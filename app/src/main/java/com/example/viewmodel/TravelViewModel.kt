package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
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

    init {
        viewModelScope.launch {
            repository.seedInitialDataIfNeeded()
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

    fun deleteTeaItem(itemId: String) {
        viewModelScope.launch {
            repository.deleteTeaItem(itemId)
        }
    }

    fun addTransaction(tx: TransactionRecord, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val res = repository.addTransaction(tx)
            if (res.isSuccess) {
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
}
