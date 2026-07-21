package com.marcolminc.creditopsv2

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CustomersScreen(
    customers: MutableList<CustomerItemData>,
    onCustomerClick: (CustomerItemData) -> Unit = {},
    highlightedCustomer: CustomerItemData? = null,
    onClearHighlight: () -> Unit = {},
    onAddCustomer: () -> Unit = {},
    onDraftClick: (CustomerOnboardingDto) -> Unit = {},
    refreshKey: Int = 0
) {
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var manualReloadKey by remember { mutableStateOf(0) }
    var customerPage by remember { mutableStateOf(1) }
    var hasMoreCustomers by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    val onboardingDrafts = remember { mutableStateListOf<CustomerOnboardingDto>() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionManager = remember { SessionManager(context) }
    val draftLocalStore = remember { OnboardingDraftLocalStore(context) }
    val isDark = isSystemInDarkTheme()
    val activeColor = if (isDark) DarkSuccess else LightSuccess
    val warningColor = if (isDark) DarkWarning else LightWarning
    val errorColor = if (isDark) DarkError else LightError
    val fallbackStatusColor = MaterialTheme.colorScheme.primary

    fun statusColor(status: String): Color {
        return when (status.lowercase()) {
            "active", "approved" -> activeColor
            "pending", "draft", "submitted", "returned" -> warningColor
            "rejected", "defaulted", "inactive" -> errorColor
            else -> fallbackStatusColor
        }
    }

    LaunchedEffect(refreshKey, manualReloadKey) {
        isLoading = true
        errorMessage = null

        val authHeader = sessionManager.getAuthHeader()
        if (authHeader == null) {
            customers.clear()
            onboardingDrafts.clear()
            errorMessage = "Please sign in again to load customers and onboarding drafts."
            isLoading = false
            return@LaunchedEffect
        }

        try {
            val currentUser = sessionManager.getUser()
            val currentOfficerId = currentUser?.takeIf { it.role.equals("fo", ignoreCase = true) }?.id

            val customerResponse = NetworkClient.api.customers(
                authorization = authHeader,
                perPage = 30,
                page = 1
            )

            if (customerResponse.isSuccessful) {
                val apiCustomers = parseCustomersPayload(customerResponse.body())
                draftLocalStore.reconcileWithActiveCustomers(apiCustomers)
                hasMoreCustomers = hasMoreLaravelPages(customerResponse.body())
                customerPage = 1
                customers.clear()
                customers.addAll(apiCustomers.map { dto ->
                    val status = dto.status?.uppercase() ?: "UNKNOWN"
                    CustomerItemData(
                        id = dto.id,
                        name = dto.displayName(),
                        phone = dto.phone ?: "No phone",
                        business = dto.displayBusiness(),
                        status = status,
                        color = statusColor(status),
                        businessType = dto.businessType,
                        identityDocumentType = dto.identityDocumentType,
                        identityDocumentNumber = dto.identityDocumentNumber,
                        profileCompletenessPercent = dto.profileCompletenessPercent
                    )
                })
            } else {
                customers.clear()
                errorMessage = if (customerResponse.code() == 401) "Your session has expired. Please sign in again." else "Customers could not load. Please try again."
            }

            val draftResponse = NetworkClient.api.customerOnboardings(
                authorization = authHeader,
                status = null,
                perPage = 30,
                page = 1
            )

            val localDrafts = draftLocalStore.localDrafts()
            if (draftResponse.isSuccessful) {
                onboardingDrafts.clear()
                val remoteDrafts = parseOnboardingDraftsPayload(draftResponse.body())
                    .filter { it.status?.lowercase() in setOf("draft", "returned", "submitted") }
                    .filter { draft ->
                        currentOfficerId == null || draft.officerId == null || draft.officerId == currentOfficerId
                    }
                if (!hasMoreLaravelPages(draftResponse.body())) {
                    draftLocalStore.reconcileWithRemote(remoteDrafts)
                }
                onboardingDrafts.addAll(remoteDrafts)
                val remoteIds = remoteDrafts.mapNotNull { it.id }.toSet()
                val remoteClientUuids = remoteDrafts.mapNotNull { it.clientUuid }.toSet()
                val activePhones = customers.mapNotNull { it.phone }.toSet()
                val activeIds = customers.mapNotNull { it.id }.toSet()

                onboardingDrafts.addAll(localDrafts.filter { draft ->
                    val id = draft.id
                    val uuid = draft.clientUuid
                    val phone = draft.phone
                    val notRemote = (id == null || id !in remoteIds) && (uuid == null || uuid !in remoteClientUuids)
                    val notActive = (phone == null || phone !in activePhones) && (id == null || id !in activeIds)
                    notRemote && notActive
                })
            } else {
                onboardingDrafts.clear()
                onboardingDrafts.addAll(localDrafts)
            }
        } catch (e: Exception) {
            customers.clear()
            onboardingDrafts.clear()
            errorMessage = "Customers could not load. Check your connection and try again."
        } finally {
            isLoading = false
        }
    }

    fun loadMoreCustomers() {
        val authHeader = sessionManager.getAuthHeader() ?: return
        scope.launch {
            isLoadingMore = true
            try {
                val nextPage = customerPage + 1
                val response = NetworkClient.api.customers(
                    authorization = authHeader,
                    perPage = 30,
                    page = nextPage,
                    search = searchQuery.takeIf { it.isNotBlank() }
                )
                if (response.isSuccessful) {
                    val nextItems = parseCustomersPayload(response.body()).map { dto ->
                        val status = dto.status?.uppercase() ?: "UNKNOWN"
                        CustomerItemData(
                            id = dto.id,
                            name = dto.displayName(),
                            phone = dto.phone ?: "No phone",
                            business = dto.displayBusiness(),
                            status = status,
                            color = statusColor(status),
                            businessType = dto.businessType,
                            identityDocumentType = dto.identityDocumentType,
                            identityDocumentNumber = dto.identityDocumentNumber,
                            profileCompletenessPercent = dto.profileCompletenessPercent
                        )
                    }
                    customers.addAll(nextItems)
                    customerPage = nextPage
                    hasMoreCustomers = hasMoreLaravelPages(response.body())
                }
            } finally {
                isLoadingMore = false
            }
        }
    }

    val filteredCustomers = if (searchQuery.isEmpty()) {
        customers
    } else {
        customers.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.business.contains(searchQuery, ignoreCase = true) ||
                it.phone.contains(searchQuery, ignoreCase = true)
        }
    }

    val filteredDrafts = if (searchQuery.isEmpty()) {
        onboardingDrafts
    } else {
        onboardingDrafts.filter { draft ->
            draftLocalStore.displayName(draft).contains(searchQuery, ignoreCase = true) ||
                draftLocalStore.displayPhone(draft).contains(searchQuery, ignoreCase = true) ||
                draftLocalStore.displayBusinessName(draft).contains(searchQuery, ignoreCase = true)
        }
    }

    val hasRecords = customers.isNotEmpty() || onboardingDrafts.isNotEmpty()
    val hasFilteredRecords = filteredCustomers.isNotEmpty() || filteredDrafts.isNotEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onClearHighlight() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                enabled = !isLoading && hasRecords,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                placeholder = {
                    Text(
                        "Search customers or drafts...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f),
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    disabledBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.05f)
                ),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(24.dp))

            when {
                isLoading -> CustomersSkeleton()
                errorMessage != null -> CustomersErrorState(
                    message = errorMessage!!,
                    onRetry = { manualReloadKey++ },
                    onAddCustomer = onAddCustomer
                )
                !hasRecords -> EmptyCustomersState(onAddCustomer = onAddCustomer)
                !hasFilteredRecords -> NoSearchResultsState(query = searchQuery)
                else -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(bottom = 100.dp)
                    ) {
                        if (filteredDrafts.isNotEmpty()) {
                            item { ListSectionHeader(title = "Onboarding drafts & reviews") }
                            items(filteredDrafts) { draft ->
                                OnboardingDraftCard(
                                    draft = draft,
                                    color = statusColor(draft.status ?: "draft"),
                                    draftLocalStore = draftLocalStore,
                                    onClick = { onDraftClick(draft) }
                                )
                            }
                        }

                        if (filteredCustomers.isNotEmpty()) {
                            item { ListSectionHeader(title = "Customers") }
                            items(filteredCustomers) { customer ->
                                val isHighlighted = highlightedCustomer?.id == customer.id && customer.id != null
                                CustomerRegistryCard(
                                    customer = customer,
                                    onClick = { onCustomerClick(customer) },
                                    isHighlighted = isHighlighted
                                )
                            }
                            if (hasMoreCustomers && searchQuery.isBlank()) {
                                item {
                                    OutlinedButton(
                                        onClick = { loadMoreCustomers() },
                                        enabled = !isLoadingMore,
                                        modifier = Modifier.fillMaxWidth().height(52.dp),
                                        shape = RoundedCornerShape(16.dp)
                                    ) {
                                        if (isLoadingMore) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        Text(if (isLoadingMore) "Loading..." else "Load more customers", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!isLoading) {
            FloatingActionButton(
                onClick = onAddCustomer,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(24.dp)
                    .size(64.dp),
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                elevation = FloatingActionButtonDefaults.elevation(0.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PersonAdd,
                    contentDescription = "New Customer",
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
fun CustomersSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(5) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkeletonBox(modifier = Modifier.size(52.dp), shape = CircleShape)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        SkeletonBox(modifier = Modifier.fillMaxWidth(0.55f).height(14.dp))
                        SkeletonBox(modifier = Modifier.fillMaxWidth(0.75f).height(12.dp))
                    }
                    SkeletonBox(modifier = Modifier.width(72.dp).height(28.dp), shape = RoundedCornerShape(14.dp))
                }
            }
        }
    }
}

@Composable
fun EmptyCustomersState(onAddCustomer: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(120.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.PeopleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(52.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = "No customers yet",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Create a customer onboarding draft to start the verified customer lifecycle.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )

        Spacer(modifier = Modifier.height(28.dp))

        Button(
            onClick = onAddCustomer,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.height(56.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text("Start onboarding", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun CustomersErrorState(message: String, onRetry: () -> Unit, onAddCustomer: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp),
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
            text = "Customers could not load",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onRetry, shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Retry")
            }
            Button(onClick = onAddCustomer, shape = RoundedCornerShape(16.dp)) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Onboard")
            }
        }
    }
}

@Composable
fun NoSearchResultsState(query: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(120.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.SearchOff,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Text(
            text = "No results for \"$query\"",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Check the spelling, or try searching by phone number instead.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}

@Composable
private fun ListSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
private fun OnboardingDraftCard(
    draft: CustomerOnboardingDto,
    color: Color,
    draftLocalStore: OnboardingDraftLocalStore,
    onClick: () -> Unit
) {
    val displayName = draftLocalStore.displayName(draft)
    val displayPhone = draftLocalStore.displayPhone(draft)
    val displayBusiness = draftLocalStore.displayBusinessName(draft)
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = CircleShape,
                color = color.copy(alpha = 0.1f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PersonAdd,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$displayPhone • $displayBusiness",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Text(
                    text = "Continue onboarding",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            Surface(
                color = color.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = draft.status?.uppercase() ?: "DRAFT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = color,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

data class CustomerItemData(
    val id: Int? = null,
    val name: String,
    val phone: String,
    val business: String,
    val status: String,
    val color: Color,
    val businessType: String? = null,
    val identityDocumentType: String? = null,
    val identityDocumentNumber: String? = null,
    val profileCompletenessPercent: Double? = null
)

@Composable
fun CustomerRegistryCard(
    customer: CustomerItemData,
    onClick: () -> Unit = {},
    isHighlighted: Boolean = false
) {
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (isHighlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.05f) else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = androidx.compose.foundation.BorderStroke(
            if (isHighlighted) 1.5.dp else 1.dp,
            if (isHighlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
        )
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = CircleShape,
                color = customer.color.copy(alpha = 0.1f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = customer.color,
                        modifier = Modifier.size(24.dp)
                    )
                }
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
                    text = "${customer.phone} • ${customer.business}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                customer.profileCompletenessPercent?.let {
                    Text(
                        text = "Profile ${it.toInt()}% complete",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            Surface(
                color = customer.color.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(customer.color, CircleShape)
                    )
                    Text(
                        text = customer.status,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = customer.color,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }
    }
}
