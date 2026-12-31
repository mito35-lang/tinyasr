package com.tinyasr.whatsapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryItem(
    val id: Long,
    val text: String,
    val language: String,
    val timestamp: Long
)

/**
 * Simple file-based history (no Room dependency required for skeleton).
 * Can be replaced with Room later.
 */
class HistoryRepository(context: Context) {

    private val file = File(context.filesDir, "history.json")

    fun add(text: String, language: String) {
        val list = load().toMutableList()
        val item = HistoryItem(
            id = System.currentTimeMillis(),
            text = text,
            language = language,
            timestamp = System.currentTimeMillis()
        )
        list.add(0, item)
        // keep last 50
        save(list.take(50))
    }

    fun load(): List<HistoryItem> {
        if (!file.exists()) return emptyList()
        return try {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistoryItem(
                    id = o.getLong("id"),
                    text = o.getString("text"),
                    language = o.getString("language"),
                    timestamp = o.getLong("timestamp")
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun clear() {
        if (file.exists()) file.delete()
    }

    private fun save(items: List<HistoryItem>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id)
                put("text", it.text)
                put("language", it.language)
                put("timestamp", it.timestamp)
            })
        }
        file.writeText(arr.toString())
    }
}
