package com.example.model

enum class CheckCategory(val displayName: String) {
    IP_ASSIGNMENT("IP Assignment"),
    PAYMENT_TERMS("Payment Terms"),
    NON_COMPETE("Non-compete"),
    INDEMNIFICATION("Indemnification"),
    LIABILITY_CAP("Liability Cap"),
    TERMINATION_KILL_FEE("Termination/Kill Fee"),
    UNLIMITED_REVISIONS("Unlimited Revisions"),
    AUTO_RENEWAL("Auto-renewal");

    companion object {
        val ALL_NAMES: List<String> = entries.map { it.displayName }

        fun fromRaw(raw: String): CheckCategory? {
            val normalized = raw.trim().lowercase()
            return entries.firstOrNull {
                it.displayName.lowercase() == normalized || it.name.lowercase() == normalized
            } ?: when {
                "ip" in normalized || "intellectual" in normalized -> IP_ASSIGNMENT
                "payment" in normalized || "fee" in normalized && "kill" !in normalized -> PAYMENT_TERMS
                "non-compete" in normalized || "noncompete" in normalized || "non compete" in normalized -> NON_COMPETE
                "indemn" in normalized -> INDEMNIFICATION
                "liability" in normalized -> LIABILITY_CAP
                "terminat" in normalized || "kill" in normalized -> TERMINATION_KILL_FEE
                "revision" in normalized -> UNLIMITED_REVISIONS
                "renew" in normalized -> AUTO_RENEWAL
                else -> null
            }
        }
    }
}

enum class CheckStatus {
    PASS,
    RISK,
    MISSING,
    UNVERIFIED;

    companion object {
        fun fromRaw(raw: String?): CheckStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: UNVERIFIED
    }
}

enum class RiskSeverity {
    HIGH,
    MEDIUM,
    LOW,
    NONE;

    companion object {
        fun fromRaw(raw: String?): RiskSeverity =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
}

enum class ContractVerdict(val label: String, val displayTitle: String, val subtitle: String) {
    LOOKS_BALANCED(
        label = "LOOKS_BALANCED",
        displayTitle = "Looks Balanced",
        subtitle = "No high-risk clauses confirmed in the verified contract text."
    ),
    REVIEW_CAREFULLY(
        label = "REVIEW_CAREFULLY",
        displayTitle = "Review Carefully",
        subtitle = "Moderate risks or missing freelancer protections warrant review."
    ),
    HIGH_RISK_REVIEW(
        label = "HIGH_RISK_REVIEW",
        displayTitle = "High-Risk Review",
        subtitle = "Significant one-sided risks confirmed. Negotiate before signing."
    );

    companion object {
        fun fromScore(score: Int): ContractVerdict = when {
            score >= 75 -> LOOKS_BALANCED
            score >= 50 -> REVIEW_CAREFULLY
            else -> HIGH_RISK_REVIEW
        }

        fun fromRaw(raw: String?): ContractVerdict =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: HIGH_RISK_REVIEW
    }
}

enum class ScanStage(val title: String, val detail: String) {
    EXTRACTING_TEXT(
        title = "Extracting text",
        detail = "Reading document structure locally in memory without saving files."
    ),
    CHECKING_RISKS(
        title = "Checking freelancer risks",
        detail = "Evaluating IP, payment, liability, termination, revisions, and renewals."
    ),
    VERIFYING_QUOTES(
        title = "Verifying quotations",
        detail = "Cross-checking every flagged quote verbatim and recalculating score."
    )
}

data class MoneyDetails(
    val totalFee: String = NOT_FOUND,
    val currency: String = NOT_FOUND,
    val paymentDue: String = NOT_FOUND,
    val killFee: String = NOT_FOUND,
    val lateFee: String = NOT_FOUND
)

data class DeadlineDetails(
    val dates: String = NOT_FOUND,
    val noticePeriods: String = NOT_FOUND,
    val renewalTerms: String = NOT_FOUND,
    val missedDeadlineConsequences: String = NOT_FOUND
)

data class RiskCheckItem(
    val category: String,
    val status: CheckStatus,
    val severity: RiskSeverity,
    val originalQuote: String,
    val explanation: String,
    val freelancerImpact: String,
    val saferAlternative: String
)

data class NegotiationScript(
    val category: String,
    val title: String,
    val message: String
)

data class ContractAnalysisReport(
    val id: String = "",
    val userId: String = "",
    val originalFilename: String = "",
    val fileDeleted: Boolean = true,
    val documentTypeDetected: String = "",
    val riskScore: Int = 0,
    val verdict: ContractVerdict = ContractVerdict.HIGH_RISK_REVIEW,
    val summary: String = "",
    val money: MoneyDetails = MoneyDetails(),
    val deadlines: DeadlineDetails = DeadlineDetails(),
    val checks: List<RiskCheckItem> = emptyList(),
    val missingClauses: List<String> = emptyList(),
    val negotiationScripts: List<NegotiationScript> = emptyList(),
    val createdAtMillis: Long = 0L
)

data class UserQuotaProfile(
    val userId: String = "",
    val freeScanUsed: Boolean = false,
    val creditsRemaining: Int = 0,
    val dailyScanCount: Int = 0,
    val dailyWindowDate: String = ""
) {
    val hasAvailableScan: Boolean
        get() = !freeScanUsed || creditsRemaining > 0
}

sealed interface AnalysisOutcome {
    data class Success(val report: ContractAnalysisReport) : AnalysisOutcome
    data class RejectedNonFreelance(
        val documentTypeDetected: String,
        val reason: String
    ) : AnalysisOutcome
}

const val NOT_FOUND = "NOT_FOUND"
