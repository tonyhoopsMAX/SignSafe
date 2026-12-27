package com.example.export

import com.example.model.ContractAnalysisReport
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportExporter {

    fun buildPlainReport(report: ContractAnalysisReport): String {
        val timestampText = if (report.createdAtMillis > 0L) {
            SimpleDateFormat("yyyy-MM-dd HH:mm z", Locale.US).format(Date(report.createdAtMillis))
        } else {
            SimpleDateFormat("yyyy-MM-dd HH:mm z", Locale.US).format(Date())
        }

        return buildString {
            appendLine("SIGNSAFE — FREELANCER EDITION | CONTRACT RISK REPORT")
            appendLine("====================================================")
            appendLine("Document: ${report.originalFilename}")
            appendLine("Detected Type: ${report.documentTypeDetected}")
            appendLine("Generated: $timestampText")
            appendLine("Source Document Retained: No (fileDeleted=true)")
            appendLine()
            appendLine("RISK SCORE: ${report.riskScore} / 100")
            appendLine("VERDICT: ${report.verdict.label}")
            appendLine("SUMMARY: ${report.summary}")
            appendLine()
            appendLine("MONEY AT RISK")
            appendLine("-------------")
            appendLine("- Total Fee: ${report.money.totalFee}")
            appendLine("- Currency: ${report.money.currency}")
            appendLine("- Payment Due: ${report.money.paymentDue}")
            appendLine("- Kill Fee: ${report.money.killFee}")
            appendLine("- Late Fee: ${report.money.lateFee}")
            appendLine()
            appendLine("DEADLINES & RENEWAL TRAPS")
            appendLine("-------------------------")
            appendLine("- Dates: ${report.deadlines.dates}")
            appendLine("- Notice Periods: ${report.deadlines.noticePeriods}")
            appendLine("- Renewal Terms: ${report.deadlines.renewalTerms}")
            appendLine("- Missed Deadline Consequences: ${report.deadlines.missedDeadlineConsequences}")
            appendLine()
            appendLine("EIGHT FREELANCER RISK CHECKS")
            appendLine("----------------------------")
            report.checks.forEachIndexed { index, check ->
                appendLine("${index + 1}. ${check.category} [${check.status.name} | Severity: ${check.severity.name}]")
                appendLine("   Quote: \"${check.originalQuote}\"")
                appendLine("   Explanation: ${check.explanation}")
                appendLine("   Freelancer Impact: ${check.freelancerImpact}")
                appendLine("   Safer Alternative: ${check.saferAlternative}")
                appendLine()
            }
            appendLine("MISSING PROTECTIONS")
            appendLine("-------------------")
            if (report.missingClauses.isEmpty()) {
                appendLine("- None flagged")
            } else {
                report.missingClauses.forEach { appendLine("- $it") }
            }
            appendLine()
            appendLine("NEGOTIATION SCRIPTS")
            appendLine("-------------------")
            if (report.negotiationScripts.isEmpty()) {
                appendLine("- No scripts generated for this report.")
            } else {
                report.negotiationScripts.forEachIndexed { idx, script ->
                    appendLine("${idx + 1}. [${script.category}] ${script.title}")
                    appendLine(script.message)
                    appendLine()
                }
            }
            appendLine("----------------------------------------------------")
            appendLine("DISCLAIMER: Informational only — SignSafe is not a lawyer and does not provide legal advice.")
        }
    }
}
