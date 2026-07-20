package com.marcolminc.creditopsv2

import android.content.Intent
import android.net.Uri
import android.webkit.WebSettings
import android.webkit.WebView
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
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Person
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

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

    val submittedOnboardings = remember { mutableStateListOf<CustomerOnboardingDto>() }
    val expandedDetails = remember { mutableStateMapOf<Int, CustomerOnboardingDto>() }
    val loadingDetails = remember { mutableStateMapOf<Int, Boolean>() }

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

    fun loadDetail(onboarding: CustomerOnboardingDto) {
        val id = onboarding.id ?: return
        if (expandedDetails.containsKey(id) || loadingDetails[id] == true) return
        val auth = sessionManager.getAuthHeader() ?: return
        scope.launch {
            loadingDetails[id] = true
            runCatching {
                NetworkClient.api.customerOnboarding(auth, id)
            }.onSuccess { response ->
                val detail = response.body()?.data
                if (response.isSuccessful && detail != null) {
                    expandedDetails[id] = detail
                }
            }
            loadingDetails[id] = false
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
                approvingId = approvingId,
                onRefresh = { refreshKey++ },
                onReview = { onboarding -> loadDetail(onboarding) },
                onApprove = { onboarding, notes -> approve(onboarding, notes) }
            )
            else -> LoanApprovalsPlaceholder()
        }
    }
}

@Composable
private fun OnboardingApprovalsTab(
    isLoading: Boolean,
    submittedOnboardings: SnapshotStateList<CustomerOnboardingDto>,
    expandedDetails: Map<Int, CustomerOnboardingDto>,
    loadingDetails: Map<Int, Boolean>,
    approvingId: Int?,
    onRefresh: () -> Unit,
    onReview: (CustomerOnboardingDto) -> Unit,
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
                    isApproving = approvingId == onboarding.id,
                    onReview = { onReview(onboarding) },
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
    isApproving: Boolean,
    onReview: () -> Unit,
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
            Row(verticalAlignment = Alignment.CenterVertically) {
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
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ApprovalMiniChip("Type", review.businessTypeLabel())
                ApprovalMiniChip("Evidence", review.evidenceReadinessLabel())
                ApprovalMiniChip("Locations", review.locationReadinessLabel())
                if (!review.isEmployment()) {
                    ApprovalMiniChip("Guarantors", review.guarantorReadinessLabel())
                }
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
            isDetailLoading = isDetailLoading,
            isApproving = isApproving,
            decisionNotes = decisionNotes,
            onDecisionNotesChange = { decisionNotes = it.take(3000) },
            onDismiss = { expanded = false },
            onApprove = { onApprove(decisionNotes) }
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

@Composable
private fun OnboardingReviewDialog(
    onboarding: CustomerOnboardingDto,
    isDetailLoading: Boolean,
    isApproving: Boolean,
    decisionNotes: String,
    onDecisionNotesChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onApprove: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Review onboarding", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                        Text(onboarding.displayName(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }

                if (isDetailLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Loading full details...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                OnboardingReviewDetails(onboarding)
                Divider()
                EvidenceReviewSection(onboarding.evidences, title = "Customer evidence photos")
                GpsReviewSection(onboarding.gpsVerifications, title = "Customer location maps")
                if (!onboarding.isEmployment()) {
                    GuarantorReviewSection(onboarding.guarantors)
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

@Composable
private fun EvidenceReviewSection(
    evidences: List<OnboardingEvidenceDto>,
    title: String = "Evidence photos"
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (evidences.isEmpty()) {
            Text("No evidence items returned by the detail endpoint.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            evidences.forEach { evidence ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(evidence.evidenceType.labelFromCode(), fontWeight = FontWeight.SemiBold)
                                Text(
                                    evidence.fileUrl ?: "No image URL",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (!evidence.fileUrl.isNullOrBlank()) {
                                OutlinedButton(onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(evidence.fileUrl)))
                                    }
                                }) { Text("Full image") }
                            }
                        }

                        if (!evidence.fileUrl.isNullOrBlank()) {
                            EvidenceImagePreview(evidence.fileUrl)
                        } else {
                            Text(evidence.evidenceType.labelFromCode(), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GpsReviewSection(
    gpsChecks: List<GpsVerificationDto>,
    title: String = "Location maps"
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
                            LocationMapPreview(lat, lng)
                            OutlinedButton(onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng")))
                                }
                            }) { Text("Open in Maps") }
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
private fun GuarantorReviewSection(guarantors: List<OnboardingGuarantorDto>) {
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
                            title = "Guarantor ${index + 1} location maps"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EvidenceImagePreview(imageUrl: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { context -> configuredReviewWebView(context) },
            update = { webView ->
                webView.loadDataWithBaseURL(
                    imageUrl,
                    evidencePreviewHtml(imageUrl),
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        )
    }
}

@Composable
private fun LocationMapPreview(latitude: Double, longitude: Double) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { context -> configuredReviewWebView(context) },
            update = { webView ->
                webView.loadUrl(mapEmbedUrl(latitude, longitude))
            }
        )
    }
}

private fun configuredReviewWebView(context: android.content.Context): WebView {
    return WebView(context).apply {
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        settings.domStorageEnabled = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
    }
}

private fun evidencePreviewHtml(imageUrl: String): String {
    val safeUrl = htmlEscape(imageUrl)
    return """
        <html><head><meta name="viewport" content="width=device-width, initial-scale=1.0"></head>
        <body style="margin:0;background:#111;display:flex;align-items:center;justify-content:center;min-height:100vh;">
        <img src="$safeUrl" style="max-width:100%;max-height:100vh;object-fit:contain;" />
        </body></html>
    """.trimIndent()
}

private fun htmlEscape(value: String): String = value
    .replace("&", "&amp;")
    .replace("\"", "&quot;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

private fun mapEmbedUrl(latitude: Double, longitude: Double): String {
    val delta = 0.003
    val left = longitude - delta
    val right = longitude + delta
    val bottom = latitude - delta
    val top = latitude + delta
    return "https://www.openstreetmap.org/export/embed.html?bbox=$left%2C$bottom%2C$right%2C$top&layer=mapnik&marker=$latitude%2C$longitude"
}

@Composable
private fun ApprovalMiniChip(label: String, value: String) {
    AssistChip(onClick = {}, label = { Text("$label: $value") })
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

private fun CustomerOnboardingDto.evidenceReadinessLabel(): String {
    val available = evidencesCount ?: evidences.size
    return if (available > 0) "Ready" else "Open review"
}

private fun CustomerOnboardingDto.locationReadinessLabel(): String {
    val available = gpsVerificationsCount ?: gpsVerifications.size
    return if (available > 0) "Ready" else "Open review"
}

private fun CustomerOnboardingDto.guarantorReadinessLabel(): String {
    val available = guarantorsCount ?: guarantors.size
    return if (available > 0) "Ready" else "Open review"
}

private fun String?.labelFromCode(): String = this
    ?.replace("_", " ")
    ?.trim()
    ?.split(" ")
    ?.filter { it.isNotBlank() }
    ?.joinToString(" ") { word -> word.replaceFirstChar { it.titlecase() } }
    ?: "Not captured"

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
