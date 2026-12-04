package com.sanjay.jarvis

import android.content.Context
import org.json.JSONArray

class MemoryVault(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_memory_vault", Context.MODE_PRIVATE)

    init {
        if (getAllMemories().isEmpty()) {
            addMemory("User's name is Sanjay. Address him warmly, respectfully, and concisely.")
        }
    }

    fun addMemory(fact: String) {
        val current = getAllMemories().toMutableList()
        if (!current.contains(fact)) {
            current.add(fact)
            val jsonArray = JSONArray(current)
            prefs.edit().putString("facts", jsonArray.toString()).apply()
        }
    }

    fun getAllMemories(): List<String> {
        val raw = prefs.getString("facts", "[]") ?: "[]"
        val jsonArray = JSONArray(raw)
        return List(jsonArray.length()) { i -> jsonArray.getString(i) }
    }

    fun getFormattedContext(): String {
        val memories = getAllMemories()
        return if (memories.isEmpty()) "No saved memories yet."
        else memories.joinToString("\n") { "- $it" }
    }
}
