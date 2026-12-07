package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PrivateNoteRepository
import com.example.model.NoteCategories
import com.example.model.PrivateNote
import com.example.model.UiState
import com.example.security.PinVerificationResult
import com.example.security.VaultSecurityManager
import com.example.security.VaultSecurityPrefs
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class VaultFilter {
    ALL,
    PINNED,
}

sealed interface VaultLockUiState {
    data object LoadingPrefs : VaultLockUiState
    data object SetupPin : VaultLockUiState
    data object ConfirmSetupPin : VaultLockUiState
    data object Locked : VaultLockUiState
    data object Unlocked : VaultLockUiState
}

class VaultViewModel(
    private val repository: PrivateNoteRepository,
    private val securityManager: VaultSecurityManager,
    val currentUserId: String,
) : ViewModel() {

    private val _securityPrefs = securityManager.observePrefs(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null,
        )
    val securityPrefs: StateFlow<VaultSecurityPrefs?> = _securityPrefs

    private val _isUnlocked = MutableStateFlow(false)
    private val _setupDraftPin = MutableStateFlow<String?>(null)
    private val _lockError = MutableStateFlow<String?>(null)
    val lockError: StateFlow<String?> = _lockError.asStateFlow()

    private val _cooldownSeconds = MutableStateFlow(0)
    val cooldownSeconds: StateFlow<Int> = _cooldownSeconds.asStateFlow()

    val lockState: StateFlow<VaultLockUiState> = combine(
        _securityPrefs,
        _isUnlocked,
        _setupDraftPin,
    ) { prefs, unlocked, draftPin ->
        when {
            prefs == null -> VaultLockUiState.LoadingPrefs
            !prefs.hasPinConfigured && draftPin == null -> VaultLockUiState.SetupPin
            !prefs.hasPinConfigured && draftPin != null -> VaultLockUiState.ConfirmSetupPin
            unlocked -> VaultLockUiState.Unlocked
            else -> VaultLockUiState.Locked
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = VaultLockUiState.LoadingPrefs,
    )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    private val _pinnedOnly = MutableStateFlow(false)
    val pinnedOnly: StateFlow<Boolean> = _pinnedOnly.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val rawNotesState: StateFlow<UiState<List<PrivateNote>>> =
        repository.observeNotes(currentUserId)
            .map<List<PrivateNote>, UiState<List<PrivateNote>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing private notes", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Unable to load private notes."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val availableCategories: StateFlow<List<String>> = rawNotesState.map { state ->
        val custom = (state as? UiState.Success)?.data
            ?.map { NoteCategories.normalize(it.category) }
            ?.distinct()
            .orEmpty()
        (NoteCategories.PRESETS + custom).distinct()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = NoteCategories.PRESETS,
    )

    val filteredNotesState: StateFlow<UiState<List<PrivateNote>>> = combine(
        rawNotesState,
        _searchQuery,
        _selectedCategory,
        _pinnedOnly,
    ) { notesState, query, category, pinnedOnly ->
        when (notesState) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> notesState
            is UiState.Success -> {
                val trimmed = query.trim().lowercase()
                val filtered = notesState.data.filter { note ->
                    val matchesSearch = trimmed.isEmpty() ||
                        note.title.lowercase().contains(trimmed) ||
                        note.body.lowercase().contains(trimmed) ||
                        note.category.lowercase().contains(trimmed)
                    val matchesCategory = category == null ||
                        NoteCategories.normalize(note.category).equals(category, ignoreCase = true)
                    val matchesPinned = !pinnedOnly || note.pinned
                    matchesSearch && matchesCategory && matchesPinned
                }
                UiState.Success(filtered)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
    )

    val allNotesCount: StateFlow<Int> = rawNotesState.map { state ->
        (state as? UiState.Success)?.data?.size ?: 0
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = 0,
    )

    init {
        viewModelScope.launch {
            while (true) {
                val lockoutUntil = _securityPrefs.value?.lockoutUntilEpochMs ?: 0L
                val remainingMs = lockoutUntil - System.currentTimeMillis()
                if (remainingMs > 0) {
                    _cooldownSeconds.value = ((remainingMs + 999L) / 1000L).toInt()
                } else {
                    if (_cooldownSeconds.value != 0) {
                        _cooldownSeconds.value = 0
                    }
                }
                delay(500L)
            }
        }
    }

    fun submitSetupPin(pin: String) {
        if (pin.length != VaultSecurityManager.PIN_LENGTH) return
        _lockError.value = null
        _setupDraftPin.value = pin
    }

    fun submitConfirmSetupPin(confirmPin: String) {
        val draft = _setupDraftPin.value ?: return
        if (confirmPin.length != VaultSecurityManager.PIN_LENGTH) return
        if (confirmPin != draft) {
            _lockError.value = "PINs did not match. Please try again."
            _setupDraftPin.value = null
            return
        }
        viewModelScope.launch {
            securityManager.setPin(currentUserId, confirmPin)
            _setupDraftPin.value = null
            _lockError.value = null
            _isUnlocked.value = true
        }
    }

    fun cancelSetupConfirm() {
        _setupDraftPin.value = null
        _lockError.value = null
    }

    fun submitUnlockPin(pin: String) {
        if (pin.length != VaultSecurityManager.PIN_LENGTH) return
        viewModelScope.launch {
            when (val result = securityManager.verifyPin(currentUserId, pin)) {
                is PinVerificationResult.Success -> {
                    _lockError.value = null
                    _cooldownSeconds.value = 0
                    _isUnlocked.value = true
                }
                is PinVerificationResult.Incorrect -> {
                    _lockError.value = "Incorrect PIN. ${result.attemptsRemaining} attempts left."
                }
                is PinVerificationResult.LockedOut -> {
                    val secs = ((result.lockoutUntilEpochMs - System.currentTimeMillis() + 999L) / 1000L)
                        .coerceAtLeast(1L).toInt()
                    _cooldownSeconds.value = secs
                    _lockError.value = "Too many attempts. Wait ${secs}s."
                }
            }
        }
    }

    fun unlockWithBiometric() {
        viewModelScope.launch {
            securityManager.resetFailedAttempts(currentUserId)
            _lockError.value = null
            _cooldownSeconds.value = 0
            _isUnlocked.value = true
        }
    }

    fun lockVault() {
        _isUnlocked.value = false
        _lockError.value = null
    }

    fun onAppBackgrounded() {
        val autoLock = _securityPrefs.value?.autoLockOnBackground ?: true
        if (autoLock && _securityPrefs.value?.hasPinConfigured == true) {
            _isUnlocked.value = false
        }
    }

    fun clearLockError() {
        _lockError.value = null
    }

    suspend fun verifyCurrentPinForChange(pin: String): Boolean {
        return when (securityManager.verifyPin(currentUserId, pin)) {
            is PinVerificationResult.Success -> true
            else -> false
        }
    }

    fun changePin(newPin: String) {
        viewModelScope.launch {
            securityManager.setPin(currentUserId, newPin)
            _actionMessage.value = "4-digit PIN updated"
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityManager.setBiometricEnabled(currentUserId, enabled)
        }
    }

    fun setAutoLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityManager.setAutoLockOnBackground(currentUserId, enabled)
        }
    }

    fun addVaultApp(packageName: String, label: String) {
        viewModelScope.launch {
            securityManager.addVaultApp(currentUserId, packageName)
            _actionMessage.value = "$label added to vault"
        }
    }

    fun removeVaultApp(packageName: String, label: String) {
        viewModelScope.launch {
            securityManager.removeVaultApp(currentUserId, packageName)
            _actionMessage.value = "$label removed from vault"
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: String?) {
        _selectedCategory.value = category
    }

    fun togglePinnedOnly() {
        _pinnedOnly.value = !_pinnedOnly.value
    }

    fun saveNote(
        existingNoteId: String?,
        title: String,
        body: String,
        category: String,
        pinned: Boolean,
        monoFont: Boolean,
        onComplete: (Boolean) -> Unit,
    ) {
        viewModelScope.launch {
            val result = if (existingNoteId.isNullOrBlank()) {
                repository.addNote(currentUserId, title, body, category, pinned, monoFont)
                    .map { Unit }
            } else {
                repository.updateNote(currentUserId, existingNoteId, title, body, category, pinned, monoFont)
            }
            result.onSuccess {
                _actionMessage.value = if (existingNoteId.isNullOrBlank()) "Note saved to vault" else "Note updated"
                onComplete(true)
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to save note"
                onComplete(false)
            }
        }
    }

    fun toggleNotePin(note: PrivateNote) {
        viewModelScope.launch {
            repository.togglePin(currentUserId, note.id, !note.pinned)
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Failed to update pin"
                }
        }
    }

    fun deleteNote(noteId: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteNote(currentUserId, noteId)
                .onSuccess {
                    _actionMessage.value = "Note deleted"
                    onComplete(true)
                }
                .onFailure { err ->
                    _actionMessage.value = err.localizedMessage ?: "Failed to delete note"
                    onComplete(false)
                }
        }
    }

    fun findNoteById(noteId: String): PrivateNote? {
        val state = rawNotesState.value
        return (state as? UiState.Success)?.data?.firstOrNull { it.id == noteId }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    private companion object {
        const val TAG = "VaultViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
