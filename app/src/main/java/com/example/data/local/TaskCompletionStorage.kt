package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

class TaskCompletionStorage(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadCompletedIds(): Set<Long> {
        val raw = prefs.getString(KEY_COMPLETED_IDS, null) ?: return emptySet()
        return runCatching {
            val array = JSONArray(raw)
            buildSet {
                for (i in 0 until array.length()) {
                    val value = array.optLong(i, -1L)
                    if (value > 0L) add(value)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun saveCompletedIds(ids: Set<Long>) {
        val array = JSONArray()
        ids.sorted().forEach { array.put(it) }
        prefs.edit().putString(KEY_COMPLETED_IDS, array.toString()).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val PREFS_NAME = "uni_tasks_completion_prefs"
        private const val KEY_COMPLETED_IDS = "completed_task_ids_json"
    }
}
