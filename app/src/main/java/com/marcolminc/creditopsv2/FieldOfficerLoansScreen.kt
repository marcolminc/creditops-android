package com.marcolminc.creditopsv2

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.google.gson.JsonParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID
import kotlin.math.round

private val loanStatuses = listOf("all", "applied", "approved", "active", "defaulted", "closed", "rejected")
private val activeLoanStatuses = setOf("active", "disbursed")
private val livePrincipalStatuses = setOf("active", "disbursed", "defaulted")

@Composable
fun FieldOfficerLoansScreen(
    initialCustomer: CustomerItemData? = null,
    onInitialCustomerHandled: () -> Unit = {},
    externalRefreshKey: Int = 0,
    loans: List<LoanDto> = emptyList(),
    onLoansChanged: (List<LoanDto>) -> Unit = {},
    isInitiallyLoaded: Boolean = false,
    onLoaded: () -> Unit = {},
    searchVisible: Boolean = false
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    var isLoading by remember { mutableStateOf(!isInitiallyLoaded && loans.isEmpty()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedStatus by rememberSaveable { mutableStateOf("all") }
    var refreshKey by remember { mutableIntStateOf(0) }
    var showApplicationModal by remember { mutableStateOf(false) }
    var applicationCustomer by remember { mutableStateOf<CustomerItemData?>(null) }
    var rejectedLoanToAmend by remember { mutableStateOf<LoanDto?>(null) }

    LaunchedEffect(searchVisible) {
        if (!searchVisible) searchQuery = ""
    }

    LaunchedEffect(initialCustomer?.id) {
        if (initialCustomer?.id != null) {
            applicationCustomer = initialCustomer
            showApplicationModal = true
            onInitialCustomerHandled()
        }
    }

    LaunchedEffect(refreshKey, externalRefreshKey) {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            onLoansChanged(emptyList())
            errorMessage = "Session expired. Sign in again to load loans."
            isLoading = false
            return@LaunchedEffect
        }

        isLoading = loans.isEmpty() && !isInitiallyLoaded
        errorMessage = null
        try {
            val response = NetworkClient.api.loans(
                authorization = auth,
                perPage = 50,
                page = 1
            )
            if (response.isSuccessful) {
                onLoansChanged(parseLoansPayload(response.body()))
                onLoaded()
            } else {
                errorMessage = loanApiError(response.code(), response.errorBody()?.string())
            }
        } catch (_: Exception) {
            errorMessage = "Loans could not load. Check your connection and try again."
        } finally {
            isLoading = false
        }
    }

    val filteredLoans = remember(loans, searchQuery, selectedStatus) {
        loans.filter { loan ->
            val normalizedStatus = loan.status?.lowercase().orEmpty()
            val matchesStatus = when (selectedStatus) {
                "all" -> true
                "active" -> normalizedStatus in activeLoanStatuses
                else -> normalizedStatus == selectedStatus
            }
            val query = searchQuery.trim()
            val matchesQuery = query.isBlank() ||
                loan.displayCustomer().contains(query, ignoreCase = true) ||
                loan.id?.toString()?.contains(query) == true ||
                loan.status.orEmpty().contains(query, ignoreCase = true)
            matchesStatus && matchesQuery
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .blur(if (showApplicationModal) 6.dp else 0.dp)
        ) {
            if (isLoading && loans.isEmpty()) {
                LoanPageSkeleton()
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LoanPortfolioSummary(loans = loans)

                    if (searchVisible) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            label = { Text("Search customer or loan") }
                        )
                    }

                    LoanStatusTabs(
                        selectedStatus = selectedStatus,
                        onStatusSelected = { selectedStatus = it }
                    )

                    when {
                        errorMessage != null && loans.isEmpty() -> LoanErrorState(
                            message = errorMessage.orEmpty(),
                            onRetry = { refreshKey++ }
                        )
                        filteredLoans.isEmpty() -> LoanEmptyState(
                            hasAnyLoans = loans.isNotEmpty(),
                            onApply = {
                                applicationCustomer = null
                                rejectedLoanToAmend = null
                                showApplicationModal = true
                            }
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            errorMessage?.let { message ->
                                item { InlineLoanMessage(message, isError = true) }
                            }
                            items(filteredLoans, key = { it.id ?: it.clientUuid ?: it.hashCode() }) { loan ->
                                FieldOfficerLoanCard(
                                    loan = loan,
                                    onAmendRejected = {
                                        applicationCustomer = null
                                        rejectedLoanToAmend = loan
                                        showApplicationModal = true
                                    }
                                )
                            }
                            item { Spacer(modifier = Modifier.height(88.dp)) }
                        }
                    }
                }

                if (errorMessage == null && loans.isNotEmpty()) {
                    FloatingActionButton(
                        onClick = {
                            applicationCustomer = null
                            rejectedLoanToAmend = null
                            showApplicationModal = true
                        },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(22.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Apply for loan")
                    }
                }
            }
        }

        if (showApplicationModal) {
            LoanApplicationModal(
                initialCustomer = applicationCustomer,
                rejectedLoan = rejectedLoanToAmend,
                onDismiss = {
                    showApplicationModal = false
                    applicationCustomer = null
                    rejectedLoanToAmend = null
                },
                onSubmitted = {
                    showApplicationModal = false
                    applicationCustomer = null
                    rejectedLoanToAmend = null
                    selectedStatus = "applied"
                    refreshKey++
                }
            )
        }
    }
}

@Composable
private fun LoanStatusTabs(
    selectedStatus: String,
    onStatusSelected: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        loanStatuses.forEach { status ->
            val selected = selectedStatus == status
            Column(
                modifier = Modifier
                    .clickable { onStatusSelected(status) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = status.loanStatusLabel(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(7.dp))
                Box(
                    modifier = Modifier
                        .width(30.dp)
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
private fun LoanPageSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SkeletonBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(154.dp),
            shape = RoundedCornerShape(18.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            repeat(4) {
                SkeletonBox(
                    modifier = Modifier
                        .width(58.dp)
                        .height(28.dp),
                    shape = RoundedCornerShape(8.dp)
                )
            }
        }
        LoanListSkeleton()
    }
}

@Composable
private fun LoanPortfolioSummary(loans: List<LoanDto>) {
    val pending = loans.count { it.status.equals("applied", true) }
    val liveLoans = loans.filter { loan ->
        loan.status?.lowercase()?.let(livePrincipalStatuses::contains) == true
    }
    val principal = liveLoans.sumOf { it.principalAmount ?: 0.0 }

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(46.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("My loan portfolio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "Applications and active customer loans",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LoanSummaryMetric("Applications", pending.toString(), Modifier.weight(1f))
                LoanSummaryMetric("Live loans", liveLoans.size.toString(), Modifier.weight(1f))
                LoanSummaryMetric("Principal", compactTzs(principal), Modifier.weight(1.35f))
            }
        }
    }
}

@Composable
private fun LoanSummaryMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FieldOfficerLoanCard(
    loan: LoanDto,
    onAmendRejected: () -> Unit
) {
    val status = loan.status?.lowercase() ?: "unknown"
    val statusColor = loanStatusColor(status)
    var showRejectionDetails by rememberSaveable(loan.id) { mutableStateOf(false) }
    val cardInteractionSource = remember(loan.id) { MutableInteractionSource() }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .then(
                if (status == "rejected") {
                    Modifier.clickable(
                        interactionSource = cardInteractionSource,
                        indication = null
                    ) {
                        showRejectionDetails = !showRejectionDetails
                    }
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = CircleShape,
                    color = statusColor.copy(alpha = 0.1f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = statusColor)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        loan.displayCustomer(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "Loan #${loan.id ?: "-"} • ${loan.repaymentCycle.loanCycleLabel()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LoanStatusBadge(status, statusColor)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LoanAmountColumn("Principal", tzs(loan.principalAmount), Modifier.weight(1f))
                LoanAmountColumn("Interest", tzs(loan.interestAmount), Modifier.weight(1f))
                LoanAmountColumn(
                    if (status in setOf("active", "disbursed", "defaulted")) "Outstanding" else "Total",
                    tzs(loan.outstandingBalance ?: loan.resolvedTotal()),
                    Modifier.weight(1f)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "${loan.termDays ?: "-"} days • Applied ${loan.appliedAt.displayLoanDate()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (status == "rejected" && showRejectionDetails) {
                RejectedLoanAction(
                    reason = loan.resolvedRejectionReason(),
                    onAmend = onAmendRejected
                )
            }
        }
    }
}

@Composable
private fun RejectedLoanAction(
    reason: String,
    onAmend: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.48f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "Branch rejection reason",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.86f)
            )
            OutlinedButton(
                onClick = onAmend,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Amend & reapply", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LoanAmountColumn(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LoanStatusBadge(status: String, color: Color) {
    Surface(color = color.copy(alpha = 0.12f), shape = RoundedCornerShape(12.dp)) {
        Text(
            status.loanStatusLabel(),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = color
        )
    }
}

@Composable
private fun LoanListSkeleton() {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(4) {
            SkeletonBox(modifier = Modifier.fillMaxWidth().height(116.dp))
        }
    }
}

@Composable
private fun LoanErrorState(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.ErrorOutline, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.error)
        Spacer(modifier = Modifier.height(12.dp))
        Text("Loans could not load", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            message,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = onRetry) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Retry")
        }
    }
}

@Composable
private fun LoanEmptyState(hasAnyLoans: Boolean, onApply: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(54.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            if (hasAnyLoans) "No matching loans" else "No loan applications yet",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            if (hasAnyLoans) "Change the search or status filter." else "Run the customer eligibility check and submit the first application.",
            modifier = Modifier.padding(horizontal = 30.dp, vertical = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!hasAnyLoans) {
            Button(onClick = onApply, shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Apply for loan")
            }
        }
    }
}

@Composable
private fun LoanApplicationModal(
    initialCustomer: CustomerItemData?,
    rejectedLoan: LoanDto?,
    onDismiss: () -> Unit,
    onSubmitted: () -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    val scrimInteraction = remember { MutableInteractionSource() }

    var customers by remember { mutableStateOf<List<CustomerDto>>(emptyList()) }
    var customersLoading by remember { mutableStateOf(true) }
    var customerLoadError by remember { mutableStateOf<String?>(null) }
    var sourceRejectedLoan by remember(rejectedLoan?.id) { mutableStateOf(rejectedLoan) }
    var customerSearch by rememberSaveable(rejectedLoan?.id) { mutableStateOf("") }
    var selectedCustomer by remember(rejectedLoan?.id, initialCustomer?.id) {
        mutableStateOf(
            initialCustomer?.toCustomerDto()
                ?: rejectedLoan?.customer
                ?: rejectedLoan?.customerId?.let { customerId ->
                    CustomerDto(
                        id = customerId,
                        name = rejectedLoan.customerName
                    )
                }
        )
    }
    var eligibility by remember { mutableStateOf<LoanEligibilityDto?>(null) }
    var eligibilityLoading by remember { mutableStateOf(false) }
    var eligibilityError by remember { mutableStateOf<String?>(null) }

    var principal by rememberSaveable(rejectedLoan?.id) {
        mutableStateOf(rejectedLoan?.principalAmount.loanAmountInputValue())
    }
    var interestRate by rememberSaveable(rejectedLoan?.id) {
        mutableStateOf(rejectedLoan.loanInterestRateInputValue())
    }
    var termDays by rememberSaveable(rejectedLoan?.id) {
        mutableStateOf(rejectedLoan?.termDays?.toString() ?: "90")
    }
    var notes by rememberSaveable(rejectedLoan?.id) { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(rejectedLoan?.id) {
        val loanId = rejectedLoan?.id ?: return@LaunchedEffect
        val auth = sessionManager.getAuthHeader() ?: return@LaunchedEffect
        try {
            val response = NetworkClient.api.loan(auth, loanId)
            if (response.isSuccessful) {
                sourceRejectedLoan = response.body()?.data ?: rejectedLoan
            }
        } catch (_: Exception) {
            // The list payload remains usable when the detail request is unavailable.
        }
    }

    suspend fun checkEligibility(customer: CustomerDto) {
        val customerId = customer.id ?: return
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            eligibilityError = "Session expired. Sign in again."
            return
        }
        eligibility = null
        eligibilityError = null
        eligibilityLoading = true
        try {
            val response = NetworkClient.api.customerLoanEligibility(auth, customerId)
            if (response.isSuccessful) {
                eligibility = response.body()?.data
                if (eligibility == null) {
                    eligibilityError = "Eligibility response was empty. Refresh and try again."
                }
            } else {
                eligibilityError = loanApiError(response.code(), response.errorBody()?.string())
            }
        } catch (_: Exception) {
            eligibilityError = "Eligibility check failed. Check your connection and try again."
        } finally {
            eligibilityLoading = false
        }
    }

    LaunchedEffect(customerSearch) {
        delay(300)
        customersLoading = true
        customerLoadError = null

        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            customers = emptyList()
            customersLoading = false
            customerLoadError = "Session expired. Sign in again."
            return@LaunchedEffect
        }

        try {
            val response = NetworkClient.api.customers(
                authorization = auth,
                perPage = 50,
                page = 1,
                search = customerSearch.trim().takeIf { it.isNotBlank() },
                status = "active"
            )
            if (response.isSuccessful) {
                customers = parseCustomersPayload(response.body()).filter { customer ->
                    customer.id != null && customer.status?.lowercase() !in setOf("disabled", "inactive")
                }
            } else {
                customers = emptyList()
                customerLoadError = loanApiError(response.code(), response.errorBody()?.string())
            }
        } catch (_: Exception) {
            customers = emptyList()
            customerLoadError = "Customers could not load. Check your connection."
        } finally {
            customersLoading = false
        }
    }

    LaunchedEffect(customers, selectedCustomer?.id) {
        val selectedId = selectedCustomer?.id ?: return@LaunchedEffect
        customers.firstOrNull { it.id == selectedId }?.let { fullCustomer ->
            if (selectedCustomer != fullCustomer) selectedCustomer = fullCustomer
        }
    }

    LaunchedEffect(selectedCustomer?.id) {
        selectedCustomer?.let { checkEligibility(it) }
    }

    val filteredCustomers = remember(customers, customerSearch) {
        val query = customerSearch.trim()
        if (query.isBlank()) customers else customers.filter { customer ->
            customer.displayName().contains(query, true) ||
                customer.phone.orEmpty().contains(query, true) ||
                customer.displayBusiness().contains(query, true)
        }
    }

    val repaymentCycle = recommendedCycle(selectedCustomer?.businessType ?: eligibility?.businessType)
    val principalValue = principal.cleanAmountOrNull()
    val interestRateValue = interestRate.cleanAmountOrNull()
    val calculatedInterestAmount = if (
        principalValue != null &&
        interestRateValue != null &&
        interestRateValue in 0.0..100.0
    ) {
        round(principalValue * interestRateValue) / 100.0
    } else {
        null
    }
    val termValue = termDays.toIntOrNull()
    val eligibilityAllowsSubmit = eligibility != null && eligibility?.isBlocked() == false
    val canSubmit = selectedCustomer?.id != null &&
        eligibilityAllowsSubmit &&
        principalValue != null && principalValue > 0.0 &&
        interestRate.isNotBlank() && interestRateValue != null && interestRateValue in 0.0..100.0 &&
        calculatedInterestAmount != null &&
        termValue != null && termValue in 1..3650 &&
        !submitting

    fun submitApplication() {
        if (!canSubmit) return
        val customerId = selectedCustomer?.id ?: return
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            submitError = "Session expired. Sign in again."
            return
        }
        submitting = true
        submitError = null
        scope.launch {
            try {
                val response = NetworkClient.api.createLoan(
                    authorization = auth,
                    request = LoanApplicationRequest(
                        clientUuid = UUID.randomUUID().toString(),
                        customerId = customerId,
                        principalAmount = principalValue ?: 0.0,
                        interestAmount = calculatedInterestAmount,
                        repaymentCycle = repaymentCycle,
                        termDays = termValue ?: 90,
                        notes = buildLoanApplicationNotes(
                            rejectedLoan = sourceRejectedLoan,
                            amendmentNotes = notes
                        )
                    )
                )
                if (response.isSuccessful) {
                    val confirmation = if (rejectedLoan != null) {
                        "Amended loan application resubmitted for branch review."
                    } else {
                        "Loan application submitted for branch review."
                    }
                    Toast.makeText(context, confirmation, Toast.LENGTH_LONG).show()
                    onSubmitted()
                } else {
                    submitError = loanApiError(response.code(), response.errorBody()?.string())
                }
            } catch (_: Exception) {
                submitError = "Loan application could not be submitted. Check your connection and try again."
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
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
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
                            if (rejectedLoan == null) "New loan application" else "Amend rejected loan",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            if (rejectedLoan == null) {
                                "Eligibility is checked by the server before submission."
                            } else {
                                "Update the rejected terms and submit a new application for branch review."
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
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (rejectedLoan != null) {
                        item {
                            ReapplicationContextCard(sourceRejectedLoan ?: rejectedLoan)
                        }
                    }

                    if (selectedCustomer == null) {
                        item {
                            OutlinedTextField(
                                value = customerSearch,
                                onValueChange = { customerSearch = it },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                label = { Text("Choose active customer") },
                                shape = RoundedCornerShape(16.dp)
                            )
                        }

                        when {
                            customersLoading -> item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    repeat(3) {
                                        SkeletonBox(
                                            modifier = Modifier.fillMaxWidth().height(70.dp),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                    }
                                }
                            }
                            customerLoadError != null -> item {
                                InlineLoanMessage(customerLoadError.orEmpty(), isError = true)
                            }
                            filteredCustomers.isEmpty() -> item {
                                InlineLoanMessage("No active customer matches this search.", isError = false)
                            }
                            else -> items(filteredCustomers.take(30), key = { it.id ?: it.hashCode() }) { customer ->
                                CustomerSelectionRow(customer = customer, onClick = { selectedCustomer = customer })
                            }
                        }
                    } else {
                        item {
                            SelectedLoanCustomerCard(
                                customer = selectedCustomer!!,
                                onChange = if (rejectedLoan == null) {
                                    {
                                        selectedCustomer = null
                                        eligibility = null
                                        eligibilityError = null
                                    }
                                } else {
                                    null
                                }
                            )
                        }

                        item {
                            when {
                                eligibilityLoading -> EligibilityLoadingCard()
                                eligibilityError != null -> EligibilityResultCard(
                                    title = "Eligibility check failed",
                                    message = eligibilityError.orEmpty(),
                                    color = MaterialTheme.colorScheme.error,
                                    icon = Icons.Default.ErrorOutline,
                                    actionLabel = "Retry",
                                    onAction = { selectedCustomer?.let { scope.launch { checkEligibility(it) } } }
                                )
                                eligibility?.isBlocked() == true -> EligibilityResultCard(
                                    title = "Application blocked",
                                    message = buildEligibilityMessage(eligibility!!),
                                    color = MaterialTheme.colorScheme.error,
                                    icon = Icons.Default.WarningAmber
                                )
                                eligibility?.needsManagerReview() == true -> EligibilityResultCard(
                                    title = "Manager review required",
                                    message = "Profile ${eligibility?.profileCompletenessPercent?.toInt() ?: "-"}% complete. The application may proceed but requires manager attention.",
                                    color = MaterialTheme.colorScheme.tertiary,
                                    icon = Icons.Default.Info
                                )
                                eligibility != null -> EligibilityResultCard(
                                    title = "Eligible to apply",
                                    message = "Profile ${eligibility?.profileCompletenessPercent?.toInt() ?: "-"}% complete and ready for loan review.",
                                    color = MaterialTheme.colorScheme.primary,
                                    icon = Icons.Default.CheckCircle
                                )
                            }
                        }

                        item {
                            ModernInput(
                                value = principal,
                                onValueChange = { principal = it.amountInput() },
                                placeholder = "e.g. 500000",
                                label = "PRINCIPAL AMOUNT (TZS)",
                                keyboardType = KeyboardType.Decimal,
                                imeAction = ImeAction.Next
                            )
                        }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ModernInput(
                                    value = interestRate,
                                    onValueChange = { interestRate = it.percentageInput() },
                                    placeholder = "e.g. 10",
                                    label = "INTEREST RATE (%)",
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                )
                                Text(
                                    text = calculatedInterestAmount?.let { "Calculated API interest amount: ${tzs(it)}" }
                                        ?: "Required. Enter a rate from 0% to 100%.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (interestRate.isNotBlank() && calculatedInterestAmount == null) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        item {
                            ModernInput(
                                value = termDays,
                                onValueChange = { termDays = it.filter(Char::isDigit).take(4) },
                                placeholder = "e.g. 90",
                                label = "LOAN TERM (DAYS)",
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            )
                        }

                        item {
                            RepaymentScheduleNotice(repaymentCycle = repaymentCycle)
                        }

                        item {
                            OutlinedTextField(
                                value = notes,
                                onValueChange = { notes = it.take(5000) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
                                label = { Text(if (rejectedLoan == null) "Application notes" else "Amendment notes") },
                                placeholder = {
                                    Text(
                                        if (rejectedLoan == null) {
                                            "Repayment capacity, business context, or review notes"
                                        } else {
                                            "Describe how the rejected terms were corrected"
                                        }
                                    )
                                },
                                shape = RoundedCornerShape(16.dp),
                                minLines = 3,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
                            )
                        }

                        submitError?.let { message ->
                            item { InlineLoanMessage(message, isError = true) }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedCustomer != null && calculatedInterestAmount != null) {
                        Text(
                            text = "Interest ${interestRateValue?.let { formatLoanPercent(it) }} • Total ${tzs((principalValue ?: 0.0) + calculatedInterestAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { submitApplication() },
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        if (submitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Text(
                            when {
                                submitting -> "Submitting"
                                rejectedLoan != null -> "Resubmit amended application"
                                else -> "Submit loan application"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReapplicationContextCard(loan: LoanDto) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.46f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                "Amending rejected loan #${loan.id ?: "-"}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                loan.resolvedRejectionReason(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.86f)
            )
            Text(
                "The rejected record remains unchanged. Submission creates a fresh application for the Branch Manager.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun RepaymentScheduleNotice(repaymentCycle: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${repaymentCycle.loanCycleLabel()} repayment schedule",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = if (repaymentCycle == "monthly") {
                        "Employment customers use a monthly repayment cycle. Exact installment dates are generated and controlled by the server."
                    } else {
                        "Small and medium business customers use a weekly repayment cycle. Exact installment dates are generated and controlled by the server."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                )
            }
        }
    }
}

@Composable
private fun CustomerSelectionRow(customer: CustomerDto, onClick: () -> Unit) {
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(modifier = Modifier.size(42.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(customer.displayName(), fontWeight = FontWeight.Bold)
                Text(
                    "${customer.phone ?: "No phone"} • ${customer.displayBusiness()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SelectedLoanCustomerCard(customer: CustomerDto, onChange: (() -> Unit)?) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Row(modifier = Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(customer.displayName(), fontWeight = FontWeight.ExtraBold)
                Text(
                    "${customer.phone ?: "No phone"} • ${customer.displayBusiness()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onChange != null) {
                TextButton(onClick = onChange) { Text("Change") }
            }
        }
    }
}

@Composable
private fun EligibilityLoadingCard() {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)) {
        Row(modifier = Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Text("Checking profile completeness and loan readiness…")
        }
    }
}

@Composable
private fun EligibilityResultCard(
    title: String,
    message: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = color.copy(alpha = 0.1f)) {
        Row(modifier = Modifier.padding(15.dp), verticalAlignment = Alignment.Top) {
            Icon(icon, contentDescription = null, tint = color)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.ExtraBold, color = color)
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (actionLabel != null && onAction != null) {
                    TextButton(onClick = onAction) { Text(actionLabel) }
                }
            }
        }
    }
}

@Composable
private fun InlineLoanMessage(message: String, isError: Boolean) {
    val color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = color.copy(alpha = 0.08f)) {
        Text(message, modifier = Modifier.padding(13.dp), style = MaterialTheme.typography.bodySmall, color = color)
    }
}

private fun CustomerItemData.toCustomerDto(): CustomerDto = CustomerDto(
    id = id,
    name = name,
    phone = phone,
    businessName = business,
    businessType = businessType,
    status = status,
    identityDocumentType = identityDocumentType,
    identityDocumentNumber = identityDocumentNumber,
    profileCompletenessPercent = profileCompletenessPercent
)

private fun LoanDto.resolvedRejectionReason(): String =
    rejectionReason?.takeIf { it.isNotBlank() }
        ?: notes?.takeIf { it.isNotBlank() }
        ?: "No rejection reason was returned by the server. Contact the Branch Manager before reapplying."

private fun Double?.loanAmountInputValue(): String = when {
    this == null -> ""
    this % 1.0 == 0.0 -> toLong().toString()
    else -> String.format(Locale.US, "%.2f", this).trimEnd('0').trimEnd('.')
}

private fun LoanDto?.loanInterestRateInputValue(): String {
    val loan = this ?: return ""
    val principal = loan.principalAmount ?: return ""
    val interest = loan.interestAmount ?: return ""
    if (principal <= 0.0) return ""
    return ((interest / principal) * 100.0).loanAmountInputValue()
}

private fun buildLoanApplicationNotes(
    rejectedLoan: LoanDto?,
    amendmentNotes: String
): String? {
    val cleanNotes = amendmentNotes.trim()
    if (rejectedLoan == null) return cleanNotes.takeIf { it.isNotBlank() }

    return buildString {
        append("Reapplication of rejected loan #")
        append(rejectedLoan.id ?: "-")
        append(".\nPrevious branch reason: ")
        append(rejectedLoan.resolvedRejectionReason())
        if (cleanNotes.isNotBlank()) {
            append("\nFO amendment notes: ")
            append(cleanNotes)
        }
    }.take(5000)
}

private fun recommendedCycle(businessType: String?): String =
    if (businessType.equals("employment", true) || businessType.equals("employed", true)) "monthly" else "weekly"

private fun buildEligibilityMessage(value: LoanEligibilityDto): String {
    val reason = value.blockReason?.takeIf { it.isNotBlank() } ?: "Customer profile is not ready for a loan application."
    return if (value.missingItems.isEmpty()) reason else "$reason Missing: ${value.missingItems.joinToString()}."
}

private fun loanApiError(code: Int, raw: String?): String {
    val parsed = raw?.takeIf { it.isNotBlank() }?.let { body ->
        runCatching {
            val root = JsonParser.parseString(body).asJsonObject
            root.get("message")?.asString?.takeIf { it.isNotBlank() }
                ?: root.getAsJsonObject("errors")?.entrySet()?.firstOrNull()?.value?.asJsonArray?.firstOrNull()?.asString
        }.getOrNull()
    }
    return parsed ?: when (code) {
        401 -> "Session expired. Sign in again."
        403 -> "You do not have permission to perform this loan action."
        404 -> "The selected customer or loan was not found."
        422 -> "The server rejected one or more loan details. Review the form and try again."
        429 -> "Too many requests. Wait briefly and try again."
        else -> "Loan request failed. Server returned $code."
    }
}

@Composable
private fun loanStatusColor(status: String): Color {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    return when (status) {
        "approved", "active", "closed" -> if (dark) DarkSuccess else LightSuccess
        "applied", "disbursed" -> if (dark) DarkInfo else LightInfo
        "rejected", "defaulted" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
}

private fun String.loanStatusLabel(): String = when (lowercase()) {
    "all" -> "All"
    "applied" -> "Applied"
    "approved" -> "Approved"
    "rejected" -> "Rejected"
    "disbursed" -> "Disbursed"
    "active" -> "Active"
    "closed" -> "Closed"
    "defaulted" -> "Defaulted"
    else -> replace('_', ' ').replaceFirstChar { it.titlecase() }
}

private fun String?.loanCycleLabel(): String = when (this?.lowercase()) {
    "weekly" -> "Weekly"
    "monthly" -> "Monthly"
    "daily" -> "Daily"
    else -> "Cycle not set"
}

private fun String?.displayLoanDate(): String = this?.take(10) ?: "date unavailable"

private fun String.amountInput(): String {
    var decimalSeen = false
    return filter { char ->
        when {
            char.isDigit() -> true
            char == '.' && !decimalSeen -> {
                decimalSeen = true
                true
            }
            else -> false
        }
    }
}

private fun String.percentageInput(): String = amountInput().take(6)

private fun String.cleanAmountOrNull(): Double? = trim().replace(",", "").takeIf { it.isNotBlank() }?.toDoubleOrNull()

private fun formatLoanPercent(value: Double): String = if (value % 1.0 == 0.0) {
    "${value.toInt()}%"
} else {
    "${String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')}%"
}

private fun tzs(value: Double?): String = "TZS ${NumberFormat.getNumberInstance(Locale.US).format(value ?: 0.0)}"

private fun compactTzs(value: Double): String = when {
    value >= 1_000_000_000 -> "TZS ${String.format(Locale.US, "%.1fB", value / 1_000_000_000)}"
    value >= 1_000_000 -> "TZS ${String.format(Locale.US, "%.1fM", value / 1_000_000)}"
    value >= 1_000 -> "TZS ${String.format(Locale.US, "%.1fK", value / 1_000)}"
    else -> "TZS ${value.toInt()}"
}
