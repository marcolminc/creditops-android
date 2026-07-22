package com.marcolminc.creditopsv2

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.google.gson.JsonParser
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

private val bmLoanReviewTabs = listOf("applied", "approved", "history")

private enum class BmLoanAction {
    APPROVE,
    REJECT,
    DISBURSE
}

internal class BmLoanReviewOverlayState {
    var selectedLoan by mutableStateOf<LoanDto?>(null)
    var detailedLoan by mutableStateOf<LoanDto?>(null)
    var detailedCustomer by mutableStateOf<CustomerDto?>(null)
    var detailLoading by mutableStateOf(false)
    var customerLoading by mutableStateOf(false)
    var customerError by mutableStateOf<String?>(null)
    var eligibility by mutableStateOf<LoanEligibilityDto?>(null)
    var eligibilityLoading by mutableStateOf(false)
    var actionLoading by mutableStateOf(false)
    var actionError by mutableStateOf<String?>(null)

    internal var approveAction: (String) -> Unit = {}
    internal var rejectAction: (String) -> Unit = {}
    internal var disburseAction: (String, Int?) -> Unit = { _, _ -> }

    fun dismiss(force: Boolean = false) {
        if (actionLoading && !force) return
        selectedLoan = null
        detailedLoan = null
        detailedCustomer = null
        detailLoading = false
        customerLoading = false
        customerError = null
        eligibility = null
        eligibilityLoading = false
        actionError = null
    }
}

@Composable
internal fun rememberBmLoanReviewOverlayState(): BmLoanReviewOverlayState =
    remember { BmLoanReviewOverlayState() }

@Composable
internal fun BranchManagerLoanApprovalsTab(
    reviewState: BmLoanReviewOverlayState
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()

    var loans by remember { mutableStateOf<List<LoanDto>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var searchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedTab by rememberSaveable { mutableStateOf("applied") }

    LaunchedEffect(searchVisible) {
        if (!searchVisible) searchQuery = ""
    }

    LaunchedEffect(refreshKey) {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            loans = emptyList()
            loadError = "Session expired. Sign in again to review branch loans."
            isLoading = false
            return@LaunchedEffect
        }

        isLoading = loans.isEmpty()
        loadError = null
        try {
            val response = NetworkClient.api.loans(
                authorization = auth,
                perPage = 100,
                page = 1
            )
            if (response.isSuccessful) {
                loans = parseLoansPayload(response.body())
            } else {
                loadError = bmLoanApiError(response.code(), response.errorBody()?.string())
                if (response.code() == 401) sessionManager.clear()
            }
        } catch (_: Exception) {
            loadError = "Branch loans could not load. Check connection and retry."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(reviewState.selectedLoan?.id) {
        val selection = reviewState.selectedLoan ?: run {
            reviewState.dismiss(force = true)
            return@LaunchedEffect
        }
        val loanId = selection.id ?: return@LaunchedEffect
        val auth = sessionManager.getAuthHeader() ?: run {
            reviewState.actionError = "Session expired. Sign in again to review this loan."
            return@LaunchedEffect
        }

        reviewState.detailedLoan = selection
        reviewState.detailedCustomer = selection.customer
        reviewState.customerError = null
        reviewState.eligibility = null
        reviewState.eligibilityLoading = false
        reviewState.actionError = null
        reviewState.detailLoading = true
        try {
            val response = NetworkClient.api.loan(auth, loanId)
            if (response.isSuccessful && response.body()?.data != null) {
                reviewState.detailedLoan = response.body()?.data
            } else if (!response.isSuccessful) {
                reviewState.actionError = bmLoanApiError(response.code(), response.errorBody()?.string())
                if (response.code() == 401) sessionManager.clear()
            }
        } catch (_: Exception) {
            reviewState.actionError = "Full loan details could not load. The list information remains available."
        } finally {
            reviewState.detailLoading = false
        }

        val customerId = reviewState.detailedLoan?.customerId
            ?: reviewState.detailedLoan?.customer?.id
            ?: selection.customerId
            ?: selection.customer?.id

        if (customerId != null) {
            reviewState.customerLoading = true
            reviewState.customerError = null
            try {
                val response = NetworkClient.api.customer(auth, customerId)
                if (response.isSuccessful) {
                    val parsedCustomer = parseCustomerPayload(response.body())
                    if (parsedCustomer != null) {
                        var resolvedCustomer = parsedCustomer
                        reviewState.detailedCustomer = resolvedCustomer

                        if (resolvedCustomer.monthlyRevenueEstimate == null &&
                            resolvedCustomer.currentTakeawayAmount == null
                        ) {
                            try {
                                val completenessResponse =
                                    NetworkClient.api.customerProfileCompleteness(auth, customerId)
                                val onboardingId = completenessResponse.body()?.data?.onboardingId
                                if (completenessResponse.isSuccessful && onboardingId != null) {
                                    val onboardingResponse =
                                        NetworkClient.api.customerOnboarding(auth, onboardingId)
                                    val onboarding = onboardingResponse.body()?.data
                                    if (onboardingResponse.isSuccessful && onboarding != null) {
                                        resolvedCustomer =
                                            resolvedCustomer.withOnboardingFinancials(onboarding)
                                        reviewState.detailedCustomer = resolvedCustomer
                                    }
                                }
                            } catch (_: Exception) {
                                // The customer response remains usable when its onboarding fallback is unavailable.
                            }
                        }
                    } else {
                        reviewState.customerError = "The customer detail response was empty."
                    }
                } else {
                    reviewState.customerError = bmLoanApiError(response.code(), response.errorBody()?.string())
                    if (response.code() == 401) sessionManager.clear()
                }
            } catch (_: Exception) {
                reviewState.customerError = "Customer details could not load. Check connection and retry."
            } finally {
                reviewState.customerLoading = false
            }

            reviewState.eligibilityLoading = true
            try {
                val response = NetworkClient.api.customerLoanEligibility(auth, customerId)
                if (response.isSuccessful) {
                    reviewState.eligibility = response.body()?.data
                }
            } catch (_: Exception) {
                // Eligibility context is helpful for BM review but must not hide the loan itself.
            } finally {
                reviewState.eligibilityLoading = false
            }
        } else {
            reviewState.customerError = "This loan response did not include a customer identifier."
        }
    }

    fun performAction(
        action: BmLoanAction,
        loan: LoanDto,
        notes: String,
        salaryDueDay: Int?
    ) {
        val id = loan.id ?: return
        val auth = sessionManager.getAuthHeader() ?: run {
            reviewState.actionError = "Session expired. Sign in again before taking a loan action."
            return
        }

        scope.launch {
            reviewState.actionLoading = true
            reviewState.actionError = null
            successMessage = null
            try {
                val response = when (action) {
                    BmLoanAction.APPROVE -> NetworkClient.api.approveLoan(
                        authorization = auth,
                        loanId = id,
                        request = LoanDecisionRequest(notes = notes.trim().ifBlank { null })
                    )
                    BmLoanAction.REJECT -> NetworkClient.api.rejectLoan(
                        authorization = auth,
                        loanId = id,
                        request = LoanDecisionRequest(notes = notes.trim())
                    )
                    BmLoanAction.DISBURSE -> NetworkClient.api.disburseLoan(
                        authorization = auth,
                        loanId = id,
                        request = LoanDisbursementRequest(
                            notes = notes.trim().ifBlank { null },
                            salaryDueDay = salaryDueDay
                        )
                    )
                }

                if (response.isSuccessful) {
                    reviewState.dismiss(force = true)
                    successMessage = when (action) {
                        BmLoanAction.APPROVE -> "Loan #$id approved. It is now ready for disbursement."
                        BmLoanAction.REJECT -> "Loan #$id rejected and removed from pending review."
                        BmLoanAction.DISBURSE -> "Loan #$id disbursed. The server will generate its repayment schedule."
                    }
                    selectedTab = when (action) {
                        BmLoanAction.APPROVE -> "approved"
                        BmLoanAction.REJECT, BmLoanAction.DISBURSE -> "history"
                    }
                    refreshKey++
                } else {
                    reviewState.actionError = bmLoanApiError(response.code(), response.errorBody()?.string())
                    if (response.code() == 401) sessionManager.clear()
                }
            } catch (_: Exception) {
                reviewState.actionError = "The loan action could not be completed. Check connection and retry."
            } finally {
                reviewState.actionLoading = false
            }
        }
    }

    val displayedLoans = remember(loans, selectedTab, searchQuery) {
        loans.filter { loan: LoanDto ->
            val status = loan.status?.lowercase().orEmpty()
            val tabMatch = when (selectedTab) {
                "applied" -> status == "applied"
                "approved" -> status == "approved"
                else -> status !in setOf("applied", "approved")
            }
            val query = searchQuery.trim()
            val queryMatch = query.isBlank() ||
                loan.displayCustomer().contains(query, ignoreCase = true) ||
                loan.id?.toString()?.contains(query) == true ||
                status.contains(query, ignoreCase = true)
            tabMatch && queryMatch
        }
    }

    val appliedCount = loans.count { it.status.equals("applied", ignoreCase = true) }
    val approvedCount = loans.count { it.status.equals("approved", ignoreCase = true) }

    SideEffect {
        reviewState.approveAction = { notes ->
            val loan = reviewState.detailedLoan ?: reviewState.selectedLoan
            if (loan != null) performAction(BmLoanAction.APPROVE, loan, notes, null)
        }
        reviewState.rejectAction = { notes ->
            val loan = reviewState.detailedLoan ?: reviewState.selectedLoan
            if (loan != null) performAction(BmLoanAction.REJECT, loan, notes, null)
        }
        reviewState.disburseAction = { notes, salaryDay ->
            val loan = reviewState.detailedLoan ?: reviewState.selectedLoan
            if (loan != null) performAction(BmLoanAction.DISBURSE, loan, notes, salaryDay)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BmLoanReviewHeader(
            appliedCount = appliedCount,
            approvedCount = approvedCount,
            searchVisible = searchVisible,
            searchQuery = searchQuery,
            onSearchVisibleChange = { searchVisible = it },
            onSearchQueryChange = { searchQuery = it }
        )

        BmLoanReviewTabs(
            selectedTab = selectedTab,
            counts = mapOf(
                "applied" to appliedCount,
                "approved" to approvedCount,
                "history" to loans.count { it.status?.lowercase() !in setOf("applied", "approved") }
            ),
            onTabSelected = { selectedTab = it }
        )

        successMessage?.let {
            BmLoanMessage(text = it, isError = false, onDismiss = { successMessage = null })
        }

        when {
            isLoading && loans.isEmpty() -> BmLoanApprovalSkeleton()
            loadError != null && loans.isEmpty() -> BmLoanLoadError(
                message = loadError.orEmpty(),
                onRetry = { refreshKey++ }
            )
            displayedLoans.isEmpty() -> BmLoanEmptyState(
                selectedTab = selectedTab,
                hasSearch = searchQuery.isNotBlank(),
                onRefresh = { refreshKey++ }
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (loadError != null) {
                    item {
                        BmLoanMessage(
                            text = loadError.orEmpty(),
                            isError = true,
                            onDismiss = { loadError = null }
                        )
                    }
                }
                items(displayedLoans, key = { item: LoanDto -> item.id ?: item.hashCode() }) { loan: LoanDto ->
                    BmLoanReviewCard(
                        loan = loan,
                        onClick = { reviewState.selectedLoan = loan }
                    )
                }
                item { Spacer(Modifier.height(88.dp)) }
            }
        }
    }
}

@Composable
private fun BmLoanReviewHeader(
    appliedCount: Int,
    approvedCount: Int,
    searchVisible: Boolean,
    searchQuery: String,
    onSearchVisibleChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Loan review queue",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "$appliedCount pending review • $approvedCount ready to disburse",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { onSearchVisibleChange(!searchVisible) }) {
                Icon(
                    imageVector = if (searchVisible) Icons.Default.Close else Icons.Default.Search,
                    contentDescription = if (searchVisible) "Close loan search" else "Search branch loans",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (searchVisible) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                label = { Text("Search customer, loan number or status") }
            )
        }
    }
}

@Composable
private fun BmLoanReviewTabs(
    selectedTab: String,
    counts: Map<String, Int>,
    onTabSelected: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        bmLoanReviewTabs.forEach { tab ->
            val selected = tab == selectedTab
            Column(
                modifier = Modifier
                    .clickable { onTabSelected(tab) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "${tab.bmLoanTabLabel()} (${counts[tab] ?: 0})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(7.dp))
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(3.dp)
                        .background(
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            shape = RoundedCornerShape(2.dp)
                        )
                )
            }
        }
    }
}

@Composable
private fun BmLoanReviewCard(
    loan: LoanDto,
    onClick: () -> Unit
) {
    val status = loan.status?.lowercase().orEmpty()
    val statusColor = bmLoanStatusColor(status)
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = statusColor.copy(alpha = 0.1f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (status == "approved") Icons.Default.Payments else Icons.Default.FactCheck,
                            contentDescription = null,
                            tint = statusColor
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        loan.displayCustomer(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Loan #${loan.id ?: "-"} • ${loan.repaymentCycle.bmLoanCycleLabel()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                BmLoanStatusBadge(status = status, color = statusColor)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BmLoanAmountColumn("Principal", bmTzs(loan.principalAmount), Modifier.weight(1f))
                BmLoanAmountColumn("Interest", bmTzs(loan.interestAmount), Modifier.weight(1f))
                BmLoanAmountColumn("Total", bmTzs(loan.resolvedTotal()), Modifier.weight(1f))
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "${loan.termDays ?: "-"} days • Applied ${loan.appliedAt.bmLoanDate()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    when (status) {
                        "applied" -> "Review"
                        "approved" -> "Disburse"
                        else -> "View"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun BmLoanReviewOverlay(
    reviewState: BmLoanReviewOverlayState
) {
    val original = reviewState.selectedLoan ?: return
    val detailed = reviewState.detailedLoan ?: original
    val hydratedLoan = reviewState.detailedCustomer?.let { customer: CustomerDto ->
        detailed.copy(customer = customer, customerId = detailed.customerId ?: customer.id)
    } ?: detailed

    BmLoanReviewModal(
        loan = hydratedLoan,
        detailLoading = reviewState.detailLoading,
        customerLoading = reviewState.customerLoading,
        customerError = reviewState.customerError,
        eligibility = reviewState.eligibility,
        eligibilityLoading = reviewState.eligibilityLoading,
        actionLoading = reviewState.actionLoading,
        actionError = reviewState.actionError,
        onClearActionError = { reviewState.actionError = null },
        onDismiss = { reviewState.dismiss() },
        onApprove = reviewState.approveAction,
        onReject = reviewState.rejectAction,
        onDisburse = reviewState.disburseAction
    )
}

@Composable
private fun BmLoanReviewModal(
    loan: LoanDto,
    detailLoading: Boolean,
    customerLoading: Boolean,
    customerError: String?,
    eligibility: LoanEligibilityDto?,
    eligibilityLoading: Boolean,
    actionLoading: Boolean,
    actionError: String?,
    onClearActionError: () -> Unit,
    onDismiss: () -> Unit,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onDisburse: (String, Int?) -> Unit
) {
    val status = loan.status?.lowercase().orEmpty()
    val isMonthly = loan.repaymentCycle.equals("monthly", ignoreCase = true)
    var notes by rememberSaveable(loan.id) { mutableStateOf("") }
    var salaryDueDayText by rememberSaveable(loan.id) {
        mutableStateOf(loan.salaryDueDay?.toString().orEmpty())
    }
    var localValidation by rememberSaveable(loan.id) { mutableStateOf<String?>(null) }
    var confirmation by remember { mutableStateOf<BmLoanAction?>(null) }

    fun requestAction(action: BmLoanAction) {
        localValidation = when {
            action == BmLoanAction.REJECT && notes.trim().isBlank() ->
                "A rejection reason is required by the API."
            action == BmLoanAction.DISBURSE && isMonthly && salaryDueDayText.toIntOrNull() !in 28..31 ->
                "Choose a salary due day from 28 to 31 for this monthly loan."
            else -> null
        }
        if (localValidation == null) confirmation = action
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.18f))
            .pointerInput(actionLoading) {
                detectTapGestures {
                    if (!actionLoading) onDismiss()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .imePadding()
                .pointerInput(Unit) { detectTapGestures { } },
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            shadowElevation = 12.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Loan #${loan.id ?: "-"}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            when (status) {
                                "applied" -> "Review application"
                                "approved" -> "Confirm disbursement"
                                else -> "Loan details"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BmLoanStatusBadge(status = status, color = bmLoanStatusColor(status))
                    Spacer(Modifier.width(6.dp))
                    IconButton(onClick = onDismiss, enabled = !actionLoading) {
                        Icon(Icons.Default.Close, contentDescription = "Close loan review")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (detailLoading) {
                        SkeletonBox(modifier = Modifier.fillMaxWidth().height(76.dp), shape = RoundedCornerShape(16.dp))
                    }

                    BmLoanSectionTitle("Customer")
                    BmLoanCustomerCard(
                        loan = loan,
                        isLoading = customerLoading,
                        errorMessage = customerError
                    )

                    BmLoanSectionTitle("Application")
                    BmLoanApplicationCard(loan = loan)

                    BmLoanSectionTitle("Readiness context")
                    BmLoanEligibilityCard(
                        loan = loan,
                        eligibility = eligibility,
                        isLoading = eligibilityLoading
                    )

                    if (!loan.notes.isNullOrBlank()) {
                        BmLoanSectionTitle("Field officer notes")
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        ) {
                            Text(
                                loan.notes,
                                modifier = Modifier.padding(14.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    if (status == "applied" || status == "approved") {
                        BmLoanSectionTitle(
                            if (status == "approved") "Disbursement details" else "Manager decision"
                        )

                        if (status == "approved" && isMonthly) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Default.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "This employment loan uses a monthly schedule. Select the customer salary due day from 28 to 31; the server remains responsible for generating exact installment dates.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = salaryDueDayText,
                                onValueChange = { value: String ->
                                    salaryDueDayText = value.filter(Char::isDigit).take(2)
                                    localValidation = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Salary due day (28–31)") },
                                supportingText = { Text("Required before disbursing a monthly employment loan") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next
                                )
                            )
                        }

                        OutlinedTextField(
                            value = notes,
                            onValueChange = {
                                notes = it.take(5000)
                                localValidation = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp),
                            label = {
                                Text(
                                    when (status) {
                                        "applied" -> "Decision notes"
                                        else -> "Disbursement notes"
                                    }
                                )
                            },
                            supportingText = {
                                Text(
                                    if (status == "applied") {
                                        "Optional for approval; mandatory when rejecting"
                                    } else {
                                        "Optional operational note for the disbursement record"
                                    }
                                )
                            },
                            shape = RoundedCornerShape(16.dp)
                        )
                    }

                    val visibleError = localValidation ?: actionError
                    visibleError?.let {
                        BmLoanMessage(
                            text = it,
                            isError = true,
                            onDismiss = {
                                localValidation = null
                                onClearActionError()
                            }
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (status) {
                        "applied" -> {
                            OutlinedButton(
                                onClick = { requestAction(BmLoanAction.REJECT) },
                                enabled = !actionLoading,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Reject")
                            }
                            Button(
                                onClick = { requestAction(BmLoanAction.APPROVE) },
                                enabled = !actionLoading,
                                modifier = Modifier.weight(1.25f),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                if (actionLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                                    Spacer(Modifier.width(7.dp))
                                    Text("Approve")
                                }
                            }
                        }
                        "approved" -> {
                            OutlinedButton(
                                onClick = onDismiss,
                                enabled = !actionLoading,
                                modifier = Modifier.weight(0.8f),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = { requestAction(BmLoanAction.DISBURSE) },
                                enabled = !actionLoading,
                                modifier = Modifier.weight(1.3f),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                if (actionLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.Default.Payments, contentDescription = null)
                                    Spacer(Modifier.width(7.dp))
                                    Text("Disburse")
                                }
                            }
                        }
                        else -> {
                            Button(
                                onClick = onDismiss,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text("Close")
                            }
                        }
                    }
                }
            }
        }
    }

    confirmation?.let { action: BmLoanAction ->
        BmLoanConfirmationDialog(
            action = action,
            loan = loan,
            onDismiss = { confirmation = null },
            onConfirm = {
                confirmation = null
                when (action) {
                    BmLoanAction.APPROVE -> onApprove(notes)
                    BmLoanAction.REJECT -> onReject(notes)
                    BmLoanAction.DISBURSE -> onDisburse(notes, salaryDueDayText.toIntOrNull())
                }
            }
        )
    }
}


private fun CustomerDto.withOnboardingFinancials(onboarding: CustomerOnboardingDto): CustomerDto {
    val business = onboarding.business
    val onboardingCustomer = onboarding.customer
    return copy(
        fullName = fullName ?: onboardingCustomer?.fullName ?: onboarding.fullName ?: onboarding.customerName,
        phone = phone ?: onboardingCustomer?.phone ?: onboarding.phone,
        businessName = businessName ?: business?.businessName ?: onboarding.businessName,
        businessType = businessType ?: business?.businessType ?: onboarding.businessType,
        monthlyRevenueEstimate = monthlyRevenueEstimate
            ?: business?.monthlyRevenueEstimate
            ?: onboarding.monthlyRevenueEstimate,
        currentTakeawayAmount = currentTakeawayAmount
            ?: business?.currentTakeawayAmount
            ?: onboarding.currentTakeawayAmount,
        businessAgeMonths = businessAgeMonths
            ?: business?.businessAgeMonths
            ?: onboarding.businessAgeMonths,
        identityDocumentType = identityDocumentType
            ?: onboardingCustomer?.identityDocumentType
            ?: onboarding.identityDocumentType,
        identityDocumentNumber = identityDocumentNumber
            ?: onboardingCustomer?.identityDocumentNumber
            ?: onboarding.identityDocumentNumber
    )
}

@Composable
private fun BmLoanCustomerCard(
    loan: LoanDto,
    isLoading: Boolean,
    errorMessage: String?
) {
    val customer = loan.customer
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(loan.displayCustomer(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        customer?.phone ?: "Phone not returned with this loan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))

            if (isLoading) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(4) {
                        SkeletonBox(
                            modifier = Modifier.fillMaxWidth().height(18.dp),
                            shape = RoundedCornerShape(8.dp)
                        )
                    }
                }
            } else {
                val isEmployment = customer?.businessType.equals("employment", true)
                BmLoanDetailRow("Business / workplace", customer?.displayBusiness() ?: "Not captured")
                BmLoanDetailRow("Business type", customer?.businessType.bmReadableValue())

                val income = if (isEmployment) {
                    customer?.currentTakeawayAmount
                } else {
                    customer?.monthlyRevenueEstimate
                }
                BmLoanDetailRow(
                    if (isEmployment) "Take-home amount" else "Monthly revenue",
                    income?.let(::bmTzs) ?: "Not captured"
                )

                if (!isEmployment) {
                    BmLoanDetailRow(
                        "Business age",
                        customer?.businessAgeMonths?.let { "$it months" } ?: "Not captured"
                    )
                }

                BmLoanDetailRow(
                    "Identity",
                    listOfNotNull(customer?.identityDocumentType, customer?.identityDocumentNumber)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                        .ifBlank { "Not captured" }
                )
            }

            errorMessage?.let { message ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = message,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun BmLoanApplicationCard(loan: LoanDto) {
    val principal = loan.principalAmount ?: 0.0
    val interest = loan.interestAmount ?: 0.0
    val interestRate = if (principal > 0.0) (interest / principal) * 100.0 else null
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BmLoanAmountColumn("Principal", bmTzs(loan.principalAmount), Modifier.weight(1f))
                BmLoanAmountColumn(
                    "Interest${interestRate?.let { " (${bmLoanPercent(it)})" }.orEmpty()}",
                    bmTzs(loan.interestAmount),
                    Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BmLoanAmountColumn("Total payable", bmTzs(loan.resolvedTotal()), Modifier.weight(1f))
                BmLoanAmountColumn("Term", "${loan.termDays ?: "-"} days", Modifier.weight(1f))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
            BmLoanDetailRow("Repayment cycle", loan.repaymentCycle.bmLoanCycleLabel())
            BmLoanDetailRow("Applied", loan.appliedAt.bmLoanDate())
            loan.approvedAt?.let { BmLoanDetailRow("Approved", it.bmLoanDate()) }
            loan.disbursedAt?.let { BmLoanDetailRow("Disbursed", it.bmLoanDate()) }
        }
    }
}

@Composable
private fun BmLoanEligibilityCard(
    loan: LoanDto,
    eligibility: LoanEligibilityDto?,
    isLoading: Boolean
) {
    when {
        isLoading -> SkeletonBox(
            modifier = Modifier.fillMaxWidth().height(96.dp),
            shape = RoundedCornerShape(16.dp)
        )
        eligibility != null -> {
            val warning = eligibility.needsManagerReview()
            val blocked = eligibility.isBlocked()
            val container = when {
                blocked -> MaterialTheme.colorScheme.errorContainer
                warning -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
                else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
            }
            val content = when {
                blocked -> MaterialTheme.colorScheme.onErrorContainer
                else -> MaterialTheme.colorScheme.onPrimaryContainer
            }
            Surface(shape = RoundedCornerShape(16.dp), color = container) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (blocked || warning) Icons.Default.WarningAmber else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                when {
                                    blocked -> "Eligibility warning"
                                    warning -> "Manager review required"
                                    else -> "Ready for loan review"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = content
                            )
                            Text(
                                "Profile completeness: ${eligibility.profileCompletenessPercent?.let { bmLoanPercent(it) } ?: "Not available"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = content
                            )
                        }
                    }
                    eligibility.blockReason?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = content)
                    }
                    if (eligibility.missingItems.isNotEmpty()) {
                        Text(
                            "Missing: ${eligibility.missingItems.joinToString()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = content
                        )
                    }
                    Text(
                        "The server is the source of truth. Review this context together with the application and customer evidence.",
                        style = MaterialTheme.typography.labelSmall,
                        color = content.copy(alpha = 0.82f)
                    )
                }
            }
        }
        else -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(9.dp))
                    Column {
                        Text(
                            loan.customer?.profileCompletenessPercent?.let {
                                "Profile completeness: ${bmLoanPercent(it)}"
                            } ?: "Eligibility context was not returned",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "This does not replace server validation. Refresh or review the customer record when additional context is required.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BmLoanConfirmationDialog(
    action: BmLoanAction,
    loan: LoanDto,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val destructive = action == BmLoanAction.REJECT
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                when (action) {
                    BmLoanAction.APPROVE -> Icons.Default.CheckCircle
                    BmLoanAction.REJECT -> Icons.Default.WarningAmber
                    BmLoanAction.DISBURSE -> Icons.Default.Payments
                },
                contentDescription = null,
                tint = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                when (action) {
                    BmLoanAction.APPROVE -> "Approve this loan?"
                    BmLoanAction.REJECT -> "Reject this loan?"
                    BmLoanAction.DISBURSE -> "Confirm disbursement?"
                }
            )
        },
        text = {
            Text(
                when (action) {
                    BmLoanAction.APPROVE -> "Loan #${loan.id ?: "-"} for ${loan.displayCustomer()} will move to the approved queue."
                    BmLoanAction.REJECT -> "Loan #${loan.id ?: "-"} will be rejected using the reason entered in the review form."
                    BmLoanAction.DISBURSE -> "Confirm that ${bmTzs(loan.principalAmount)} is ready to be disbursed to ${loan.displayCustomer()}. The backend will create the authoritative repayment schedule."
                }
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (destructive) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(
                    when (action) {
                        BmLoanAction.APPROVE -> "Approve"
                        BmLoanAction.REJECT -> "Reject"
                        BmLoanAction.DISBURSE -> "Disburse"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun BmLoanApprovalSkeleton() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(4) {
            SkeletonBox(
                modifier = Modifier.fillMaxWidth().height(124.dp),
                shape = RoundedCornerShape(16.dp)
            )
        }
    }
}

@Composable
private fun BmLoanLoadError(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(12.dp))
        Text("Loan approvals could not load", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            message,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(16.dp)) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Retry")
        }
    }
}

@Composable
private fun BmLoanEmptyState(
    selectedTab: String,
    hasSearch: Boolean,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(76.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (selectedTab == "approved") Icons.Default.Payments else Icons.Default.AccountBalanceWallet,
                    contentDescription = null,
                    modifier = Modifier.size(38.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (hasSearch) "No matching branch loans" else when (selectedTab) {
                "applied" -> "No loans awaiting review"
                "approved" -> "No loans awaiting disbursement"
                else -> "No completed loan decisions"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            if (hasSearch) "Clear the search or change the review tab." else "The queue will update when the server records a new loan state.",
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!hasSearch) {
            OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Refresh")
            }
        }
    }
}

@Composable
private fun BmLoanMessage(
    text: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Dismiss message")
            }
        }
    }
}

@Composable
private fun BmLoanSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun BmLoanDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            label,
            modifier = Modifier.weight(0.42f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            modifier = Modifier.weight(0.58f),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun BmLoanAmountColumn(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BmLoanStatusBadge(status: String, color: Color) {
    Surface(color = color.copy(alpha = 0.12f), shape = RoundedCornerShape(12.dp)) {
        Text(
            status.bmLoanStatusLabel(),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = color
        )
    }
}

@Composable
private fun bmLoanStatusColor(status: String): Color {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    return when (status) {
        "approved", "active", "closed" -> if (dark) DarkSuccess else LightSuccess
        "applied", "disbursed" -> if (dark) DarkInfo else LightInfo
        "rejected", "defaulted" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
}

private fun String.bmLoanTabLabel(): String = when (this) {
    "applied" -> "Pending"
    "approved" -> "Approved"
    else -> "History"
}

private fun String.bmLoanStatusLabel(): String = when (lowercase()) {
    "applied" -> "Applied"
    "approved" -> "Approved"
    "rejected" -> "Rejected"
    "disbursed" -> "Disbursed"
    "active" -> "Active"
    "closed" -> "Closed"
    "defaulted" -> "Defaulted"
    else -> replace('_', ' ').replaceFirstChar { it.titlecase() }
}

private fun String?.bmLoanCycleLabel(): String = when (this?.lowercase()) {
    "weekly" -> "Weekly"
    "monthly" -> "Monthly"
    "daily" -> "Daily"
    else -> "Cycle not set"
}

private fun String?.bmReadableValue(): String = this
    ?.replace('_', ' ')
    ?.replaceFirstChar { it.titlecase() }
    ?: "Not returned"

private fun String?.bmLoanDate(): String = this?.take(10) ?: "Not available"

private fun bmLoanPercent(value: Double): String = if (value % 1.0 == 0.0) {
    "${value.toInt()}%"
} else {
    "${String.format(Locale.US, "%.1f", value)}%"
}

private fun bmTzs(value: Double?): String =
    "TZS ${NumberFormat.getNumberInstance(Locale.US).format(value ?: 0.0)}"

private fun bmLoanApiError(code: Int, raw: String?): String {
    val parsed = raw?.takeIf { it.isNotBlank() }?.let { body ->
        runCatching {
            val root = JsonParser.parseString(body).asJsonObject
            root.get("message")?.asString?.takeIf { it.isNotBlank() }
                ?: root.getAsJsonObject("errors")
                    ?.entrySet()
                    ?.firstOrNull()
                    ?.value
                    ?.asJsonArray
                    ?.firstOrNull()
                    ?.asString
        }.getOrNull()
    }

    return parsed ?: when (code) {
        401 -> "Session expired. Sign in again."
        403 -> "Your account cannot perform this branch loan action."
        404 -> "This loan was not found. Refresh the branch queue."
        409 -> "The loan state changed on the server. Refresh before trying again."
        422 -> "The server rejected the loan action. Review the notes and schedule details."
        429 -> "Too many requests. Wait briefly and retry."
        else -> "Loan action failed. Server returned $code."
    }
}
