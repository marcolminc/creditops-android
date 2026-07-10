package com.marcolminc.creditops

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CustomersScreen(
    customers: MutableList<CustomerItemData>,
    onCustomerClick: (CustomerItemData) -> Unit = {},
    highlightedCustomer: CustomerItemData? = null,
    onClearHighlight: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(customers.isEmpty()) }
    val isDark = isSystemInDarkTheme()
    
    LaunchedEffect(Unit) {
        if (customers.isEmpty()) {
            isLoading = true
            // Simulate production API fetch
            kotlinx.coroutines.delay(600)
            val fetchedData = listOf(
                CustomerItemData("Amina Joseph", "0712 345 678", "Duka la Nguo", "ACTIVE", if (isDark) DarkSuccess else LightSuccess),
                CustomerItemData("Juma Mwita", "0712 345 679", "Mama Ntilie", "PENDING", if (isDark) DarkWarning else LightWarning),
                CustomerItemData("Halima Said", "0712 345 680", "Saloon", "ACTIVE", if (isDark) DarkSuccess else LightSuccess),
                CustomerItemData("David Mushi", "0712 345 681", "Hardware", "ACTIVE", if (isDark) DarkSuccess else LightSuccess),
                CustomerItemData("Grace Temu", "0712 345 682", "Pharmacy", "ACTIVE", if (isDark) DarkSuccess else LightSuccess),
                CustomerItemData("Peter John", "0712 345 683", "Bodaboda", "PENDING", if (isDark) DarkWarning else LightWarning),
                CustomerItemData("Mariam Ally", "0712 345 684", "Fruit Vendor", "ACTIVE", if (isDark) DarkSuccess else LightSuccess),
                CustomerItemData("Lucas Malwa", "0712 345 685", "Grocery Store", "ACTIVE", if (isDark) DarkSuccess else LightSuccess),
                CustomerItemData("Sara Komba", "0712 345 686", "Tailoring", "PENDING", if (isDark) DarkWarning else LightWarning),
                CustomerItemData("Emmanuel Mollel", "0712 345 687", "Cyber Cafe", "ACTIVE", if (isDark) DarkSuccess else LightSuccess),
                CustomerItemData("Neema Shayo", "0712 345 688", "Boutique", "ACTIVE", if (isDark) DarkSuccess else LightSuccess)
            )
            customers.addAll(fetchedData)
            isLoading = false
        } else {
            // Data is already available, skip skeleton
            isLoading = false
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
            // Search Utility - Always visible for stability, disabled during load
            if (isLoading || customers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    placeholder = { 
                        Text(
                            "Search customers...", 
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
            }
            
            if (isLoading) {
                CustomersSkeleton()
            } else if (customers.isEmpty()) {
                EmptyCustomersState(onAddCustomer = { /* TODO */ })
            } else if (filteredCustomers.isEmpty()) {
                NoSearchResultsState(query = searchQuery)
            } else {
                // Customer List - Lazy Loading handled by Compose natively
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 100.dp) // Extra space for FAB
                ) {
                    items(filteredCustomers) { customer ->
                        val isHighlighted = highlightedCustomer?.name == customer.name
                        CustomerRegistryCard(
                            customer = customer, 
                            onClick = { onCustomerClick(customer) },
                            isHighlighted = isHighlighted
                        )
                    }
                }
            }
        }

        // FAB
        if (!isLoading && filteredCustomers.isNotEmpty()) {
            FloatingActionButton(
                onClick = { /* TODO: New Customer */ },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(24.dp)
                    .size(64.dp),
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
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
                modifier = Modifier.fillMaxWidth().height(84.dp),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SkeletonBox(modifier = Modifier.size(52.dp), shape = CircleShape)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        SkeletonBox(modifier = Modifier.width(120.dp).height(20.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        SkeletonBox(modifier = Modifier.width(180.dp).height(14.dp))
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    SkeletonBox(modifier = Modifier.width(60.dp).height(24.dp), shape = RoundedCornerShape(12.dp))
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
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.PersonOff,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                )
            }
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Text(
            text = "No customers yet",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(
            text = "Customers you add in the field will show up here.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
        
        Spacer(modifier = Modifier.height(40.dp))
        
        Button(
            onClick = onAddCustomer,
            modifier = Modifier
                .height(56.dp)
                .fillMaxWidth(0.8f),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary
            )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Add your first customer",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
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
            text = "Check the spelling, or try searching by\nphone number instead.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}

data class CustomerItemData(
    val name: String,
    val phone: String,
    val business: String,
    val status: String,
    val color: Color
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
            // Avatar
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
            }
            
            // Status Chip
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
