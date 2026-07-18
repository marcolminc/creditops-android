package com.marcolminc.creditopsv2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private val RecoveryReminderQuestionPrompts = listOf(
    "What was the name of your first school?",
    "What is the name of the street or area where you grew up?",
    "What is your mother's middle name?",
    "What was your childhood nickname?",
    "What is the name of your best childhood friend?"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoverySetupReminderDialog(
    user: User,
    onDismiss: () -> Unit,
    onCompleted: (User) -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var answers by remember(user.id) { mutableStateOf(List(RecoveryReminderQuestionPrompts.size) { "" }) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun validationError(): String? = when {
        answers.any { it.trim().length < 3 } -> "Answer all five recovery questions using at least 3 characters each."
        answers.map { it.trim().lowercase() }.distinct().size < answers.size -> "Recovery answers must not be repeated."
        else -> null
    }

    fun submit() {
        val validation = validationError()
        if (validation != null) {
            error = validation
            return
        }
        val auth = sessionManager.getAuthHeader()
        if (auth == null) {
            error = "Session expired. Sign in again."
            return
        }

        focusManager.clearFocus()
        loading = true
        error = null
        scope.launch {
            try {
                val response = NetworkClient.api.setupSecurityQuestions(
                    authorization = auth,
                    request = SecurityQuestionsSetupRequest(
                        questions = RecoveryReminderQuestionPrompts.mapIndexed { index, prompt ->
                            SecurityQuestionAnswerRequest(
                                questionText = prompt,
                                questionKey = "default_${index + 1}",
                                answer = answers[index].trim()
                            )
                        }
                    )
                )
                if (response.isSuccessful) {
                    RecoverySetupState.markCompleted(context, user.id)
                    val updated = user.copy(securityQuestionsSet = true)
                    sessionManager.saveUser(updated)
                    onCompleted(updated)
                } else {
                    error = response.errorBody()?.string()?.takeIf { it.isNotBlank() }
                        ?: "Could not save recovery questions. Try again."
                }
            } catch (e: Exception) {
                error = "Could not save recovery questions: ${e.message ?: e::class.java.simpleName}"
            } finally {
                loading = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f))
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        modifier = Modifier.size(46.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Security, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp)
                    ) {
                        Text("Account Recovery Setup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Complete this once so your account can be recovered from a known device.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                    }
                    IconButton(onClick = onDismiss, enabled = !loading) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss")
                    }
                }

                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    RecoveryReminderQuestionPrompts.forEachIndexed { index, prompt ->
                        OutlinedTextField(
                            value = answers[index],
                            onValueChange = { value ->
                                answers = answers.toMutableList().also { it[index] = value.take(80) }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(prompt) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = if (index == RecoveryReminderQuestionPrompts.lastIndex) ImeAction.Done else ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                }

                Button(
                    onClick = { submit() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    enabled = !loading,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.size(10.dp))
                    }
                    Text("Save Recovery Questions", fontWeight = FontWeight.Bold)
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !loading,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f))
                ) {
                    Text("Remind me next login")
                }
            }
        }
    }
}