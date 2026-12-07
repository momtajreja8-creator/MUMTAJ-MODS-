package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.security.BiometricAvailability
import com.example.security.BiometricHelper
import com.example.security.VaultSecurityManager
import com.example.ui.viewmodel.VaultLockUiState

@Composable
fun VaultLockScreen(
    lockState: VaultLockUiState,
    userEmail: String?,
    biometricEnabled: Boolean,
    errorMessage: String?,
    cooldownSeconds: Int,
    onSubmitSetupPin: (String) -> Unit,
    onSubmitConfirmSetupPin: (String) -> Unit,
    onCancelSetupConfirm: () -> Unit,
    onSubmitUnlockPin: (String) -> Unit,
    onBiometricSuccess: () -> Unit,
    onClearError: () -> Unit,
    onSignOut: () -> Unit,
    onBiometricPromptVisibilityChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val activity = context as? FragmentActivity
    val biometricAvailability = remember(context) { BiometricHelper.checkAvailability(context) }
    val canUseBiometrics = lockState == VaultLockUiState.Locked &&
        biometricEnabled &&
        biometricAvailability == BiometricAvailability.AVAILABLE &&
        activity != null &&
        cooldownSeconds == 0

    var enteredPin by remember(lockState) { mutableStateOf("") }
    var biometricPromptError by remember { mutableStateOf<String?>(null) }
    var autoTriggeredThisLock by remember(lockState) { mutableStateOf(false) }

    fun triggerBiometric() {
        val fragActivity = activity ?: return
        if (!canUseBiometrics) return
        biometricPromptError = null
        onBiometricPromptVisibilityChange(true)
        BiometricHelper.authenticate(
            activity = fragActivity,
            onSuccess = {
                onBiometricPromptVisibilityChange(false)
                onBiometricSuccess()
            },
            onUsePin = {
                onBiometricPromptVisibilityChange(false)
            },
            onError = { err ->
                onBiometricPromptVisibilityChange(false)
                biometricPromptError = err
            },
        )
    }

    LaunchedEffect(lockState, canUseBiometrics) {
        if (canUseBiometrics && !autoTriggeredThisLock) {
            autoTriggeredThisLock = true
            triggerBiometric()
        }
    }

    // Clear dots after an error
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            enteredPin = ""
        }
    }

    val title = when (lockState) {
        VaultLockUiState.SetupPin -> "Create 4-Digit PIN"
        VaultLockUiState.ConfirmSetupPin -> "Confirm Your PIN"
        VaultLockUiState.Locked -> "Mumtaj Mods Locked"
        VaultLockUiState.LoadingPrefs -> "Securing Vault..."
        VaultLockUiState.Unlocked -> "Unlocked"
    }

    val subtitle = when (lockState) {
        VaultLockUiState.SetupPin -> "Set a private 4-digit PIN to protect your notes."
        VaultLockUiState.ConfirmSetupPin -> "Re-enter the same 4 digits to seal your vault."
        VaultLockUiState.Locked -> if (biometricAvailability == BiometricAvailability.AVAILABLE && biometricEnabled) {
            "Enter your 4-digit PIN or verify with biometrics."
        } else {
            "Enter your 4-digit PIN to view or edit notes."
        }
        else -> ""
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                            MaterialTheme.colorScheme.background,
                        )
                    )
                )
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top account & sign out row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!userEmail.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    TextButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("lock_sign_out_button"),
                    ) {
                        Icon(
                            painter = painterResource(com.example.R.drawable.ic_logout),
                            contentDescription = "Sign out",
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Sign out")
                    }
                }

                // Shield + Title + PIN Dots
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .border(
                                1.5.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (lockState == VaultLockUiState.Locked) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(34.dp),
                            )
                        } else {
                            Icon(
                                painter = painterResource(com.example.R.drawable.ic_shield),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )

                    Spacer(Modifier.height(28.dp))

                    PinDotsIndicator(
                        filledCount = enteredPin.length,
                        hasError = errorMessage != null || cooldownSeconds > 0,
                    )

                    Spacer(Modifier.height(16.dp))

                    val activeError = when {
                        cooldownSeconds > 0 -> "Vault temporarily locked. Try again in ${cooldownSeconds}s."
                        errorMessage != null -> errorMessage
                        biometricPromptError != null -> biometricPromptError
                        else -> null
                    }

                    AnimatedVisibility(visible = activeError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(
                                text = activeError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }

                    if (lockState == VaultLockUiState.ConfirmSetupPin) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                enteredPin = ""
                                onCancelSetupConfirm()
                            },
                            modifier = Modifier.testTag("reset_setup_pin_button"),
                        ) {
                            Text("Start PIN over")
                        }
                    }
                }

                // Custom 4-digit keypad
                val keypadEnabled = cooldownSeconds == 0 && lockState != VaultLockUiState.LoadingPrefs
                PinKeypad(
                    enabled = keypadEnabled,
                    showBiometricKey = canUseBiometrics,
                    onDigitClick = { digit ->
                        if (enteredPin.length < VaultSecurityManager.PIN_LENGTH) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClearError()
                            biometricPromptError = null
                            val next = enteredPin + digit
                            enteredPin = next
                            if (next.length == VaultSecurityManager.PIN_LENGTH) {
                                when (lockState) {
                                    VaultLockUiState.SetupPin -> {
                                        enteredPin = ""
                                        onSubmitSetupPin(next)
                                    }
                                    VaultLockUiState.ConfirmSetupPin -> {
                                        enteredPin = ""
                                        onSubmitConfirmSetupPin(next)
                                    }
                                    VaultLockUiState.Locked -> {
                                        onSubmitUnlockPin(next)
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    },
                    onBackspaceClick = {
                        if (enteredPin.isNotEmpty()) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            enteredPin = enteredPin.dropLast(1)
                        }
                    },
                    onBiometricClick = { triggerBiometric() },
                )
            }
        }
    }
}

@Composable
fun PinDotsIndicator(
    filledCount: Int,
    hasError: Boolean = false,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.testTag("pin_dots_indicator"),
    ) {
        repeat(VaultSecurityManager.PIN_LENGTH) { index ->
            val filled = index < filledCount
            val scale by animateFloatAsState(
                targetValue = if (filled) 1.18f else 1f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "pinDotScale",
            )
            val color by animateColorAsState(
                targetValue = when {
                    hasError -> MaterialTheme.colorScheme.error
                    filled -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outline
                },
                label = "pinDotColor",
            )
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(if (filled) color else color.copy(alpha = 0.15f))
                    .border(
                        width = 1.5.dp,
                        color = color,
                        shape = CircleShape,
                    )
            )
        }
    }
}

@Composable
fun PinKeypad(
    enabled: Boolean,
    showBiometricKey: Boolean,
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    onBiometricClick: () -> Unit,
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
    )
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(bottom = 8.dp),
    ) {
        rows.forEach { rowDigits ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowDigits.forEach { digit ->
                    DigitKeyButton(
                        digit = digit,
                        enabled = enabled,
                        onClick = { onDigitClick(digit) },
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBiometricKey) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(72.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(enabled = enabled, onClick = onBiometricClick)
                        .testTag("pin_biometric_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(com.example.R.drawable.ic_fingerprint),
                            contentDescription = "Unlock with biometrics",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(72.dp))
            }

            DigitKeyButton(
                digit = "0",
                enabled = enabled,
                onClick = { onDigitClick("0") },
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = CircleShape,
                modifier = Modifier
                    .size(72.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable(enabled = enabled, onClick = onBackspaceClick)
                    .testTag("pin_backspace_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(com.example.R.drawable.ic_backspace),
                        contentDescription = "Delete digit",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DigitKeyButton(
    digit: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shape = CircleShape,
        modifier = Modifier
            .size(72.dp)
            .minimumInteractiveComponentSize()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape,
            )
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("pin_key_$digit"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                ),
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                },
            )
        }
    }
}
