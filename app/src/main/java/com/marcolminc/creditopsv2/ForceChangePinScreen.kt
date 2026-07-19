package com.marcolminc.creditopsv2

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private val DefaultSecurityQuestionPrompts = listOf(
    "What was the name of your first school?",
    "What is the name of the street or area where you grew up?",
    "What is your mother's middle name?",
    "What was your childhood nickname?",
    "What is the name of your best childhood friend?"
)

@Composable
fun ForceChangePinScreen(
    user: User,
    onPinChanged: (User) -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var securityAnswers by remember { mutableStateOf(List(DefaultSecurityQuestionPrompts.size) { "" }) }
    var pinStepComplete by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    fun authHeaderOrError(): String? {
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            error = "Session expired. Sign in again."
        }
        return auth
    }

    fun pinValidationError(): String? = when {
        currentPin.length != 6 || currentPin.any { !it.isDigit() } -> "Enter your current temporary PIN."
        newPin.length != 6 || newPin.any { !it.isDigit() } -> "New PIN must be exactly 6 digits."
        confirmPin != newPin -> "Confirm PIN must match the new PIN."
        currentPin == newPin -> "New PIN must be different from the temporary PIN."
        else -> null
    }

    fun securityValidationError(): String? = when {
        securityAnswers.any { it.trim().length < 3 } -> "Answer all five security questions using at least 3 characters each."
        securityAnswers.map { it.trim().lowercase() }.distinct().size < securityAnswers.size -> "Security answers must not be repeated."
        else -> null
    }

    fun submitPin() {
        val auth = authHeaderOrError() ?: return
        val validation = pinValidationError()
        if (validation != null) {
            error = validation
            return
        }

        keyboardController?.hide()
        focusManager.clearFocus()
        loading = true
        error = null
        successMessage = null

        scope.launch {
            try {
                val response = NetworkClient.api.changeOwnPin(
                    authorization = auth,
                    request = ChangePinRequest(
                        currentPin = currentPin,
                        newPin = newPin,
                        newPinConfirmation = confirmPin
                    )
                )

                if (response.isSuccessful) {
                    pinStepComplete = true
                    successMessage = "PIN saved. Now secure your account recovery."
                    currentPin = ""
                    newPin = ""
                    confirmPin = ""
                } else {
                    error = response.errorBody()?.string()?.takeIf { it.isNotBlank() }
                        ?: "Could not change PIN. Check the current temporary PIN and try again."
                }
            } catch (e: Exception) {
                error = "Could not change PIN: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    fun submitSecurityQuestions() {
        val auth = authHeaderOrError() ?: return
        val validation = securityValidationError()
        if (validation != null) {
            error = validation
            return
        }

        keyboardController?.hide()
        focusManager.clearFocus()
        loading = true
        error = null
        successMessage = null

        scope.launch {
            try {
                val response = NetworkClient.api.setupSecurityQuestions(
                    authorization = auth,
                    request = SecurityQuestionsSetupRequest(
                        questions = DefaultSecurityQuestionPrompts.mapIndexed { index, prompt ->
                            SecurityQuestionAnswerRequest(
                                questionText = prompt,
                                questionKey = "default_${index + 1}",
                                answer = securityAnswers[index].trim()
                            )
                        }
                    )
                )

                if (response.isSuccessful) {
                    val updated = user.copy(mustChangePin = false, securityQuestionsSet = true)
                    sessionManager.saveUser(updated)
                    RecoverySetupState.markCompleted(context, user.id)
                    onPinChanged(updated)
                } else {
                    error = response.errorBody()?.string()?.takeIf { it.isNotBlank() }
                        ?: "Could not save security questions. Try again."
                }
            } catch (e: Exception) {
                error = "Could not save security questions: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Icon(
                            imageVector = if (pinStepComplete) Icons.Default.Security else Icons.Default.LockReset,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(58.dp)
                        )
                        Text(
                            text = if (pinStepComplete) "Recovery Setup" else "Change PIN",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (pinStepComplete) {
                                "Answer five questions. These will help recover your account from a known registered device."
                            } else {
                                "${user.name}, set a private 6-digit PIN before continuing."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                        )

                        if (!pinStepComplete) {
                            ModernInput(
                                value = currentPin,
                                onValueChange = { currentPin = it.filter(Char::isDigit).take(6) },
                                placeholder = "Temporary PIN",
                                label = "Current PIN",
                                isPassword = true,
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Next
                            )

                            ModernInput(
                                value = newPin,
                                onValueChange = { newPin = it.filter(Char::isDigit).take(6) },
                                placeholder = "New 6-digit PIN",
                                label = "New PIN",
                                isPassword = true,
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Next
                            )

                            ModernInput(
                                value = confirmPin,
                                onValueChange = { confirmPin = it.filter(Char::isDigit).take(6) },
                                placeholder = "Confirm new PIN",
                                label = "Confirm PIN",
                                isPassword = true,
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done,
                                onDone = { submitPin() }
                            )
                        } else {
                            DefaultSecurityQuestionPrompts.forEachIndexed { index, prompt ->
                                ModernInput(
                                    value = securityAnswers[index],
                                    onValueChange = { value ->
                                        securityAnswers = securityAnswers.toMutableList().also { answers ->
                                            answers[index] = value.take(80)
                                        }
                                    },
                                    placeholder = "Your answer",
                                    label = prompt.uppercase(),
                                    keyboardType = KeyboardType.Text,
                                    imeAction = if (index == DefaultSecurityQuestionPrompts.lastIndex) ImeAction.Done else ImeAction.Next,
                                    onDone = { submitSecurityQuestions() }
                                )
                            }
                        }

                        successMessage?.let {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        error?.let {
                            Text(
                                text = it,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        ModernButton(
                            text = if (pinStepComplete) "Save Recovery Questions" else "Save PIN",
                            onClick = { if (pinStepComplete) submitSecurityQuestions() else submitPin() },
                            modifier = Modifier.fillMaxWidth(),
                            isLoading = loading
                        )

                        TextButton(
                            onClick = {
                                sessionManager.clear()
                                onLogout()
                            },
                            enabled = !loading
                        ) {
                            Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign out")
                        }
                    }
                }
            }
        }
    }
}
