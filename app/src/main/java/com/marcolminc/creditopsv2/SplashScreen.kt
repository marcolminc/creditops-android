package com.marcolminc.creditopsv2

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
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
    var isPulsing by remember { mutableStateOf(false) }
    
    LaunchedEffect(Unit) {
        // Phase 1: Security Audit
        statusText = "Performing Secure Environment Audit..."
        delay(800.milliseconds)
        progress = 0.15f
        isPulsing = true
        delay(600.milliseconds) 
        isPulsing = false
        
        // Phase 2: Network & Handshake
        statusText = "Establishing Encrypted Cloud Handshake..."
        delay(1000.milliseconds)
        progress = 0.4f
        isPulsing = true
        delay(500.milliseconds)
        isPulsing = false
        
        // Phase 3: Protocol Negotiation
        statusText = "Negotiating TLS 1.3 Security Protocols..."
        delay(800.milliseconds)
        progress = 0.65f
        isPulsing = true
        delay(400.milliseconds)
        isPulsing = false
        
        // Phase 4: Delta Sync
        statusText = "Synchronizing Local Metadata & Logs..."
        delay(800.milliseconds)
        progress = 0.9f
        isPulsing = true
        delay(300.milliseconds)
        isPulsing = false
        
        // Phase 5: Finalizing
        statusText = "System Integrity Verified. Welcome."
        progress = 1.0f
        isPulsing = true
        delay(400.milliseconds)
        onFinish()
    }

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 600, easing = LinearOutSlowInEasing),
        label = "BootstrappingProgress"
    )

    // Pulse Intensity animation (fade in/out)
    val fireIntensity by animateFloatAsState(
        targetValue = if (isPulsing) 1f else 0f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "FireIntensity"
    )

    // Surge offset: Always from far left (-0.5) to far right (1.5)
    // We use a repeatable animation when isPulsing is true to keep it moving L->R
    val infiniteTransition = rememberInfiniteTransition(label = "FireballSurge")
    val surgeOffset by infiniteTransition.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart // Ensures it always goes Left -> Right
        ),
        label = "SurgeOffset"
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

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 48.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                // Background Track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                )

                // Filled portion with "Fireball" surge
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(animatedProgress)
                        .clip(RoundedCornerShape(3.dp))
                ) {
                    // Base color layer
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                    )

                    // The High-Intensity "Fireball" Surge (Left to Right)
                    val fireballBrush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.7f * fireIntensity),
                            MaterialTheme.colorScheme.primary.copy(alpha = fireIntensity),
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.7f * fireIntensity),
                            Color.Transparent
                        ),
                        start = androidx.compose.ui.geometry.Offset(surgeOffset * 1000f - 300f, 0f),
                        end = androidx.compose.ui.geometry.Offset(surgeOffset * 1000f + 100f, 0f)
                    )
                    
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(fireballBrush)
                    )
                }
                
                // Subtle External Glow
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .height(12.dp)
                        .blur(8.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent, 
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.3f * fireIntensity), 
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Text(
                text = statusText.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                letterSpacing = 2.sp,
                fontWeight = FontWeight.ExtraBold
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
