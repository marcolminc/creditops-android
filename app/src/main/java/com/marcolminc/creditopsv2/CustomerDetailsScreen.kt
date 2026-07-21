package com.marcolminc.creditopsv2

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CustomerDetailsScreen(
    customer: CustomerItemData,
    onBack: () -> Unit,
    onNewLoan: (CustomerItemData) -> Unit = {}
) {
    val isDark = isSystemInDarkTheme()
    val scrollState = rememberScrollState()
    val identityLabel = listOfNotNull(customer.identityDocumentType?.uppercase(), customer.identityDocumentNumber).joinToString(" · ").ifBlank { "Identity not captured" }
    val profileText = customer.profileCompletenessPercent?.let { "Profile ${it.toInt()}% complete" } ?: "Profile completeness not loaded"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Sections
        DetailSection(
            icon = Icons.Default.Person,
            iconColor = if (isDark) DarkInfo else LightInfo,
            title = "Personal",
            subtitle = "${customer.phone} · $identityLabel"
        )

        DetailSection(
            icon = Icons.Default.Storefront,
            iconColor = if (isDark) DarkWarning else LightWarning,
            title = "Business",
            subtitle = "${customer.business} · ${customer.businessType ?: "type not captured"}"
        )

        DetailSection(
            icon = Icons.Default.LocationOn,
            iconColor = if (isDark) DarkSuccess else LightSuccess,
            title = "Profile",
            subtitle = profileText,
            badge = customer.profileCompletenessPercent?.let { "${it.toInt()}%" },
            badgeColor = if (isDark) DarkSuccess else LightSuccess
        )

        DetailSection(
            icon = Icons.Default.Payments,
            iconColor = if (isDark) DarkInfo else LightInfo,
            title = "Loan",
            subtitle = "Open Loans tab to view live loan status",
            badge = null,
            badgeColor = if (isDark) DarkWarning else LightWarning
        )

        DetailSection(
            icon = Icons.Default.CheckCircle,
            iconColor = if (isDark) DarkSuccess else LightSuccess,
            title = "Repayments",
            subtitle = "Use repayment history for live collection records",
            badge = null,
            badgeColor = if (isDark) DarkSuccess else LightSuccess
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = { /* Edit */ },
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(28.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            ) {
                Text("Edit", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = { /* Visit Log */ },
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(28.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            ) {
                Text("Visit Log", fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = { onNewLoan(customer) },
                modifier = Modifier.weight(1.2f).height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryTeal)
            ) {
                Text("New Loan", fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        
        Spacer(modifier = Modifier.height(100.dp)) // Padding for bottom bar
    }
}

@Composable
fun DetailSection(
    icon: ImageVector,
    iconColor: Color,
    title: String,
    subtitle: String,
    badge: String? = null,
    badgeColor: Color = Color.Gray
) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = iconColor.copy(alpha = 0.1f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }

            if (badge != null) {
                Surface(
                    color = badgeColor.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(badgeColor, CircleShape)
                        )
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeColor,
                            letterSpacing = 0.5.sp
                        )
                    }
                }
            }
        }
    }
}
