package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

class SubjectStorage(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSubjects(): List<String> {
        val raw = prefs.getString(KEY_SUBJECTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList<String> {
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.isNotEmpty() && none { it.equals(value, ignoreCase = true) }) {
                        add(value)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveSubjects(subjects: List<String>) {
        val array = JSONArray()
        subjects.forEach { array.put(it) }
        prefs.edit().putString(KEY_SUBJECTS, array.toString()).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val PREFS_NAME = "uni_subjects_prefs"
        private const val KEY_SUBJECTS = "saved_subjects_json"
    }
}
