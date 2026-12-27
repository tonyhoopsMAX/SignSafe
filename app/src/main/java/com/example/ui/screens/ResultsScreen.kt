package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.export.ReportExporter
import com.example.model.CheckStatus
import com.example.model.ContractAnalysisReport
import com.example.model.ContractVerdict
import com.example.model.NOT_FOUND
import com.example.model.NegotiationScript
import com.example.model.RiskCheckItem
import com.example.model.RiskSeverity
import com.example.ui.theme.CardSurface
import com.example.ui.theme.ChampagneBright
import com.example.ui.theme.ChampagneContainer
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IvoryMuted
import com.example.ui.theme.IvoryPrimary
import com.example.ui.theme.IvorySecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NewsreaderFamily
import com.example.ui.theme.OnChampagneDark
import com.example.ui.theme.RiskBalanced
import com.example.ui.theme.RiskBalancedBg
import com.example.ui.theme.RiskCaution
import com.example.ui.theme.RiskCautionBg
import com.example.ui.theme.RiskHigh
import com.example.ui.theme.RiskHighBg
import com.example.ui.theme.RiskUnverified
import com.example.ui.theme.RiskUnverifiedBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SubtleGoldBorder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class CheckFilter(val label: String) {
    ALL("All"),
    RISK("Risks"),
    MISSING("Missing"),
    PASS("Passed"),
    UNVERIFIED("Unverified")
}

@Composable
fun ResultsScreen(
    report: ContractAnalysisReport,
    onBack: () -> Unit,
    onDeleteAnalysis: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(CheckFilter.ALL) }
    var summaryCopied by remember { mutableStateOf(false) }
    var allScriptsCopied by remember { mutableStateOf(false) }
    val copiedScriptIndices = remember { mutableStateMapOf<Int, Boolean>() }

    // Default expanded: RISK, MISSING, UNVERIFIED; collapsed: PASS for executive readability
    val expandedChecks = remember(report.id, report.checks) {
        mutableStateMapOf<String, Boolean>().apply {
            report.checks.forEach { item ->
                put(item.category, item.status != CheckStatus.PASS)
            }
        }
    }

    BackHandler { onBack() }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            try {
                val content = ReportExporter.buildPlainReport(report)
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(content.toByteArray(StandardCharsets.UTF_8))
                }
                Toast.makeText(context, "Report downloaded (source contract omitted).", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Could not save report: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = SlateSurface,
            titleContentColor = IvoryPrimary,
            textContentColor = IvorySecondary,
            title = {
                Text("Delete Analysis?", style = MaterialTheme.typography.headlineSmall)
            },
            text = {
                Text("This permanently removes this saved report from your history. Your source contract was already discarded.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAnalysis(report.id)
                    }
                ) {
                    Text("Delete", color = RiskHigh, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = IvorySecondary)
                }
            }
        )
    }

    val riskCount = remember(report.checks) { report.checks.count { it.status == CheckStatus.RISK } }
    val missingCount = remember(report.checks) { report.checks.count { it.status == CheckStatus.MISSING } }
    val passCount = remember(report.checks) { report.checks.count { it.status == CheckStatus.PASS } }
    val unverifiedCount = remember(report.checks) { report.checks.count { it.status == CheckStatus.UNVERIFIED } }

    val filteredChecks = remember(report.checks, selectedFilter) {
        when (selectedFilter) {
            CheckFilter.ALL -> report.checks
            CheckFilter.RISK -> report.checks.filter { it.status == CheckStatus.RISK }
            CheckFilter.MISSING -> report.checks.filter { it.status == CheckStatus.MISSING }
            CheckFilter.PASS -> report.checks.filter { it.status == CheckStatus.PASS }
            CheckFilter.UNVERIFIED -> report.checks.filter { it.status == CheckStatus.UNVERIFIED }
        }
    }

    val allFilteredExpanded = filteredChecks.isNotEmpty() && filteredChecks.all { expandedChecks[it.category] == true }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 24.dp)
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top bar navigation
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = IvoryPrimary
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = report.originalFilename.ifBlank { "Contract Review" },
                        style = MaterialTheme.typography.titleMedium,
                        color = IvoryPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${report.documentTypeDetected} • Source discarded",
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 1. Editorial Risk Score & Verdict Card with animated radial arc
            VerdictScoreCard(
                score = report.riskScore,
                verdict = report.verdict,
                riskCount = riskCount,
                missingCount = missingCount,
                passCount = passCount,
                unverifiedCount = unverifiedCount
            )

            // 2. Executive Summary Card
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, SubtleGoldBorder),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "EXECUTIVE SUMMARY",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                            color = ChampagneBright
                        )
                        TextButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(report.summary))
                                summaryCopied = true
                                scope.launch {
                                    delay(2000)
                                    summaryCopied = false
                                }
                                Toast.makeText(context, "Summary copied.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(
                                imageVector = if (summaryCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                contentDescription = if (summaryCopied) "Copied summary" else "Copy summary",
                                tint = if (summaryCopied) RiskBalanced else ChampagneBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (summaryCopied) "Copied" else "Copy",
                                color = if (summaryCopied) RiskBalanced else ChampagneBright,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    Text(
                        text = report.summary,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = NewsreaderFamily,
                            fontSize = 18.sp,
                            lineHeight = 26.sp
                        ),
                        color = IvoryPrimary
                    )
                }
            }

            // 3. Money-at-Risk Panel
            SectionCard(
                title = "Money at Risk",
                icon = Icons.Filled.AttachMoney,
                accentColor = ChampagneBright
            ) {
                DetailMetricRow("Total Fee", report.money.totalFee, emphasize = true)
                HairlineInset()
                DetailMetricRow("Currency", report.money.currency)
                HairlineInset()
                DetailMetricRow("Payment Due", report.money.paymentDue)
                HairlineInset()
                DetailMetricRow("Kill Fee", report.money.killFee)
                HairlineInset()
                DetailMetricRow("Late Fee", report.money.lateFee)
            }

            // 4. Deadlines & Renewal Traps
            SectionCard(
                title = "Deadlines & Renewal Traps",
                icon = Icons.Filled.Schedule,
                accentColor = RiskCaution
            ) {
                DetailMetricRow("Key Dates", report.deadlines.dates)
                HairlineInset()
                DetailMetricRow("Notice Periods", report.deadlines.noticePeriods)
                HairlineInset()
                DetailMetricRow("Renewal Terms", report.deadlines.renewalTerms)
                HairlineInset()
                DetailMetricRow("Missed Deadlines", report.deadlines.missedDeadlineConsequences)
            }

            // 5. Eight Freelancer Risk Checks (with filter chips + expand/collapse QoL)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Eight Freelancer Risk Checks",
                            style = MaterialTheme.typography.headlineSmall,
                            color = IvoryPrimary
                        )
                        Text(
                            text = "Tap any card to inspect quote & safer wording",
                            style = MaterialTheme.typography.bodySmall,
                            color = IvoryMuted
                        )
                    }
                    if (filteredChecks.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                val next = !allFilteredExpanded
                                filteredChecks.forEach { expandedChecks[it.category] = next }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = if (allFilteredExpanded) "Collapse all" else "Expand all",
                                color = ChampagneBright,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                // Filter chip row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chipCounts = listOf(
                        CheckFilter.ALL to report.checks.size,
                        CheckFilter.RISK to riskCount,
                        CheckFilter.MISSING to missingCount,
                        CheckFilter.PASS to passCount,
                        CheckFilter.UNVERIFIED to unverifiedCount
                    )
                    chipCounts.forEach { (filter, count) ->
                        val selected = selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFilter = filter },
                            label = {
                                Text(
                                    text = "${filter.label} ($count)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = CardSurface,
                                labelColor = IvorySecondary,
                                selectedContainerColor = ChampagneContainer,
                                selectedLabelColor = ChampagneBright
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = HairlineBorder,
                                selectedBorderColor = ChampagneGold.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                if (filteredChecks.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, HairlineBorder),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No risk checks match \"${selectedFilter.label}\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = IvorySecondary,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        filteredChecks.forEach { check ->
                            val isExpanded = expandedChecks[check.category] ?: (check.status != CheckStatus.PASS)
                            RiskCheckCard(
                                check = check,
                                expanded = isExpanded,
                                onToggle = { expandedChecks[check.category] = !isExpanded }
                            )
                        }
                    }
                }
            }

            // 6. Missing Protections
            SectionCard(
                title = "Missing Protections",
                icon = Icons.Filled.EventBusy,
                accentColor = RiskCaution
            ) {
                if (report.missingClauses.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = RiskBalanced,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "No missing protections flagged.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = IvorySecondary
                        )
                    }
                } else {
                    report.missingClauses.forEachIndexed { idx, clause ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Surface(
                                color = RiskCautionBg,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, RiskCaution.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskCaution,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = clause,
                                style = MaterialTheme.typography.bodyMedium,
                                color = IvoryPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 7. Copy-Ready Negotiation Scripts
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Negotiation Scripts",
                    style = MaterialTheme.typography.headlineSmall,
                    color = IvoryPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (report.negotiationScripts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            val combined = report.negotiationScripts.joinToString("\n\n---\n\n") { script ->
                                "${script.category} — ${script.title}\n${script.message}"
                            }
                            clipboardManager.setText(AnnotatedString(combined))
                            allScriptsCopied = true
                            scope.launch {
                                delay(2200)
                                allScriptsCopied = false
                            }
                            Toast.makeText(
                                context,
                                "Copied all ${report.negotiationScripts.size} scripts.",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        border = BorderStroke(
                            1.dp,
                            if (allScriptsCopied) RiskBalanced.copy(alpha = 0.7f) else SubtleGoldBorder
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("copy_all_scripts_button")
                    ) {
                        Icon(
                            imageVector = if (allScriptsCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                            contentDescription = "Copy all negotiation scripts",
                            tint = if (allScriptsCopied) RiskBalanced else ChampagneBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (allScriptsCopied) "Copied All" else "Copy All",
                            color = if (allScriptsCopied) RiskBalanced else ChampagneBright,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            if (report.negotiationScripts.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardSurface),
                    border = BorderStroke(1.dp, HairlineBorder),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No negotiation scripts generated because no confirmed risks or missing clauses required changes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = IvorySecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    report.negotiationScripts.forEachIndexed { idx, script ->
                        val copied = copiedScriptIndices[idx] == true
                        NegotiationScriptCard(
                            script = script,
                            copied = copied,
                            testTag = "copy_script_button_$idx",
                            onCopy = {
                                clipboardManager.setText(AnnotatedString(script.message))
                                copiedScriptIndices[idx] = true
                                scope.launch {
                                    delay(2000)
                                    copiedScriptIndices[idx] = false
                                }
                                Toast.makeText(
                                    context,
                                    "Copied ${script.category} script.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                }
            }

            // 8. Report Actions (Full-width Download + balanced Share & Delete row)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val safeBase = report.originalFilename
                            .substringBeforeLast('.')
                            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                            .ifBlank { "contract" }
                        exportLauncher.launch("SignSafe_${safeBase}_Report.txt")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ChampagneGold,
                        contentColor = OnChampagneDark
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("download_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Download Report",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val shareText = ReportExporter.buildPlainReport(report)
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "SignSafe Report: ${report.originalFilename}")
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Share SignSafe report"))
                            }.onFailure {
                                Toast.makeText(context, "No share app available.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        border = BorderStroke(1.dp, SubtleGoldBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("share_report_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            tint = ChampagneBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share", color = ChampagneBright, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        border = BorderStroke(1.dp, RiskHigh.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("delete_analysis_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            tint = RiskHigh,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete", color = RiskHigh, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // 9. Persistent Legal Disclaimer
            Surface(
                color = SlateSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Gavel,
                        contentDescription = null,
                        tint = IvoryMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.legal_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryMuted
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerdictScoreCard(
    score: Int,
    verdict: ContractVerdict,
    riskCount: Int,
    missingCount: Int,
    passCount: Int,
    unverifiedCount: Int
) {
    val (bg, fg, icon) = when (verdict) {
        ContractVerdict.LOOKS_BALANCED -> Triple(RiskBalancedBg, RiskBalanced, Icons.Filled.GppGood)
        ContractVerdict.REVIEW_CAREFULLY -> Triple(RiskCautionBg, RiskCaution, Icons.Filled.WarningAmber)
        ContractVerdict.HIGH_RISK_REVIEW -> Triple(RiskHighBg, RiskHigh, Icons.Filled.GppBad)
    }

    val animatedProgress = remember(score) { Animatable(0f) }
    LaunchedEffect(score) {
        animatedProgress.animateTo(
            targetValue = (score.coerceIn(0, 100)) / 100f,
            animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing)
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("verdict_score_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(bg, CardSurface)
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Radial Canvas Score Gauge
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(94.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 8.dp.toPx()
                            val inset = strokeWidth / 2f
                            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                            drawArc(
                                color = HairlineBorder,
                                startAngle = 135f,
                                sweepAngle = 270f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = fg,
                                startAngle = 135f,
                                sweepAngle = 270f * animatedProgress.value,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$score",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = fg
                            )
                            Text(
                                text = "/ 100",
                                style = MaterialTheme.typography.labelSmall,
                                color = IvoryMuted
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = SlateSurface.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = verdict.displayTitle,
                                    tint = fg,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = verdict.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Text(
                            text = verdict.displayTitle,
                            style = MaterialTheme.typography.headlineSmall,
                            color = IvoryPrimary
                        )

                        Text(
                            text = verdict.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = IvorySecondary
                        )
                    }
                }

                HorizontalDivider(color = HairlineBorder)

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VerdictCountPill("$riskCount Risks", RiskHigh, RiskHighBg)
                    VerdictCountPill("$missingCount Missing", RiskCaution, RiskCautionBg)
                    VerdictCountPill("$passCount Passed", RiskBalanced, RiskBalancedBg)
                    if (unverifiedCount > 0) {
                        VerdictCountPill("$unverifiedCount Unverified", RiskUnverified, RiskUnverifiedBg)
                    }
                }
            }
        }
    }
}

@Composable
private fun VerdictCountPill(label: String, fg: Color, bg: Color) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, HairlineBorder),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = accentColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(9.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier
                            .padding(7.dp)
                            .size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = IvoryPrimary
                )
            }
            HorizontalDivider(color = HairlineBorder)
            content()
        }
    }
}

@Composable
private fun HairlineInset() {
    HorizontalDivider(color = HairlineBorder.copy(alpha = 0.6f))
}

@Composable
private fun DetailMetricRow(
    label: String,
    value: String,
    emphasize: Boolean = false
) {
    val isMissing = value.isBlank() || value.equals(NOT_FOUND, ignoreCase = true)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.9.sp),
            color = IvoryMuted
        )
        if (isMissing) {
            Surface(
                color = SlateSurface,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, HairlineBorder)
            ) {
                Text(
                    text = NOT_FOUND,
                    style = MaterialTheme.typography.labelSmall,
                    color = IvoryMuted,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        } else {
            Text(
                text = value,
                style = if (emphasize) {
                    MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily)
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                color = if (emphasize) ChampagneBright else IvoryPrimary
            )
        }
    }
}

@Composable
private fun RiskCheckCard(
    check: RiskCheckItem,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val (badgeBg, badgeFg, badgeIcon) = when (check.status) {
        CheckStatus.PASS -> Triple(RiskBalancedBg, RiskBalanced, Icons.Filled.CheckCircle)
        CheckStatus.MISSING -> Triple(RiskCautionBg, RiskCaution, Icons.Filled.WarningAmber)
        CheckStatus.UNVERIFIED -> Triple(RiskUnverifiedBg, RiskUnverified, Icons.Filled.HelpOutline)
        CheckStatus.RISK -> when (check.severity) {
            RiskSeverity.HIGH -> Triple(RiskHighBg, RiskHigh, Icons.Filled.ReportProblem)
            RiskSeverity.MEDIUM -> Triple(RiskCautionBg, RiskCaution, Icons.Filled.WarningAmber)
            else -> Triple(RiskCautionBg, RiskCaution, Icons.Filled.WarningAmber)
        }
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "chevronRotation"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, badgeFg.copy(alpha = if (expanded) 0.48f else 0.28f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(durationMillis = 220))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Clickable header (min touch target >= 56dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = check.category,
                        style = MaterialTheme.typography.titleMedium,
                        color = IvoryPrimary
                    )
                    if (!expanded) {
                        Text(
                            text = check.explanation,
                            style = MaterialTheme.typography.bodySmall,
                            color = IvoryMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.5f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        val label = if (check.status == CheckStatus.RISK) {
                            "${check.severity.name} RISK"
                        } else {
                            check.status.name
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = badgeFg
                        )
                    }
                }

                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse ${check.category}" else "Expand ${check.category}",
                    tint = IvoryMuted,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(chevronRotation)
                )
            }

            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = HairlineBorder)

                    // Verbatim quote box with vertical accent strip
                    Surface(
                        color = SlateSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(22.dp)
                                    .background(badgeFg, RoundedCornerShape(2.dp))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Filled.FormatQuote,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = check.originalQuote,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    lineHeight = 19.sp
                                ),
                                color = if (check.originalQuote == NOT_FOUND) IvoryMuted else IvoryPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    DetailBlock("Plain-English Explanation", check.explanation, IvoryPrimary)
                    DetailBlock("Why It Affects You", check.freelancerImpact, IvorySecondary)

                    Surface(
                        color = ChampagneContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SubtleGoldBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "SAFER ALTERNATIVE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    letterSpacing = 0.8.sp
                                ),
                                color = ChampagneBright
                            )
                            Text(
                                text = check.saferAlternative,
                                style = MaterialTheme.typography.bodyMedium,
                                color = IvoryPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailBlock(label: String, text: String, textColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
            color = IvoryMuted
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = textColor
        )
    }
}

@Composable
private fun NegotiationScriptCard(
    script: NegotiationScript,
    copied: Boolean,
    testTag: String,
    onCopy: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
        border = BorderStroke(1.dp, if (copied) RiskBalanced.copy(alpha = 0.6f) else SubtleGoldBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = script.category.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.9.sp),
                    color = ChampagneBright
                )
                Text(
                    text = script.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = IvoryPrimary
                )
            }

            Surface(
                color = SlateSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = script.message,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = IvoryPrimary,
                    modifier = Modifier.padding(14.dp)
                )
            }

            OutlinedButton(
                onClick = onCopy,
                border = BorderStroke(
                    1.dp,
                    if (copied) RiskBalanced.copy(alpha = 0.7f) else ChampagneGold.copy(alpha = 0.6f)
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(testTag)
            ) {
                Icon(
                    imageVector = if (copied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                    contentDescription = if (copied) "Copied script" else "Copy script",
                    tint = if (copied) RiskBalanced else ChampagneBright,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (copied) "Copied to clipboard" else "Copy Reply",
                    color = if (copied) RiskBalanced else ChampagneBright,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
