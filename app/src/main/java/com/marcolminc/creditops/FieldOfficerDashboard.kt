package com.marcolminc.creditops

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
fun FieldOfficerDashboard(
    user: User,
    onLogout: () -> Unit,
    onToggleTheme: () -> Unit,
    onNavigateTo: (Screen) -> Unit = {},
    isInitiallyLoaded: Boolean = false,
    onLoaded: () -> Unit = {}
) {
    var isLoading by remember { mutableStateOf(!isInitiallyLoaded) }
    
    LaunchedEffect(Unit) {
        if (!isInitiallyLoaded) {
            // Simulate production data fetch
            kotlinx.coroutines.delay(600)
            onLoaded()
            isLoading = false
        } else {
            isLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
        ) {
            Spacer(modifier = Modifier.height(24.dp))
            GreetingSection(userName = user.name.split(" ").first())
            Spacer(modifier = Modifier.height(24.dp))
            
            if (isLoading) {
                DashboardSkeleton()
            } else {
                StatsSection()
                Spacer(modifier = Modifier.height(24.dp))
                CustomerListSection()
            }
        }
    }
}

@Composable
fun DashboardSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        // Stats Circles Skeleton
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            repeat(3) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SkeletonBox(modifier = Modifier.size(80.dp), shape = CircleShape)
                    Spacer(modifier = Modifier.height(8.dp))
                    SkeletonBox(modifier = Modifier.width(40.dp).height(12.dp))
                }
            }
        }
        
        // List Skeleton
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(3) {
                SkeletonBox(
                    modifier = Modifier.fillMaxWidth().height(100.dp),
                    shape = RoundedCornerShape(16.dp)
                )
            }
        }
    }
}

@Composable
fun GreetingSection(userName: String) {
    Column {
        Text(
            text = "Good morning, $userName",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "18 customers due today",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

@Composable
fun StatsSection() {
    val isDark = isSystemInDarkTheme()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StatCircle(percentage = 0.68f, label = "TODAY", color = MaterialTheme.colorScheme.primary)
        StatCircle(percentage = 0.91f, label = "PORTFOLIO", color = if (isDark) DarkSuccess else LightSuccess)
        StatCircle(percentage = 0.20f, label = "ARREARS", color = if (isDark) DarkError else LightError)
    }
}

@Composable
fun StatCircle(percentage: Float, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(80.dp)) {
            CircularProgressIndicator(
                progress = { 1f },
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                strokeWidth = 6.dp,
            )
            CircularProgressIndicator(
                progress = { percentage },
                modifier = Modifier.fillMaxSize(),
                color = color,
                strokeWidth = 6.dp,
            )
            Text(
                text = "${(percentage * 100).toInt()}%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

@Composable
fun CustomerListSection() {
    val isDark = isSystemInDarkTheme()
    val customers = listOf(
        CustomerStatus("Amina Joseph", "Duka la Nguo", "TZS 45,000 due", "Due", if (isDark) DarkWarning else LightWarning, Icons.Default.Schedule),
        CustomerStatus("Juma Mwita", "Mama Ntilie", "3 days late", "Late", if (isDark) DarkError else LightError, Icons.Default.ErrorOutline),
        CustomerStatus("Halima Said", "Saloon", "Paid today", "Paid", if (isDark) DarkSuccess else LightSuccess, Icons.Default.CheckCircleOutline)
    )

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        items(customers) { customer ->
            CustomerItem(customer)
        }
    }
}

data class CustomerStatus(
    val name: String,
    val business: String,
    val statusText: String,
    val tag: String,
    val color: Color,
    val icon: ImageVector
)

@Composable
fun CustomerItem(customer: CustomerStatus) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(customer.color.copy(alpha = 0.1f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = customer.icon,
                    contentDescription = null,
                    tint = customer.color
                )
            }
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = customer.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${customer.business} • ${customer.statusText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
            
            Text(
                text = customer.tag,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = customer.color
            )
        }
    }
}
