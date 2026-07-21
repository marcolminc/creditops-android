package com.marcolminc.creditopsv2

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Approval
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Money
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import java.text.NumberFormat
import java.util.Locale

private data class BranchDashboardState(
    val loading: Boolean = true,
    val error: String? = null,
    val metrics: BranchDashboardMetrics = BranchDashboardMetrics()
)

private data class BranchDashboardMetrics(
    val branchName: String? = null,
    val branchCode: String? = null,
    val fieldOfficersTotal: Int = 0,
    val customersTotal: Int = 0,
    val submittedOnboardings: Int = 0,
    val activeLoans: Int = 0,
    val defaultedLoans: Int = 0,
    val outstandingTotal: Double = 0.0,
    val amountCollected: Double = 0.0,
    val appliedLoans: Int = 0,
    val openCashSessions: Int = 0,
    val variancePendingSessions: Int = 0
)

@Composable
fun BranchManagerDashboard(
    user: User,
    onNavigateTo: (Screen) -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    var state by remember(user.id) { mutableStateOf(BranchDashboardState()) }

    LaunchedEffect(user.id) {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            state = BranchDashboardState(loading = false, error = "Session expired. Please sign in again.")
            return@LaunchedEffect
        }

        state = BranchDashboardState(loading = true)
        try {
            val overviewResponse = NetworkClient.api.dashboardOverview(auth)
            val branchResponse = NetworkClient.api.dashboardBranchPerformance(auth)
            val onboardingResponse = NetworkClient.api.customerOnboardings(
                authorization = auth,
                status = "submitted",
                perPage = 1
            )

            val overview = if (overviewResponse.isSuccessful) parseOverviewMetrics(overviewResponse.body()) else BranchDashboardMetrics()
            val branch = if (branchResponse.isSuccessful) parseBranchPerformanceMetrics(branchResponse.body()) else BranchDashboardMetrics()
            val submittedOnboardings = if (onboardingResponse.isSuccessful) {
                parseOnboardingReviewCount(onboardingResponse.body())
            } else {
                0
            }

            state = BranchDashboardState(
                loading = false,
                error = null,
                metrics = mergeMetrics(branch, overview).copy(submittedOnboardings = submittedOnboardings)
            )
        } catch (e: Exception) {
            state = BranchDashboardState(
                loading = false,
                error = "Could not load branch dashboard: ${e.message ?: e::class.java.simpleName}"
            )
        }
    }

    val metrics = state.metrics
    val branchName = metrics.branchName?.takeIf { it.isNotBlank() }
        ?: user.branchName?.takeIf { it.isNotBlank() }
        ?: user.branchCode?.takeIf { it.isNotBlank() }
        ?: "Branch"

    val defaultRisk = loanRiskPercent(metrics.activeLoans, metrics.defaultedLoans)
    val collectionProgress = safeRatio(metrics.amountCollected, metrics.amountCollected + metrics.outstandingTotal)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {

        BranchManagerGreetingRow(
            managerName = user.name,
            branchName = branchName
        )

        Text(
            text = when {
                state.loading -> "Loading live branch metrics..."
                state.error != null -> "Live branch metrics are partially available"
                else -> "${metrics.fieldOfficersTotal} officers - ${metrics.customersTotal} customers - ${metrics.activeLoans} active loans"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
        )

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BranchMetricRing("Active", metrics.activeLoans.toString(), 1f)
                    BranchMetricRing("Defaulted", "${defaultRisk.toInt()}%", (defaultRisk / 100.0).toFloat())
                    BranchMetricRing("Officers", metrics.fieldOfficersTotal.toString(), safeRatio(metrics.fieldOfficersTotal.toDouble(), 20.0))
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Collected this period",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                        )
                        Text(
                            text = formatTzs(metrics.amountCollected),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    LinearProgressIndicator(
                        progress = { collectionProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )

                    Text(
                        text = "Outstanding portfolio: ${formatTzs(metrics.outstandingTotal)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BranchActionTile(
                title = "Approvals",
                subtitle = "${metrics.submittedOnboardings} onboarding reviews\n${metrics.appliedLoans} loan approvals",
                icon = Icons.Default.FactCheck,
                modifier = Modifier.weight(1f),
                onClick = { onNavigateTo(Screen.BranchApprovals) }
            )
            BranchActionTile(
                title = "Cash",
                subtitle = "${metrics.openCashSessions} open sessions",
                icon = Icons.Default.Payments,
                modifier = Modifier.weight(1f),
                onClick = { onNavigateTo(Screen.BranchCash) }
            )
        }

        OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BranchQueueRow(
                    icon = Icons.Default.PendingActions,
                    title = "Customers",
                    subtitle = "Total customers under this branch",
                    trailing = metrics.customersTotal.toString()
                )
                BranchQueueRow(
                    icon = Icons.Default.Approval,
                    title = "Onboarding reviews",
                    subtitle = "Submitted customers awaiting branch decision",
                    trailing = metrics.submittedOnboardings.toString()
                )
                BranchQueueRow(
                    icon = Icons.Default.FactCheck,
                    title = "Loan approvals",
                    subtitle = "Applied loans awaiting branch decision",
                    trailing = metrics.appliedLoans.toString()
                )
                BranchQueueRow(
                    icon = Icons.Default.Money,
                    title = "Cash checks",
                    subtitle = "Open or variance-pending sessions",
                    trailing = (metrics.openCashSessions + metrics.variancePendingSessions).toString()
                )
            }
        }

        Button(
            onClick = { onNavigateTo(Screen.BranchReports) },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Text("View Branch Report", fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
fun BranchManagerApprovalsPlaceholder() {
    BranchManagerApprovalsScreen()
}

@Composable
fun BranchManagerCashPlaceholder() {
    BranchManagerPlaceholderScreen(
        title = "Cash",
        subtitle = "Cash sessions, collection checks, and branch reconciliation will live here next.",
        icon = Icons.Default.Payments,
        firstStat = "Cash sessions",
        secondStat = "Reconciliation"
    )
}

@Composable
fun BranchManagerReportsPlaceholder() {
    BranchManagerPlaceholderScreen(
        title = "Reports",
        subtitle = "Branch collection quality, officer performance, and arrears trends will live here next.",
        icon = Icons.Default.Analytics,
        firstStat = "Portfolio view",
        secondStat = "Risk trend"
    )
}

@Composable
private fun BranchManagerPlaceholderScreen(
    title: String,
    subtitle: String,
    icon: ImageVector,
    firstStat: String,
    secondStat: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(18.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(onClick = {}, label = { Text(firstStat) })
            AssistChip(onClick = {}, label = { Text(secondStat) })
        }
    }
}

@Composable
private fun BranchManagerGreetingRow(
    managerName: String,
    branchName: String
) {
    val firstName = managerName
        .trim()
        .substringBefore(" ")
        .ifBlank { "Manager" }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "Welcome, $firstName",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "$branchName Branch Manager",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
@Composable
private fun BranchMetricRing(
    label: String,
    valueLabel: String,
    progress: Float
) {
    Box(
        modifier = Modifier.size(78.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.size(68.dp),
            strokeWidth = 6.dp,
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(valueLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
            )
        }
    }
}

@Composable
private fun BranchActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    OutlinedCard(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
        }
    }
}

@Composable
private fun BranchQueueRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
        }

        Text(
            text = trailing,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

private fun parseBranchPerformanceMetrics(payload: JsonElement?): BranchDashboardMetrics {
    val item = firstBranchPerformanceItem(payload) ?: return BranchDashboardMetrics()
    val obj = item.asObjectOrNull() ?: return BranchDashboardMetrics()
    val branch = obj.get("branch")?.asObjectOrNull()

    return BranchDashboardMetrics(
        branchName = branch?.string("name"),
        branchCode = branch?.string("code"),
        fieldOfficersTotal = obj.int("field_officers_total"),
        customersTotal = obj.int("customers_total"),
        activeLoans = obj.int("active_loans"),
        defaultedLoans = obj.int("defaulted_loans"),
        outstandingTotal = obj.double("outstanding_total"),
        amountCollected = obj.double("amount_collected")
    )
}

private fun parseOverviewMetrics(payload: JsonElement?): BranchDashboardMetrics {
    val root = payload?.asObjectOrNull() ?: return BranchDashboardMetrics()
    val loans = root.get("loans")?.asObjectOrNull()
    val cash = root.get("cash")?.asObjectOrNull()
    val collections = root.get("collections")?.asObjectOrNull()

    return BranchDashboardMetrics(
        activeLoans = loans?.int("active") ?: 0,
        defaultedLoans = loans?.int("defaulted") ?: 0,
        outstandingTotal = loans?.double("outstanding_total") ?: 0.0,
        amountCollected = collections?.double("amount_collected") ?: 0.0,
        appliedLoans = loans?.int("applied") ?: 0,
        openCashSessions = cash?.int("open_sessions") ?: 0,
        variancePendingSessions = cash?.int("variance_pending_sessions") ?: 0
    )
}

private fun parseOnboardingReviewCount(payload: JsonElement?): Int {
    val root = payload?.asObjectOrNull() ?: return 0
    val data = root.get("data") ?: return 0

    if (data.isJsonArray) return data.asJsonArray.size()

    val dataObj = data.asObjectOrNull() ?: return 0
    val total = dataObj.int("total")
    if (total != 0) return total

    val nested = dataObj.get("data")
    return if (nested != null && nested.isJsonArray) nested.asJsonArray.size() else 0
}

private fun mergeMetrics(primary: BranchDashboardMetrics, fallback: BranchDashboardMetrics): BranchDashboardMetrics {
    return BranchDashboardMetrics(
        branchName = primary.branchName ?: fallback.branchName,
        branchCode = primary.branchCode ?: fallback.branchCode,
        fieldOfficersTotal = if (primary.fieldOfficersTotal != 0) primary.fieldOfficersTotal else fallback.fieldOfficersTotal,
        customersTotal = if (primary.customersTotal != 0) primary.customersTotal else fallback.customersTotal,
        submittedOnboardings = if (primary.submittedOnboardings != 0) primary.submittedOnboardings else fallback.submittedOnboardings,
        activeLoans = if (primary.activeLoans != 0) primary.activeLoans else fallback.activeLoans,
        defaultedLoans = if (primary.defaultedLoans != 0) primary.defaultedLoans else fallback.defaultedLoans,
        outstandingTotal = if (primary.outstandingTotal != 0.0) primary.outstandingTotal else fallback.outstandingTotal,
        amountCollected = if (primary.amountCollected != 0.0) primary.amountCollected else fallback.amountCollected,
        appliedLoans = if (primary.appliedLoans != 0) primary.appliedLoans else fallback.appliedLoans,
        openCashSessions = if (primary.openCashSessions != 0) primary.openCashSessions else fallback.openCashSessions,
        variancePendingSessions = if (primary.variancePendingSessions != 0) primary.variancePendingSessions else fallback.variancePendingSessions
    )
}

private fun firstBranchPerformanceItem(payload: JsonElement?): JsonElement? {
    val root = payload?.asObjectOrNull() ?: return null
    val data = root.get("data") ?: return null

    if (data.isJsonArray) return data.asJsonArray.firstOrNull()

    val dataObj = data.asObjectOrNull() ?: return null
    val nested = dataObj.get("data")
    if (nested != null && nested.isJsonArray) return nested.asJsonArray.firstOrNull()

    return data
}

private fun JsonElement.asObjectOrNull(): JsonObject? = runCatching {
    if (isJsonObject) asJsonObject else null
}.getOrNull()

private fun JsonObject.string(key: String): String? {
    val value = get(key) ?: return null
    return runCatching { value.asString }.getOrNull()?.takeIf { it.isNotBlank() }
}

private fun JsonObject.int(key: String): Int {
    val value = get(key) ?: return 0
    return runCatching {
        when {
            value.isJsonPrimitive && value.asJsonPrimitive.isNumber -> value.asInt
            value.isJsonPrimitive -> value.asString.toIntOrNull() ?: 0
            else -> 0
        }
    }.getOrDefault(0)
}

private fun JsonObject.double(key: String): Double {
    val value = get(key) ?: return 0.0
    return runCatching {
        when {
            value.isJsonPrimitive && value.asJsonPrimitive.isNumber -> value.asDouble
            value.isJsonPrimitive -> value.asString.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }.getOrDefault(0.0)
}

private fun loanRiskPercent(activeLoans: Int, defaultedLoans: Int): Double {
    val total = activeLoans + defaultedLoans
    return if (total <= 0) 0.0 else (defaultedLoans.toDouble() / total.toDouble()) * 100.0
}

private fun safeRatio(numerator: Double, denominator: Double): Float {
    if (denominator <= 0.0) return 0f
    return (numerator / denominator).toFloat().coerceIn(0f, 1f)
}

private fun formatTzs(value: Double): String {
    val formatter = NumberFormat.getNumberInstance(Locale.US)
    return "TZS ${formatter.format(value.toLong())}"
}