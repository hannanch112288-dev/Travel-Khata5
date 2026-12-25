package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DistributorLedgerRepository
import com.example.data.Party
import com.example.data.TransactionRecord
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * Isolated ViewModel managing Distributor Ledger's own separate database (distributor_ledger.db).
 * Changes here never affect main app Dashboard, Parties, Warehouse, Reports, or Expenses.
 */
class DistributorLedgerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DistributorLedgerRepository(application)

    val parties: StateFlow<List<Party>> = repository.observeParties()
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

    fun saveParty(party: Party, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.saveParty(party)
            if (res.isSuccess) {
                _uiMessage.value = "Distributor party saved"
                onComplete(true)
            } else {
                _uiMessage.value = "Error: ${res.exceptionOrNull()?.localizedMessage}"
                onComplete(false)
            }
        }
    }

    fun deleteParty(partyId: String) {
        viewModelScope.launch {
            val res = repository.deleteParty(partyId)
            if (res.isSuccess) {
                _uiMessage.value = "Distributor party deleted"
            }
        }
    }

    fun addTransaction(tx: TransactionRecord, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.addTransaction(tx)
            if (res.isSuccess) {
                when (tx.type) {
                    "PAYMENT_IN", "RECOVERY" -> com.example.util.SoundEffectsManager.playPaymentRecovery(getApplication())
                    "SALE", "PURCHASE" -> com.example.util.SoundEffectsManager.playBillGenerated(getApplication())
                }
                val label = when (tx.type) {
                    "CLAIM" -> "Distributor claim saved"
                    "GIFT_SCHEME" -> "Distributor gift scheme saved"
                    "PAYMENT_IN" -> "Distributor recovery saved"
                    "SALE_RETURN" -> "Distributor return saved"
                    else -> "Distributor sale saved"
                }
                _uiMessage.value = label
                onComplete(true)
            } else {
                _uiMessage.value = "Error: ${res.exceptionOrNull()?.localizedMessage}"
                onComplete(false)
            }
        }
    }

    fun updateTransaction(
        oldTx: TransactionRecord,
        newTx: TransactionRecord,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.updateTransaction(oldTx, newTx)
            if (res.isSuccess) {
                _uiMessage.value = "Distributor entry updated"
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
                _uiMessage.value = "Distributor entry deleted"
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
}
