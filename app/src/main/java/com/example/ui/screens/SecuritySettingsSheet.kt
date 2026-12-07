package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.security.BiometricAvailability
import com.example.security.BiometricHelper
import com.example.security.VaultSecurityPrefs
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecuritySettingsSheet(
    userEmail: String?,
    prefs: VaultSecurityPrefs?,
    onDismiss: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleAutoLock: (Boolean) -> Unit,
    onVerifyCurrentPin: suspend (String) -> Boolean,
    onChangePin: (String) -> Unit,
    onLockVaultNow: () -> Unit,
    onSignOut: () -> Unit,
    onCopyFeedback: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val biometricAvailability = remember(context) { BiometricHelper.checkAvailability(context) }

    var showChangePinForm by remember { mutableStateOf(false) }
    var currentPinInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var pinChangeError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
        ) {
            Text(
                text = "Security & Developer",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!userEmail.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Signed in as $userEmail",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(20.dp))

            // Biometric toggle
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_fingerprint),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Biometric Unlock",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = when (biometricAvailability) {
                                        BiometricAvailability.AVAILABLE -> "Unlock with fingerprint or face"
                                        BiometricAvailability.NOT_ENROLLED -> "No biometrics enrolled on this device"
                                        BiometricAvailability.UNAVAILABLE -> "Biometric hardware unavailable"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = (prefs?.biometricEnabled ?: true) &&
                                biometricAvailability == BiometricAvailability.AVAILABLE,
                            onCheckedChange = onToggleBiometric,
                            enabled = biometricAvailability == BiometricAvailability.AVAILABLE,
                            modifier = Modifier.testTag("biometric_toggle_switch"),
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_lock_clock),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Auto-Lock on Exit",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "Re-lock notes whenever app moves to background",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = prefs?.autoLockOnBackground ?: true,
                            onCheckedChange = onToggleAutoLock,
                            modifier = Modifier.testTag("autolock_toggle_switch"),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Change PIN expandable form
            OutlinedButton(
                onClick = {
                    showChangePinForm = !showChangePinForm
                    pinChangeError = null
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("change_pin_toggle_button"),
            ) {
                Icon(painterResource(R.drawable.ic_key), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (showChangePinForm) "Cancel PIN Change" else "Change 4-Digit PIN")
            }

            if (showChangePinForm) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = currentPinInput,
                            onValueChange = { value ->
                                if (value.length <= 4 && value.all { it.isDigit() }) {
                                    currentPinInput = value
                                }
                            },
                            label = { Text("Current 4-digit PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("current_pin_input"),
                        )
                        OutlinedTextField(
                            value = newPinInput,
                            onValueChange = { value ->
                                if (value.length <= 4 && value.all { it.isDigit() }) {
                                    newPinInput = value
                                }
                            },
                            label = { Text("New 4-digit PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_pin_input"),
                        )
                        OutlinedTextField(
                            value = confirmPinInput,
                            onValueChange = { value ->
                                if (value.length <= 4 && value.all { it.isDigit() }) {
                                    confirmPinInput = value
                                }
                            },
                            label = { Text("Confirm new 4-digit PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confirm_new_pin_input"),
                        )

                        if (pinChangeError != null) {
                            Text(
                                text = pinChangeError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }

                        Button(
                            onClick = {
                                if (currentPinInput.length != 4 || newPinInput.length != 4 || confirmPinInput.length != 4) {
                                    pinChangeError = "All PIN fields must be 4 digits."
                                    return@Button
                                }
                                if (newPinInput != confirmPinInput) {
                                    pinChangeError = "New PINs do not match."
                                    return@Button
                                }
                                scope.launch {
                                    val valid = onVerifyCurrentPin(currentPinInput)
                                    if (!valid) {
                                        pinChangeError = "Current PIN is incorrect."
                                    } else {
                                        onChangePin(newPinInput)
                                        showChangePinForm = false
                                        currentPinInput = ""
                                        newPinInput = ""
                                        confirmPinInput = ""
                                        pinChangeError = null
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_new_pin_button"),
                        ) {
                            Text("Update PIN")
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Developer Contact Details (Email + Phone 9700761186)
            DeveloperInfoCard(
                onCopy = { label, value ->
                    copyText(context, label, value)
                    onCopyFeedback("$label copied")
                }
            )

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = {
                        onDismiss()
                        onLockVaultNow()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_lock_now_button"),
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Lock Now")
                }

                TextButton(
                    onClick = {
                        onDismiss()
                        onSignOut()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_sign_out_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_logout),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Sign Out")
                }
            }
        }
    }
}
