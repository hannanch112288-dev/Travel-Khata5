package com.example.data

import android.content.Context
import org.json.JSONArray

class WarehouseDirectory(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "warehouse_directory_prefs",
        Context.MODE_PRIVATE
    )

    fun loadWarehouses(): List<String> {
        val raw = prefs.getString("saved_warehouses_json", null)
        val parsed = if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length())
                    .mapNotNull { arr.optString(it).trim().takeIf(String::isNotBlank) }
            }.getOrDefault(emptyList())
        }
        val combined = mutableListOf(DEFAULT_WAREHOUSE_NAME)
        for (name in parsed) {
            if (combined.none { it.equals(name, ignoreCase = true) }) {
                combined.add(name.take(100))
            }
        }
        return combined
    }

    fun addWarehouse(rawName: String): List<String> {
        val clean = rawName.trim().take(100)
        if (clean.isBlank()) return loadWarehouses()
        val current = loadWarehouses().toMutableList()
        if (current.none { it.equals(clean, ignoreCase = true) }) {
            current.add(clean)
            saveList(current)
        }
        return current
    }

    fun removeWarehouse(rawName: String): List<String> {
        val clean = rawName.trim()
        if (clean.equals(DEFAULT_WAREHOUSE_NAME, ignoreCase = true)) return loadWarehouses()
        val updated = loadWarehouses().filterNot { it.equals(clean, ignoreCase = true) }
        saveList(updated)
        return updated
    }

    fun mergeDiscovered(names: Collection<String>): List<String> {
        val current = loadWarehouses().toMutableList()
        var changed = false
        for (raw in names) {
            val clean = raw.trim().take(100)
            if (clean.isNotBlank() && current.none { it.equals(clean, ignoreCase = true) }) {
                current.add(clean)
                changed = true
            }
        }
        if (changed) saveList(current)
        return current
    }

    private fun saveList(list: List<String>) {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString("saved_warehouses_json", arr.toString()).apply()
    }
}
