package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class ChatMessage(val text: String, val isUser: Boolean)

class AiViewModel : ViewModel() {
    private val aiRepo = AiRepository()

    private val _messages = MutableStateFlow<List<ChatMessage>>(
        listOf(ChatMessage("Hello! I am your Travel Khata AI Accountant. Ask me about ledger balances, tea distribution stock (CTN/PKT/KGS), or business insights!", false))
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    fun askQuestion(prompt: String, ledgerContext: String) {
        if (prompt.isBlank()) return
        val currentList = _messages.value.toMutableList()
        currentList.add(ChatMessage(prompt, true))
        _messages.value = currentList
        _isLoading.value = true

        viewModelScope.launch {
            val answer = aiRepo.askAssistant(prompt, ledgerContext)
            val updatedList = _messages.value.toMutableList()
            updatedList.add(ChatMessage(answer, false))
            _messages.value = updatedList
            _isLoading.value = false
        }
    }
}
