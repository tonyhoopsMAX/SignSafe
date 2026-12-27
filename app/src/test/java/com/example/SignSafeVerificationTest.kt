package com.example

import com.example.ai.ContractAnalysisAiService
import com.example.export.ReportExporter
import com.example.extraction.DocumentFormat
import com.example.extraction.DocumentTextExtractor
import com.example.extraction.ExtractionException
import com.example.model.AnalysisOutcome
import com.example.model.CheckCategory
import com.example.model.CheckStatus
import com.example.model.ContractVerdict
import com.example.model.DeadlineDetails
import com.example.model.MoneyDetails
import com.example.model.NOT_FOUND
import com.example.model.NegotiationScript
import com.example.model.RiskCheckItem
import com.example.model.RiskSeverity
import com.example.model.UserQuotaProfile
import com.example.verification.ContractAnalysisVerifier
import com.example.verification.RawModelAnalysis
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SignSafeVerificationTest {

    @Test
    fun `high risk synthetic freelance contract verifies verbatim quotes and recalculates score`() {
        val highRiskContract = """
            FREELANCE DESIGN SERVICES AGREEMENT
            Client agrees to pay Contractor a total fee of $4,500 USD upon completion.
            Payment Terms: Invoices shall be paid Net 90 days after Client final approval.
            IP Assignment: Contractor assigns all right, title, and interest in all Deliverables and any pre-existing tools or background IP incorporated therein.
            Indemnification: Contractor shall indemnify, defend, and hold harmless Client from any and all unlimited claims, losses, and legal fees without cap.
            Revisions: Contractor shall provide unlimited revisions at no additional charge until Client is satisfied.
            Non-compete: Contractor agrees not to work with any competing software company for 24 months worldwide.
        """.trimIndent()

        val raw = RawModelAnalysis(
            documentTypeDetected = "Freelance Design Services Agreement",
            isFreelanceServiceAgreement = true,
            rejectionReason = "",
            summary = "High-risk freelance agreement with Net 90 payment, pre-existing IP assignment, unlimited liability, and unlimited revisions.",
            money = MoneyDetails(
                totalFee = "$4,500",
                currency = "USD",
                paymentDue = "Net 90 days after Client final approval",
                killFee = NOT_FOUND,
                lateFee = NOT_FOUND
            ),
            deadlines = DeadlineDetails(
                dates = NOT_FOUND,
                noticePeriods = NOT_FOUND,
                renewalTerms = NOT_FOUND,
                missedDeadlineConsequences = NOT_FOUND
            ),
            checks = listOf(
                RiskCheckItem(
                    category = "IP Assignment",
                    status = CheckStatus.RISK,
                    severity = RiskSeverity.HIGH,
                    originalQuote = "Contractor assigns all right, title, and interest in all Deliverables and any pre-existing tools or background IP incorporated therein.",
                    explanation = "Transfers pre-existing tools along with deliverables.",
                    freelancerImpact = "You could lose rights to reusable libraries.",
                    saferAlternative = "Carve out background IP with a non-exclusive license."
                ),
                RiskCheckItem(
                    category = "Payment Terms",
                    status = CheckStatus.RISK,
                    severity = RiskSeverity.HIGH,
                    originalQuote = "Invoices shall be paid Net 90 days after Client final approval.",
                    explanation = "90-day delay tied to subjective approval.",
                    freelancerImpact = "Severe cashflow delay.",
                    saferAlternative = "Request Net 15 or Net 30 with milestone payments."
                ),
                RiskCheckItem(
                    category = "Non-compete",
                    status = CheckStatus.RISK,
                    severity = RiskSeverity.MEDIUM,
                    originalQuote = "Contractor agrees not to work with any competing software company for 24 months worldwide.",
                    explanation = "Broad 2-year non-compete.",
                    freelancerImpact = "Restricts future freelance clients.",
                    saferAlternative = "Limit to confidentiality and non-solicitation only."
                ),
                RiskCheckItem(
                    category = "Indemnification",
                    status = CheckStatus.RISK,
                    severity = RiskSeverity.HIGH,
                    originalQuote = "Contractor shall indemnify, defend, and hold harmless Client from any and all unlimited claims, losses, and legal fees without cap.",
                    explanation = "Uncapped indemnification obligation.",
                    freelancerImpact = "Personal financial exposure exceeds project fee.",
                    saferAlternative = "Cap indemnity at fees paid under this agreement."
                ),
                RiskCheckItem(
                    category = "Liability Cap",
                    status = CheckStatus.MISSING,
                    severity = RiskSeverity.NONE,
                    originalQuote = NOT_FOUND,
                    explanation = "No limitation of liability clause found.",
                    freelancerImpact = "Uncapped liability exposure.",
                    saferAlternative = "Add a mutual liability cap equal to total fees paid."
                ),
                RiskCheckItem(
                    category = "Termination/Kill Fee",
                    status = CheckStatus.MISSING,
                    severity = RiskSeverity.NONE,
                    originalQuote = NOT_FOUND,
                    explanation = "No kill fee or termination notice protection.",
                    freelancerImpact = "Risk of unpaid work if cancelled mid-project.",
                    saferAlternative = "Add a 25% kill fee plus payment for completed milestones."
                ),
                RiskCheckItem(
                    category = "Unlimited Revisions",
                    status = CheckStatus.RISK,
                    severity = RiskSeverity.HIGH,
                    originalQuote = "Contractor shall provide unlimited revisions at no additional charge until Client is satisfied.",
                    explanation = "Unbounded revision obligation.",
                    freelancerImpact = "Scope creep with no extra pay.",
                    saferAlternative = "Cap included revisions at 2 rounds."
                ),
                RiskCheckItem(
                    category = "Auto-renewal",
                    status = CheckStatus.RISK,
                    severity = RiskSeverity.HIGH,
                    // Hallucinated quote NOT present in contract text -> MUST become UNVERIFIED!
                    originalQuote = "This agreement automatically renews for successive twelve-month terms unless cancelled 60 days prior.",
                    explanation = "Hallucinated auto-renewal.",
                    freelancerImpact = "Should not be trusted.",
                    saferAlternative = "N/A"
                )
            ),
            missingClauses = listOf("Liability Cap", "Termination/Kill Fee"),
            negotiationScripts = listOf(
                NegotiationScript(
                    category = "Payment Terms",
                    title = "Adjust Net 90 to Net 15",
                    message = "Hi, could we update Payment Terms from Net 90 to Net 15 from invoice date?"
                ),
                NegotiationScript(
                    category = "Auto-renewal",
                    title = "Hallucinated renewal script",
                    message = "This script must be stripped because the quote is unverified."
                )
            )
        )

        val outcome = ContractAnalysisVerifier.verifyAndScore(
            raw = raw,
            extractedContractText = highRiskContract,
            originalFilename = "high_risk_msa.pdf",
            userId = "user_test_1"
        )

        assertTrue(outcome is AnalysisOutcome.Success)
        val report = (outcome as AnalysisOutcome.Success).report

        // 4 confirmed HIGH (-100) + 1 confirmed MEDIUM (-10) -> clamped at 0; hallucinated Auto-renewal excluded
        assertEquals(0, report.riskScore)
        assertEquals(ContractVerdict.HIGH_RISK_REVIEW, report.verdict)
        assertEquals(8, report.checks.size)
        assertTrue(report.fileDeleted)

        val autoRenewal = report.checks.first { it.category == CheckCategory.AUTO_RENEWAL.displayName }
        assertEquals(CheckStatus.UNVERIFIED, autoRenewal.status)
        assertEquals(RiskSeverity.NONE, autoRenewal.severity)

        // Hallucinated category script must be stripped
        assertEquals(1, report.negotiationScripts.size)
        assertEquals("Payment Terms", report.negotiationScripts.first().category)

        // Download report must never leak source contract text
        val exported = ReportExporter.buildPlainReport(report)
        assertTrue(exported.contains("HIGH_RISK_REVIEW"))
        assertFalse(exported.contains("FREELANCE DESIGN SERVICES AGREEMENT"))
    }

    @Test
    fun `balanced synthetic freelance contract returns high score and invents no warnings`() {
        val balancedContract = """
            INDEPENDENT CONTRACTOR CONSULTING AGREEMENT
            Total Compensation: $6,000 USD, payable Net 15 days of invoice.
            Ownership: Client owns final paid Deliverables; Contractor retains all pre-existing tools and know-how.
            Revisions: Up to two (2) rounds of revisions are included.
            Termination: Either party may terminate with 14 days written notice; Client pays for completed work plus a 20% kill fee on remaining milestones.
            Liability Cap: Neither party's liability shall exceed the total fees paid under this Agreement.
            Indemnification: Each party indemnifies the other only for third-party claims arising from its own gross negligence or willful misconduct, capped at fees paid.
            Non-compete: No exclusivity or post-termination non-compete applies.
            Renewal: This Agreement expires upon final delivery and does not auto-renew.
        """.trimIndent()

        val raw = RawModelAnalysis(
            documentTypeDetected = "Independent Contractor Consulting Agreement",
            isFreelanceServiceAgreement = true,
            rejectionReason = "",
            summary = "Balanced contractor agreement with Net 15 payment, clear IP boundaries, 2 revision rounds, and a mutual liability cap.",
            money = MoneyDetails(
                totalFee = "$6,000",
                currency = "USD",
                paymentDue = "Net 15 days of invoice",
                killFee = "20% kill fee on remaining milestones",
                lateFee = NOT_FOUND
            ),
            deadlines = DeadlineDetails(
                dates = NOT_FOUND,
                noticePeriods = "14 days written notice",
                renewalTerms = "Expires upon final delivery; does not auto-renew",
                missedDeadlineConsequences = NOT_FOUND
            ),
            checks = listOf(
                RiskCheckItem("IP Assignment", CheckStatus.PASS, RiskSeverity.NONE, "Client owns final paid Deliverables; Contractor retains all pre-existing tools and know-how.", "Balanced IP.", "Protects tools.", "No change needed."),
                RiskCheckItem("Payment Terms", CheckStatus.PASS, RiskSeverity.NONE, "Total Compensation: $6,000 USD, payable Net 15 days of invoice.", "Fast payment.", "Good cashflow.", "No change needed."),
                RiskCheckItem("Non-compete", CheckStatus.PASS, RiskSeverity.NONE, "No exclusivity or post-termination non-compete applies.", "No restriction.", "Freedom to work.", "No change needed."),
                RiskCheckItem("Indemnification", CheckStatus.PASS, RiskSeverity.NONE, "Each party indemnifies the other only for third-party claims arising from its own gross negligence or willful misconduct, capped at fees paid.", "Mutual and capped.", "Fair risk sharing.", "No change needed."),
                RiskCheckItem("Liability Cap", CheckStatus.PASS, RiskSeverity.NONE, "Neither party's liability shall exceed the total fees paid under this Agreement.", "Mutual cap.", "Limits downside.", "No change needed."),
                RiskCheckItem("Termination/Kill Fee", CheckStatus.PASS, RiskSeverity.NONE, "Either party may terminate with 14 days written notice; Client pays for completed work plus a 20% kill fee on remaining milestones.", "Kill fee included.", "Protects time.", "No change needed."),
                RiskCheckItem("Unlimited Revisions", CheckStatus.PASS, RiskSeverity.NONE, "Up to two (2) rounds of revisions are included.", "Capped revisions.", "Prevents scope creep.", "No change needed."),
                RiskCheckItem("Auto-renewal", CheckStatus.PASS, RiskSeverity.NONE, "This Agreement expires upon final delivery and does not auto-renew.", "No auto-renewal.", "Clean exit.", "No change needed.")
            ),
            missingClauses = emptyList(),
            negotiationScripts = emptyList()
        )

        val outcome = ContractAnalysisVerifier.verifyAndScore(
            raw = raw,
            extractedContractText = balancedContract,
            originalFilename = "balanced_sow.docx",
            userId = "user_test_1"
        )

        assertTrue(outcome is AnalysisOutcome.Success)
        val report = (outcome as AnalysisOutcome.Success).report
        assertEquals(100, report.riskScore)
        assertEquals(ContractVerdict.LOOKS_BALANCED, report.verdict)
        assertEquals(NOT_FOUND, report.money.lateFee)
        assertTrue(report.checks.all { it.status == CheckStatus.PASS })
    }

    @Test
    fun `synthetic residential lease is politely rejected`() {
        val leaseJson = """
            {
              "document_type_detected": "Residential Apartment Lease Agreement",
              "is_freelance_service_agreement": false,
              "rejection_reason": "This document is a residential apartment lease, not a US freelance or contractor service agreement.",
              "summary": "",
              "money": {},
              "deadlines": {},
              "checks": [],
              "missing_clauses": [],
              "negotiation_scripts": []
            }
        """.trimIndent()

        val parsed = ContractAnalysisAiService.parseRawAnalysis(leaseJson)
        val outcome = ContractAnalysisVerifier.verifyAndScore(
            raw = parsed,
            extractedContractText = "RESIDENTIAL LEASE AGREEMENT Landlord rents Apartment 4B to Tenant for $2,200/month.",
            originalFilename = "apartment_lease.pdf",
            userId = "user_test_1"
        )

        assertTrue(outcome is AnalysisOutcome.RejectedNonFreelance)
        val rejected = outcome as AnalysisOutcome.RejectedNonFreelance
        assertEquals("Residential Apartment Lease Agreement", rejected.documentTypeDetected)
        assertTrue(rejected.reason.contains("lease", ignoreCase = true))
    }

    @Test
    fun `in-memory docx and txt extraction enforce limits and normalize text`() {
        // Build a minimal valid DOCX ZIP in memory
        val docXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>FREELANCE SERVICE AGREEMENT</w:t></w:r></w:p>
                <w:p><w:r><w:t>Contractor shall be paid $3,000 USD within 15 days of invoice.</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(docXml.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }

        val extractedDocx = DocumentTextExtractor.extractFromBytes(
            bytes = baos.toByteArray(),
            format = DocumentFormat.DOCX,
            filename = "sow.docx"
        )
        assertTrue(extractedDocx.text.contains("FREELANCE SERVICE AGREEMENT"))
        assertTrue(extractedDocx.text.contains("$3,000 USD"))
        assertEquals(1, extractedDocx.pageCount)

        // Reject >20 pages pasted text
        val hugeText = List(11_000) { "contract" }.joinToString(" ")
        var threwTooManyPages = false
        try {
            DocumentTextExtractor.extractFromPastedText(hugeText)
        } catch (_: ExtractionException.TooManyPages) {
            threwTooManyPages = true
        }
        assertTrue(threwTooManyPages)

        // Free scan allowance check
        val freshProfile = UserQuotaProfile(userId = "u1", freeScanUsed = false, creditsRemaining = 0)
        assertTrue(freshProfile.hasAvailableScan)
        val exhaustedProfile = UserQuotaProfile(userId = "u1", freeScanUsed = true, creditsRemaining = 0)
        assertFalse(exhaustedProfile.hasAvailableScan)
    }
}
