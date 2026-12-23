package com.example.ui.security

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.SecurityHelper
import com.example.ui.theme.CoralRed
import com.example.ui.theme.EmeraldTealLight
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MutedGold
import com.example.ui.theme.PremiumNavy

@Composable
fun AppLockScreen(
    biometricEnabled: Boolean,
    onVerifyPin: (String) -> Boolean,
    onBiometricSuccess: () -> Unit
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val canBio = remember(context, biometricEnabled) {
        biometricEnabled && SecurityHelper.canUseBiometrics(context)
    }

    LaunchedEffect(canBio) {
        if (canBio) {
            SecurityHelper.launchBiometricPrompt(
                context = context,
                onSuccess = onBiometricSuccess,
                onError = { errorMsg = it }
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(PremiumNavy, MidnightNavy)))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(MutedGold.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MutedGold, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text("My Wealth Locked", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Text(
                "Enter your 4-digit vault PIN",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f)
            )
            Spacer(Modifier.height(24.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                repeat(4) { idx ->
                    val filled = idx < pin.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (filled) MutedGold else Color.White.copy(alpha = 0.25f))
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = errorMsg.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = CoralRed,
                modifier = Modifier.height(20.dp)
            )
            Spacer(Modifier.height(20.dp))

            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("BIO", "0", "DEL")
            )
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        row.forEach { key ->
                            when (key) {
                                "BIO" -> {
                                    if (canBio) {
                                        Surface(
                                            shape = CircleShape,
                                            color = EmeraldTealLight.copy(alpha = 0.15f),
                                            modifier = Modifier
                                                .size(68.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    errorMsg = null
                                                    SecurityHelper.launchBiometricPrompt(
                                                        context = context,
                                                        onSuccess = onBiometricSuccess,
                                                        onError = { errorMsg = it }
                                                    )
                                                }
                                                .testTag("lock_biometric_button")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Rounded.Fingerprint,
                                                    contentDescription = "Unlock with biometric",
                                                    tint = EmeraldTealLight,
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        Spacer(Modifier.size(68.dp))
                                    }
                                }
                                "DEL" -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.08f),
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                errorMsg = null
                                                if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                            }
                                            .testTag("lock_backspace_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.AutoMirrored.Rounded.Backspace,
                                                contentDescription = "Delete digit",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.12f),
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                if (pin.length < 4) {
                                                    errorMsg = null
                                                    val next = pin + key
                                                    pin = next
                                                    if (next.length == 4) {
                                                        val ok = onVerifyPin(next)
                                                        if (!ok) {
                                                            errorMsg = "Incorrect PIN. Try again."
                                                            pin = ""
                                                        }
                                                    }
                                                }
                                            }
                                            .testTag("pin_key_$key")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = key,
                                                style = MaterialTheme.typography.headlineMedium,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
