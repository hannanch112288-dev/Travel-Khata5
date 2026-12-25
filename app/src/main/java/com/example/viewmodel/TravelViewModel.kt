package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class TravelViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = TravelRepository(application)

    val parties: StateFlow<List<Party>> = repository.observeParties()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val teaItems: StateFlow<List<TeaItem>> = repository.observeItems()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val transactions: StateFlow<List<TransactionRecord>> = repository.observeTransactions()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _uiMessage = MutableStateFlow<String?>(null)
    val uiMessage: StateFlow<String?> = _uiMessage.asStateFlow()

    private val _ledgerSyncState = MutableStateFlow(LedgerSyncState())
    val ledgerSyncState: StateFlow<LedgerSyncState> = _ledgerSyncState.asStateFlow()

    private val _stockSyncState = MutableStateFlow(StockSyncState())
    val stockSyncState: StateFlow<StockSyncState> = _stockSyncState.asStateFlow()

    private val _savedWarehouses = MutableStateFlow(repository.warehouseDirectory.loadWarehouses())

    val warehouses: StateFlow<List<String>> = combine(_savedWarehouses, teaItems) { saved, items ->
        val discovered = items.map { it.warehouseName.trim().ifBlank { DEFAULT_WAREHOUSE_NAME } }
        val merged = repository.warehouseDirectory.mergeDiscovered(discovered)
        val result = mutableListOf<String>()
        for (name in saved + merged + discovered) {
            if (name.isNotBlank() && result.none { it.equals(name, ignoreCase = true) }) {
                result.add(name)
            }
        }
        if (result.isEmpty()) listOf(DEFAULT_WAREHOUSE_NAME) else result
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = _savedWarehouses.value
    )

    private var partiesSyncJob: Job? = null
    private var txSyncJob: Job? = null
    private var stockSyncJob: Job? = null
    private var activeSyncKey: String? = null

    init {
        viewModelScope.launch {
            repository.seedInitialDataIfNeeded()
        }
    }

    fun attachCloudSync(uid: String?, teamId: String, teamName: String) {
        if (uid.isNullOrBlank()) {
            stopCloudSync()
            return
        }
        val key = "$uid|$teamId"
        val scopeLabel = if (teamId.isNotBlank() && teamName.isNotBlank()) {
            "Team: $teamName"
        } else if (teamId.isNotBlank()) {
            "Shared Team"
        } else {
            "Personal Cloud"
        }
        if (activeSyncKey == key && partiesSyncJob?.isActive == true && txSyncJob?.isActive == true && stockSyncJob?.isActive == true) {
            _ledgerSyncState.update { it.copy(scopeLabel = scopeLabel) }
            _stockSyncState.update { it.copy(scopeLabel = scopeLabel) }
            return
        }

        stopCloudSync()
        activeSyncKey = key
        _ledgerSyncState.value = LedgerSyncState(
            status = LedgerSyncStatus.SYNCING,
            scopeLabel = scopeLabel
        )
        _stockSyncState.value = StockSyncState(
            status = StockSyncStatus.SYNCING,
            scopeLabel = scopeLabel
        )

        partiesSyncJob = viewModelScope.launch {
            repository.observeCloudParties(uid, teamId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    _ledgerSyncState.update {
                        it.copy(
                            status = LedgerSyncStatus.ERROR,
                            errorMessage = firestoreError?.localizedMessage
                                ?: error.localizedMessage
                                ?: "Customer sync offline"
                        )
                    }
                }
                .collect { count ->
                    _ledgerSyncState.update {
                        it.copy(
                            status = LedgerSyncStatus.LIVE,
                            scopeLabel = scopeLabel,
                            syncedPartiesCount = count,
                            lastSyncedAtMillis = System.currentTimeMillis(),
                            errorMessage = null
                        )
                    }
                }
        }

        txSyncJob = viewModelScope.launch {
            repository.observeCloudTransactions(uid, teamId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    _ledgerSyncState.update {
                        it.copy(
                            status = LedgerSyncStatus.ERROR,
                            errorMessage = firestoreError?.localizedMessage
                                ?: error.localizedMessage
                                ?: "Ledger sync offline"
                        )
                    }
                }
                .collect { count ->
                    _ledgerSyncState.update {
                        it.copy(
                            status = LedgerSyncStatus.LIVE,
                            scopeLabel = scopeLabel,
                            syncedTransactionsCount = count,
                            lastSyncedAtMillis = System.currentTimeMillis(),
                            errorMessage = null
                        )
                    }
                }
        }

        stockSyncJob = viewModelScope.launch {
            repository.observeCloudTeaItems(uid, teamId)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    _stockSyncState.update {
                        it.copy(
                            status = StockSyncStatus.ERROR,
                            errorMessage = firestoreError?.localizedMessage
                                ?: error.localizedMessage
                                ?: "Warehouse stock sync offline"
                        )
                    }
                }
                .collect { count ->
                    _stockSyncState.update {
                        it.copy(
                            status = StockSyncStatus.LIVE,
                            scopeLabel = scopeLabel,
                            syncedItemCount = count,
                            lastSyncedAtMillis = System.currentTimeMillis(),
                            errorMessage = null
                        )
                    }
                }
        }
    }

    fun stopCloudSync() {
        partiesSyncJob?.cancel()
        partiesSyncJob = null
        txSyncJob?.cancel()
        txSyncJob = null
        stockSyncJob?.cancel()
        stockSyncJob = null
        activeSyncKey = null
        _ledgerSyncState.value = LedgerSyncState()
        _stockSyncState.value = StockSyncState()
    }

    fun syncAllLedgerNow() {
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            _uiMessage.value = "Sign in with Google to sync customers and invoices online"
            return
        }
        viewModelScope.launch {
            _ledgerSyncState.update { it.copy(status = LedgerSyncStatus.SYNCING, errorMessage = null) }
            val res = repository.syncAllLocalToCloud()
            if (res.isSuccess) {
                val (partyCount, txCount) = res.getOrDefault(0 to 0)
                _ledgerSyncState.update {
                    it.copy(
                        status = LedgerSyncStatus.LIVE,
                        syncedPartiesCount = maxOf(it.syncedPartiesCount, partyCount),
                        syncedTransactionsCount = maxOf(it.syncedTransactionsCount, txCount),
                        lastSyncedAtMillis = System.currentTimeMillis(),
                        errorMessage = null
                    )
                }
                _uiMessage.value = "Synced $partyCount customer(s) & $txCount bill(s) in real time"
            } else {
                _ledgerSyncState.update {
                    it.copy(
                        status = LedgerSyncStatus.ERROR,
                        errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Sync deferred (saved offline)"
                    )
                }
                _uiMessage.value = "Ledger sync deferred (changes stay saved locally)"
            }
        }
    }

    fun saveParty(party: Party, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val res = repository.saveParty(party)
            if (res.isSuccess) {
                _uiMessage.value = "Party saved successfully"
                onComplete(true)
            } else {
                _uiMessage.value = "Error: ${res.exceptionOrNull()?.localizedMessage}"
                onComplete(false)
            }
        }
    }

    fun deleteParty(partyId: String) {
        viewModelScope.launch {
            repository.deleteParty(partyId)
        }
    }

    fun saveTeaItem(item: TeaItem, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val res = repository.saveTeaItem(item)
            if (res.isSuccess) {
                _uiMessage.value = "Warehouse item saved"
                onComplete(true)
            } else {
                _uiMessage.value = "Error: ${res.exceptionOrNull()?.localizedMessage}"
                onComplete(false)
            }
        }
    }

    fun adjustStock(
        itemId: String,
        deltaCtns: Int,
        deltaPkts: Int,
        deltaBdls: Int,
        deltaKgs: Double,
        actionLabel: String = "Warehouse updated",
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.adjustStock(itemId, deltaCtns, deltaPkts, deltaBdls, deltaKgs)
            if (res.isSuccess) {
                _uiMessage.value = actionLabel
                onComplete(true)
            } else {
                _uiMessage.value = "Error: ${res.exceptionOrNull()?.localizedMessage}"
                onComplete(false)
            }
        }
    }

    fun addWarehouse(rawName: String, onAdded: (String) -> Unit = {}) {
        val clean = rawName.trim().take(100)
        if (clean.isBlank()) return
        val updated = repository.warehouseDirectory.addWarehouse(clean)
        _savedWarehouses.value = updated
        _uiMessage.value = "Warehouse '$clean' ready"
        onAdded(clean)
    }

    fun deleteWarehouse(name: String) {
        if (name.equals(DEFAULT_WAREHOUSE_NAME, ignoreCase = true)) {
            _uiMessage.value = "Main Warehouse cannot be removed"
            return
        }
        val hasItems = teaItems.value.any { it.warehouseName.equals(name, ignoreCase = true) }
        if (hasItems) {
            _uiMessage.value = "Move items out of '$name' before removing it"
            return
        }
        _savedWarehouses.value = repository.warehouseDirectory.removeWarehouse(name)
        _uiMessage.value = "Warehouse '$name' removed"
    }

    fun transferStock(
        sourceItemId: String,
        targetWarehouse: String,
        moveCtns: Int,
        movePkts: Int,
        moveBdls: Int,
        moveKgs: Double,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.transferStockBetweenWarehouses(
                sourceItemId = sourceItemId,
                targetWarehouseRaw = targetWarehouse,
                moveCtns = moveCtns,
                movePkts = movePkts,
                moveBdls = moveBdls,
                moveKgs = moveKgs
            )
            if (res.isSuccess) {
                _savedWarehouses.value = repository.warehouseDirectory.loadWarehouses()
                _uiMessage.value = "Transferred stock to $targetWarehouse"
                onComplete(true)
            } else {
                _uiMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Transfer failed"
                onComplete(false)
            }
        }
    }

    fun syncAllStockNow() {
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            _uiMessage.value = "Sign in with Google to sync warehouse stock online"
            return
        }
        viewModelScope.launch {
            _stockSyncState.update { it.copy(status = StockSyncStatus.SYNCING, errorMessage = null) }
            val res = repository.syncAllStockToCloud()
            if (res.isSuccess) {
                val count = res.getOrDefault(0)
                _stockSyncState.update {
                    it.copy(
                        status = StockSyncStatus.LIVE,
                        syncedItemCount = maxOf(it.syncedItemCount, count),
                        lastSyncedAtMillis = System.currentTimeMillis(),
                        errorMessage = null
                    )
                }
                _uiMessage.value = "Synced $count warehouse stock item(s) live"
            } else {
                _stockSyncState.update {
                    it.copy(
                        status = StockSyncStatus.ERROR,
                        errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Sync deferred (saved offline)"
                    )
                }
                _uiMessage.value = "Warehouse sync deferred (saved locally)"
            }
        }
    }

    fun deleteTeaItem(itemId: String) {
        viewModelScope.launch {
            repository.deleteTeaItem(itemId)
        }
    }

    fun addTransaction(tx: TransactionRecord, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val res = repository.addTransaction(tx)
            if (res.isSuccess) {
                when (tx.type) {
                    "PAYMENT_IN", "RECOVERY" -> com.example.util.SoundEffectsManager.playPaymentRecovery(getApplication())
                    "SALE", "PURCHASE" -> com.example.util.SoundEffectsManager.playBillGenerated(getApplication())
                }
                _uiMessage.value = "Bill / Invoice saved successfully"
                onComplete(true)
            } else {
                _uiMessage.value = "Error: ${res.exceptionOrNull()?.localizedMessage}"
                onComplete(false)
            }
        }
    }

    fun updateTransaction(oldTx: TransactionRecord, newTx: TransactionRecord, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val res = repository.updateTransaction(oldTx, newTx)
            if (res.isSuccess) {
                _uiMessage.value = "Bill / Invoice updated successfully"
                onComplete(true)
            } else {
                _uiMessage.value = "Error: ${res.exceptionOrNull()?.localizedMessage}"
                onComplete(false)
            }
        }
    }

    fun deleteTransaction(tx: TransactionRecord, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.deleteTransaction(tx)
            if (res.isSuccess) {
                _uiMessage.value = "Bill / Invoice deleted"
                onComplete(true)
            } else {
                _uiMessage.value = "Error: ${res.exceptionOrNull()?.localizedMessage}"
                onComplete(false)
            }
        }
    }

    fun clearMessage() {
        _uiMessage.value = null
    }

    override fun onCleared() {
        stopCloudSync()
        super.onCleared()
    }
}
