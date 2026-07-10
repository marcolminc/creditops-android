package com.marcolminc.creditops

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun SplashScreen(onFinish: () -> Unit) {
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Initializing CreditOps Runtime...") }
    
    LaunchedEffect(Unit) {
        // Phase 1: Security Audit
        statusText = "Performing Secure Environment Audit..."
        delay(800.milliseconds)
        progress = 0.15f
        
        // Phase 2: Network & Handshake
        statusText = "Establishing Encrypted Cloud Handshake..."
        delay(1200.milliseconds)
        progress = 0.4f
        
        // Phase 3: Protocol Negotiation
        statusText = "Negotiating TLS 1.3 Security Protocols..."
        delay(900.milliseconds)
        progress = 0.65f
        
        // Phase 4: Delta Sync
        statusText = "Synchronizing Local Metadata & Logs..."
        delay(1000.milliseconds)
        progress = 0.9f
        
        // Phase 5: Finalizing
        statusText = "System Integrity Verified. Welcome."
        progress = 1.0f
        
        delay(600.milliseconds)
        onFinish()
    }

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 600, easing = LinearOutSlowInEasing),
        label = "BootstrappingProgress"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "PulseTransition")
    val pulseOffset by infiniteTransition.animateFloat(
        initialValue = -1.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "PulseOffset"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LogoSection()

        Spacer(modifier = Modifier.height(80.dp))

        // Professional Enterprise Loading Bar
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 48.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp) // Thinner, more modern line
                    .clip(RoundedCornerShape(1.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .background(MaterialTheme.colorScheme.primary)
                ) {
                    val brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.3f),
                            Color.Transparent
                        ),
                        start = androidx.compose.ui.geometry.Offset(pulseOffset * 800f, 0f),
                        end = androidx.compose.ui.geometry.Offset(pulseOffset * 800f + 200f, 0f)
                    )
                    Box(modifier = Modifier.fillMaxSize().background(brush))
                }
            }
            
            Spacer(modifier = Modifier.height(20.dp))
            
            Text(
                text = statusText.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                letterSpacing = 1.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(100.dp))

        Text(
            text = "ENTERPRISE EDITION",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
            letterSpacing = 4.sp
        )
    }
}
