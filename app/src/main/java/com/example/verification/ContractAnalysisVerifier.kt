package com.example.verification

import com.example.model.AnalysisOutcome
import com.example.model.CheckCategory
import com.example.model.CheckStatus
import com.example.model.ContractAnalysisReport
import com.example.model.ContractVerdict
import com.example.model.DeadlineDetails
import com.example.model.MoneyDetails
import com.example.model.NOT_FOUND
import com.example.model.NegotiationScript
import com.example.model.RiskCheckItem
import com.example.model.RiskSeverity
import kotlin.math.max

data class RawModelAnalysis(
    val documentTypeDetected: String,
    val isFreelanceServiceAgreement: Boolean,
    val rejectionReason: String,
    val summary: String,
    val money: MoneyDetails,
    val deadlines: DeadlineDetails,
    val checks: List<RiskCheckItem>,
    val missingClauses: List<String>,
    val negotiationScripts: List<NegotiationScript>
)

object ContractAnalysisVerifier {

    private const val MIN_VERBATIM_QUOTE_CHARS = 10

    fun normalizeForMatch(input: String): String {
        return input
            .replace('\u00A0', ' ')
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('“', '"')
            .replace('”', '"')
            .replace('–', '-')
            .replace('—', '-')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun quoteExistsInContract(normalizedContract: String, quote: String): Boolean {
        val normalizedQuote = normalizeForMatch(quote)
        if (normalizedQuote.length < MIN_VERBATIM_QUOTE_CHARS) return false
        if (normalizedQuote.equals(NOT_FOUND, ignoreCase = true)) return false
        return normalizedContract.contains(normalizedQuote, ignoreCase = true)
    }

    fun verifyAndScore(
        raw: RawModelAnalysis,
        extractedContractText: String,
        originalFilename: String,
        userId: String
    ): AnalysisOutcome {
        val detectedType = raw.documentTypeDetected.trim().ifBlank { "Unknown Document" }
        if (!raw.isFreelanceServiceAgreement) {
            val reason = raw.rejectionReason.trim().ifBlank {
                "SignSafe is focused exclusively on US freelance and contractor service agreements. This document appears to be \"$detectedType\"."
            }
            return AnalysisOutcome.RejectedNonFreelance(
                documentTypeDetected = detectedType,
                reason = reason
            )
        }

        val normalizedContract = normalizeForMatch(extractedContractText)

        // Index AI-returned checks by canonical CheckCategory
        val checksByCategory = linkedMapOf<CheckCategory, RiskCheckItem>()
        for (item in raw.checks) {
            val canonical = CheckCategory.fromRaw(item.category) ?: continue
            if (!checksByCategory.containsKey(canonical)) {
                checksByCategory[canonical] = item.copy(category = canonical.displayName)
            }
        }

        val verifiedChecks = mutableListOf<RiskCheckItem>()
        val unverifiedCategories = mutableSetOf<String>()
        val confirmedRiskCategories = mutableSetOf<String>()

        for (category in CheckCategory.entries) {
            val candidate = checksByCategory[category]
            if (candidate == null) {
                verifiedChecks.add(
                    RiskCheckItem(
                        category = category.displayName,
                        status = CheckStatus.UNVERIFIED,
                        severity = RiskSeverity.NONE,
                        originalQuote = NOT_FOUND,
                        explanation = "This check was not returned in the analysis output and remains unverified.",
                        freelancerImpact = "Review the contract manually for ${category.displayName} terms.",
                        saferAlternative = "Confirm explicit ${category.displayName} terms in writing before signing."
                    )
                )
                unverifiedCategories.add(category.displayName)
                continue
            }

            val sanitizedQuote = normalizeForMatch(candidate.originalQuote)
            val verifiedItem = when (candidate.status) {
                CheckStatus.RISK -> {
                    if (quoteExistsInContract(normalizedContract, sanitizedQuote)) {
                        val effectiveSeverity = if (candidate.severity == RiskSeverity.NONE) {
                            RiskSeverity.MEDIUM
                        } else {
                            candidate.severity
                        }
                        confirmedRiskCategories.add(category.displayName)
                        candidate.copy(
                            category = category.displayName,
                            status = CheckStatus.RISK,
                            severity = effectiveSeverity,
                            originalQuote = sanitizedQuote,
                            explanation = candidate.explanation.ifBlank { "Potential risk identified in quoted clause." },
                            freelancerImpact = candidate.freelancerImpact.ifBlank { "May disadvantage the freelancer if left unmodified." },
                            saferAlternative = candidate.saferAlternative.ifBlank { "Request balanced, mutually protective wording." }
                        )
                    } else {
                        unverifiedCategories.add(category.displayName)
                        candidate.copy(
                            category = category.displayName,
                            status = CheckStatus.UNVERIFIED,
                            severity = RiskSeverity.NONE,
                            originalQuote = "UNVERIFIED — quote could not be matched verbatim in contract text",
                            explanation = "A potential concern was flagged, but the supporting quotation could not be verified verbatim in the extracted document.",
                            freelancerImpact = "Unverified finding excluded from risk score; inspect the contract text directly.",
                            saferAlternative = candidate.saferAlternative.ifBlank { "Verify exact wording in the agreement before requesting changes." }
                        )
                    }
                }
                CheckStatus.PASS -> {
                    if (sanitizedQuote.isNotBlank() &&
                        !sanitizedQuote.equals(NOT_FOUND, ignoreCase = true) &&
                        !quoteExistsInContract(normalizedContract, sanitizedQuote)
                    ) {
                        unverifiedCategories.add(category.displayName)
                        candidate.copy(
                            category = category.displayName,
                            status = CheckStatus.UNVERIFIED,
                            severity = RiskSeverity.NONE,
                            originalQuote = "UNVERIFIED — quote could not be matched verbatim in contract text",
                            explanation = "The referenced clause could not be verified verbatim in the contract text.",
                            freelancerImpact = "Unverified clause; review manually.",
                            saferAlternative = candidate.saferAlternative.ifBlank { NOT_FOUND }
                        )
                    } else {
                        candidate.copy(
                            category = category.displayName,
                            status = CheckStatus.PASS,
                            severity = RiskSeverity.NONE,
                            originalQuote = if (sanitizedQuote.isBlank()) NOT_FOUND else sanitizedQuote,
                            explanation = candidate.explanation.ifBlank { "Quoted provision appears balanced for a freelance agreement." },
                            freelancerImpact = candidate.freelancerImpact.ifBlank { "Low risk to the freelancer based on quoted language." },
                            saferAlternative = candidate.saferAlternative.ifBlank { "No change required." }
                        )
                    }
                }
                CheckStatus.MISSING -> {
                    candidate.copy(
                        category = category.displayName,
                        status = CheckStatus.MISSING,
                        severity = RiskSeverity.NONE,
                        originalQuote = NOT_FOUND,
                        explanation = candidate.explanation.ifBlank { "No explicit ${category.displayName} clause was found in the contract." },
                        freelancerImpact = candidate.freelancerImpact.ifBlank { "Absence of clear ${category.displayName} terms creates ambiguity for the freelancer." },
                        saferAlternative = candidate.saferAlternative.ifBlank { "Add an explicit, balanced ${category.displayName} clause." }
                    )
                }
                CheckStatus.UNVERIFIED -> {
                    unverifiedCategories.add(category.displayName)
                    candidate.copy(
                        category = category.displayName,
                        status = CheckStatus.UNVERIFIED,
                        severity = RiskSeverity.NONE,
                        originalQuote = NOT_FOUND,
                        explanation = candidate.explanation.ifBlank { "Could not verify clause language from the supplied text." },
                        freelancerImpact = candidate.freelancerImpact.ifBlank { "Inspect the agreement directly." },
                        saferAlternative = candidate.saferAlternative.ifBlank { NOT_FOUND }
                    )
                }
            }
            verifiedChecks.add(verifiedItem)
        }

        // Deterministically recalculate score from verified RISK checks only
        var penalty = 0
        for (check in verifiedChecks) {
            if (check.status == CheckStatus.RISK) {
                penalty += when (check.severity) {
                    RiskSeverity.HIGH -> 25
                    RiskSeverity.MEDIUM -> 10
                    RiskSeverity.LOW -> 3
                    RiskSeverity.NONE -> 0
                }
            }
        }
        val recalculatedScore = max(0, 100 - penalty)

        // Never label incomplete/mostly-unverified extraction as balanced
        val verifiedCount = verifiedChecks.count { it.status != CheckStatus.UNVERIFIED }
        val finalVerdict = if (verifiedCount < 4 && recalculatedScore >= 75) {
            ContractVerdict.REVIEW_CAREFULLY
        } else {
            ContractVerdict.fromScore(recalculatedScore)
        }

        // Unsupported quotations become UNVERIFIED and CANNOT generate negotiation scripts
        val allowedScriptCategories = confirmedRiskCategories + verifiedChecks
            .filter { it.status == CheckStatus.MISSING }
            .map { it.category }

        val verifiedScripts = raw.negotiationScripts
            .mapNotNull { script ->
                val canonical = CheckCategory.fromRaw(script.category)?.displayName ?: return@mapNotNull null
                if (canonical in unverifiedCategories) return@mapNotNull null
                if (canonical !in allowedScriptCategories) return@mapNotNull null
                val cleanMsg = script.message.trim()
                if (cleanMsg.isBlank()) return@mapNotNull null
                NegotiationScript(
                    category = canonical,
                    title = script.title.trim().ifBlank { "Request clarification on $canonical" },
                    message = cleanMsg
                )
            }

        val normalizedMissing = (raw.missingClauses.mapNotNull { it.trim().takeIf(String::isNotBlank) } +
            verifiedChecks.filter { it.status == CheckStatus.MISSING }.map { it.category })
            .distinct()

        return AnalysisOutcome.Success(
            ContractAnalysisReport(
                userId = userId,
                originalFilename = originalFilename.take(120),
                fileDeleted = true,
                documentTypeDetected = detectedType,
                riskScore = recalculatedScore,
                verdict = finalVerdict,
                summary = raw.summary.trim().ifBlank {
                    "Contract reviewed across eight core freelancer protection checks."
                },
                money = sanitizeMoney(raw.money),
                deadlines = sanitizeDeadlines(raw.deadlines),
                checks = verifiedChecks,
                missingClauses = normalizedMissing,
                negotiationScripts = verifiedScripts
            )
        )
    }

    private fun sanitizeMoney(money: MoneyDetails): MoneyDetails = MoneyDetails(
        totalFee = money.totalFee.orNotFound(),
        currency = money.currency.orNotFound(),
        paymentDue = money.paymentDue.orNotFound(),
        killFee = money.killFee.orNotFound(),
        lateFee = money.lateFee.orNotFound()
    )

    private fun sanitizeDeadlines(deadlines: DeadlineDetails): DeadlineDetails = DeadlineDetails(
        dates = deadlines.dates.orNotFound(),
        noticePeriods = deadlines.noticePeriods.orNotFound(),
        renewalTerms = deadlines.renewalTerms.orNotFound(),
        missedDeadlineConsequences = deadlines.missedDeadlineConsequences.orNotFound()
    )

    private fun String.orNotFound(): String = trim().ifBlank { NOT_FOUND }
}
