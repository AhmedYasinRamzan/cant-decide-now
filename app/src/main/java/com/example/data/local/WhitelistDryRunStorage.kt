package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.ApprovedGroupDryRunCount
import com.example.data.model.WhatsAppGroupWhitelist
import com.example.data.model.WhitelistDryRunEvaluation
import com.example.data.model.WhitelistDryRunOutcome
import com.example.data.model.WhitelistDryRunSummary
import com.example.data.model.WhitelistMatchKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class WhitelistDryRunStorage(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _summary = MutableStateFlow(loadSummaryLocked())
    val summary: StateFlow<WhitelistDryRunSummary> = _summary.asStateFlow()

    fun snapshot(): WhitelistDryRunSummary = synchronized(lock) {
        _summary.value
    }

    fun recordEvaluation(
        evaluation: WhitelistDryRunEvaluation,
        isSync: Boolean,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        recordBatch(listOf(evaluation), isSync = isSync, timestampMs = timestampMs)
    }

    fun recordBatch(
        evaluations: List<WhitelistDryRunEvaluation>,
        isSync: Boolean,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        if (evaluations.isEmpty()) return
        synchronized(lock) {
            val state = loadMutableStateLocked()
            evaluations.forEach { eval ->
                applyEvaluationLocked(state, eval, isSync, timestampMs)
            }
            saveStateLocked(state)
            _summary.value = state.toSummary()
        }
    }

    fun clearAll() {
        synchronized(lock) {
            prefs.edit().clear().apply()
            _summary.value = WhitelistDryRunSummary()
        }
    }

    private fun applyEvaluationLocked(
        state: MutableDryRunState,
        eval: WhitelistDryRunEvaluation,
        isSync: Boolean,
        timestampMs: Long
    ) {
        state.totalEvaluated++
        if (isSync) {
            state.syncEvaluated++
        } else {
            state.postedEvaluated++
        }
        state.lastEvaluatedAt = timestampMs

        if (eval.hasShortcutId) state.shortcutIdPresentCount++
        if (eval.hasTag) state.tagPresentCount++

        when (eval.messagingStyleIsGroupConversation) {
            true -> state.messagingStyleGroupTrueCount++
            false -> state.messagingStyleGroupFalseCount++
            null -> Unit
        }
        when (eval.extraIsGroupConversation) {
            true -> state.extraIsGroupTrueCount++
            false -> state.extraIsGroupFalseCount++
            null -> Unit
        }
        if (eval.hasTitleOnlyGroupAmbiguity) state.titleOnlyGroupAmbiguityCount++
        if (eval.matchedNameWithoutExplicitGroupFlag) state.matchedWithoutExplicitGroupFlagCount++

        when (eval.outcome) {
            WhitelistDryRunOutcome.MATCHED_APPROVED_GROUP -> {
                state.matchedApprovedGroupCount++
                when (eval.titleMatch.matchKind) {
                    WhitelistMatchKind.EXACT_RAW -> state.matchedExactRawCount++
                    WhitelistMatchKind.NORMALIZED_EXACT -> state.matchedNormalizedCount++
                    WhitelistMatchKind.NONE -> Unit
                }
                val slot = eval.titleMatch.entry?.slot
                if (slot != null) {
                    val slotState = state.groups.getOrPut(slot) { MutableGroupState(slot) }
                    slotState.totalMatches++
                    when (eval.titleMatch.matchKind) {
                        WhitelistMatchKind.EXACT_RAW -> slotState.exactMatches++
                        WhitelistMatchKind.NORMALIZED_EXACT -> slotState.normalizedMatches++
                        WhitelistMatchKind.NONE -> Unit
                    }
                    if (isSync) slotState.syncMatches++ else slotState.postedMatches++
                    if (eval.shortcutIdHash != null) {
                        slotState.shortcutIdSeenCount++
                        if (slotState.shortcutHashes.size < MAX_HASHES_PER_GROUP) {
                            slotState.shortcutHashes.add(eval.shortcutIdHash)
                        }
                    }
                    if (eval.tagHash != null) {
                        slotState.tagSeenCount++
                        if (slotState.tagHashes.size < MAX_HASHES_PER_GROUP) {
                            slotState.tagHashes.add(eval.tagHash)
                        }
                    }
                    slotState.lastMatchedAt = timestampMs
                }
            }
            WhitelistDryRunOutcome.REJECTED_NON_WHITELISTED_GROUP -> state.rejectedNonWhitelistedGroupCount++
            WhitelistDryRunOutcome.REJECTED_DIRECT_OR_PERSONAL_CHAT -> state.rejectedDirectChatCount++
            WhitelistDryRunOutcome.SKIPPED_UMBRELLA_OR_SUMMARY -> state.skippedSummaryCount++
            WhitelistDryRunOutcome.IGNORED_NON_CONVERSATION -> state.ignoredNonConversationCount++
        }
    }

    private fun loadSummaryLocked(): WhitelistDryRunSummary = loadMutableStateLocked().toSummary()

    private fun loadMutableStateLocked(): MutableDryRunState {
        val raw = prefs.getString(KEY_STATE_JSON, null) ?: return MutableDryRunState()
        return runCatching {
            val json = JSONObject(raw)
            val groupsMap = mutableMapOf<Int, MutableGroupState>()
            val groupsObj = json.optJSONObject("groups")
            if (groupsObj != null) {
                WhatsAppGroupWhitelist.entries.forEach { entry ->
                    val gObj = groupsObj.optJSONObject("g${entry.slot}")
                    if (gObj != null) {
                        groupsMap[entry.slot] = MutableGroupState(
                            slot = entry.slot,
                            totalMatches = gObj.optInt("totalMatches", 0),
                            exactMatches = gObj.optInt("exactMatches", 0),
                            normalizedMatches = gObj.optInt("normalizedMatches", 0),
                            postedMatches = gObj.optInt("postedMatches", 0),
                            syncMatches = gObj.optInt("syncMatches", 0),
                            shortcutIdSeenCount = gObj.optInt("shortcutIdSeenCount", 0),
                            shortcutHashes = readHashSet(gObj.optJSONArray("shortcutHashes")),
                            tagSeenCount = gObj.optInt("tagSeenCount", 0),
                            tagHashes = readHashSet(gObj.optJSONArray("tagHashes")),
                            lastMatchedAt = gObj.optLong("lastMatchedAt", 0L).takeIf { it > 0L }
                        )
                    }
                }
            }
            MutableDryRunState(
                totalEvaluated = json.optInt("totalEvaluated", 0),
                postedEvaluated = json.optInt("postedEvaluated", 0),
                syncEvaluated = json.optInt("syncEvaluated", 0),
                matchedApprovedGroupCount = json.optInt("matchedApprovedGroupCount", 0),
                matchedExactRawCount = json.optInt("matchedExactRawCount", 0),
                matchedNormalizedCount = json.optInt("matchedNormalizedCount", 0),
                rejectedNonWhitelistedGroupCount = json.optInt("rejectedNonWhitelistedGroupCount", 0),
                rejectedDirectChatCount = json.optInt("rejectedDirectChatCount", 0),
                skippedSummaryCount = json.optInt("skippedSummaryCount", 0),
                ignoredNonConversationCount = json.optInt("ignoredNonConversationCount", 0),
                shortcutIdPresentCount = json.optInt("shortcutIdPresentCount", 0),
                tagPresentCount = json.optInt("tagPresentCount", 0),
                messagingStyleGroupTrueCount = json.optInt("messagingStyleGroupTrueCount", 0),
                messagingStyleGroupFalseCount = json.optInt("messagingStyleGroupFalseCount", 0),
                extraIsGroupTrueCount = json.optInt("extraIsGroupTrueCount", 0),
                extraIsGroupFalseCount = json.optInt("extraIsGroupFalseCount", 0),
                titleOnlyGroupAmbiguityCount = json.optInt("titleOnlyGroupAmbiguityCount", 0),
                matchedWithoutExplicitGroupFlagCount = json.optInt("matchedWithoutExplicitGroupFlagCount", 0),
                lastEvaluatedAt = json.optLong("lastEvaluatedAt", 0L).takeIf { it > 0L },
                groups = groupsMap
            )
        }.getOrDefault(MutableDryRunState())
    }

    private fun saveStateLocked(state: MutableDryRunState) {
        val groupsObj = JSONObject()
        WhatsAppGroupWhitelist.entries.forEach { entry ->
            val g = state.groups[entry.slot]
            if (g != null) {
                groupsObj.put(
                    "g${entry.slot}",
                    JSONObject().apply {
                        put("totalMatches", g.totalMatches)
                        put("exactMatches", g.exactMatches)
                        put("normalizedMatches", g.normalizedMatches)
                        put("postedMatches", g.postedMatches)
                        put("syncMatches", g.syncMatches)
                        put("shortcutIdSeenCount", g.shortcutIdSeenCount)
                        put("shortcutHashes", JSONArray(g.shortcutHashes.toList()))
                        put("tagSeenCount", g.tagSeenCount)
                        put("tagHashes", JSONArray(g.tagHashes.toList()))
                        put("lastMatchedAt", g.lastMatchedAt ?: 0L)
                    }
                )
            }
        }

        val root = JSONObject().apply {
            put("totalEvaluated", state.totalEvaluated)
            put("postedEvaluated", state.postedEvaluated)
            put("syncEvaluated", state.syncEvaluated)
            put("matchedApprovedGroupCount", state.matchedApprovedGroupCount)
            put("matchedExactRawCount", state.matchedExactRawCount)
            put("matchedNormalizedCount", state.matchedNormalizedCount)
            put("rejectedNonWhitelistedGroupCount", state.rejectedNonWhitelistedGroupCount)
            put("rejectedDirectChatCount", state.rejectedDirectChatCount)
            put("skippedSummaryCount", state.skippedSummaryCount)
            put("ignoredNonConversationCount", state.ignoredNonConversationCount)
            put("shortcutIdPresentCount", state.shortcutIdPresentCount)
            put("tagPresentCount", state.tagPresentCount)
            put("messagingStyleGroupTrueCount", state.messagingStyleGroupTrueCount)
            put("messagingStyleGroupFalseCount", state.messagingStyleGroupFalseCount)
            put("extraIsGroupTrueCount", state.extraIsGroupTrueCount)
            put("extraIsGroupFalseCount", state.extraIsGroupFalseCount)
            put("titleOnlyGroupAmbiguityCount", state.titleOnlyGroupAmbiguityCount)
            put("matchedWithoutExplicitGroupFlagCount", state.matchedWithoutExplicitGroupFlagCount)
            put("lastEvaluatedAt", state.lastEvaluatedAt ?: 0L)
            put("groups", groupsObj)
        }
        prefs.edit().putString(KEY_STATE_JSON, root.toString()).apply()
    }

    private fun readHashSet(array: JSONArray?): LinkedHashSet<String> {
        val result = linkedSetOf<String>()
        if (array == null) return result
        for (i in 0 until array.length()) {
            val item = array.optString(i).takeIf { it.isNotBlank() }
            if (item != null) result.add(item)
        }
        return result
    }

    private data class MutableGroupState(
        val slot: Int,
        var totalMatches: Int = 0,
        var exactMatches: Int = 0,
        var normalizedMatches: Int = 0,
        var postedMatches: Int = 0,
        var syncMatches: Int = 0,
        var shortcutIdSeenCount: Int = 0,
        val shortcutHashes: LinkedHashSet<String> = linkedSetOf(),
        var tagSeenCount: Int = 0,
        val tagHashes: LinkedHashSet<String> = linkedSetOf(),
        var lastMatchedAt: Long? = null
    )

    private data class MutableDryRunState(
        var totalEvaluated: Int = 0,
        var postedEvaluated: Int = 0,
        var syncEvaluated: Int = 0,
        var matchedApprovedGroupCount: Int = 0,
        var matchedExactRawCount: Int = 0,
        var matchedNormalizedCount: Int = 0,
        var rejectedNonWhitelistedGroupCount: Int = 0,
        var rejectedDirectChatCount: Int = 0,
        var skippedSummaryCount: Int = 0,
        var ignoredNonConversationCount: Int = 0,
        var shortcutIdPresentCount: Int = 0,
        var tagPresentCount: Int = 0,
        var messagingStyleGroupTrueCount: Int = 0,
        var messagingStyleGroupFalseCount: Int = 0,
        var extraIsGroupTrueCount: Int = 0,
        var extraIsGroupFalseCount: Int = 0,
        var titleOnlyGroupAmbiguityCount: Int = 0,
        var matchedWithoutExplicitGroupFlagCount: Int = 0,
        var lastEvaluatedAt: Long? = null,
        val groups: MutableMap<Int, MutableGroupState> = mutableMapOf()
    ) {
        fun toSummary(): WhitelistDryRunSummary {
            val breakdown = WhatsAppGroupWhitelist.entries.map { entry ->
                val g = groups[entry.slot]
                ApprovedGroupDryRunCount(
                    slot = entry.slot,
                    canonicalName = entry.canonicalName,
                    totalMatches = g?.totalMatches ?: 0,
                    exactMatches = g?.exactMatches ?: 0,
                    normalizedMatches = g?.normalizedMatches ?: 0,
                    postedMatches = g?.postedMatches ?: 0,
                    syncMatches = g?.syncMatches ?: 0,
                    shortcutIdSeenCount = g?.shortcutIdSeenCount ?: 0,
                    distinctShortcutHashCount = g?.shortcutHashes?.size ?: 0,
                    tagSeenCount = g?.tagSeenCount ?: 0,
                    distinctTagHashCount = g?.tagHashes?.size ?: 0,
                    lastMatchedAt = g?.lastMatchedAt
                )
            }
            return WhitelistDryRunSummary(
                totalEvaluated = totalEvaluated,
                postedEvaluated = postedEvaluated,
                syncEvaluated = syncEvaluated,
                matchedApprovedGroupCount = matchedApprovedGroupCount,
                matchedExactRawCount = matchedExactRawCount,
                matchedNormalizedCount = matchedNormalizedCount,
                rejectedNonWhitelistedGroupCount = rejectedNonWhitelistedGroupCount,
                rejectedDirectChatCount = rejectedDirectChatCount,
                skippedSummaryCount = skippedSummaryCount,
                ignoredNonConversationCount = ignoredNonConversationCount,
                shortcutIdPresentCount = shortcutIdPresentCount,
                tagPresentCount = tagPresentCount,
                messagingStyleGroupTrueCount = messagingStyleGroupTrueCount,
                messagingStyleGroupFalseCount = messagingStyleGroupFalseCount,
                extraIsGroupTrueCount = extraIsGroupTrueCount,
                extraIsGroupFalseCount = extraIsGroupFalseCount,
                titleOnlyGroupAmbiguityCount = titleOnlyGroupAmbiguityCount,
                matchedWithoutExplicitGroupFlagCount = matchedWithoutExplicitGroupFlagCount,
                lastEvaluatedAt = lastEvaluatedAt,
                groupBreakdown = breakdown
            )
        }
    }

    companion object {
        const val PREFS_NAME = "whitelist_dry_run_prefs"
        private const val KEY_STATE_JSON = "dry_run_state_v1"
        private const val MAX_HASHES_PER_GROUP = 20
    }
}
