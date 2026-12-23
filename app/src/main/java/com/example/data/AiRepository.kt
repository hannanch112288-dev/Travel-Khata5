package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AiRepository {
    private val TAG = "AiRepository"

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                temperature = 0.7f
            }
        )
    }

    suspend fun askAssistant(prompt: String, ledgerContext: String): String = withContext(Dispatchers.IO) {
        val fullPrompt = """
            You are Travel Khata AI, an expert accountant and consultant for tea distribution businesses (handling Cartons CTN, Packets PKT, and Kilograms KGS).
            Business Context & Ledger Summary:
            $ledgerContext
            
            User Question / Request:
            $prompt
            
            Provide a clear, professional, and helpful response.
        """.trimIndent()

        try {
            val response = model.generateContent(fullPrompt)
            response.text ?: "Could not generate AI insights at the moment."
        } catch (e: Exception) {
            Log.e(TAG, "AI generation failed", e)
            "AI Assistant error: ${e.localizedMessage ?: "Unknown error"}"
        }
    }
}
