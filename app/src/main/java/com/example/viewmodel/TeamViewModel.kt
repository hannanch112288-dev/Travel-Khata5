package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TeamEntry
import com.example.data.TeamMember
import com.example.data.TeamRepository
import com.example.data.TeamWorkspace
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

sealed interface SyncBannerState {
    data object OfflineLocal : SyncBannerState
    data object Syncing : SyncBannerState
    data class Synced(val label: String) : SyncBannerState
    data class Error(val message: String) : SyncBannerState
}

class TeamViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = TeamRepository(application)

    val members: StateFlow<List<TeamMember>> = repository.observeMembers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val entries: StateFlow<List<TeamEntry>> = repository.observeEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingCount: StateFlow<Int> = combine(
        repository.observePendingMemberCount(),
        repository.observePendingEntryCount()
    ) { m, e -> m + e }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _syncState = MutableStateFlow<SyncBannerState>(SyncBannerState.OfflineLocal)
    val syncState: StateFlow<SyncBannerState> = _syncState.asStateFlow()

    private val _activeTeamId = MutableStateFlow(repository.getSavedTeamId())
    val activeTeamId: StateFlow<String> = _activeTeamId.asStateFlow()

    private val _activeTeamName = MutableStateFlow(repository.getSavedTeamName())
    val activeTeamName: StateFlow<String> = _activeTeamName.asStateFlow()

    private val _activeJoinCode = MutableStateFlow(repository.getSavedJoinCode())
    val activeJoinCode: StateFlow<String> = _activeJoinCode.asStateFlow()

    private val _myTeams = MutableStateFlow<List<TeamWorkspace>>(emptyList())
    val myTeams: StateFlow<List<TeamWorkspace>> = _myTeams.asStateFlow()

    private val _uiMessage = MutableStateFlow<String?>(null)
    val uiMessage: StateFlow<String?> = _uiMessage.asStateFlow()

    private var membersSyncJob: Job? = null
    private var entriesSyncJob: Job? = null

    fun attachCloudSync(uid: String?) {
        stopCloudSync()
        if (uid.isNullOrBlank()) {
            _syncState.value = SyncBannerState.OfflineLocal
            _myTeams.value = emptyList()
            return
        }
        val teamId = _activeTeamId.value
        _syncState.value = SyncBannerState.Syncing

        membersSyncJob = viewModelScope.launch {
            repository.observeCloudMembers(uid, teamId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    _syncState.value = SyncBannerState.Error(
                        firestoreError?.localizedMessage ?: error.localizedMessage ?: "Offline — saved locally"
                    )
                }
                .collect {
                    val label = if (_activeTeamName.value.isNotBlank()) "Synced • ${_activeTeamName.value}" else "Synced Online"
                    _syncState.value = SyncBannerState.Synced(label)
                }
        }

        entriesSyncJob = viewModelScope.launch {
            repository.observeCloudEntries(uid, teamId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    _syncState.value = SyncBannerState.Error(
                        firestoreError?.localizedMessage ?: error.localizedMessage ?: "Offline — saved locally"
                    )
                }
                .collect {
                    val label = if (_activeTeamName.value.isNotBlank()) "Synced • ${_activeTeamName.value}" else "Synced Online"
                    _syncState.value = SyncBannerState.Synced(label)
                }
        }

        viewModelScope.launch {
            val pushRes = repository.syncAllPending()
            if (pushRes.isSuccess) {
                val label = if (_activeTeamName.value.isNotBlank()) "Synced • ${_activeTeamName.value}" else "Synced Online"
                _syncState.value = SyncBannerState.Synced(label)
            }
            val teamsRes = repository.loadMyTeams()
            if (teamsRes.isSuccess) {
                _myTeams.value = teamsRes.getOrDefault(emptyList())
            }
        }
    }

    fun stopCloudSync() {
        membersSyncJob?.cancel()
        membersSyncJob = null
        entriesSyncJob?.cancel()
        entriesSyncJob = null
    }

    fun syncNow() {
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            _uiMessage.value = "Sign in with Google to sync team data online"
            return
        }
        viewModelScope.launch {
            _syncState.value = SyncBannerState.Syncing
            val res = repository.syncAllPending()
            if (res.isSuccess) {
                val count = res.getOrDefault(0)
                val label = if (_activeTeamName.value.isNotBlank()) "Synced • ${_activeTeamName.value}" else "Synced Online"
                _syncState.value = SyncBannerState.Synced(label)
                _uiMessage.value = if (count > 0) "Synced $count pending item(s)" else "All team data is up to date"
            } else {
                _syncState.value = SyncBannerState.Error("Offline — changes stay saved locally")
                _uiMessage.value = "Sync deferred (saved offline safely)"
            }
            val teamsRes = repository.loadMyTeams()
            if (teamsRes.isSuccess) _myTeams.value = teamsRes.getOrDefault(emptyList())
        }
    }

    fun saveMember(member: TeamMember, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.saveMember(member)
            if (res.isSuccess) {
                _uiMessage.value = "Team member saved"
                onComplete(true)
            } else {
                _uiMessage.value = "Error: ${res.exceptionOrNull()?.localizedMessage}"
                onComplete(false)
            }
        }
    }

    fun deleteMember(memberId: String) {
        viewModelScope.launch {
            val res = repository.deleteMember(memberId)
            if (res.isSuccess) _uiMessage.value = "Team member removed"
        }
    }

    fun saveEntry(entry: TeamEntry, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.saveEntry(entry)
            if (res.isSuccess) {
                _uiMessage.value = "Team entry saved"
                onComplete(true)
            } else {
                _uiMessage.value = "Error: ${res.exceptionOrNull()?.localizedMessage}"
                onComplete(false)
            }
        }
    }

    fun deleteEntry(entryId: String) {
        viewModelScope.launch {
            val res = repository.deleteEntry(entryId)
            if (res.isSuccess) _uiMessage.value = "Team entry deleted"
        }
    }

    fun createSharedTeam(name: String, onComplete: (TeamWorkspace?) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.createSharedTeam(name)
            val team = res.getOrNull()
            if (team != null) {
                _activeTeamId.value = team.id
                _activeTeamName.value = team.teamName
                _activeJoinCode.value = team.joinCode
                _uiMessage.value = "Team created! Code: ${team.joinCode}"
                attachCloudSync(Firebase.auth.currentUser?.uid)
                onComplete(team)
            } else {
                _uiMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to create team"
                onComplete(null)
            }
        }
    }

    fun joinSharedTeam(code: String, onComplete: (TeamWorkspace?) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.joinSharedTeam(code)
            val team = res.getOrNull()
            if (team != null) {
                _activeTeamId.value = team.id
                _activeTeamName.value = team.teamName
                _activeJoinCode.value = team.joinCode
                _uiMessage.value = "Joined team: ${team.teamName}"
                attachCloudSync(Firebase.auth.currentUser?.uid)
                onComplete(team)
            } else {
                _uiMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not join team"
                onComplete(null)
            }
        }
    }

    fun switchWorkspace(team: TeamWorkspace?) {
        repository.selectTeamWorkspace(team)
        _activeTeamId.value = team?.id ?: ""
        _activeTeamName.value = team?.teamName ?: ""
        _activeJoinCode.value = team?.joinCode ?: ""
        attachCloudSync(Firebase.auth.currentUser?.uid)
    }

    fun clearMessage() {
        _uiMessage.value = null
    }

    override fun onCleared() {
        stopCloudSync()
        super.onCleared()
    }
}
