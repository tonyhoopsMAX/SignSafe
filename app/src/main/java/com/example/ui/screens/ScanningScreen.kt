package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ScanStage
import com.example.ui.theme.CardSurface
import com.example.ui.theme.ChampagneBright
import com.example.ui.theme.ChampagneContainer
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IvoryMuted
import com.example.ui.theme.IvoryPrimary
import com.example.ui.theme.IvorySecondary
import com.example.ui.theme.OnChampagneDark
import com.example.ui.theme.RiskBalanced
import com.example.ui.theme.RiskCaution
import com.example.ui.theme.RiskCautionBg
import com.example.ui.theme.RiskHigh
import com.example.ui.theme.RiskHighBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SubtleGoldBorder
import com.example.viewmodel.ScanUiState

@Composable
fun ScanningScreen(
    scanState: ScanUiState,
    onBackToUpload: () -> Unit,
    onOpenAllowanceSheet: () -> Unit
) {
    BackHandler(enabled = scanState !is ScanUiState.Scanning) {
        onBackToUpload()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 28.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.Center),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (scanState) {
                is ScanUiState.Scanning -> {
                    val stages = ScanStage.entries
                    val currentIndex = stages.indexOf(scanState.stage)
                    val targetProgress = (currentIndex + 1).toFloat() / stages.size.toFloat()
                    val animatedProgress by animateFloatAsState(
                        targetValue = targetProgress,
                        animationSpec = tween(durationMillis = 420),
                        label = "scanProgress"
                    )

                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardSurface),
                        border = BorderStroke(1.dp, SubtleGoldBorder),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    color = ChampagneGold,
                                    trackColor = SlateSurface,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(30.dp)
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "PREPARING BRIEFING",
                                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                                        color = ChampagneBright
                                    )
                                    Text(
                                        text = scanState.filename,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = IvoryPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            LinearProgressIndicator(
                                progress = { animatedProgress },
                                color = ChampagneGold,
                                trackColor = SlateSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                stages.forEachIndexed { idx, stage ->
                                    StageRow(
                                        stepNumber = idx + 1,
                                        stage = stage,
                                        isDone = idx < currentIndex,
                                        isActive = idx == currentIndex
                                    )
                                }
                            }

                            HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))

                            Surface(
                                color = ChampagneContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, SubtleGoldBorder.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Processing strictly in memory. Your source document is never saved to cloud storage or history.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = IvorySecondary,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }

                is ScanUiState.Rejected -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = RiskCautionBg),
                        border = BorderStroke(1.dp, RiskCaution.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("non_freelance_rejected_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Description,
                                    contentDescription = null,
                                    tint = RiskCaution,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Document Outside Scope",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = IvoryPrimary
                                )
                            }
                            Surface(
                                color = SlateSurface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, RiskCaution.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = "Detected: ${scanState.documentTypeDetected}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskCaution,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Text(
                                text = scanState.reason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = IvoryPrimary
                            )
                            Text(
                                text = "SignSafe reviews US freelance and independent contractor agreements only and will not fabricate a report for other document types.",
                                style = MaterialTheme.typography.bodySmall,
                                color = IvorySecondary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = onBackToUpload,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChampagneGold,
                                    contentColor = OnChampagneDark
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("back_to_upload_button")
                            ) {
                                Text("Upload Another Contract", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                is ScanUiState.Error -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = RiskHighBg),
                        border = BorderStroke(1.dp, RiskHigh.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scan_error_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = null,
                                    tint = RiskHigh,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = if (scanState.isAllowanceBlocked) {
                                        "Free Scan Used"
                                    } else {
                                        "Could Not Complete Scan"
                                    },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = IvoryPrimary
                                )
                            }
                            Text(
                                text = scanState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = IvoryPrimary
                            )
                            if (scanState.isAllowanceBlocked) {
                                Button(
                                    onClick = onOpenAllowanceSheet,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ChampagneGold,
                                        contentColor = OnChampagneDark
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                ) {
                                    Text("View Scan Packs", fontWeight = FontWeight.Bold)
                                }
                            }
                            OutlinedButton(
                                onClick = onBackToUpload,
                                border = BorderStroke(1.dp, HairlineBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("error_back_button")
                            ) {
                                Text("Return to Upload", color = IvoryPrimary)
                            }
                        }
                    }
                }

                else -> {
                    Text(
                        text = "Ready to analyze.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = IvorySecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onBackToUpload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ChampagneGold,
                            contentColor = OnChampagneDark
                        )
                    ) {
                        Text("Go to Upload")
                    }
                }
            }
        }
    }
}

@Composable
private fun StageRow(
    stepNumber: Int,
    stage: ScanStage,
    isDone: Boolean,
    isActive: Boolean
) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth()
    ) {
        when {
            isDone -> Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Completed",
                tint = RiskBalanced,
                modifier = Modifier.size(20.dp)
            )
            isActive -> CircularProgressIndicator(
                color = ChampagneGold,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp)
            )
            else -> Icon(
                imageVector = Icons.Filled.RadioButtonUnchecked,
                contentDescription = "Pending",
                tint = IvoryMuted,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "0$stepNumber · ${stage.title}",
                style = MaterialTheme.typography.titleSmall,
                color = if (isActive || isDone) IvoryPrimary else IvoryMuted
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stage.detail,
                style = MaterialTheme.typography.bodySmall,
                color = if (isActive) IvorySecondary else IvoryMuted
            )
        }
    }
}
