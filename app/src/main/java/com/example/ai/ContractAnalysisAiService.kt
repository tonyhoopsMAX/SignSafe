package com.example.ai

import android.util.Log
import com.example.model.AnalysisOutcome
import com.example.model.CheckCategory
import com.example.model.CheckStatus
import com.example.model.DeadlineDetails
import com.example.model.MoneyDetails
import com.example.model.NOT_FOUND
import com.example.model.NegotiationScript
import com.example.model.RiskCheckItem
import com.example.model.RiskSeverity
import com.example.verification.ContractAnalysisVerifier
import com.example.verification.RawModelAnalysis
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

object AiModelConfig {
    // Primary model with LOW thinking for structured legal risk extraction
    const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
    // Current stable Gemini Flash-Lite model constant for fast fallback / replacement
    const val FALLBACK_FLASH_LITE_MODEL_NAME = "gemini-3.5-flash-lite"

    const val PRIMARY_TIMEOUT_MS = 25_000L
    const val FALLBACK_TIMEOUT_MS = 35_000L
    const val MAX_OUTPUT_TOKENS = 8192

    const val SYSTEM_INSTRUCTION =
        "You explain potential contract risks; you are not a lawyer. Use only supplied contract text. " +
            "Never invent clauses, facts, dates, law, enforceability, or illegality. Describe provisions " +
            "only as potentially one-sided, unusual, unclear, or risky for the freelancer. Every confirmed " +
            "finding must include a verbatim quotation. If a quotation cannot be supported, mark it " +
            "UNVERIFIED and do not present it as a confirmed risk. Missing protections belong in " +
            "missing_clauses. Return valid structured JSON only."
}

class ContractAnalysisAiService {

    private val contractSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "document_type_detected" to Schema.string(
                    description = "Detected document category, e.g. Freelance Service Agreement, Independent Contractor Agreement, Residential Lease, Employment Offer"
                ),
                "is_freelance_service_agreement" to Schema.boolean(
                    description = "True ONLY if the document is a US freelance, consulting, creative, or independent contractor service agreement / SOW. False for leases, W-2 employment, consumer terms, or unrelated text."
                ),
                "rejection_reason" to Schema.string(
                    description = "If is_freelance_service_agreement is false, a polite plain-English explanation of why this document is out of scope. Empty string if true."
                ),
                "summary" to Schema.string(
                    description = "One clear sentence summarizing the contract's posture from the freelancer's perspective."
                ),
                "money" to Schema.obj(
                    properties = mapOf(
                        "total_fee" to Schema.string(description = "Total fee or rate supported by text, or NOT_FOUND"),
                        "currency" to Schema.string(description = "Currency supported by text, or NOT_FOUND"),
                        "payment_due" to Schema.string(description = "Payment timing / Net terms supported by text, or NOT_FOUND"),
                        "kill_fee" to Schema.string(description = "Kill fee or early cancellation payout supported by text, or NOT_FOUND"),
                        "late_fee" to Schema.string(description = "Late payment interest or penalty supported by text, or NOT_FOUND")
                    )
                ),
                "deadlines" to Schema.obj(
                    properties = mapOf(
                        "dates" to Schema.string(description = "Key effective, delivery, or end dates supported by text, or NOT_FOUND"),
                        "notice_periods" to Schema.string(description = "Termination or dispute notice periods supported by text, or NOT_FOUND"),
                        "renewal_terms" to Schema.string(description = "Auto-renewal or extension terms supported by text, or NOT_FOUND"),
                        "missed_deadline_consequences" to Schema.string(description = "Consequences of missed deadlines supported by text, or NOT_FOUND")
                    )
                ),
                "checks" to Schema.array(
                    description = "Exactly all 8 freelancer checks in order: IP Assignment, Payment Terms, Non-compete, Indemnification, Liability Cap, Termination/Kill Fee, Unlimited Revisions, Auto-renewal",
                    items = Schema.obj(
                        properties = mapOf(
                            "category" to Schema.enumeration(values = CheckCategory.ALL_NAMES),
                            "status" to Schema.enumeration(values = listOf("PASS", "RISK", "MISSING", "UNVERIFIED")),
                            "severity" to Schema.enumeration(values = listOf("HIGH", "MEDIUM", "LOW", "NONE")),
                            "original_quote" to Schema.string(description = "Exact verbatim substring copied character-for-character from the supplied contract text, or NOT_FOUND if MISSING"),
                            "explanation" to Schema.string(description = "Plain-English explanation of what this clause or absence means"),
                            "freelancer_impact" to Schema.string(description = "Why it may disadvantage or protect the freelancer"),
                            "safer_alternative" to Schema.string(description = "Practical, balanced alternative wording or safeguard")
                        )
                    )
                ),
                "missing_clauses" to Schema.array(
                    items = Schema.string(),
                    description = "List of important freelancer protections missing from the contract"
                ),
                "negotiation_scripts" to Schema.array(
                    description = "Polite, specific, professional copy-ready messages only for confirmed RISK or MISSING items",
                    items = Schema.obj(
                        properties = mapOf(
                            "category" to Schema.enumeration(values = CheckCategory.ALL_NAMES),
                            "title" to Schema.string(description = "Short topic label for this reply"),
                            "message" to Schema.string(description = "Polite, specific, professional negotiation message ready to paste in an email")
                        )
                    )
                )
            )
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = contractSchema
        maxOutputTokens = AiModelConfig.MAX_OUTPUT_TOKENS
        temperature = 0.1f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.PRIMARY_MODEL_NAME,
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(AiModelConfig.SYSTEM_INSTRUCTION) }
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.FALLBACK_FLASH_LITE_MODEL_NAME,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(AiModelConfig.SYSTEM_INSTRUCTION) }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(AiModelConfig.PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to Flash-Lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back to Flash-Lite", e)
        }
        return withTimeout(AiModelConfig.FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeContract(
        extractedText: String,
        originalFilename: String,
        userId: String
    ): AnalysisOutcome {
        val prompt = buildString {
            appendLine("Review the following document exclusively from the US freelancer/contractor perspective.")
            appendLine("First classify document_type_detected and set is_freelance_service_agreement=true ONLY for US freelance/independent-contractor/consulting service agreements or SOWs.")
            appendLine("If it is a residential lease, W-2 employment offer, consumer receipt, or other non-freelance document, set is_freelance_service_agreement=false, explain politely in rejection_reason, and do not fabricate a contract risk report.")
            appendLine("For freelance agreements, always return ALL 8 checks: ${CheckCategory.ALL_NAMES.joinToString(", ")}.")
            appendLine("Every RISK or quoted PASS must copy an EXACT verbatim substring into original_quote from the contract text below. Do NOT paraphrase quotes. If a value is not explicitly stated, output NOT_FOUND.")
            appendLine()
            appendLine("--- BEGIN SUPPLIED CONTRACT TEXT ---")
            appendLine(extractedText)
            appendLine("--- END SUPPLIED CONTRACT TEXT ---")
        }

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Analysis returned an empty response. Please try again.")
        }

        val rawAnalysis = parseRawAnalysis(jsonString)
        return ContractAnalysisVerifier.verifyAndScore(
            raw = rawAnalysis,
            extractedContractText = extractedText,
            originalFilename = originalFilename,
            userId = userId
        )
    }

    companion object {
        private const val TAG = "ContractAiService"
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )

        fun parseRawAnalysis(jsonString: String): RawModelAnalysis {
            val root = JSONObject(jsonString)
            val moneyObj = root.optJSONObject("money") ?: JSONObject()
            val deadlinesObj = root.optJSONObject("deadlines") ?: JSONObject()
            val checksArr = root.optJSONArray("checks") ?: JSONArray()
            val missingArr = root.optJSONArray("missing_clauses") ?: JSONArray()
            val scriptsArr = root.optJSONArray("negotiation_scripts") ?: JSONArray()

            val checks = (0 until checksArr.length()).mapNotNull { idx ->
                val obj = checksArr.optJSONObject(idx) ?: return@mapNotNull null
                RiskCheckItem(
                    category = obj.optString("category", ""),
                    status = CheckStatus.fromRaw(obj.optString("status", "UNVERIFIED")),
                    severity = RiskSeverity.fromRaw(obj.optString("severity", "NONE")),
                    originalQuote = obj.optString("original_quote", NOT_FOUND),
                    explanation = obj.optString("explanation", ""),
                    freelancerImpact = obj.optString("freelancer_impact", ""),
                    saferAlternative = obj.optString("safer_alternative", "")
                )
            }

            val missingClauses = (0 until missingArr.length())
                .mapNotNull { idx -> missingArr.optString(idx, "").trim().takeIf(String::isNotBlank) }

            val scripts = (0 until scriptsArr.length()).mapNotNull { idx ->
                val obj = scriptsArr.optJSONObject(idx) ?: return@mapNotNull null
                NegotiationScript(
                    category = obj.optString("category", ""),
                    title = obj.optString("title", ""),
                    message = obj.optString("message", "")
                )
            }

            return RawModelAnalysis(
                documentTypeDetected = root.optString("document_type_detected", "Unknown Document"),
                isFreelanceServiceAgreement = root.optBoolean("is_freelance_service_agreement", false),
                rejectionReason = root.optString("rejection_reason", ""),
                summary = root.optString("summary", ""),
                money = MoneyDetails(
                    totalFee = moneyObj.optString("total_fee", NOT_FOUND).ifBlank { NOT_FOUND },
                    currency = moneyObj.optString("currency", NOT_FOUND).ifBlank { NOT_FOUND },
                    paymentDue = moneyObj.optString("payment_due", NOT_FOUND).ifBlank { NOT_FOUND },
                    killFee = moneyObj.optString("kill_fee", NOT_FOUND).ifBlank { NOT_FOUND },
                    lateFee = moneyObj.optString("late_fee", NOT_FOUND).ifBlank { NOT_FOUND }
                ),
                deadlines = DeadlineDetails(
                    dates = deadlinesObj.optString("dates", NOT_FOUND).ifBlank { NOT_FOUND },
                    noticePeriods = deadlinesObj.optString("notice_periods", NOT_FOUND).ifBlank { NOT_FOUND },
                    renewalTerms = deadlinesObj.optString("renewal_terms", NOT_FOUND).ifBlank { NOT_FOUND },
                    missedDeadlineConsequences = deadlinesObj.optString("missed_deadline_consequences", NOT_FOUND).ifBlank { NOT_FOUND }
                ),
                checks = checks,
                missingClauses = missingClauses,
                negotiationScripts = scripts
            )
        }
    }
}
