package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.ContractAnalysisReport
import com.example.model.ContractVerdict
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
import com.example.ui.theme.RiskBalanced
import com.example.ui.theme.RiskBalancedBg
import com.example.ui.theme.RiskCaution
import com.example.ui.theme.RiskCautionBg
import com.example.ui.theme.RiskHigh
import com.example.ui.theme.RiskHighBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SubtleGoldBorder
import com.example.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HistoryVerdictFilter(val label: String) {
    ALL("All"),
    HIGH_RISK("High Risk"),
    CAREFUL("Careful"),
    BALANCED("Balanced")
}

@Composable
fun HistoryScreen(
    historyState: UiState<List<ContractAnalysisReport>>,
    userEmail: String?,
    onOpenReport: (ContractAnalysisReport) -> Unit,
    onDeleteAnalysis: (String) -> Unit,
    onDeleteAllMyData: () -> Unit,
    onSignOut: () -> Unit
) {
    var showDeleteAllConfirm by remember { mutableStateOf(false) }
    var pendingDeleteReport by remember { mutableStateOf<ContractAnalysisReport?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var verdictFilter by remember { mutableStateOf(HistoryVerdictFilter.ALL) }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            containerColor = SlateSurface,
            titleContentColor = IvoryPrimary,
            textContentColor = IvorySecondary,
            title = {
                Text("Delete All My Data?", style = MaterialTheme.typography.headlineSmall)
            },
            text = {
                Text("This permanently deletes all saved analysis reports and your quota profile from SignSafe. Source contract documents were never stored.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAllConfirm = false
                        onDeleteAllMyData()
                    }
                ) {
                    Text("Delete Everything", color = RiskHigh, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllConfirm = false }) {
                    Text("Cancel", color = IvorySecondary)
                }
            }
        )
    }

    pendingDeleteReport?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteReport = null },
            containerColor = SlateSurface,
            titleContentColor = IvoryPrimary,
            textContentColor = IvorySecondary,
            title = {
                Text("Remove Report?", style = MaterialTheme.typography.headlineSmall)
            },
            text = {
                Text("Delete the saved review for \"${target.originalFilename}\"?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteReport = null
                        onDeleteAnalysis(target.id)
                    }
                ) {
                    Text("Delete", color = RiskHigh, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteReport = null }) {
                    Text("Cancel", color = IvorySecondary)
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
        ) {
            // Account & Privacy Card (no crowded horizontal title/email vs button)
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, SubtleGoldBorder),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = ChampagneContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SubtleGoldBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = ChampagneBright,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Analysis Archive",
                                style = MaterialTheme.typography.titleLarge,
                                color = IvoryPrimary
                            )
                            Text(
                                text = userEmail ?: "Signed in with Google",
                                style = MaterialTheme.typography.bodySmall,
                                color = IvorySecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = "Structured reports only — original contract files are never saved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onSignOut,
                            border = BorderStroke(1.dp, HairlineBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                tint = IvorySecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Sign Out",
                                color = IvoryPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { showDeleteAllConfirm = true },
                            border = BorderStroke(1.dp, RiskHigh.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("delete_my_data_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteForever,
                                contentDescription = null,
                                tint = RiskHigh,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Delete My Data",
                                color = RiskHigh,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            when (historyState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ChampagneGold)
                    }
                }

                is UiState.Error -> {
                    Surface(
                        color = RiskHighBg,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RiskHigh.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = historyState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = IvoryPrimary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }

                is UiState.Success -> {
                    val items = historyState.data
                    if (items.isEmpty()) {
                        EmptyVaultState(modifier = Modifier.weight(1f))
                    } else {
                        val avgScore = remember(items) {
                            items.map { it.riskScore }.average().toInt()
                        }
                        val highRiskCount = remember(items) {
                            items.count { it.verdict == ContractVerdict.HIGH_RISK_REVIEW }
                        }

                        val filteredItems = remember(items, searchQuery, verdictFilter) {
                            val q = searchQuery.trim().lowercase()
                            items.filter { report ->
                                val matchesFilter = when (verdictFilter) {
                                    HistoryVerdictFilter.ALL -> true
                                    HistoryVerdictFilter.HIGH_RISK -> report.verdict == ContractVerdict.HIGH_RISK_REVIEW
                                    HistoryVerdictFilter.CAREFUL -> report.verdict == ContractVerdict.REVIEW_CAREFULLY
                                    HistoryVerdictFilter.BALANCED -> report.verdict == ContractVerdict.LOOKS_BALANCED
                                }
                                val matchesQuery = q.isEmpty() ||
                                    report.originalFilename.lowercase().contains(q) ||
                                    report.documentTypeDetected.lowercase().contains(q)
                                matchesFilter && matchesQuery
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Portfolio Summary Strip
                            item(key = "portfolio_stats") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    StatTile(
                                        label = "REVIEWS",
                                        value = "${items.size}",
                                        valueColor = ChampagneBright,
                                        modifier = Modifier.weight(1f)
                                    )
                                    val avgColor = when {
                                        avgScore >= 75 -> RiskBalanced
                                        avgScore >= 50 -> RiskCaution
                                        else -> RiskHigh
                                    }
                                    StatTile(
                                        label = "AVG SCORE",
                                        value = "$avgScore",
                                        valueColor = avgColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                    StatTile(
                                        label = "HIGH RISK",
                                        value = "$highRiskCount",
                                        valueColor = if (highRiskCount > 0) RiskHigh else RiskBalanced,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            // Search Bar + Filter Chips
                            item(key = "search_and_filters") {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                ) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = {
                                            Text(
                                                "Search contract name or type",
                                                color = IvoryMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Search,
                                                contentDescription = null,
                                                tint = IvoryMuted
                                            )
                                        },
                                        trailingIcon = {
                                            if (searchQuery.isNotEmpty()) {
                                                IconButton(onClick = { searchQuery = "" }) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = "Clear search",
                                                        tint = IvorySecondary
                                                    )
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = CardSurface,
                                            unfocusedContainerColor = CardSurface,
                                            focusedBorderColor = ChampagneGold.copy(alpha = 0.7f),
                                            unfocusedBorderColor = HairlineBorder,
                                            focusedTextColor = IvoryPrimary,
                                            unfocusedTextColor = IvoryPrimary,
                                            cursorColor = ChampagneBright
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("history_search_input")
                                    )

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        HistoryVerdictFilter.entries.forEach { filter ->
                                            val selected = verdictFilter == filter
                                            FilterChip(
                                                selected = selected,
                                                onClick = { verdictFilter = filter },
                                                label = {
                                                    Text(
                                                        text = filter.label,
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
                                }
                            }

                            if (filteredItems.isEmpty()) {
                                item(key = "no_matches") {
                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                                        border = BorderStroke(1.dp, HairlineBorder),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(20.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "No matching reports",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = IvoryPrimary
                                            )
                                            Text(
                                                text = "Try adjusting your search or filter.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = IvorySecondary
                                            )
                                            TextButton(
                                                onClick = {
                                                    searchQuery = ""
                                                    verdictFilter = HistoryVerdictFilter.ALL
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Clear filters", color = ChampagneBright)
                                            }
                                        }
                                    }
                                }
                            } else {
                                items(filteredItems, key = { it.id }) { report ->
                                    HistoryItemCard(
                                        report = report,
                                        onClick = { onOpenReport(report) },
                                        onDelete = { pendingDeleteReport = report }
                                    )
                                }
                            }

                            item(key = "bottom_spacer") {
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, HairlineBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = valueColor
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
                color = IvoryMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EmptyVaultState(modifier: Modifier = Modifier) {
    val isPreview = LocalInspectionMode.current
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, SubtleGoldBorder),
                colors = CardDefaults.cardColors(containerColor = ElevatedCardSurface),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 280.dp)
                    .height(168.dp)
            ) {
                if (isPreview) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ElevatedCardSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "Empty archive vault",
                            tint = ChampagneBright,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                } else {
                    AsyncImage(
                        model = R.drawable.img_archive_vault_1798379867938,
                        contentDescription = "Empty SignSafe archive vault illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp))
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Your vault is clear",
                    style = MaterialTheme.typography.headlineSmall,
                    color = IvoryPrimary,
                    textAlign = TextAlign.Center
                )
                HorizontalDivider(
                    modifier = Modifier.width(42.dp),
                    thickness = 1.dp,
                    color = ChampagneGold.copy(alpha = 0.5f)
                )
                Text(
                    text = "Completed contract reviews will be archived here with scores, verified risk summaries, and negotiation scripts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = IvorySecondary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun HistoryItemCard(
    report: ContractAnalysisReport,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val (bg, fg, icon) = when (report.verdict) {
        ContractVerdict.LOOKS_BALANCED -> Triple(RiskBalancedBg, RiskBalanced, Icons.Filled.GppGood)
        ContractVerdict.REVIEW_CAREFULLY -> Triple(RiskCautionBg, RiskCaution, Icons.Filled.WarningAmber)
        ContractVerdict.HIGH_RISK_REVIEW -> Triple(RiskHighBg, RiskHigh, Icons.Filled.GppBad)
    }

    val dateLabel = remember(report.createdAtMillis) {
        if (report.createdAtMillis > 0L) {
            SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.US).format(Date(report.createdAtMillis))
        } else {
            "Just now"
        }
    }

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        border = BorderStroke(1.dp, HairlineBorder),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = bg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, fg.copy(alpha = 0.5f))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .widthIn(min = 54.dp)
                        .padding(horizontal = 8.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = "${report.riskScore}",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = fg
                    )
                    Text(
                        text = "/100",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = fg.copy(alpha = 0.78f)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = report.originalFilename.ifBlank { "Untitled Contract" },
                    style = MaterialTheme.typography.titleSmall,
                    color = IvoryPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = report.verdict.displayTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = IvoryMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete analysis",
                    tint = IvoryMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
