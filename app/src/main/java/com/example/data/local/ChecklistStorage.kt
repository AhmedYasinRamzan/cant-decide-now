package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.TestResultState

class ChecklistStorage(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadStates(itemIds: List<Int>): Map<Int, TestResultState> {
        return itemIds.associateWith { id ->
            val raw = prefs.getString(keyFor(id), null)
            raw?.let { runCatching { TestResultState.valueOf(it) }.getOrNull() }
                ?: TestResultState.UNTESTED
        }
    }

    fun saveState(id: Int, state: TestResultState) {
        prefs.edit().putString(keyFor(id), state.name).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        const val PREFS_NAME = "verification_checklist_prefs"

        private fun keyFor(id: Int): String = "test_state_$id"
    }
}
