package com.example.security

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val Context.vaultSecurityDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "vault_security_prefs"
)

data class VaultSecurityPrefs(
    val hasPinConfigured: Boolean = false,
    val biometricEnabled: Boolean = true,
    val autoLockOnBackground: Boolean = true,
    val failedAttempts: Int = 0,
    val lockoutUntilEpochMs: Long = 0L,
    val savedAppPackages: Set<String> = emptySet(),
)

sealed interface PinVerificationResult {
    data object Success : PinVerificationResult
    data class Incorrect(val attemptsRemaining: Int) : PinVerificationResult
    data class LockedOut(val lockoutUntilEpochMs: Long) : PinVerificationResult
}

class VaultSecurityManager(private val appContext: Context) {

    private fun pinHashKey(uid: String) = stringPreferencesKey("pin_hash_$uid")
    private fun pinSaltKey(uid: String) = stringPreferencesKey("pin_salt_$uid")
    private fun biometricKey(uid: String) = booleanPreferencesKey("biometric_enabled_$uid")
    private fun autoLockKey(uid: String) = booleanPreferencesKey("auto_lock_enabled_$uid")
    private fun failedAttemptsKey(uid: String) = intPreferencesKey("failed_attempts_$uid")
    private fun lockoutUntilKey(uid: String) = longPreferencesKey("lockout_until_$uid")
    private fun savedAppsKey(uid: String) = stringSetPreferencesKey("saved_apps_$uid")

    fun observePrefs(uid: String): Flow<VaultSecurityPrefs> {
        return appContext.vaultSecurityDataStore.data.map { prefs ->
            VaultSecurityPrefs(
                hasPinConfigured = !prefs[pinHashKey(uid)].isNullOrBlank() &&
                    !prefs[pinSaltKey(uid)].isNullOrBlank(),
                biometricEnabled = prefs[biometricKey(uid)] ?: true,
                autoLockOnBackground = prefs[autoLockKey(uid)] ?: true,
                failedAttempts = prefs[failedAttemptsKey(uid)] ?: 0,
                lockoutUntilEpochMs = prefs[lockoutUntilKey(uid)] ?: 0L,
                savedAppPackages = prefs[savedAppsKey(uid)] ?: emptySet(),
            )
        }
    }

    suspend fun setPin(uid: String, pin: String) {
        require(pin.length == PIN_LENGTH && pin.all { it.isDigit() }) {
            "PIN must be exactly $PIN_LENGTH digits."
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin.toCharArray(), salt)
        appContext.vaultSecurityDataStore.edit { prefs ->
            prefs[pinSaltKey(uid)] = Base64.encodeToString(salt, Base64.NO_WRAP)
            prefs[pinHashKey(uid)] = Base64.encodeToString(hash, Base64.NO_WRAP)
            prefs[failedAttemptsKey(uid)] = 0
            prefs[lockoutUntilKey(uid)] = 0L
        }
    }

    suspend fun verifyPin(uid: String, pin: String): PinVerificationResult {
        val prefs = appContext.vaultSecurityDataStore.data.first()
        val now = System.currentTimeMillis()
        val lockoutUntil = prefs[lockoutUntilKey(uid)] ?: 0L
        if (lockoutUntil > now) {
            return PinVerificationResult.LockedOut(lockoutUntil)
        }

        val storedHashStr = prefs[pinHashKey(uid)] ?: return PinVerificationResult.Incorrect(MAX_FAILED_ATTEMPTS)
        val storedSaltStr = prefs[pinSaltKey(uid)] ?: return PinVerificationResult.Incorrect(MAX_FAILED_ATTEMPTS)

        val storedHash = Base64.decode(storedHashStr, Base64.NO_WRAP)
        val salt = Base64.decode(storedSaltStr, Base64.NO_WRAP)
        val candidateHash = pbkdf2(pin.toCharArray(), salt)

        return if (MessageDigest.isEqual(storedHash, candidateHash)) {
            appContext.vaultSecurityDataStore.edit { mutablePrefs ->
                mutablePrefs[failedAttemptsKey(uid)] = 0
                mutablePrefs[lockoutUntilKey(uid)] = 0L
            }
            PinVerificationResult.Success
        } else {
            val newFailures = (prefs[failedAttemptsKey(uid)] ?: 0) + 1
            if (newFailures >= MAX_FAILED_ATTEMPTS) {
                val until = now + LOCKOUT_DURATION_MS
                appContext.vaultSecurityDataStore.edit { mutablePrefs ->
                    mutablePrefs[failedAttemptsKey(uid)] = 0
                    mutablePrefs[lockoutUntilKey(uid)] = until
                }
                PinVerificationResult.LockedOut(until)
            } else {
                appContext.vaultSecurityDataStore.edit { mutablePrefs ->
                    mutablePrefs[failedAttemptsKey(uid)] = newFailures
                }
                PinVerificationResult.Incorrect(MAX_FAILED_ATTEMPTS - newFailures)
            }
        }
    }

    suspend fun resetFailedAttempts(uid: String) {
        appContext.vaultSecurityDataStore.edit { prefs ->
            prefs[failedAttemptsKey(uid)] = 0
            prefs[lockoutUntilKey(uid)] = 0L
        }
    }

    suspend fun setBiometricEnabled(uid: String, enabled: Boolean) {
        appContext.vaultSecurityDataStore.edit { prefs ->
            prefs[biometricKey(uid)] = enabled
        }
    }

    suspend fun setAutoLockOnBackground(uid: String, enabled: Boolean) {
        appContext.vaultSecurityDataStore.edit { prefs ->
            prefs[autoLockKey(uid)] = enabled
        }
    }

    suspend fun addVaultApp(uid: String, packageName: String) {
        appContext.vaultSecurityDataStore.edit { prefs ->
            val current = prefs[savedAppsKey(uid)] ?: emptySet()
            prefs[savedAppsKey(uid)] = current + packageName
        }
    }

    suspend fun removeVaultApp(uid: String, packageName: String) {
        appContext.vaultSecurityDataStore.edit { prefs ->
            val current = prefs[savedAppsKey(uid)] ?: emptySet()
            prefs[savedAppsKey(uid)] = current - packageName
        }
    }

    private fun pbkdf2(chars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, HASH_BITS)
        chars.fill('\u0000')
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
    }

    companion object {
        const val PIN_LENGTH = 4
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MS = 30_000L
        private const val PBKDF2_ITERATIONS = 10_000
        private const val HASH_BITS = 256
    }
}
