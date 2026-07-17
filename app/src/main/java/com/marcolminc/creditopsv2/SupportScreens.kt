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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.launch

private data class ForgotPinQuestionUi(
    val id: Int,
    val question: String,
    val answer: String = ""
)

private enum class ForgotPinStep { Phone, Questions, NewPin, Support, Success }

@Composable
fun ResetPasswordScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var phoneNumber by remember { mutableStateOf("") }
    var questions by remember { mutableStateOf<List<ForgotPinQuestionUi>>(emptyList()) }
    var requestId by remember { mutableStateOf<Int?>(null) }
    var resetToken by remember { mutableStateOf<String?>(null) }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(ForgotPinStep.Phone) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun phoneValidation(): String? {
        val clean = phoneNumber.filter(Char::isDigit)
        return when {
            clean.length < 10 -> "Enter the registered phone number."
            !clean.startsWith("0") -> "Use local phone format starting with 0."
            else -> null
        }
    }

    fun startRecovery() {
        val validation = phoneValidation()
        if (validation != null) {
            error = validation
            return
        }

        keyboardController?.hide()
        focusManager.clearFocus()
        loading = true
        error = null
        message = null

        scope.launch {
            try {
                val response = NetworkClient.api.startForgotPin(
                    ForgotPinStartRequest(
                        phone = phoneNumber.filter(Char::isDigit),
                        deviceId = sessionManager.getOrCreateDeviceId(context),
                        deviceName = sessionManager.getDeviceName(),
                        platform = sessionManager.getDevicePlatform()
                    )
                )

                val body = response.body()
                if (response.isSuccessful && body != null) {
                    val data = body.dataObject() ?: body.objectOrNull()
                    val parsedQuestions = data?.questionsFromBody().orEmpty()
                    val status = data?.stringOf("status", "state") ?: body.objectOrNull()?.stringOf("status")

                    requestId = data?.intOf("request_id", "id")
                    message = data?.stringOf("message") ?: body.objectOrNull()?.stringOf("message")

                    if (parsedQuestions.isNotEmpty() && requestId != null) {
                        questions = parsedQuestions
                        step = ForgotPinStep.Questions
                    } else {
                        step = ForgotPinStep.Support
                        message = message ?: when (status) {
                            "support_open", "support_required", "missing_device", "unknown_device", "disabled_device" ->
                                "A support ticket has been opened. A system administrator will verify and reset your PIN."
                            else -> "Your request has been sent to support for verification."
                        }
                    }
                } else {
                    error = response.errorBody()?.string()?.takeIf { it.isNotBlank() }
                        ?: "Could not start PIN recovery. Please try again."
                }
            } catch (e: Exception) {
                error = "Could not start PIN recovery: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    fun verifyAnswers() {
        val id = requestId
        if (id == null) {
            error = "Recovery request was not created. Start again."
            return
        }
        if (questions.any { it.answer.trim().isBlank() }) {
            error = "Answer all security questions."
            return
        }

        keyboardController?.hide()
        focusManager.clearFocus()
        loading = true
        error = null
        message = null

        scope.launch {
            try {
                val response = NetworkClient.api.verifyForgotPin(
                    ForgotPinVerifyRequest(
                        requestId = id,
                        answers = questions.map { ForgotPinAnswerRequest(questionId = it.id, answer = it.answer.trim()) }
                    )
                )

                val body = response.body()
                if (response.isSuccessful && body != null) {
                    val data = body.dataObject() ?: body.objectOrNull()
                    val token = data?.stringOf("pin_reset_token", "reset_token", "token")
                        ?: body.objectOrNull()?.stringOf("pin_reset_token", "reset_token", "token")

                    if (!token.isNullOrBlank()) {
                        resetToken = token
                        step = ForgotPinStep.NewPin
                    } else {
                        step = ForgotPinStep.Support
                        message = data?.stringOf("message")
                            ?: "Verification could not continue. Support has been notified."
                    }
                } else {
                    val raw = response.errorBody()?.string()
                    error = raw?.takeIf { it.isNotBlank() } ?: "Security answers were not accepted."
                    if (raw?.contains("support", ignoreCase = true) == true) {
                        step = ForgotPinStep.Support
                    }
                }
            } catch (e: Exception) {
                error = "Could not verify answers: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    fun resetPin() {
        val token = resetToken
        when {
            token.isNullOrBlank() -> { error = "Verification token is missing. Start again."; return }
            newPin.length != 6 || newPin.any { !it.isDigit() } -> { error = "New PIN must be exactly 6 digits."; return }
            confirmPin != newPin -> { error = "Confirm PIN must match the new PIN."; return }
        }

        keyboardController?.hide()
        focusManager.clearFocus()
        loading = true
        error = null
        message = null

        scope.launch {
            try {
                val response = NetworkClient.api.resetForgotPin(
                    ForgotPinResetRequest(
                        pinResetToken = token,
                        newPin = newPin,
                        newPinConfirmation = confirmPin
                    )
                )

                if (response.isSuccessful) {
                    sessionManager.clearSessionOnly()
                    step = ForgotPinStep.Success
                    message = "PIN reset successfully. Sign in with your new PIN."
                } else {
                    error = response.errorBody()?.string()?.takeIf { it.isNotBlank() }
                        ?: "Could not reset PIN. Please try again."
                }
            } catch (e: Exception) {
                error = "Could not reset PIN: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.LockReset, null, modifier = Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Access Recovery",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = when (step) {
                ForgotPinStep.Phone -> "Use your registered phone. The app will silently attach this device for verification."
                ForgotPinStep.Questions -> "Answer the security questions linked to your known device."
                ForgotPinStep.NewPin -> "Create a new private 6-digit PIN."
                ForgotPinStep.Support -> "Your request needs system administrator support."
                ForgotPinStep.Success -> "PIN reset completed."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            modifier = Modifier.padding(top = 8.dp),
        )

        Spacer(modifier = Modifier.height(24.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                when (step) {
                    ForgotPinStep.Phone -> {
                        ModernInput(
                            value = phoneNumber,
                            onValueChange = { phoneNumber = it.filter(Char::isDigit).take(10) },
                            placeholder = "0712 345 678",
                            label = "PHONE NUMBER",
                            keyboardType = KeyboardType.Phone,
                            imeAction = ImeAction.Done,
                            onDone = { startRecovery() }
                        )
                        ModernButton(
                            text = "Start recovery",
                            onClick = { startRecovery() },
                            modifier = Modifier.fillMaxWidth(),
                            isLoading = loading
                        )
                    }

                    ForgotPinStep.Questions -> {
                        questions.forEachIndexed { index, item ->
                            Text(
                                text = "Question ${index + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = item.question,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            ModernInput(
                                value = item.answer,
                                onValueChange = { value ->
                                    questions = questions.toMutableList().also { list ->
                                        list[index] = item.copy(answer = value)
                                    }
                                },
                                placeholder = "Your answer",
                                label = "ANSWER",
                                keyboardType = KeyboardType.Text,
                                imeAction = if (index == questions.lastIndex) ImeAction.Done else ImeAction.Next,
                                onDone = { if (index == questions.lastIndex) verifyAnswers() }
                            )
                        }
                        ModernButton(
                            text = "Verify answers",
                            onClick = { verifyAnswers() },
                            modifier = Modifier.fillMaxWidth(),
                            isLoading = loading
                        )
                    }

                    ForgotPinStep.NewPin -> {
                        ModernInput(
                            value = newPin,
                            onValueChange = { newPin = it.filter(Char::isDigit).take(6) },
                            placeholder = "New 6-digit PIN",
                            label = "NEW PIN",
                            isPassword = true,
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Next
                        )
                        ModernInput(
                            value = confirmPin,
                            onValueChange = { confirmPin = it.filter(Char::isDigit).take(6) },
                            placeholder = "Confirm new PIN",
                            label = "CONFIRM PIN",
                            isPassword = true,
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done,
                            onDone = { resetPin() }
                        )
                        ModernButton(
                            text = "Reset PIN",
                            onClick = { resetPin() },
                            modifier = Modifier.fillMaxWidth(),
                            isLoading = loading
                        )
                    }

                    ForgotPinStep.Support -> {
                        Icon(Icons.Default.SupportAgent, null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = message ?: "A support ticket has been opened. A system administrator will verify and reset your PIN.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ModernButton(
                            text = "Back to sign in",
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    ForgotPinStep.Success -> {
                        Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = message ?: "PIN reset successfully. Sign in with your new PIN.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ModernButton(
                            text = "Sign in",
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                error?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        TextButton(onClick = onBack, enabled = !loading) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Back")
        }
    }
}

private fun JsonElement.objectOrNull(): JsonObject? = runCatching {
    takeIf { it.isJsonObject }?.asJsonObject
}.getOrNull()

private fun JsonElement.dataObject(): JsonObject? = objectOrNull()
    ?.get("data")
    ?.takeIf { it.isJsonObject }
    ?.asJsonObject

private fun JsonObject.stringOf(vararg names: String): String? {
    for (name in names) {
        val value = get(name)
        if (value != null && !value.isJsonNull) {
            return runCatching { value.asString }.getOrNull()?.takeIf { it.isNotBlank() }
        }
    }
    return null
}

private fun JsonObject.intOf(vararg names: String): Int? {
    for (name in names) {
        val value = get(name)
        if (value != null && !value.isJsonNull) {
            runCatching { value.asInt }.getOrNull()?.let { return it }
        }
    }
    return null
}

private fun JsonObject.questionsFromBody(): List<ForgotPinQuestionUi> {
    val array = get("questions")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
    return array.mapNotNull { item ->
        val obj = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
        val id = obj.intOf("id", "question_id") ?: return@mapNotNull null
        val question = obj.stringOf("question_text", "question", "label") ?: "Security question"
        ForgotPinQuestionUi(id = id, question = question)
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
