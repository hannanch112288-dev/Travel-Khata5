package com.example.viewmodel

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.drive.DriveBackupFileInfo
import com.example.drive.DriveOperationResult
import com.example.drive.GoogleDriveBackupManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DrivePendingAction {
    BACKUP,
    LIST_BACKUPS,
    RESTORE
}

data class DriveBackupUiState(
    val isBusy: Boolean = false,
    val isCheckingBackups: Boolean = false,
    val isDriveConnected: Boolean = false,
    val autoBackupEnabled: Boolean = true,
    val lastBackupTimeMillis: Long = 0L,
    val lastBackupSummary: String = "",
    val availableBackups: List<DriveBackupFileInfo> = emptyList(),
    val showRestorePickerDialog: Boolean = false,
    val showNewPhoneRestoreBanner: Boolean = false,
    val pendingConsentIntent: PendingIntent? = null,
    val pendingAction: DrivePendingAction? = null,
    val pendingRestoreFileId: String? = null,
    val restoreVersion: Int = 0,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class DriveBackupViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(DriveBackupUiState())
    val uiState: StateFlow<DriveBackupUiState> = _uiState.asStateFlow()

    fun loadForUser(uid: String) {
        val ctx = getApplication<Application>()
        _uiState.update {
            it.copy(
                isDriveConnected = GoogleDriveBackupManager.isDriveAuthorized(ctx, uid),
                autoBackupEnabled = GoogleDriveBackupManager.isAutoBackupEnabled(ctx, uid),
                lastBackupTimeMillis = GoogleDriveBackupManager.getLastBackupTime(ctx, uid),
                lastBackupSummary = GoogleDriveBackupManager.getLastBackupSummary(ctx, uid)
            )
        }
    }

    fun toggleAutoBackup(uid: String, enabled: Boolean) {
        val ctx = getApplication<Application>()
        GoogleDriveBackupManager.setAutoBackupEnabled(ctx, uid, enabled)
        _uiState.update { it.copy(autoBackupEnabled = enabled) }
    }

    fun backupNow(context: Context, email: String, uid: String) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            when (
                val res = GoogleDriveBackupManager.uploadBackupToDrive(
                    context = context,
                    accountEmail = email,
                    accountUid = uid,
                    allowConsentPrompt = true
                )
            ) {
                is DriveOperationResult.NeedsConsent -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            pendingConsentIntent = res.pendingIntent,
                            pendingAction = DrivePendingAction.BACKUP
                        )
                    }
                }
                is DriveOperationResult.Success -> {
                    val (timestamp, summary) = res.data
                    GoogleDriveBackupManager.setDriveAuthorized(context, uid, true)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            isDriveConnected = true,
                            lastBackupTimeMillis = timestamp,
                            lastBackupSummary = summary.formatShort(),
                            statusMessage = "Google Drive backup complete ($email): ${summary.formatShort()}"
                        )
                    }
                }
                is DriveOperationResult.Failure -> {
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = res.message)
                    }
                }
            }
        }
    }

    fun trySilentAutoBackup(context: Context, email: String, uid: String) {
        val state = _uiState.value
        if (state.isBusy || !state.autoBackupEnabled || !state.isDriveConnected) return
        viewModelScope.launch {
            when (
                val res = GoogleDriveBackupManager.uploadBackupToDrive(
                    context = context,
                    accountEmail = email,
                    accountUid = uid,
                    allowConsentPrompt = false
                )
            ) {
                is DriveOperationResult.Success -> {
                    val (timestamp, summary) = res.data
                    _uiState.update {
                        it.copy(
                            isDriveConnected = true,
                            lastBackupTimeMillis = timestamp,
                            lastBackupSummary = summary.formatShort()
                        )
                    }
                }
                else -> Unit
            }
        }
    }

    fun checkBackupsForRestore(
        context: Context,
        email: String,
        uid: String,
        openPickerDialog: Boolean = true,
        allowConsentPrompt: Boolean = true
    ) {
        if (_uiState.value.isCheckingBackups || _uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingBackups = true, errorMessage = null) }
            when (
                val res = GoogleDriveBackupManager.listBackupsFromDrive(
                    context = context,
                    accountEmail = email,
                    allowConsentPrompt = allowConsentPrompt
                )
            ) {
                is DriveOperationResult.NeedsConsent -> {
                    _uiState.update {
                        it.copy(
                            isCheckingBackups = false,
                            pendingConsentIntent = if (allowConsentPrompt) res.pendingIntent else null,
                            pendingAction = if (allowConsentPrompt) DrivePendingAction.LIST_BACKUPS else null
                        )
                    }
                }
                is DriveOperationResult.Success -> {
                    GoogleDriveBackupManager.setDriveAuthorized(context, uid, true)
                    val backups = res.data
                    _uiState.update {
                        it.copy(
                            isCheckingBackups = false,
                            isDriveConnected = true,
                            availableBackups = backups,
                            showRestorePickerDialog = openPickerDialog,
                            showNewPhoneRestoreBanner = backups.isNotEmpty() && !openPickerDialog,
                            statusMessage = if (openPickerDialog && backups.isEmpty()) {
                                "Is Gmail ($email) ki Google Drive mein abhi koi backup nahi mila."
                            } else null
                        )
                    }
                }
                is DriveOperationResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isCheckingBackups = false,
                            errorMessage = if (allowConsentPrompt) res.message else null
                        )
                    }
                }
            }
        }
    }

    fun restoreFromFile(context: Context, fileId: String, uid: String) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isBusy = true, showRestorePickerDialog = false, errorMessage = null)
            }
            when (
                val res = GoogleDriveBackupManager.restoreBackupFromDrive(
                    context = context,
                    fileId = fileId,
                    allowConsentPrompt = true
                )
            ) {
                is DriveOperationResult.NeedsConsent -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            pendingConsentIntent = res.pendingIntent,
                            pendingAction = DrivePendingAction.RESTORE,
                            pendingRestoreFileId = fileId
                        )
                    }
                }
                is DriveOperationResult.Success -> {
                    GoogleDriveBackupManager.setDriveAuthorized(context, uid, true)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            isDriveConnected = true,
                            showNewPhoneRestoreBanner = false,
                            restoreVersion = it.restoreVersion + 1,
                            statusMessage = "Backup restore ho gaya! (${res.data.formatShort()})"
                        )
                    }
                }
                is DriveOperationResult.Failure -> {
                    _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun handleConsentResult(
        context: Context,
        intentData: Intent?,
        email: String,
        uid: String
    ) {
        val action = _uiState.value.pendingAction
        val restoreId = _uiState.value.pendingRestoreFileId
        val token = GoogleDriveBackupManager.extractTokenFromConsentIntent(context, intentData)
        _uiState.update {
            it.copy(
                pendingConsentIntent = null,
                pendingAction = null,
                pendingRestoreFileId = null
            )
        }
        if (token.isNullOrBlank()) {
            _uiState.update {
                it.copy(errorMessage = "Google Drive permission cancel ho gayi ya mukammal nahi hui.")
            }
            return
        }

        GoogleDriveBackupManager.setDriveAuthorized(context, uid, true)
        _uiState.update { it.copy(isDriveConnected = true) }

        viewModelScope.launch {
            when (action) {
                DrivePendingAction.BACKUP -> {
                    _uiState.update { it.copy(isBusy = true) }
                    when (val res = GoogleDriveBackupManager.uploadWithToken(context, token, email, uid)) {
                        is DriveOperationResult.Success -> {
                            val (timestamp, summary) = res.data
                            _uiState.update {
                                it.copy(
                                    isBusy = false,
                                    lastBackupTimeMillis = timestamp,
                                    lastBackupSummary = summary.formatShort(),
                                    statusMessage = "Google Drive backup complete ($email): ${summary.formatShort()}"
                                )
                            }
                        }
                        is DriveOperationResult.Failure -> {
                            _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
                        }
                        is DriveOperationResult.NeedsConsent -> {
                            _uiState.update { it.copy(isBusy = false, errorMessage = "Permission required") }
                        }
                    }
                }
                DrivePendingAction.LIST_BACKUPS -> {
                    _uiState.update { it.copy(isCheckingBackups = true) }
                    when (val res = GoogleDriveBackupManager.listWithTokenRetry(context, token, email)) {
                        is DriveOperationResult.Success -> {
                            _uiState.update {
                                it.copy(
                                    isCheckingBackups = false,
                                    availableBackups = res.data,
                                    showRestorePickerDialog = true,
                                    statusMessage = if (res.data.isEmpty()) "Is Gmail ki Google Drive mein koi backup nahi mila." else null
                                )
                            }
                        }
                        is DriveOperationResult.Failure -> {
                            _uiState.update { it.copy(isCheckingBackups = false, errorMessage = res.message) }
                        }
                        is DriveOperationResult.NeedsConsent -> {
                            _uiState.update { it.copy(isCheckingBackups = false, errorMessage = "Permission required") }
                        }
                    }
                }
                DrivePendingAction.RESTORE -> {
                    if (!restoreId.isNullOrBlank()) {
                        _uiState.update { it.copy(isBusy = true) }
                        when (val res = GoogleDriveBackupManager.restoreWithTokenRetry(context, token, restoreId)) {
                            is DriveOperationResult.Success -> {
                                _uiState.update {
                                    it.copy(
                                        isBusy = false,
                                        showNewPhoneRestoreBanner = false,
                                        restoreVersion = it.restoreVersion + 1,
                                        statusMessage = "Backup restore ho gaya! (${res.data.formatShort()})"
                                    )
                                }
                            }
                            is DriveOperationResult.Failure -> {
                                _uiState.update { it.copy(isBusy = false, errorMessage = res.message) }
                            }
                            is DriveOperationResult.NeedsConsent -> {
                                _uiState.update { it.copy(isBusy = false, errorMessage = "Permission required") }
                            }
                        }
                    }
                }
                null -> Unit
            }
        }
    }

    fun dismissRestoreDialog() {
        _uiState.update { it.copy(showRestorePickerDialog = false) }
    }

    fun dismissNewPhoneBanner() {
        _uiState.update { it.copy(showNewPhoneRestoreBanner = false) }
    }

    fun notifyManualRestoreComplete(summaryText: String) {
        _uiState.update {
            it.copy(
                restoreVersion = it.restoreVersion + 1,
                showNewPhoneRestoreBanner = false,
                statusMessage = "JSON backup imported! ($summaryText)"
            )
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }
}
