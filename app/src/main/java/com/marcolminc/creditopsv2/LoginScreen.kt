package com.marcolminc.creditopsv2

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    onLoginSuccess: (AuthResponse) -> Unit,
    onForgotPassword: () -> Unit
) {
    var phoneNumber by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionManager = remember { SessionManager(context) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val onSignIn = {
        if (phoneNumber.isNotBlank() && pin.isNotBlank()) {
            isLoading = true
            errorMessage = null
            
            // Auto-hide keyboard and clear focus for immediate feedback visibility
            keyboardController?.hide()
            focusManager.clearFocus()
            
            scope.launch {
                try {
                    val deviceId = sessionManager.getOrCreateDeviceId(context)
                    val deviceName = sessionManager.getDeviceName()
                    val response = NetworkClient.api.login(
                        LoginRequest(
                            phone = phoneNumber,
                            pin = pin,
                            deviceId = deviceId,
                            deviceName = deviceName,
                            platform = sessionManager.getDevicePlatform()
                        )
                    )
                    if (response.isSuccessful && response.body() != null) {
                        val auth = response.body()!!
                        sessionManager.saveAuth(auth)
                        runCatching {
                            NetworkClient.api.registerDevice(
                                authorization = "Bearer ${auth.accessToken}",
                                request = RegisterDeviceRequest(
                                    deviceId = deviceId,
                                    deviceName = deviceName,
                                    platform = sessionManager.getDevicePlatform(),
                                    appVersion = sessionManager.getAppVersion(context),
                                    osVersion = sessionManager.getOsVersion()
                                )
                            )
                        }
                        onLoginSuccess(auth)
                    } else {
                        errorMessage = "Invalid credentials. Please verify your details."
                    }
                } catch (e: Exception) {
                    errorMessage = "Network error. Please try again later."
                } finally {
                    isLoading = false
                }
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
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .imePadding() // Keyboard pushes content up
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Surface with Material 3 subtle shadow
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp, // Minimal shadow/elevation for clean look
                    shadowElevation = 2.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp, 
                        Brush.linearGradient(
                            listOf(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                        )
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LogoSection()

                        Spacer(modifier = Modifier.height(32.dp))

                        Text(
                            text = "Welcome Back",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Enter your credentials to continue",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.padding(top = 8.dp, bottom = 32.dp)
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            ModernInput(
                                value = phoneNumber,
                                onValueChange = { phoneNumber = it },
                                placeholder = "07XX XXX XXX",
                                label = "Phone number",
                                keyboardType = KeyboardType.Phone,
                                imeAction = ImeAction.Next
                            )

                            ModernInput(
                                value = pin,
                                onValueChange = { pin = it },
                                placeholder = "••••••",
                                label = "Security PIN",
                                isPassword = true,
                                keyboardType = KeyboardType.NumberPassword,
                                imeAction = ImeAction.Done,
                                onDone = onSignIn,
                                trailingAction = {
                                    TextButton(onClick = onForgotPassword) {
                                        Text(
                                            "Forgot?",
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            )
                        }
                        
                        if (errorMessage != null) {
                            Text(
                                text = errorMessage!!,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 16.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(32.dp))

                        ModernButton(
                            text = "Sign In",
                            onClick = onSignIn,
                            modifier = Modifier.fillMaxWidth(),
                            isLoading = isLoading
                        )
                    }
                }
            }

            // Fixed Copyright text at bottom, outside of scrolling column
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 24.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Text(
                    text = "© Thomas Copyright 2026",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun LoginScreenPreview() {
    LoginScreen(onLoginSuccess = {}, onForgotPassword = {})
}
