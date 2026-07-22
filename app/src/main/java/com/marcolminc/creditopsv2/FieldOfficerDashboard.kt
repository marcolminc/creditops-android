package com.marcolminc.creditopsv2

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

@Composable
fun FieldOfficerDashboard(
    user: User,
    onLogout: () -> Unit,
    onToggleTheme: () -> Unit,
    onNavigateTo: (Screen) -> Unit = {},
    isInitiallyLoaded: Boolean = false,
    onLoaded: () -> Unit = {},
    externalRefreshKey: Int = 0,
    onCollectCustomer: (DueCustomerDto) -> Unit = {}
) {
    var isLoading by remember { mutableStateOf(!isInitiallyLoaded) }
    var dashboard by remember { mutableStateOf<DashboardSnapshot?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableStateOf(0) }
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }

    LaunchedEffect(refreshKey, externalRefreshKey) {
        isLoading = true
        errorMessage = null

        val authHeader = sessionManager.getAuthHeader()
        if (authHeader == null) {
            dashboard = null
            errorMessage = "Session token missing. Please login again."
            isLoading = false
            return@LaunchedEffect
        }

        try {
            val dueResponse = NetworkClient.api.dueSchedule(authorization = authHeader)
            val targetsResponse = NetworkClient.api.myCurrentTargets(authorization = authHeader)

            if (dueResponse.isSuccessful) {
                val dueBody = dueResponse.body()
                dashboard = DashboardSnapshot(
                    summary = dueBody?.resolvedSummary() ?: DueScheduleSummary(),
                    dueCustomers = dueBody?.resolvedCustomers().orEmpty(),
                    targets = if (targetsResponse.isSuccessful) parseOfficerTargetsPayload(targetsResponse.body()) else emptyList()
                )
                onLoaded()
            } else {
                dashboard = null
                errorMessage = "Unable to load dashboard (${dueResponse.code()})."
            }
        } catch (e: Exception) {
            dashboard = null
            errorMessage = "Dashboard could not load. Check your connection and try again."
        } finally {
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
            GreetingSection(
                userName = user.name.split(" ").firstOrNull().orEmpty().ifBlank { user.name },
                summary = dashboard?.summary
            )
            Spacer(modifier = Modifier.height(24.dp))

            when {
                isLoading -> DashboardSkeleton()
                errorMessage != null -> DashboardErrorState(message = errorMessage!!, onRetry = { refreshKey++ })
                dashboard != null -> {
                    StatsSection(snapshot = dashboard!!)
                    Spacer(modifier = Modifier.height(24.dp))
                    CustomerListSection(
                        customers = dashboard!!.dueCustomers,
                        onCustomerClick = onCollectCustomer
                    )
                }
            }
        }
    }
}

data class DashboardSnapshot(
    val summary: DueScheduleSummary,
    val dueCustomers: List<DueCustomerDto>,
    val targets: List<OfficerTargetDto>
)

@Composable
fun DashboardSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            repeat(3) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SkeletonBox(modifier = Modifier.size(80.dp), shape = CircleShape)
                    Spacer(modifier = Modifier.height(8.dp))
                    SkeletonBox(modifier = Modifier.width(64.dp).height(12.dp))
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(3) {
                SkeletonBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    shape = RoundedCornerShape(16.dp)
                )
            }
        }
    }
}

@Composable
fun GreetingSection(userName: String, summary: DueScheduleSummary?) {
    val customerCount = summary?.customerCount ?: 0
    val total = summary?.totalCollectable ?: 0.0
    Column {
        Text(
            text = "Good morning, $userName",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "$customerCount customers due • ${formatMoney(total)} collectable",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
        )
    }
}

@Composable
fun StatsSection(snapshot: DashboardSnapshot) {
    val isDark = isSystemInDarkTheme()
    val summary = snapshot.summary
    val targets = snapshot.targets

    val todayAchievement = (summary.achievementPercent ?: 0.0).coerceIn(0.0, 100.0)
    val activeCustomerTarget = targets.firstOrNull { it.targetType == "active_customers" }
    val acquisitionTarget = targets.firstOrNull { it.targetType == "customer_acquisition" }
    val portfolioTarget = activeCustomerTarget ?: acquisitionTarget
    val arrearsTarget = targets.firstOrNull { it.targetType == "arrears_reduction" }

    val portfolioAchievement = portfolioTarget?.resolvedAchievementPercent()?.coerceIn(0.0, 100.0) ?: 0.0
    val portfolioActual = portfolioTarget?.resolvedActual() ?: (summary.customerCount ?: 0).toDouble()
    val portfolioLabel = if (portfolioTarget?.targetType == "customer_acquisition") "ACQUIRED" else "PORTFOLIO"

    val arrearsActual = arrearsTarget?.resolvedDetails()?.outsideSumsPercent ?: arrearsTarget?.resolvedActual() ?: 0.0
    val arrearsAchievement = arrearsTarget?.resolvedAchievementPercent()?.coerceIn(0.0, 100.0) ?: if (arrearsActual <= 0.0) 100.0 else 0.0
    val arrearsColor = if (arrearsTarget?.resolvedDetails()?.targetMet == true || arrearsAchievement >= 100.0) {
        if (isDark) DarkSuccess else LightSuccess
    } else {
        if (isDark) DarkError else LightError
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StatCircle(
            progress = todayAchievement / 100.0,
            valueText = "${todayAchievement.toInt()}%",
            label = "Today",
            supportingText = "Collected",
            color = MaterialTheme.colorScheme.primary
        )
        StatCircle(
            progress = portfolioAchievement / 100.0,
            valueText = if (portfolioTarget?.unit == "amount") formatShortMoney(portfolioActual) else portfolioActual.toInt().toString(),
            label = portfolioLabel.lowercase().replaceFirstChar { it.uppercase() },
            supportingText = "Target",
            color = if (isDark) DarkSuccess else LightSuccess
        )
        StatCircle(
            progress = arrearsAchievement / 100.0,
            valueText = "${formatPercent(arrearsActual)}%",
            label = "Arrears ↓",
            supportingText = "Lower better",
            color = arrearsColor
        )
    }
}

@Composable
fun StatCircle(
    progress: Double,
    valueText: String,
    label: String,
    supportingText: String,
    color: Color
) {
    val safeProgress = min(1.0f, max(0.0f, progress.toFloat()))
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(94.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(82.dp)) {
            CircularProgressIndicator(
                progress = { 1f },
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                strokeWidth = 6.dp,
            )
            CircularProgressIndicator(
                progress = { safeProgress },
                modifier = Modifier.fillMaxSize(),
                color = color,
                strokeWidth = 6.dp,
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            textAlign = TextAlign.Center
        )
        Text(
            text = supportingText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun CustomerListSection(
    customers: List<DueCustomerDto>,
    onCustomerClick: (DueCustomerDto) -> Unit = {}
) {
    if (customers.isEmpty()) {
        EmptyDueCustomersState()
        return
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        items(customers) { customer ->
            CustomerItem(
                customer = customer.toCustomerStatus(),
                onClick = { onCustomerClick(customer) }
            )
        }
    }
}

@Composable
fun EmptyDueCustomersState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircleOutline,
            contentDescription = null,
            modifier = Modifier.size(54.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "No customers due today",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "You have no customer collections due right now.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun DashboardErrorState(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.CloudOff,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Dashboard unavailable",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onRetry, shape = RoundedCornerShape(16.dp)) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Retry")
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
fun DueCustomerDto.toCustomerStatus(): CustomerStatus {
    val isDark = isSystemInDarkTheme()
    val arrears = arrearsAmount ?: 0.0
    val todayDue = todayDueAmount ?: 0.0
    val total = totalCollectable ?: 0.0

    return when {
        arrears > 0.0 -> CustomerStatus(
            name = customerName ?: "Unnamed customer",
            business = businessName ?: businessType ?: "Business not captured",
            statusText = "${formatMoney(arrears)} arrears • ${formatMoney(total)} total",
            tag = "Late",
            color = if (isDark) DarkError else LightError,
            icon = Icons.Default.ErrorOutline
        )
        todayDue > 0.0 -> CustomerStatus(
            name = customerName ?: "Unnamed customer",
            business = businessName ?: businessType ?: "Business not captured",
            statusText = "${formatMoney(todayDue)} due today",
            tag = "Due",
            color = if (isDark) DarkWarning else LightWarning,
            icon = Icons.Default.Schedule
        )
        else -> CustomerStatus(
            name = customerName ?: "Unnamed customer",
            business = businessName ?: businessType ?: "Business not captured",
            statusText = "No balance due",
            tag = "OK",
            color = if (isDark) DarkSuccess else LightSuccess,
            icon = Icons.Default.CheckCircleOutline
        )
    }
}

@Composable
fun CustomerItem(customer: CustomerStatus, onClick: () -> Unit = {}) {
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp)
            .clickable(onClick = onClick),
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

fun formatMoney(amount: Double): String {
    return "TZS ${String.format("%,.0f", amount)}"
}

fun formatShortMoney(amount: Double): String {
    return when {
        amount >= 1_000_000 -> "${formatDecimal(amount / 1_000_000)}M"
        amount >= 1_000 -> "${formatDecimal(amount / 1_000)}K"
        else -> amount.toInt().toString()
    }
}

fun formatPercent(value: Double): String = formatDecimal(value)

private fun formatDecimal(value: Double): String {
    val rounded = String.format("%.1f", value)
    return if (rounded.endsWith(".0")) rounded.dropLast(2) else rounded
}
