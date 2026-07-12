package com.marcolminc.creditopsv2

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ResetPasswordScreen(onBack: () -> Unit) {
    var phoneNumber by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.LockReset, null, modifier = Modifier.size(80.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(32.dp))
        Text("Access Recovery", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.height(24.dp))

        if (step == 1) {
            ModernInput(phoneNumber, { phoneNumber = it }, "0712 345 678", "PHONE NUMBER", keyboardType = KeyboardType.Phone)
        } else if (step == 2) {
            ModernInput("", { }, "••••••", "OTP CODE", keyboardType = KeyboardType.Number)
        } else {
            ModernInput("", { }, "••••", "NEW PIN", isPassword = true, keyboardType = KeyboardType.NumberPassword)
            Spacer(modifier = Modifier.height(20.dp))
            ModernInput("", { }, "••••", "CONFIRM PIN", isPassword = true, keyboardType = KeyboardType.NumberPassword)
        }

        Spacer(modifier = Modifier.height(40.dp))
        ModernButton(if (step < 3) "Continue" else "Reset PIN", { if (step < 3) step++ else onBack() }, Modifier.fillMaxWidth())
    }
}

@Composable
fun FeedbackScreen(onBack: () -> Unit) {
    var rating by remember { mutableStateOf(0) }
    var feedbackMsg by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("User Experience", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text("How would you rate your experience?", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 8.dp))

        val isDark = isSystemInDarkTheme()
        val starColor = if (isDark) DarkWarning else LightWarning
        
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            repeat(5) { index ->
                IconButton(onClick = { rating = index + 1 }) {
                    Icon(
                        imageVector = if (index < rating) Icons.Default.Star else Icons.Default.StarOutline,
                        contentDescription = null,
                        tint = if (index < rating) starColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                        modifier = Modifier.size(40.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        ModernInput(feedbackMsg, { feedbackMsg = it }, "Tell us what you like or what could be better...", "FEEDBACK MESSAGE")

        Spacer(modifier = Modifier.height(32.dp))
        Text("Share the experience", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Row(modifier = Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SocialButton(Icons.Default.Share, "Share App")
            SocialButton(Icons.Default.ThumbUp, "Leave Testimony")
        }

        Spacer(modifier = Modifier.height(40.dp))
        ModernButton("Submit Feedback", onBack, Modifier.fillMaxWidth())
    }
}

@Composable
fun SocialButton(icon: ImageVector, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.size(56.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
fun ComplaintsScreen(onBack: () -> Unit) {
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState())
    ) {
        Text("Technical Support", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text("Our tech team will look into this immediately.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.padding(vertical = 8.dp))

        Spacer(modifier = Modifier.height(24.dp))
        ModernInput(subject, { subject = it }, "e.g., Login issue, Payment not sync", "SUBJECT")
        Spacer(modifier = Modifier.height(24.dp))
        
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("DETAILED MESSAGE", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                modifier = Modifier.fillMaxWidth().height(160.dp),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }

        Spacer(modifier = Modifier.height(40.dp))
        ModernButton("Send to Tech Team", onBack, Modifier.fillMaxWidth())
    }
}

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState())) {
        Text("Privacy Policy & EULA", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.height(16.dp))
        PolicySection("1. SECURE DATA GOVERNANCE", "This Enterprise Edition of CreditOps employs AES-256 bit encryption for all data at rest and TLS 1.3 for data in transit. By using this application, you agree to the monitoring of field visits via GPS for audit trail integrity.")
        PolicySection("2. DATA COLLECTION PROTOCOLS", "We collect biometric identifiers (where applicable), real-time geolocation, and device metadata to prevent fraudulent credit applications and ensure officer accountability.")
        PolicySection("3. COMPLIANCE & LICENSING", "Licensed to [Company Name] for internal credit operations only. Reverse engineering, unauthorized distribution, or tampering with the security modules is strictly prohibited and subject to legal action under local cybercrime laws.")
        PolicySection("4. END USER LICENSE AGREEMENT (EULA)", "The user (Field Officer) acknowledges that all customer data entered remains the sole property of the Financial Institution. Unauthorized data leakage will result in immediate termination of access and potential prosecution.")
        Spacer(modifier = Modifier.height(40.dp))
    }
}

@Composable
fun PolicySection(title: String, content: String) {
    Column(modifier = Modifier.padding(bottom = 24.dp)) {
        Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text(content, color = MaterialTheme.colorScheme.onSurface, lineHeight = 22.sp, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun CompanyContactsScreen(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LogoSection()
        Spacer(modifier = Modifier.height(48.dp))
        ContactItem(Icons.Default.Phone, "Technical Support HotLine", "+255 700 000 000", {})
        ContactItem(Icons.Default.Email, "System Administrator", "sysadmin@creditops.com", {})
        ContactItem(Icons.Default.LocationOn, "IT Operations Hub", "Financial District, Dar es Salaam", {})
        ContactItem(Icons.Default.Gavel, "Legal & Compliance", "compliance@creditops.com", {})
    }
}

@Composable
fun ContactItem(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f)),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
fun HelpScreen(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState())) {
        Text("System Operations Guide", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text("Knowledge Base v2.4", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        
        Spacer(modifier = Modifier.height(24.dp))
        
        HelpTopicItem("AUTHENTICATION (POST /auth/login)", "Ensure you have a valid staff phone number and PIN. Sessions expire after 8 hours of inactivity.")
        HelpTopicItem("PAYMENT COLLECTION", "Use the 'Payments' FAB on the dashboard. Requires active GPS lock for verification.")
        HelpTopicItem("OFFLINE SYNC", "The app buffers up to 50 transactions locally if internet is unavailable. Syncing occurs automatically once 4G/WiFi is restored.")
        HelpTopicItem("ARREARS MANAGEMENT", "Access the Reports tab to view high-risk customers. Sorted by PAR (Portfolio at Risk) 30+ days.")
        HelpTopicItem("SECURE LOGOUT", "Always log out when leaving the device unattended. Data is wiped from RAM upon exit.")
    }
}

@Composable
fun HelpTopicItem(title: String, subtitle: String) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).clickable { }, 
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f), lineHeight = 20.sp)
        }
    }
}

@Composable
fun ProfileScreen(user: User, onLogout: () -> Unit, onNavigateTo: (Screen) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(100.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
            Text(user.name.take(1), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(user.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Text("OFFICER CODE: CS-${user.id.toString().padStart(4, '0')} • ${user.role.uppercase()}", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))

        Spacer(modifier = Modifier.height(32.dp))
        
        OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                ProfileOption(Icons.Default.Lock, "Security & PIN Reset", "Manage encrypted access") { onNavigateTo(Screen.ResetPassword) }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ProfileOption(Icons.Default.PhoneIphone, "Device Binding", "Update registered IMEI/Number") { }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ProfileOption(Icons.Default.Badge, "Achievement Badges", "View performance milestones") { }
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ProfileOption(Icons.Default.Settings, "System Preferences", "Biometrics and Notifications") { }
            }
        }
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Button(
            onClick = onLogout,
            modifier = Modifier.fillMaxWidth().height(60.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, null)
            Spacer(modifier = Modifier.width(12.dp))
            Text("TERMINATE SESSION", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ProfileOption(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
        }
    }
}
