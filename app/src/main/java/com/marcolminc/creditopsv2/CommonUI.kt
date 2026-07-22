package com.marcolminc.creditopsv2

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Base Palette (Shared)
val PrimaryTeal = Color(0xFF00695C)
val PrimaryTealDark = Color(0xFF4DB6AC)

// Semantic Colors - Light
val LightSuccess = Color(0xFF2E7D32)
val LightWarning = Color(0xFFEF6C00)
val LightError = Color(0xFFC62828)
val LightInfo = Color(0xFF1565C0)
val LightMuted = Color(0xFF546E7A)

// Semantic Colors - Dark
val DarkSuccess = Color(0xFF81C784)
val DarkWarning = Color(0xFFFFD54F)
val DarkError = Color(0xFFE57373)
val DarkInfo = Color(0xFF64B5F6)
val DarkMuted = Color(0xFF90A4AE)

@Composable
fun LogoSection(
    modifier: Modifier = Modifier,
    showText: Boolean = true,
    subtitle: String? = null
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier.size(80.dp),
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(24.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f),
                    modifier = Modifier.fillMaxSize(0.7f)
                )
                Icon(
                    imageVector = Icons.Default.AllInclusive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        
        if (showText) {
            Spacer(modifier = Modifier.height(20.dp))
            
            Text(
                text = "CreditOps",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (!isSystemInDarkTheme()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                letterSpacing = (-1).sp
            )
        }

        subtitle?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
fun ModernInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    label: String,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Default,
    onDone: (() -> Unit)? = null,
    trailingAction: @Composable (() -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 1.sp
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)) },
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f),
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
            ),
            trailingIcon = trailingAction,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
        )
    }
}

@Composable
fun ModernButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false
) {
    val infiniteTransition = rememberInfiniteTransition(label = "Loading")
    val dotCount by infiniteTransition.animateValue(
        initialValue = 0,
        targetValue = 4,
        typeConverter = Int.VectorConverter,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "Dots"
    )

    Button(
        onClick = if (isLoading) ({}) else onClick,
        modifier = modifier.height(60.dp),
        enabled = !isLoading,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
    ) {
        if (isLoading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(text = ".".repeat(dotCount % 4), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        } else {
            Text(text = text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SkeletonBox(
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(8.dp)
) {
    val infiniteTransition = rememberInfiniteTransition(label = "Skeleton")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Alpha"
    )

    Box(
        modifier = modifier
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha),
                shape = shape
            )
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    onLogout: () -> Unit,
    onToggleTheme: () -> Unit,
    onNavigateTo: (Screen) -> Unit,
    notificationCount: Int = 0,
    onNotifications: () -> Unit = {},
    showActions: Boolean = true,
    customActions: @Composable RowScope.() -> Unit = {}
) {
    var showMenu by remember { mutableStateOf(false) }

    CenterAlignedTopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Default.Menu, contentDescription = "Menu", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
            
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
            ) {
                DropdownMenuItem(
                    text = { Text("Theme: Toggle Mode") },
                    onClick = { showMenu = false; onToggleTheme() },
                    leadingIcon = { Icon(Icons.Default.Brightness6, null) }
                )
                DropdownMenuItem(
                    text = { Text("Help Center") },
                    onClick = { showMenu = false; onNavigateTo(Screen.Help) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, null) }
                )
                DropdownMenuItem(
                    text = { Text("Feedback") },
                    onClick = { showMenu = false; onNavigateTo(Screen.Feedback) },
                    leadingIcon = { Icon(Icons.Default.Feedback, null) }
                )
                DropdownMenuItem(
                    text = { Text("Report Issue") },
                    onClick = { showMenu = false; onNavigateTo(Screen.Complaints) },
                    leadingIcon = { Icon(Icons.Default.ReportProblem, null) }
                )
                DropdownMenuItem(
                    text = { Text("Contact Us") },
                    onClick = { showMenu = false; onNavigateTo(Screen.Contacts) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.ContactSupport, null) }
                )
                DropdownMenuItem(
                    text = { Text("Privacy Policy") },
                    onClick = { showMenu = false; onNavigateTo(Screen.PrivacyPolicy) },
                    leadingIcon = { Icon(Icons.Default.PrivacyTip, null) }
                )
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Logout", color = MaterialTheme.colorScheme.error) },
                    onClick = { showMenu = false; onLogout() },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, null, tint = MaterialTheme.colorScheme.error) }
                )
            }
        },
        actions = {
            customActions()
            if (showActions && onBack == null) {
                IconButton(onClick = onNotifications) {
                    if (notificationCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge {
                                    Text(if (notificationCount > 99) "99+" else notificationCount.toString())
                                }
                            }
                        ) {
                            Icon(
                                Icons.Default.NotificationsNone,
                                contentDescription = "Notifications",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        Icon(
                            Icons.Default.NotificationsNone,
                            contentDescription = "Notifications",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        )
    )
}
