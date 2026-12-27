package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.extraction.DocumentTextExtractor
import com.example.model.UserQuotaProfile
import com.example.ui.theme.CardSurface
import com.example.ui.theme.ChampagneBright
import com.example.ui.theme.ChampagneContainer
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IvoryMuted
import com.example.ui.theme.IvoryPrimary
import com.example.ui.theme.IvorySecondary
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.OnChampagneDark
import com.example.ui.theme.RiskCaution
import com.example.ui.theme.RiskCautionBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SubtleGoldBorder
import com.example.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UploadScreen(
    quotaState: UiState<UserQuotaProfile>,
    onScanFile: (Uri, String) -> Unit,
    onScanPastedText: (String) -> Unit,
    onOpenAllowanceSheet: () -> Unit,
    onGrantDevTestCredit: () -> Unit
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFilename by remember { mutableStateOf("") }
    var pastedText by rememberSaveable { mutableStateOf("") }
    var disclaimerAccepted by rememberSaveable { mutableStateOf(false) }

    // Include application/octet-stream so Android file managers never gray out .docx/.txt files
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            var displayName = "contract"
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        displayName = cursor.getString(idx).orEmpty().ifBlank { "contract" }
                    }
                }
            }
            selectedFilename = displayName
            pastedText = ""
        }
    }

    val hasInput = selectedUri != null || pastedText.isNotBlank()
    val canStartScan = hasInput && disclaimerAccepted
    val ackBorderColor by animateColorAsState(
        targetValue = if (disclaimerAccepted) ChampagneGold.copy(alpha = 0.75f) else HairlineBorder,
        label = "ackBorder"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp)
                .widthIn(max = 620.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Editorial Briefing Card
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, SubtleGoldBorder.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    val previewPainter = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.img_editorial_hero_1798379868367)
                    } else {
                        null
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 7f)
                            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    ) {
                        AsyncImage(
                            model = R.drawable.img_editorial_hero_1798379868367,
                            contentDescription = "SignSafe US Freelance Contract Reviewer",
                            placeholder = previewPainter,
                            error = previewPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            CardSurface.copy(alpha = 0.88f)
                                        )
                                    )
                                )
                        )
                        // Floating Allowance Pill in top-right (never crushes heading!)
                        AllowancePill(
                            quotaState = quotaState,
                            onClick = onOpenAllowanceSheet,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                        )
                    }

                    Column(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "US FREELANCE REVIEW",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp),
                            color = ChampagneBright
                        )
                        Text(
                            text = "Submit a Contract for Briefing",
                            style = MaterialTheme.typography.headlineSmall,
                            color = IvoryPrimary
                        )
                        Text(
                            text = "Every warning is verified against exact contract quotes. Source documents are read in memory and never saved.",
                            style = MaterialTheme.typography.bodySmall,
                            color = IvorySecondary
                        )

                        if (BuildConfig.DEBUG) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = onGrantDevTestCredit,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(
                                        text = "[DEV] +1 Test Credit",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RiskCaution
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Redaction Notice
            Surface(
                color = RiskCautionBg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RiskCaution.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.PrivacyTip,
                        contentDescription = null,
                        tint = RiskCaution,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.redaction_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryPrimary
                    )
                }
            }

            // Document Intake Card
            Card(
                colors = CardDefaults.cardColors(containerColor = CardSurface),
                border = BorderStroke(1.dp, HairlineBorder),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Explicit supported types & limits BEFORE upload
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LimitChip("PDF · DOCX · TXT")
                        LimitChip("Max 25 MB")
                        LimitChip("Max 20 pp")
                    }

                    if (selectedUri != null) {
                        Surface(
                            color = ChampagneContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SubtleGoldBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Description,
                                    contentDescription = null,
                                    tint = ChampagneBright,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = selectedFilename,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = IvoryPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        selectedUri = null
                                        selectedFilename = ""
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove selected file",
                                        tint = IvoryPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            filePickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "text/plain",
                                    "application/octet-stream"
                                )
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("select_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = null,
                            tint = ChampagneBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (selectedUri == null) "Choose PDF, DOCX, or TXT" else "Replace Selected File",
                            style = MaterialTheme.typography.labelLarge,
                            color = ChampagneBright,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))

                    // Paste Header with QoL Clipboard Paste & Clear
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Or paste contract text",
                            style = MaterialTheme.typography.labelMedium,
                            color = IvorySecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (pastedText.isNotBlank()) {
                                TextButton(
                                    onClick = { pastedText = "" },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Clear", color = IvoryMuted, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            TextButton(
                                onClick = {
                                    val clip = clipboardManager.getText()?.text
                                    if (!clip.isNullOrBlank()) {
                                        pastedText = clip
                                        selectedUri = null
                                        selectedFilename = ""
                                    }
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentPaste,
                                    contentDescription = "Paste from clipboard",
                                    tint = ChampagneBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Paste", color = ChampagneBright, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = pastedText,
                        onValueChange = {
                            pastedText = it
                            if (it.isNotBlank()) {
                                selectedUri = null
                                selectedFilename = ""
                            }
                        },
                        placeholder = {
                            Text(
                                text = "Paste US freelance service agreement or SOW clauses here...",
                                color = IvoryMuted
                            )
                        },
                        minLines = 5,
                        maxLines = 9,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SlateSurface,
                            unfocusedContainerColor = SlateSurface,
                            focusedBorderColor = ChampagneGold,
                            unfocusedBorderColor = HairlineBorder,
                            focusedTextColor = IvoryPrimary,
                            unfocusedTextColor = IvoryPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paste_contract_input")
                    )

                    if (pastedText.isNotBlank()) {
                        val estPages = DocumentTextExtractor.estimatePageCount(pastedText)
                        val overLimit = estPages > DocumentTextExtractor.MAX_PAGES
                        val ratio = (estPages.toFloat() / DocumentTextExtractor.MAX_PAGES.toFloat()).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${pastedText.length} characters",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IvoryMuted
                                )
                                Text(
                                    text = "~$estPages / 20 pages",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (overLimit) RiskCaution else ChampagneBright
                                )
                            }
                            LinearProgressIndicator(
                                progress = { ratio },
                                color = if (overLimit) RiskCaution else ChampagneGold,
                                trackColor = SlateSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = IvoryMuted,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Processed strictly in RAM — never stored on servers or history.",
                            style = MaterialTheme.typography.bodySmall,
                            color = IvoryMuted
                        )
                    }
                }
            }

            // Mandatory Acknowledgment Card
            Surface(
                color = ElevatedCardSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ackBorderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { disclaimerAccepted = !disclaimerAccepted }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = disclaimerAccepted,
                        onCheckedChange = { disclaimerAccepted = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = ChampagneGold,
                            uncheckedColor = IvorySecondary,
                            checkmarkColor = OnChampagneDark
                        ),
                        modifier = Modifier.testTag("disclaimer_checkbox")
                    )
                    Text(
                        text = stringResource(R.string.ack_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = IvoryPrimary,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            }

            // Primary Action
            Button(
                onClick = {
                    val uri = selectedUri
                    if (uri != null) {
                        onScanFile(uri, selectedFilename)
                    } else {
                        onScanPastedText(pastedText)
                    }
                },
                enabled = canStartScan,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ChampagneGold,
                    contentColor = OnChampagneDark,
                    disabledContainerColor = ElevatedCardSurface,
                    disabledContentColor = IvoryMuted
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("scan_contract_button")
            ) {
                Text(
                    text = "Analyze Contract",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp
                    )
                )
            }

            Text(
                text = stringResource(R.string.legal_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = IvoryMuted,
                modifier = Modifier.padding(bottom = 14.dp)
            )
        }
    }
}

@Composable
private fun LimitChip(text: String) {
    Surface(
        color = SlateSurface,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, HairlineBorder)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = IvorySecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun AllowancePill(
    quotaState: UiState<UserQuotaProfile>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = when (quotaState) {
        is UiState.Loading -> "Checking..."
        is UiState.Error -> "Plans"
        is UiState.Success -> {
            val q = quotaState.data
            when {
                !q.freeScanUsed -> "1 Free Scan"
                q.creditsRemaining > 0 -> "${q.creditsRemaining} Credits"
                else -> "0 Scans Left"
            }
        }
    }

    Surface(
        onClick = onClick,
        color = ObsidianBackground.copy(alpha = 0.88f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ChampagneBright,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}
