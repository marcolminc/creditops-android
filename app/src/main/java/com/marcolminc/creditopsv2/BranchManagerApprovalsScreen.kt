package com.marcolminc.creditopsv2

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BranchManagerApprovalsScreen() {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val loggedInUser = remember { sessionManager.getUser() }
    val scope = rememberCoroutineScope()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var approvingId by remember { mutableStateOf<Int?>(null) }
    var customersLoading by remember { mutableStateOf(true) }
    var customersError by remember { mutableStateOf<String?>(null) }
    var selectedCustomer by remember { mutableStateOf<CustomerDto?>(null) }

    val branchCustomers = remember { mutableStateListOf<CustomerDto>() }
    val submittedOnboardings = remember { mutableStateListOf<CustomerOnboardingDto>() }
    val expandedDetails = remember { mutableStateMapOf<Int, CustomerOnboardingDto>() }
    val loadingDetails = remember { mutableStateMapOf<Int, Boolean>() }
    val detailLoadErrors = remember { mutableStateMapOf<Int, String>() }

    LaunchedEffect(refreshKey) {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            isLoading = false
            errorMessage = "Please sign in again to load branch approvals."
            submittedOnboardings.clear()
            return@LaunchedEffect
        }

        isLoading = true
        errorMessage = null
        expandedDetails.clear()
        loadingDetails.clear()
        detailLoadErrors.clear()

        try {
            val response = NetworkClient.api.customerOnboardings(
                authorization = auth,
                status = "submitted",
                perPage = 50,
                page = 1
            )
            if (response.isSuccessful) {
                submittedOnboardings.clear()
                submittedOnboardings.addAll(
                    parseOnboardingDraftsPayload(response.body())
                        .filter { it.status?.lowercase() == "submitted" }
                        .filter { visibleForBranchManager(it, loggedInUser) }
                )
            } else {
                submittedOnboardings.clear()
                errorMessage = "Submitted onboardings could not load. Server returned ${response.code()}."
                if (response.code() == 401) sessionManager.clear()
            }
        } catch (e: Exception) {
            submittedOnboardings.clear()
            errorMessage = "Submitted onboardings could not load. Check connection and retry."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(refreshKey) {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            customersLoading = false
            customersError = "Please sign in again to load branch customers."
            branchCustomers.clear()
            return@LaunchedEffect
        }

        customersLoading = true
        customersError = null
        try {
            val response = NetworkClient.api.customers(
                authorization = auth,
                perPage = 100,
                page = 1
            )
            if (response.isSuccessful) {
                branchCustomers.clear()
                branchCustomers.addAll(
                    parseCustomersPayload(response.body())
                        .filter { it.status == null || it.status.equals("active", ignoreCase = true) }
                )
            } else {
                branchCustomers.clear()
                customersError = "Active customers could not load. Server returned ${response.code()}."
                if (response.code() == 401) sessionManager.clear()
            }
        } catch (_: Exception) {
            branchCustomers.clear()
            customersError = "Active customers could not load. Check connection and retry."
        } finally {
            customersLoading = false
        }
    }

    fun loadDetail(onboarding: CustomerOnboardingDto, force: Boolean = false) {
        val id = onboarding.id ?: return
        if (!force && (expandedDetails.containsKey(id) || loadingDetails[id] == true)) return
        val auth = sessionManager.getAuthHeader() ?: run {
            detailLoadErrors[id] = "Please sign in again to load this onboarding record."
            return
        }

        scope.launch {
            loadingDetails[id] = true
            detailLoadErrors.remove(id)
            if (force) expandedDetails.remove(id)

            try {
                val response = NetworkClient.api.customerOnboarding(auth, id)
                val detail = response.body()?.data
                when {
                    response.isSuccessful && detail != null -> {
                        expandedDetails[id] = detail
                        if (BuildConfig.DEBUG) {
                            val guarantorEvidenceCount = detail.guarantors.sumOf { it.evidences.size }
                            val guarantorGpsCount = detail.guarantors.sumOf { it.gpsVerifications.size }
                            Log.d(
                                "BMApprovalDetail",
                                "onboardingId=$id http=${response.code()} customerEvidence=${detail.evidences.size} " +
                                    "guarantors=${detail.guarantors.size} guarantorEvidence=$guarantorEvidenceCount " +
                                    "customerGps=${detail.gpsVerifications.size} guarantorGps=$guarantorGpsCount"
                            )
                        }
                    }
                    response.isSuccessful -> {
                        detailLoadErrors[id] = "The server returned an empty onboarding detail response."
                        if (BuildConfig.DEBUG) {
                            Log.w("BMApprovalDetail", "onboardingId=$id http=${response.code()} empty detail payload")
                        }
                    }
                    else -> {
                        detailLoadErrors[id] = "Full onboarding details could not load. Server returned ${response.code()}."
                        if (BuildConfig.DEBUG) {
                            Log.w("BMApprovalDetail", "onboardingId=$id http=${response.code()} detail request failed")
                        }
                        if (response.code() == 401) sessionManager.clear()
                    }
                }
            } catch (e: Exception) {
                detailLoadErrors[id] = "Full onboarding details could not load. Check connection and retry."
                if (BuildConfig.DEBUG) {
                    Log.e("BMApprovalDetail", "onboardingId=$id detail request exception", e)
                }
            } finally {
                loadingDetails[id] = false
            }
        }
    }

    fun approve(onboarding: CustomerOnboardingDto, notes: String) {
        val id = onboarding.id ?: return
        val auth = sessionManager.getAuthHeader() ?: run {
            errorMessage = "Please sign in again before approval."
            return
        }
        scope.launch {
            approvingId = id
            errorMessage = null
            successMessage = null
            try {
                val response = NetworkClient.api.approveCustomerOnboarding(
                    authorization = auth,
                    onboardingId = id,
                    request = CustomerOnboardingDecisionRequest(
                        decisionNotes = notes.trim().ifBlank { null },
                        approvedCustomerStatus = "active"
                    )
                )
                if (response.isSuccessful) {
                    submittedOnboardings.removeAll { it.id == id }
                    expandedDetails.remove(id)
                    successMessage = "Customer approved and onboarded. Active account is ready for loan application."
                    refreshKey++
                } else {
                    val raw = response.errorBody()?.string().orEmpty()
                    errorMessage = approvalErrorMessage(response.code(), raw)
                    if (response.code() == 401) sessionManager.clear()
                }
            } catch (e: Exception) {
                errorMessage = "Approval failed. Check connection and retry."
            } finally {
                approvingId = null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .blur(if (selectedCustomer != null) 5.dp else 0.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Branch approvals",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = "Review submitted customer onboarding records before converting them into active customer accounts.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Onboardings") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Customers") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Loans") }
            )
        }

        errorMessage?.let { ApprovalMessage(text = it, isError = true) }
        successMessage?.let { ApprovalMessage(text = it, isError = false) }

        when (selectedTab) {
            0 -> OnboardingApprovalsTab(
                isLoading = isLoading,
                submittedOnboardings = submittedOnboardings,
                expandedDetails = expandedDetails,
                loadingDetails = loadingDetails,
                detailLoadErrors = detailLoadErrors,
                approvingId = approvingId,
                onRefresh = { refreshKey++ },
                onReview = { onboarding -> loadDetail(onboarding) },
                onRetryDetail = { onboarding -> loadDetail(onboarding, force = true) },
                onApprove = { onboarding, notes -> approve(onboarding, notes) }
            )
            1 -> BranchCustomersTab(
                isLoading = customersLoading,
                errorMessage = customersError,
                customers = branchCustomers,
                onRefresh = { refreshKey++ },
                onCustomerClick = { selectedCustomer = it }
            )
            else -> LoanApprovalsPlaceholder()
        }
    }

    selectedCustomer?.let { customer ->
        BranchCustomerDetailsDialog(
            customer = customer,
            onDismiss = { selectedCustomer = null }
        )
    }
}

@Composable
private fun BranchCustomersTab(
    isLoading: Boolean,
    errorMessage: String?,
    customers: List<CustomerDto>,
    onRefresh: () -> Unit,
    onCustomerClick: (CustomerDto) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(customers, query) {
        if (query.isBlank()) customers else customers.filter { customer ->
            customer.displayName().contains(query, ignoreCase = true) ||
                customer.phone.orEmpty().contains(query, ignoreCase = true) ||
                customer.displayBusiness().contains(query, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Search active customers") }
        )

        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            errorMessage != null -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(errorMessage, color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Retry")
                }
            }
            filtered.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (query.isBlank()) "No active customers found for this branch." else "No customers match your search.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id ?: it.hashCode() }) { customer ->
                    BranchCustomerCard(customer = customer, onClick = { onCustomerClick(customer) })
                }
                item { Spacer(Modifier.height(90.dp)) }
            }
        }
    }
}

@Composable
private fun BranchCustomerCard(customer: CustomerDto, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(customer.displayName(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(customer.phone ?: "No phone", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(customer.displayBusiness(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Text("View", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun BranchCustomerDetailsDialog(customer: CustomerDto, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(customer.displayName(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        Text("Active branch customer", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                Divider()
                ApprovalDetailRow("Phone", customer.phone ?: "Not captured")
                ApprovalDetailRow("Business", customer.displayBusiness())
                ApprovalDetailRow("Business type", customer.businessType ?: "Not captured")
                ApprovalDetailRow(
                    "Identity",
                    listOfNotNull(customer.identityDocumentType, customer.identityDocumentNumber).joinToString(" · ").ifBlank { "Not captured" }
                )
                ApprovalDetailRow(
                    "Profile completeness",
                    customer.profileCompletenessPercent?.let { "${it.toInt()}%" } ?: "Not available"
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            customer.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
                            }
                        },
                        enabled = !customer.phone.isNullOrBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Phone, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Call")
                    }
                    OutlinedButton(
                        onClick = {
                            customer.phone?.takeIf { it.isNotBlank() }?.let { phone ->
                                context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")))
                            }
                        },
                        enabled = !customer.phone.isNullOrBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Message, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Text")
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingApprovalsTab(
    isLoading: Boolean,
    submittedOnboardings: SnapshotStateList<CustomerOnboardingDto>,
    expandedDetails: Map<Int, CustomerOnboardingDto>,
    loadingDetails: Map<Int, Boolean>,
    detailLoadErrors: Map<Int, String>,
    approvingId: Int?,
    onRefresh: () -> Unit,
    onReview: (CustomerOnboardingDto) -> Unit,
    onRetryDetail: (CustomerOnboardingDto) -> Unit,
    onApprove: (CustomerOnboardingDto, String) -> Unit
) {
    when {
        isLoading -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        submittedOnboardings.isEmpty() -> EmptyApprovalState(onRefresh = onRefresh)
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(submittedOnboardings, key = { it.id ?: it.hashCode() }) { onboarding ->
                OnboardingApprovalCard(
                    onboarding = onboarding,
                    detail = onboarding.id?.let { expandedDetails[it] },
                    isDetailLoading = onboarding.id?.let { loadingDetails[it] == true } == true,
                    detailLoadError = onboarding.id?.let { detailLoadErrors[it] },
                    isApproving = approvingId == onboarding.id,
                    onReview = { onReview(onboarding) },
                    onRetryDetail = { onRetryDetail(onboarding) },
                    onApprove = { notes -> onApprove(onboarding, notes) }
                )
            }
            item { Spacer(modifier = Modifier.height(90.dp)) }
        }
    }
}

@Composable
private fun OnboardingApprovalCard(
    onboarding: CustomerOnboardingDto,
    detail: CustomerOnboardingDto?,
    isDetailLoading: Boolean,
    detailLoadError: String?,
    isApproving: Boolean,
    onReview: () -> Unit,
    onRetryDetail: () -> Unit,
    onApprove: (String) -> Unit
) {
    var expanded by rememberSaveable(onboarding.id) { mutableStateOf(false) }
    var decisionNotes by rememberSaveable(onboarding.id) { mutableStateOf("") }
    val review = detail ?: onboarding

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(review.displayName(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(review.displayPhone(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AssistChip(
                    onClick = {},
                    label = { Text(review.businessTypeLabel()) }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        expanded = !expanded
                        if (!expanded) return@OutlinedButton
                        onReview()
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Default.FactCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Review details")
                }
            }

        }
    }

    if (expanded) {
        OnboardingReviewDialog(
            onboarding = review,
            detailLoaded = detail != null,
            isDetailLoading = isDetailLoading,
            detailLoadError = detailLoadError,
            isApproving = isApproving,
            decisionNotes = decisionNotes,
            onDecisionNotesChange = { decisionNotes = it.take(3000) },
            onDismiss = { expanded = false },
            onRetryDetail = onRetryDetail,
            onApprove = {
                expanded = false
                onApprove(decisionNotes)
            }
        )
    }
}

@Composable
private fun OnboardingReviewDetails(onboarding: CustomerOnboardingDto) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ApprovalDetailRow("Customer", onboarding.displayName())
        ApprovalDetailRow("Phone", onboarding.displayPhone())
        ApprovalDetailRow("Identity", listOfNotNull(onboarding.identityDocumentType, onboarding.identityDocumentNumber).joinToString(" - ").ifBlank { "Not captured" })
        ApprovalDetailRow("Type", onboarding.businessTypeLabel())
        ApprovalDetailRow("Business / workplace", onboarding.displayBusinessName())
        if (!onboarding.isEmployment()) {
            ApprovalDetailRow("Guarantors", "${onboarding.guarantors.size} recorded")
            onboarding.guarantors.forEachIndexed { index, guarantor ->
                ApprovalDetailRow(
                    "Guarantor ${index + 1}",
                    listOfNotNull(guarantor.fullName, guarantor.phone).joinToString(" - ").ifBlank { "Captured" }
                )
            }
        }
    }
}

private data class ReviewMapLocation(
    val latitude: Double,
    val longitude: Double,
    val title: String
)

@Composable
private fun OnboardingReviewDialog(
    onboarding: CustomerOnboardingDto,
    detailLoaded: Boolean,
    isDetailLoading: Boolean,
    detailLoadError: String?,
    isApproving: Boolean,
    decisionNotes: String,
    onDecisionNotesChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onRetryDetail: () -> Unit,
    onApprove: () -> Unit
) {
    var selectedMap by remember { mutableStateOf<ReviewMapLocation?>(null) }

    Dialog(
        onDismissRequest = { if (selectedMap != null) selectedMap = null else onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            val mapLocation = selectedMap
            if (mapLocation != null) {
                FullScreenInteractiveMap(
                    location = mapLocation,
                    onBack = { selectedMap = null }
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, top = 16.dp, end = 10.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Review onboarding",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                onboarding.displayName(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close onboarding review")
                        }
                    }
                    Divider()

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {

                if (isDetailLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Loading full details...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                detailLoadError?.let { message ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
                            OutlinedButton(onClick = onRetryDetail, enabled = !isDetailLoading) {
                                Text("Retry full details")
                            }
                        }
                    }
                }

                OnboardingReviewDetails(onboarding)
                Divider()
                when {
                    detailLoaded -> {
                        EvidenceReviewSection(onboarding.evidences, title = "Customer evidence photos")
                        GpsReviewSection(
                            gpsChecks = onboarding.gpsVerifications,
                            title = "Customer location maps",
                            onOpenMap = { lat, lng, label ->
                                selectedMap = ReviewMapLocation(lat, lng, label)
                            }
                        )
                        if (!onboarding.isEmployment()) {
                            GuarantorReviewSection(
                                guarantors = onboarding.guarantors,
                                onOpenMap = { lat, lng, label ->
                                    selectedMap = ReviewMapLocation(lat, lng, label)
                                }
                            )
                        }
                    }
                    isDetailLoading -> Text(
                        "Evidence, guarantors and map locations will appear after the full record loads.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    detailLoadError == null -> Text(
                        "Open or retry the full onboarding record to review evidence and location data.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = decisionNotes,
                    onValueChange = onDecisionNotesChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Decision notes") },
                    minLines = 2,
                    supportingText = { Text("Optional. Saved as the branch manager review note.") }
                )

                Button(
                    onClick = onApprove,
                    enabled = !isApproving,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    if (isApproving) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Approving...")
                    } else {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Approve & onboard customer", fontWeight = FontWeight.Bold)
                    }
                }
                    }
                }
            }
        }
    }
}

@Composable
private fun EvidenceReviewSection(
    evidences: List<OnboardingEvidenceDto>,
    title: String = "Evidence photos"
) {
    val context = LocalContext.current
    val authHeader = remember { SessionManager(context).getAuthHeader() }
    var fullImageUrl by remember { mutableStateOf<String?>(null) }
    var fullImageTitle by remember { mutableStateOf("") }
    var visibleCount by rememberSaveable(title, evidences.size) { mutableIntStateOf(3) }

    fullImageUrl?.let { imageUrl ->
        FullImageDialog(
            imageUrl = imageUrl,
            authHeader = authHeader,
            title = fullImageTitle.ifBlank { "Evidence image" },
            onDismiss = { fullImageUrl = null }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (evidences.isEmpty()) {
            Text("No evidence items returned by the detail endpoint.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            evidences.take(visibleCount).forEach { evidence ->
                val imageUrl = evidence.fileUrl
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::resolveEvidenceUrl)
                val label = evidence.evidenceType.labelFromCode()
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(label, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (imageUrl == null) "Image URL missing" else "Tap thumbnail to expand with caption",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )

                        if (imageUrl != null) {
                            EvidenceImageThumbnail(
                                imageUrl = imageUrl,
                                authHeader = authHeader,
                                label = label,
                                onClick = {
                                    fullImageUrl = imageUrl
                                    fullImageTitle = label
                                }
                            )
                        } else {
                            EvidenceMediaSkeleton(text = "No image URL returned")
                        }
                    }
                }
            }

            if (visibleCount < evidences.size) {
                OutlinedButton(
                    onClick = { visibleCount = (visibleCount + 3).coerceAtMost(evidences.size) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Load more evidence (${evidences.size - visibleCount} remaining)")
                }
            }
        }
    }
}

@Composable
private fun GpsReviewSection(
    gpsChecks: List<GpsVerificationDto>,
    title: String = "Location maps",
    onOpenMap: (Double, Double, String) -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (gpsChecks.isEmpty()) {
            Text("No GPS verification records returned by the detail endpoint.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            gpsChecks.forEach { gps ->
                val lat = gps.latitude
                val lng = gps.longitude
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(gps.verificationType.labelFromCode(), fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${formatCoordinate(lat)}, ${formatCoordinate(lng)} - ${gps.verificationStatus ?: "status unknown"}" +
                                (gps.accuracyM?.let { " - +/- ${it}m" } ?: ""),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (lat != null && lng != null) {
                            LocationMapPreview(
                                latitude = lat,
                                longitude = lng,
                                onOpenMap = {
                                    onOpenMap(lat, lng, gps.verificationType.labelFromCode())
                                }
                            )
                            OutlinedButton(
                                onClick = { launchVisitNavigation(context, lat, lng) },
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Icon(
                                    Icons.Default.Navigation,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Visit")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApprovalDetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.9f))
        Text(value, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.1f))
    }
}

@Composable
private fun GuarantorReviewSection(
    guarantors: List<OnboardingGuarantorDto>,
    onOpenMap: (Double, Double, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Guarantor review", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (guarantors.isEmpty()) {
            Text("No guarantor records returned by the detail endpoint.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            guarantors.forEachIndexed { index, guarantor ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Guarantor ${index + 1}", fontWeight = FontWeight.Bold)
                        ApprovalDetailRow("Name", guarantor.fullName ?: "Not captured")
                        ApprovalDetailRow("Phone", guarantor.phone ?: "Not captured")
                        ApprovalDetailRow("Relationship", guarantor.relationship ?: "Not captured")
                        ApprovalDetailRow(
                            "Identity",
                            listOfNotNull(guarantor.identityType, guarantor.identityNumber).joinToString(" - ").ifBlank { "Not captured" }
                        )
                        ApprovalDetailRow("Workplace/business", guarantor.workplaceName ?: guarantor.workplaceAddress ?: "Not captured")
                        ApprovalDetailRow("Collateral", guarantor.collateralDescription ?: "Not captured")

                        EvidenceReviewSection(
                            evidences = guarantor.evidences,
                            title = "Guarantor ${index + 1} evidence photos"
                        )
                        GpsReviewSection(
                            gpsChecks = guarantor.gpsVerifications,
                            title = "Guarantor ${index + 1} location maps",
                            onOpenMap = onOpenMap
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EvidenceImageThumbnail(
    imageUrl: String,
    authHeader: String?,
    label: String,
    onClick: () -> Unit
) {
    val bitmapState by rememberNetworkBitmap(imageUrl, authHeader)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        when (val state = bitmapState) {
            is ReviewBitmapState.Loading -> EvidenceMediaSkeleton(text = "Loading thumbnail...")
            is ReviewBitmapState.Error -> EvidenceMediaSkeleton(text = "Thumbnail failed. Tap to retry full view.")
            is ReviewBitmapState.Ready -> Image(
                bitmap = state.bitmap.asImageBitmap(),
                contentDescription = label,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
    }
}

@Composable
private fun FullImageDialog(
    imageUrl: String,
    authHeader: String?,
    title: String,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Evidence photo", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                FullEvidenceImage(imageUrl = imageUrl, authHeader = authHeader, label = title)
            }
        }
    }
}

@Composable
private fun FullEvidenceImage(imageUrl: String, authHeader: String?, label: String) {
    val bitmapState by rememberNetworkBitmap(imageUrl, authHeader)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(520.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        when (val state = bitmapState) {
            is ReviewBitmapState.Loading -> EvidenceMediaSkeleton(text = "Loading full image...")
            is ReviewBitmapState.Error -> EvidenceMediaSkeleton(text = "Image could not load inside the app.")
            is ReviewBitmapState.Ready -> Image(
                bitmap = state.bitmap.asImageBitmap(),
                contentDescription = label,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
private fun EvidenceMediaSkeleton(text: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LocationMapPreview(
    latitude: Double,
    longitude: Double,
    onOpenMap: () -> Unit
) {
    val target = remember(latitude, longitude) { LatLng(latitude, longitude) }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(target, 16f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
                properties = MapProperties(isMyLocationEnabled = false),
                uiSettings = MapUiSettings(
                    compassEnabled = false,
                    indoorLevelPickerEnabled = false,
                    mapToolbarEnabled = false,
                    myLocationButtonEnabled = false,
                    rotationGesturesEnabled = false,
                    scrollGesturesEnabled = false,
                    tiltGesturesEnabled = false,
                    zoomControlsEnabled = false,
                    zoomGesturesEnabled = false
                )
            ) {
                Marker(
                    state = rememberMarkerState(position = target),
                    title = "Saved visit location"
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onOpenMap),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier.padding(10.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    tonalElevation = 3.dp
                ) {
                    Text(
                        text = "Open interactive map",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun FullScreenInteractiveMap(
    location: ReviewMapLocation,
    onBack: () -> Unit
) {
    val target = remember(location.latitude, location.longitude) {
        LatLng(location.latitude, location.longitude)
    }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(target, 17f)
    }
    var mapType by rememberSaveable(location.latitude, location.longitude) {
        mutableStateOf(MapType.NORMAL)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(640.dp)
    ) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(
                isMyLocationEnabled = false,
                mapType = mapType
            ),
            uiSettings = MapUiSettings(
                compassEnabled = true,
                indoorLevelPickerEnabled = true,
                mapToolbarEnabled = false,
                myLocationButtonEnabled = false,
                rotationGesturesEnabled = true,
                scrollGesturesEnabled = true,
                tiltGesturesEnabled = true,
                zoomControlsEnabled = true,
                zoomGesturesEnabled = true
            )
        ) {
            Marker(
                state = rememberMarkerState(position = target),
                title = location.title
            )
        }

        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 4.dp,
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) {
                    Icon(Icons.Default.Close, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Back to review")
                }
                Text(
                    text = location.title,
                    modifier = Modifier.padding(end = 10.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(10.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 4.dp,
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MapTypeButton("Normal", mapType == MapType.NORMAL) { mapType = MapType.NORMAL }
                MapTypeButton("Satellite", mapType == MapType.SATELLITE) { mapType = MapType.SATELLITE }
                MapTypeButton("Hybrid", mapType == MapType.HYBRID) { mapType = MapType.HYBRID }
                MapTypeButton("Terrain", mapType == MapType.TERRAIN) { mapType = MapType.TERRAIN }
            }
        }
    }
}

@Composable
private fun MapTypeButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    if (selected) {
        Button(onClick = onClick, shape = RoundedCornerShape(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    } else {
        TextButton(onClick = onClick, shape = RoundedCornerShape(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private sealed class ReviewBitmapState {
    object Loading : ReviewBitmapState()
    data class Ready(val bitmap: Bitmap) : ReviewBitmapState()
    object Error : ReviewBitmapState()
}

@Composable
private fun rememberNetworkBitmap(imageUrl: String, authHeader: String?): State<ReviewBitmapState> = produceState<ReviewBitmapState>(
    initialValue = ReviewBitmapState.Loading,
    key1 = imageUrl,
    key2 = authHeader
) {
    value = ReviewBitmapState.Loading
    withContext(Dispatchers.IO) {
        try {
            val url = URL(imageUrl)
            val connection = url.openConnection() as HttpURLConnection
            authHeader?.let { connection.setRequestProperty("Authorization", it) }
            connection.connectTimeout = 10000
            connection.readTimeout = 10000
            connection.connect()
            
            if (connection.responseCode == 200) {
                val bitmap = BitmapFactory.decodeStream(connection.inputStream)
                value = if (bitmap != null) ReviewBitmapState.Ready(bitmap) else ReviewBitmapState.Error
            } else {
                value = ReviewBitmapState.Error
            }
        } catch (e: Exception) {
            value = ReviewBitmapState.Error
        }
    }
}

private fun visibleForBranchManager(onboarding: CustomerOnboardingDto, user: User?): Boolean {
    if (user?.role != "bm") return true
    val userBranch = user.branchId ?: return true
    val onboardingBranch = onboarding.branchId ?: return true
    return onboardingBranch == userBranch
}

private fun CustomerOnboardingDto.isEmployment(): Boolean = businessTypeValue() == "employment"

private fun CustomerOnboardingDto.businessTypeValue(): String =
    (business?.businessType ?: businessType ?: "").lowercase()

private fun CustomerOnboardingDto.businessTypeLabel(): String = when (businessTypeValue()) {
    "small" -> "Small business"
    "medium" -> "Medium business"
    "employment" -> "Employed"
    else -> "Not captured"
}

private fun String?.labelFromCode(): String = this
    ?.replace("_", " ")
    ?.trim()
    ?.split(" ")
    ?.filter { it.isNotBlank() }
    ?.joinToString(" ") { word -> word.replaceFirstChar { it.titlecase() } }
    ?: "Not captured"

private fun resolveEvidenceUrl(rawUrl: String): String {
    if (rawUrl.startsWith("http")) return rawUrl
    return "${CreditOpsApi.BASE_URL.replace("/api/v1/", "")}$rawUrl"
}

private fun launchVisitNavigation(
    context: Context,
    latitude: Double,
    longitude: Double
) {
    val googleMapsNavigation = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("google.navigation:q=$latitude,$longitude&mode=d")
    ).apply {
        setPackage("com.google.android.apps.maps")
    }

    val fallbackMap = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude")
    )

    runCatching { context.startActivity(googleMapsNavigation) }
        .recoverCatching { context.startActivity(fallbackMap) }
}

private fun formatCoordinate(value: Double?): String = value?.let { String.format("%.6f", it) } ?: "not captured"

@Composable
private fun ApprovalMessage(text: String, isError: Boolean) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
        ),
        shape = RoundedCornerShape(18.dp)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(14.dp),
            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun EmptyApprovalState(onRefresh: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
            Text("No submitted onboardings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("When field officers submit customer onboarding records, they will appear here for BM approval.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(16.dp)) { Text("Refresh") }
        }
    }
}

@Composable
private fun LoanApprovalsPlaceholder() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Default.FactCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Loan approvals", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Text(
                "Loan approval workflow is reserved for the next patch. This tab is ready so BM approvals keep the agreed Onboardings | Loans structure.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun approvalErrorMessage(code: Int, raw: String): String {
    if (raw.contains("duplicate", ignoreCase = true)) {
        return "Potential duplicate customer found. Review duplicate records before approval."
    }
    if (raw.contains("Only submitted", ignoreCase = true)) {
        return "Only submitted onboarding records can be approved. Refresh and try again."
    }
    return "Approval failed. Server returned $code."
}
