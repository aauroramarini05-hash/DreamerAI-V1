package com.example.data

import android.content.Context
import androidx.core.content.edit
import com.example.BuildConfig

class SettingsManager(context: Context) {
    private val prefs = context.getSharedPreferences("dreamer_ai_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_API_KEY = "custom_api_key"
        private const val KEY_SELECTED_MODEL = "selected_model"
        private const val KEY_SESSION_ID = "session_id"
    }

    var customApiKey: String
        get() = prefs.getString(KEY_API_KEY, "") ?: ""
        set(value) = prefs.edit { putString(KEY_API_KEY, value) }

    val effectiveApiKey: String
        get() {
            val custom = customApiKey
            if (custom.isNotEmpty()) return custom
            // Fallback to BuildConfig key if provided
            return try {
                // If it is the default placeholder value from .env, treat as empty
                val key = BuildConfig.GROQ_API_KEY
                if (key == "MY_GROQ_API_KEY") "" else key
            } catch (e: Exception) {
                ""
            }
        }

    var selectedModel: String
        get() = prefs.getString(KEY_SELECTED_MODEL, "XDA V1 Lite") ?: "XDA V1 Lite"
        set(value) = prefs.edit { putString(KEY_SELECTED_MODEL, value) }

    var sessionId: String
        get() {
            var id = prefs.getString(KEY_SESSION_ID, "") ?: ""
            if (id.isEmpty()) {
                id = java.util.UUID.randomUUID().toString()
                sessionId = id
            }
            return id
        }
        set(value) = prefs.edit { putString(KEY_SESSION_ID, value) }

    fun regenerateSession() {
        sessionId = java.util.UUID.randomUUID().toString()
    }
}
