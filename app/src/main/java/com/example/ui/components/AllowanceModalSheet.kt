package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.ui.theme.CardSurface
import com.example.ui.theme.ChampagneBright
import com.example.ui.theme.ChampagneContainer
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.ElevatedCardSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IvoryMuted
import com.example.ui.theme.IvoryPrimary
import com.example.ui.theme.IvorySecondary
import com.example.ui.theme.RiskCaution
import com.example.ui.theme.RiskCautionBg
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SubtleGoldBorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllowanceModalSheet(
    onDismiss: () -> Unit,
    onGrantDevTestCredit: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SlateSurface,
        contentColor = IvoryPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = ChampagneContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SubtleGoldBorder)
                ) {
                    Icon(
                        imageVector = Icons.Filled.WorkspacePremium,
                        contentDescription = null,
                        tint = ChampagneBright,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Scan Packs & Allowance",
                        style = MaterialTheme.typography.titleLarge,
                        color = IvoryPrimary
                    )
                    Text(
                        text = "Preview pricing — billing is not active yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = IvoryMuted
                    )
                }
            }

            Text(
                text = "Your first full contract review is always free with no paywall interruption. Future scan packs will be available below.",
                style = MaterialTheme.typography.bodyMedium,
                color = IvorySecondary
            )

            PricingPreviewCard(
                title = "Single Scan",
                price = "$2.99",
                badge = "ONE-TIME",
                description = "1 quote-verified contract review with money & deadline summary and copyable replies."
            )
            PricingPreviewCard(
                title = "Five-Scan Pack",
                price = "$11.99",
                badge = "BEST VALUE",
                description = "5 full reviews for freelancers juggling active client proposals and SOW renewals.",
                highlighted = true
            )
            PricingPreviewCard(
                title = "Monthly Freelancer Pass",
                price = "$9.99 / mo",
                badge = "OPTIONAL",
                description = "Predictable monthly allowance for ongoing consulting and studio agreements."
            )

            if (BuildConfig.DEBUG) {
                Surface(
                    color = RiskCautionBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RiskCaution.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Build,
                                contentDescription = null,
                                tint = RiskCaution,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "DEVELOPMENT ONLY • DISABLED IN RELEASE",
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskCaution
                            )
                        }
                        Text(
                            text = "Grant a temporary credit in debug builds to verify multi-scan flows.",
                            style = MaterialTheme.typography.bodySmall,
                            color = IvorySecondary
                        )
                        OutlinedButton(
                            onClick = {
                                onGrantDevTestCredit()
                                onDismiss()
                            },
                            border = BorderStroke(1.dp, RiskCaution),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("dev_grant_credit_button")
                        ) {
                            Text(
                                text = "Add +1 Dev Test Credit",
                                color = RiskCaution,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElevatedCardSurface,
                    contentColor = IvoryPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Close")
            }
        }
    }
}

@Composable
private fun PricingPreviewCard(
    title: String,
    price: String,
    badge: String,
    description: String,
    highlighted: Boolean = false
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) ElevatedCardSurface else CardSurface
        ),
        border = BorderStroke(
            1.dp,
            if (highlighted) ChampagneGold.copy(alpha = 0.65f) else HairlineBorder
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (highlighted) ChampagneBright else IvoryMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = IvoryPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = price,
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneBright
                )
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = IvorySecondary
            )

            HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f))

            OutlinedButton(
                onClick = {},
                enabled = false,
                border = BorderStroke(1.dp, HairlineBorder),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "Payments coming soon",
                    style = MaterialTheme.typography.labelLarge,
                    color = IvoryMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
