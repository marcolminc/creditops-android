package com.marcolminc.creditopsv2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.OffsetDateTime
import java.util.Locale
import java.util.UUID

private val collectionFilters = listOf("all", "today", "arrears", "weekly", "monthly")
private val collectionModes = listOf("route", "manual")

@Composable
fun FieldOfficerCollectionsScreen(
    initialCustomer: DueCustomerDto? = null,
    onInitialCustomerHandled: () -> Unit = {},
    externalRefreshKey: Int = 0,
    searchVisible: Boolean = false,
    onCollectionRecorded: () -> Unit = {}
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    var schedule by remember { mutableStateOf<DueScheduleResponse?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedMode by rememberSaveable { mutableStateOf("route") }
    var selectedFilter by rememberSaveable { mutableStateOf("all") }
    var selectedTarget by remember { mutableStateOf<CollectionTarget?>(null) }
    var manualLoans by remember { mutableStateOf<List<LoanDto>>(emptyList()) }
    var manualLoansLoaded by remember { mutableStateOf(false) }
    var manualLoansLoading by remember { mutableStateOf(false) }
    var manualLoansError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(searchVisible) {
        if (!searchVisible) searchQuery = ""
    }

    LaunchedEffect(initialCustomer?.loanId, initialCustomer?.customerId) {
        if (initialCustomer != null) {
            selectedMode = "route"
            selectedTarget = initialCustomer.toCollectionTarget(CollectionSource.ROUTE)
            onInitialCustomerHandled()
        }
    }

    LaunchedEffect(refreshKey, externalRefreshKey) {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            schedule = null
            loadError = "Session expired. Sign in again to load collections."
            isLoading = false
            return@LaunchedEffect
        }

        isLoading = schedule == null
        loadError = null
        try {
            val response = NetworkClient.api.dueSchedule(authorization = auth)
            if (response.isSuccessful) {
                schedule = response.body() ?: DueScheduleResponse()
            } else {
                loadError = collectionApiError(response.code(), response.errorBody()?.string())
            }
        } catch (_: Exception) {
            loadError = "Collections could not load. Check your connection and try again."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(selectedMode, refreshKey, externalRefreshKey) {
        if (selectedMode != "manual") return@LaunchedEffect
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            manualLoansError = "Session expired. Sign in again to load active loans."
            manualLoansLoading = false
            return@LaunchedEffect
        }

        manualLoansLoading = !manualLoansLoaded
        manualLoansError = null
        try {
            val response = NetworkClient.api.loans(
                authorization = auth,
                perPage = 100
            )
            if (response.isSuccessful) {
                manualLoans = parseLoansPayload(response.body())
                    .filter { it.status?.lowercase() in setOf("active", "defaulted", "disbursed") }
                    .sortedByDescending { it.disbursedAt ?: it.appliedAt.orEmpty() }
                manualLoansLoaded = true
            } else {
                manualLoansError = collectionApiError(response.code(), response.errorBody()?.string())
            }
        } catch (_: Exception) {
            manualLoansError = "Active loans could not load. Check your connection and try again."
        } finally {
            manualLoansLoading = false
        }
    }

    val customers = schedule?.resolvedCustomers().orEmpty()
    val summary = schedule?.resolvedSummary() ?: DueScheduleSummary()
    val filteredCustomers = remember(customers, searchQuery, selectedFilter) {
        customers.filter { customer ->
            val matchesFilter = when (selectedFilter) {
                "today" -> (customer.todayDueAmount ?: 0.0) > 0.0
                "arrears" -> (customer.arrearsAmount ?: 0.0) > 0.0
                "weekly" -> customer.repaymentCycle.equals("weekly", true)
                "monthly" -> customer.repaymentCycle.equals("monthly", true)
                else -> true
            }
            val query = searchQuery.trim()
            val matchesSearch = query.isBlank() ||
                customer.customerName.orEmpty().contains(query, true) ||
                customer.phone.orEmpty().contains(query, true) ||
                customer.businessName.orEmpty().contains(query, true) ||
                customer.loanId?.toString()?.contains(query) == true
            matchesFilter && matchesSearch
        }
    }
    val filteredManualLoans = remember(manualLoans, searchQuery) {
        val query = searchQuery.trim()
        manualLoans.filter { loan ->
            query.isBlank() ||
                loan.displayCustomer().contains(query, true) ||
                loan.customer?.phone.orEmpty().contains(query, true) ||
                loan.id?.toString()?.contains(query) == true ||
                loan.status.orEmpty().contains(query, true)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .blur(if (selectedTarget != null) 6.dp else 0.dp)
        ) {
            when {
                isLoading && schedule == null -> CollectionPageSkeleton()
                loadError != null && schedule == null -> CollectionLoadError(
                    message = loadError.orEmpty(),
                    onRetry = { refreshKey++ }
                )
                else -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    if (searchVisible) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            label = { Text("Search customer or loan") },
                            shape = RoundedCornerShape(16.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    CollectionModeTabs(
                        selected = selectedMode,
                        onSelected = { selectedMode = it }
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    if (selectedMode == "route") {
                        CollectionSummaryCard(summary)
                        Spacer(modifier = Modifier.height(14.dp))
                        CollectionFilterTabs(
                            selected = selectedFilter,
                            counts = collectionFilters.associateWith { filter ->
                                customers.count { customer ->
                                    when (filter) {
                                        "today" -> (customer.todayDueAmount ?: 0.0) > 0.0
                                        "arrears" -> (customer.arrearsAmount ?: 0.0) > 0.0
                                        "weekly" -> customer.repaymentCycle.equals("weekly", true)
                                        "monthly" -> customer.repaymentCycle.equals("monthly", true)
                                        else -> true
                                    }
                                }
                            },
                            onSelected = { selectedFilter = it }
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        loadError?.let {
                            CollectionInlineMessage(
                                message = it,
                                isError = true,
                                actionLabel = "Retry",
                                onAction = { refreshKey++ }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        if (filteredCustomers.isEmpty()) {
                            CollectionEmptyState(
                                hasSchedule = customers.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                                onManualCollection = { selectedMode = "manual" }
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 20.dp)
                            ) {
                                items(
                                    items = filteredCustomers,
                                    key = { "${it.customerId}-${it.loanId}" }
                                ) { customer ->
                                    DueCollectionCard(
                                        customer = customer,
                                        onClick = {
                                            selectedTarget = customer.toCollectionTarget(CollectionSource.ROUTE)
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        ManualCollectionInfoCard()
                        Spacer(modifier = Modifier.height(12.dp))
                        manualLoansError?.let {
                            CollectionInlineMessage(
                                message = it,
                                isError = true,
                                actionLabel = "Retry",
                                onAction = {
                                    manualLoansLoaded = false
                                    refreshKey++
                                }
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        when {
                            manualLoansLoading && !manualLoansLoaded -> ManualLoanListSkeleton(
                                modifier = Modifier.weight(1f)
                            )
                            filteredManualLoans.isEmpty() -> ManualCollectionEmptyState(
                                hasLoans = manualLoans.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            )
                            else -> LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 20.dp)
                            ) {
                                items(
                                    items = filteredManualLoans,
                                    key = { "manual-${it.id}" }
                                ) { loan ->
                                    ManualCollectionLoanCard(
                                        loan = loan,
                                        onClick = {
                                            val scheduleMatch = customers.firstOrNull { it.loanId == loan.id }
                                            selectedTarget = loan.toCollectionTarget(scheduleMatch)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        selectedTarget?.let { target ->
            CollectionEntryModal(
                target = target,
                onDismiss = { selectedTarget = null },
                onRecorded = {
                    manualLoansLoaded = false
                    refreshKey++
                    onCollectionRecorded()
                }
            )
        }
    }
}

@Composable
private fun CollectionSummaryCard(summary: DueScheduleSummary) {
    val achievement = (summary.achievementPercent ?: 0.0).coerceIn(0.0, 100.0)
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Payments,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Today’s collection route", fontWeight = FontWeight.ExtraBold)
                    Text(
                        "${summary.customerCount ?: 0} customers • ${summary.installmentCount ?: 0} installments",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "${collectionPercent(achievement)}%",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { (achievement / 100.0).toFloat() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer
            )
            Spacer(modifier = Modifier.height(14.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                CollectionSummaryValue(
                    label = "Due today",
                    value = collectionMoney(summary.todayDueAmount),
                    modifier = Modifier.weight(1f)
                )
                CollectionSummaryValue(
                    label = "Arrears",
                    value = collectionMoney(summary.arrearsAmount),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                CollectionSummaryValue(
                    label = "Collected",
                    value = collectionMoney(summary.collectedToday),
                    modifier = Modifier.weight(1f)
                )
                CollectionSummaryValue(
                    label = "Remaining",
                    value = collectionMoney(summary.remainingAmount ?: summary.totalCollectable),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CollectionSummaryValue(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CollectionModeTabs(
    selected: String,
    onSelected: (String) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        collectionModes.forEach { mode ->
            val active = selected == mode
            val label = if (mode == "route") "Today’s route" else "Other payment"
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelected(mode) }
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.82f)
                        .height(2.dp)
                        .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                )
            }
        }
    }
}

@Composable
private fun ManualCollectionInfoCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(modifier = Modifier.padding(15.dp), verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Default.AccountBalanceWallet,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    "Collect outside today’s route",
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    "Select an active loan for an advance payment, arrears catch-up, another partial amount, or full settlement.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun CollectionFilterTabs(
    selected: String,
    counts: Map<String, Int>,
    onSelected: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        collectionFilters.forEach { filter ->
            val label = when (filter) {
                "all" -> "All"
                "today" -> "Due today"
                "arrears" -> "Arrears"
                "weekly" -> "Weekly"
                else -> "Monthly"
            }
            val active = selected == filter
            Column(
                modifier = Modifier
                    .clickable { onSelected(filter) }
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "$label (${counts[filter] ?: 0})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(7.dp))
                Box(
                    modifier = Modifier
                        .height(2.dp)
                        .width(56.dp)
                        .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                )
            }
        }
    }
}

@Composable
private fun DueCollectionCard(customer: DueCustomerDto, onClick: () -> Unit) {
    val arrears = customer.arrearsAmount ?: 0.0
    val accent = if (arrears > 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(accent.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = accent)
                }
                Spacer(modifier = Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        customer.customerName ?: "Customer #${customer.customerId ?: "-"}",
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        listOfNotNull(customer.businessName, customer.phone).joinToString(" • ").ifBlank {
                            customer.businessType.collectionBusinessType()
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accent.copy(alpha = 0.10f)
                ) {
                    Text(
                        if (arrears > 0.0) "Arrears" else "Due",
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                CollectionCardMetric("Today", collectionMoney(customer.todayDueAmount), Modifier.weight(1f))
                CollectionCardMetric("Arrears", collectionMoney(customer.arrearsAmount), Modifier.weight(1f))
                CollectionCardMetric("Collectable", collectionMoney(customer.totalCollectable), Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "Loan #${customer.loanId ?: "-"} • ${customer.repaymentCycle.collectionCycleLabel()}" +
                        (customer.earliestDueDate?.let { " • Due ${collectionDate(it)}" } ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ManualCollectionLoanCard(loan: LoanDto, onClick: () -> Unit) {
    val status = loan.status.orEmpty().lowercase()
    val accent = if (status == "defaulted") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(accent.copy(alpha = 0.12f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = accent)
                }
                Spacer(modifier = Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        loan.displayCustomer(),
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        listOfNotNull(loan.customer?.businessName, loan.customer?.phone)
                            .joinToString(" • ")
                            .ifBlank { "Loan #${loan.id ?: "-"}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(shape = RoundedCornerShape(10.dp), color = accent.copy(alpha = 0.10f)) {
                    Text(
                        status.collectionLoanStatusLabel(),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                CollectionCardMetric(
                    "Outstanding",
                    loan.outstandingBalance?.let { collectionMoney(it) } ?: "Tap to refresh",
                    Modifier.weight(1f)
                )
                CollectionCardMetric("Principal", collectionMoney(loan.principalAmount), Modifier.weight(1f))
                CollectionCardMetric("Cycle", loan.repaymentCycle.collectionCycleLabel(), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CollectionCardMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CollectionEntryModal(
    target: CollectionTarget,
    onDismiss: () -> Unit,
    onRecorded: () -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    val scrimInteraction = remember { MutableInteractionSource() }

    var loanDetails by remember(target.loanId) { mutableStateOf<LoanDto?>(null) }
    var balanceLoading by remember(target.loanId) { mutableStateOf(true) }
    var balanceError by remember(target.loanId) { mutableStateOf<String?>(null) }
    var amount by rememberSaveable(target.loanId) {
        mutableStateOf(
            target.initialSuggestedAmount()
                .takeIf { it > 0.0 }
                ?.collectionInputValue()
                .orEmpty()
        )
    }
    var method by rememberSaveable(target.loanId) { mutableStateOf("cash") }
    var reference by rememberSaveable(target.loanId) { mutableStateOf("") }
    var notes by rememberSaveable(target.loanId) { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<CollectionResult?>(null) }
    var receipt by remember { mutableStateOf<RepaymentReceiptDto?>(null) }
    var receiptLoading by remember { mutableStateOf(false) }
    var receiptError by remember { mutableStateOf<String?>(null) }
    var clientUuid by remember(target.loanId) { mutableStateOf(UUID.randomUUID().toString()) }
    var idempotencyKey by remember(target.loanId) { mutableStateOf(UUID.randomUUID().toString()) }

    LaunchedEffect(target.loanId) {
        val loanId = target.loanId
        val auth = sessionManager.getAuthHeader()
        if (loanId == null || auth == null) {
            balanceLoading = false
            balanceError = if (loanId == null) "Loan reference is missing." else "Session expired. Sign in again."
            return@LaunchedEffect
        }

        balanceLoading = true
        balanceError = null
        try {
            val response = NetworkClient.api.loan(auth, loanId)
            if (response.isSuccessful) {
                loanDetails = response.body()?.data
                if (loanDetails?.outstandingBalance == null && target.outstandingBalance == null) {
                    balanceError = "The server did not return the current outstanding balance. You can still record a scheduled due amount, but full settlement is unavailable."
                }
            } else {
                balanceError = collectionApiError(response.code(), response.errorBody()?.string())
            }
        } catch (_: Exception) {
            balanceError = "The current loan balance could not be refreshed. Scheduled collection can continue, but full settlement may be unavailable."
        } finally {
            balanceLoading = false
        }
    }

    LaunchedEffect(amount, method, reference, notes) {
        if (!submitting && result == null) {
            clientUuid = UUID.randomUUID().toString()
            idempotencyKey = UUID.randomUUID().toString()
        }
    }

    val amountValue = amount.collectionAmountOrNull()
    val outstandingBalance = loanDetails?.outstandingBalance ?: target.outstandingBalance
    val maximum = outstandingBalance ?: target.scheduledCollectable
    val hasKnownMaximum = outstandingBalance != null || target.scheduledCollectable > 0.0
    val canSubmit = target.loanId != null &&
        hasKnownMaximum &&
        amountValue != null && amountValue > 0.0 &&
        (maximum <= 0.0 || amountValue <= maximum + 0.005) &&
        !submitting && result == null

    fun chooseAmount(value: Double?) {
        if (value != null && value > 0.0) amount = value.collectionInputValue()
    }

    fun loadReceipt(repaymentId: Int) {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            receiptError = "Session expired. Sign in again to load the receipt."
            return
        }

        receiptLoading = true
        receiptError = null
        scope.launch {
            try {
                val response = NetworkClient.api.repaymentReceipt(auth, repaymentId)
                if (response.isSuccessful) {
                    receipt = response.body()?.data
                    if (receipt == null) {
                        receiptError = "The server returned an empty receipt."
                    }
                } else {
                    receiptError = collectionApiError(response.code(), response.errorBody()?.string())
                }
            } catch (_: Exception) {
                receiptError = "Receipt could not load. Check your connection and try again."
            } finally {
                receiptLoading = false
            }
        }
    }

    fun submit() {
        if (!canSubmit) return
        val loanId = target.loanId ?: return
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            submitError = "Session expired. Sign in again."
            return
        }

        submitting = true
        submitError = null
        scope.launch {
            try {
                val response = NetworkClient.api.createRepayment(
                    authorization = auth,
                    request = RepaymentRequest(
                        clientUuid = clientUuid,
                        idempotencyKey = idempotencyKey,
                        loanId = loanId,
                        amount = amountValue ?: 0.0,
                        method = method,
                        reference = reference.trim().takeIf { it.isNotBlank() },
                        collectedAt = OffsetDateTime.now().toString(),
                        syncStatus = "synced",
                        notes = notes.trim().takeIf { it.isNotBlank() }
                    )
                )
                if (response.isSuccessful) {
                    val repayment = response.body()?.data
                    result = CollectionResult(
                        repayment = repayment,
                        amount = amountValue ?: 0.0,
                        allocations = parseInstallmentAllocation(response.body()?.meta)
                    )
                    repayment?.id?.let { loadReceipt(it) }
                        ?: run { receiptError = "Payment was recorded, but its receipt reference was not returned." }
                    onRecorded()
                } else {
                    submitError = collectionApiError(response.code(), response.errorBody()?.string())
                }
            } catch (_: Exception) {
                submitError = "Payment could not be confirmed. Check the refreshed schedule before retrying. If the balance is unchanged, retry the same payment without changing its details."
            } finally {
                submitting = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.18f))
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    enabled = !submitting,
                    onClick = onDismiss
                )
        )

        Surface(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(12.dp)
                .imePadding(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
            shadowElevation = 10.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (result == null) {
                                if (target.source == CollectionSource.MANUAL) "Record another payment" else "Collect installment"
                            } else {
                                "Payment recorded"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            if (result == null) {
                                "The server allocates this payment to the oldest unpaid installment first."
                            } else {
                                "The collection schedule has been refreshed."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, enabled = !submitting) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        CollectionCustomerCard(
                            target = target,
                            loanDetails = loanDetails,
                            outstandingBalance = outstandingBalance,
                            balanceLoading = balanceLoading
                        )
                    }

                    balanceError?.let { message ->
                        item { CollectionInlineMessage(message = message, isError = false) }
                    }

                    if (result != null) {
                        item { CollectionSuccessCard(result!!) }
                        item {
                            when {
                                receiptLoading -> RepaymentReceiptLoadingCard()
                                receipt != null -> RepaymentReceiptPreviewCard(receipt!!)
                                else -> RepaymentReceiptErrorCard(
                                    message = receiptError ?: "Receipt is not available yet.",
                                    onRetry = result?.repayment?.id?.let { id -> { loadReceipt(id) } }
                                )
                            }
                        }
                    } else {
                        item {
                            OutlinedTextField(
                                value = amount,
                                onValueChange = { value ->
                                    amount = value.filter { it.isDigit() || it == '.' || it == ',' }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Amount collected (TZS)") },
                                supportingText = {
                                    Text(
                                        when {
                                            balanceLoading -> "Refreshing current outstanding balance…"
                                            outstandingBalance != null -> "Maximum available: ${collectionMoney(outstandingBalance)}"
                                            target.scheduledCollectable > 0.0 -> "Maximum scheduled amount: ${collectionMoney(target.scheduledCollectable)}"
                                            else -> "Enter the amount received from the customer."
                                        }
                                    )
                                },
                                isError = amountValue != null && maximum > 0.0 && amountValue > maximum,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(16.dp)
                            )
                        }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Quick amount", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CollectionAmountShortcut("Due now", target.scheduledCollectable.takeIf { it > 0.0 }) { chooseAmount(it) }
                                    CollectionAmountShortcut("Clear arrears", target.arrearsAmount.takeIf { it > 0.0 }) { chooseAmount(it) }
                                    CollectionAmountShortcut("Settle loan", outstandingBalance) { chooseAmount(it) }
                                }
                            }
                        }

                        item {
                            CollectionPaymentMethodTabs(selected = method, onSelected = { method = it })
                        }

                        item {
                            OutlinedTextField(
                                value = reference,
                                onValueChange = { reference = it.take(100) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text("Payment reference (optional)") },
                                supportingText = {
                                    Text(if (method == "cash") "Use only when a manual receipt/reference exists." else "Enter the mobile-money or bank transaction reference when available.")
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                shape = RoundedCornerShape(16.dp)
                            )
                        }

                        item {
                            OutlinedTextField(
                                value = notes,
                                onValueChange = { notes = it.take(1000) },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3,
                                label = { Text("Collection notes (optional)") },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                shape = RoundedCornerShape(16.dp)
                            )
                        }

                        if (target.installments.isNotEmpty()) {
                            item { DueInstallmentBreakdown(target.installments) }
                        }

                        submitError?.let { message ->
                            item { CollectionInlineMessage(message = message, isError = true) }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Surface(color = MaterialTheme.colorScheme.surface) {
                    if (result != null) {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Done")
                        }
                    } else {
                        Button(
                            onClick = { submit() },
                            enabled = canSubmit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .height(50.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            if (submitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Default.Payments, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Record ${amountValue?.let { collectionMoney(it) } ?: "payment"}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionCustomerCard(
    target: CollectionTarget,
    loanDetails: LoanDto?,
    outstandingBalance: Double?,
    balanceLoading: Boolean
) {
    val customer = loanDetails?.customer
    val displayName = customer?.displayName() ?: target.customerName ?: "Customer #${target.customerId ?: "-"}"
    val displayPhone = customer?.phone ?: target.phone
    val displayBusiness = customer?.businessName ?: target.businessName
    val displayBusinessType = customer?.businessType ?: target.businessType
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(displayName, fontWeight = FontWeight.ExtraBold)
                    Text(
                        listOfNotNull(displayBusiness, displayPhone).joinToString(" • ").ifBlank {
                            displayBusinessType.collectionBusinessType()
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                CollectionCardMetric("Due today", collectionMoney(target.todayDueAmount), Modifier.weight(1f))
                CollectionCardMetric("Arrears", collectionMoney(target.arrearsAmount), Modifier.weight(1f))
                CollectionCardMetric(
                    "Outstanding",
                    if (balanceLoading && outstandingBalance == null) "Loading…" else collectionMoney(outstandingBalance),
                    Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CollectionAmountShortcut(label: String, amount: Double?, onClick: (Double?) -> Unit) {
    OutlinedButton(
        onClick = { onClick(amount) },
        enabled = (amount ?: 0.0) > 0.0,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text("$label ${collectionMoney(amount)}", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun CollectionPaymentMethodTabs(selected: String, onSelected: (String) -> Unit) {
    Column {
        Text("Payment method", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("cash", "mobile_money", "bank").forEach { method ->
                val active = method == selected
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelected(method) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        method.collectionMethodLabel(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(7.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(2.dp)
                            .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                    )
                }
            }
        }
    }
}

@Composable
private fun DueInstallmentBreakdown(installments: List<DueInstallmentDto>) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Installments in this collection", fontWeight = FontWeight.ExtraBold)
            installments.take(8).forEach { installment ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (installment.status.equals("partial", true)) Icons.Default.WarningAmber else Icons.Default.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (installment.status.equals("partial", true)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Installment ${installment.installmentNumber ?: installment.id ?: "-"}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            installment.dueDate?.let { "Due ${collectionDate(it)}" } ?: "Due date not returned",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(collectionMoney(installment.resolvedOutstanding()), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CollectionSuccessCard(result: CollectionResult) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Collection confirmed", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(
                        collectionMoney(result.amount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }

            result.repayment?.id?.let {
                Text("Repayment #$it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }

            if (result.allocations.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f))
                Text("Installment allocation", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                result.allocations.forEach { allocation ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            allocation.label,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            collectionMoney(allocation.amount),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            } else {
                Text(
                    "The server accepted the repayment and updated the oldest unpaid installment first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun CollectionInlineMessage(
    message: String,
    isError: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.09f)
    ) {
        Row(modifier = Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = color
            )
            Spacer(modifier = Modifier.width(9.dp))
            Text(message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = color)
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

@Composable
private fun CollectionEmptyState(
    hasSchedule: Boolean,
    modifier: Modifier = Modifier,
    onManualCollection: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.AccountBalanceWallet,
            contentDescription = null,
            modifier = Modifier.size(54.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            if (hasSchedule) "No matching collections" else "No installments due",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            if (hasSchedule) "Change the search or collection filter." else "The server has not returned any customer collections for today.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(onClick = onManualCollection, shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Default.Payments, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Collect another payment")
        }
    }
}

@Composable
private fun ManualCollectionEmptyState(
    hasLoans: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.AccountBalanceWallet,
            contentDescription = null,
            modifier = Modifier.size(54.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            if (hasLoans) "No matching active loans" else "No loans available for collection",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            if (hasLoans) {
                "Change the search to find another customer or loan."
            } else {
                "Only active, defaulted, or newly disbursed loans can receive manual payments."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ManualLoanListSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(4) {
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp),
                shape = RoundedCornerShape(16.dp)
            )
        }
    }
}

@Composable
private fun CollectionLoadError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.ErrorOutline, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.error)
        Spacer(modifier = Modifier.height(14.dp))
        Text("Collections unavailable", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(18.dp))
        Button(onClick = onRetry, shape = RoundedCornerShape(16.dp)) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Retry")
        }
    }
}

@Composable
private fun CollectionPageSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SkeletonBox(modifier = Modifier.fillMaxWidth().height(190.dp), shape = RoundedCornerShape(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) {
                SkeletonBox(modifier = Modifier.width(66.dp).height(24.dp), shape = RoundedCornerShape(8.dp))
            }
        }
        repeat(4) {
            SkeletonBox(modifier = Modifier.fillMaxWidth().height(142.dp), shape = RoundedCornerShape(16.dp))
        }
    }
}

private enum class CollectionSource { ROUTE, MANUAL }

private data class CollectionTarget(
    val customerId: Int?,
    val customerName: String?,
    val phone: String?,
    val businessName: String?,
    val businessType: String?,
    val loanId: Int?,
    val loanStatus: String?,
    val repaymentCycle: String?,
    val todayDueAmount: Double,
    val arrearsAmount: Double,
    val scheduledCollectable: Double,
    val outstandingBalance: Double?,
    val earliestDueDate: String?,
    val installments: List<DueInstallmentDto>,
    val source: CollectionSource
) {
    fun initialSuggestedAmount(): Double = when {
        source == CollectionSource.MANUAL && scheduledCollectable <= 0.0 -> 0.0
        todayDueAmount > 0.0 -> todayDueAmount
        scheduledCollectable > 0.0 -> scheduledCollectable
        else -> 0.0
    }
}

private fun DueCustomerDto.toCollectionTarget(source: CollectionSource): CollectionTarget = CollectionTarget(
    customerId = customerId,
    customerName = customerName,
    phone = phone,
    businessName = businessName,
    businessType = businessType,
    loanId = loanId,
    loanStatus = loanStatus,
    repaymentCycle = repaymentCycle,
    todayDueAmount = todayDueAmount ?: 0.0,
    arrearsAmount = arrearsAmount ?: 0.0,
    scheduledCollectable = totalCollectable ?: ((todayDueAmount ?: 0.0) + (arrearsAmount ?: 0.0)),
    outstandingBalance = null,
    earliestDueDate = earliestDueDate,
    installments = installments,
    source = source
)

private fun LoanDto.toCollectionTarget(schedule: DueCustomerDto?): CollectionTarget = CollectionTarget(
    customerId = customerId ?: customer?.id,
    customerName = customer?.displayName() ?: customerName,
    phone = customer?.phone ?: schedule?.phone,
    businessName = customer?.businessName ?: schedule?.businessName,
    businessType = customer?.businessType ?: schedule?.businessType,
    loanId = id,
    loanStatus = status,
    repaymentCycle = repaymentCycle,
    todayDueAmount = schedule?.todayDueAmount ?: 0.0,
    arrearsAmount = schedule?.arrearsAmount ?: 0.0,
    scheduledCollectable = schedule?.totalCollectable
        ?: ((schedule?.todayDueAmount ?: 0.0) + (schedule?.arrearsAmount ?: 0.0)),
    outstandingBalance = outstandingBalance,
    earliestDueDate = schedule?.earliestDueDate,
    installments = schedule?.installments.orEmpty(),
    source = CollectionSource.MANUAL
)

private data class CollectionResult(
    val repayment: RepaymentDto?,
    val amount: Double,
    val allocations: List<InstallmentAllocationUi>
)

private data class InstallmentAllocationUi(val label: String, val amount: Double)

private fun parseInstallmentAllocation(meta: Map<String, Any>?): List<InstallmentAllocationUi> {
    val raw = meta?.get("installment_allocation") ?: return emptyList()
    val rows: List<*> = when (raw) {
        is List<*> -> raw
        is Map<*, *> -> {
            val nested = raw["allocations"] ?: raw["items"] ?: raw["data"]
            nested as? List<*> ?: listOf(raw)
        }
        else -> emptyList<Any>()
    }

    return rows.mapNotNull { item ->
        val row = item as? Map<*, *> ?: return@mapNotNull null
        val amount = row.collectionNumber("allocated_amount", "amount", "payment_amount") ?: return@mapNotNull null
        val number = row.collectionText("installment_number", "sequence", "id")
        val dueDate = row.collectionText("due_date")
        InstallmentAllocationUi(
            label = buildString {
                append("Installment")
                number?.let { append(" #$it") }
                dueDate?.let { append(" • ${collectionDate(it)}") }
            },
            amount = amount
        )
    }
}

private fun Map<*, *>.collectionNumber(vararg keys: String): Double? {
    keys.forEach { key ->
        when (val value = this[key]) {
            is Number -> return value.toDouble()
            is String -> value.replace(",", "").toDoubleOrNull()?.let { return it }
        }
    }
    return null
}

private fun Map<*, *>.collectionText(vararg keys: String): String? {
    keys.forEach { key ->
        this[key]?.toString()?.takeIf { it.isNotBlank() && it != "null" }?.let { return it }
    }
    return null
}

private fun String?.collectionAmountOrNull(): Double? = this
    ?.replace(",", "")
    ?.trim()
    ?.toDoubleOrNull()

private fun Double.collectionInputValue(): String = if (this % 1.0 == 0.0) {
    toLong().toString()
} else {
    String.format(Locale.US, "%.2f", this).trimEnd('0').trimEnd('.')
}

private fun collectionMoney(amount: Double?): String = "TZS " + NumberFormat
    .getNumberInstance(Locale.US)
    .apply { maximumFractionDigits = 0 }
    .format(amount ?: 0.0)

private fun collectionPercent(value: Double): String {
    val formatted = String.format(Locale.US, "%.1f", value)
    return if (formatted.endsWith(".0")) formatted.dropLast(2) else formatted
}

private fun String?.collectionCycleLabel(): String = when (this?.lowercase()) {
    "monthly" -> "Monthly"
    "weekly" -> "Weekly"
    "daily" -> "Daily"
    else -> this?.replace('_', ' ')?.replaceFirstChar { it.uppercase() } ?: "Schedule"
}

private fun String?.collectionBusinessType(): String = when (this?.lowercase()) {
    "employment", "employed" -> "Employment"
    "small" -> "Small business"
    "medium" -> "Medium business"
    else -> this?.replace('_', ' ')?.replaceFirstChar { it.uppercase() } ?: "Customer"
}

private fun String.collectionLoanStatusLabel(): String = when (lowercase()) {
    "active" -> "Active"
    "defaulted" -> "Defaulted"
    "disbursed" -> "Disbursed"
    else -> replace('_', ' ').replaceFirstChar { it.uppercase() }
}

private fun String.collectionMethodLabel(): String = when (this) {
    "mobile_money" -> "Mobile money"
    "bank" -> "Bank"
    else -> "Cash"
}

private fun collectionDate(value: String): String {
    val clean = value.substringBefore('T')
    val parts = clean.split('-')
    return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else clean
}

private fun collectionApiError(code: Int, body: String?): String {
    val clean = body.orEmpty()
    val message = runCatching {
        val root = com.google.gson.JsonParser.parseString(clean).asJsonObject
        root.get("message")?.asString
            ?: root.getAsJsonObject("errors")?.entrySet()?.firstOrNull()?.value?.let { value ->
                if (value.isJsonArray) value.asJsonArray.firstOrNull()?.asString else value.asString
            }
    }.getOrNull()
    return message?.takeIf { it.isNotBlank() } ?: when (code) {
        401 -> "Session expired. Sign in again."
        403 -> "You do not have permission to record this repayment."
        404 -> "The loan or collection schedule could not be found."
        409 -> "This repayment may already have been recorded. Refresh the schedule before retrying."
        422 -> "Check the amount and payment details, then try again."
        else -> "Request failed ($code). Try again."
    }
}
