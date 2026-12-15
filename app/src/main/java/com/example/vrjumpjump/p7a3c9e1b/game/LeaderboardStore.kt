package com.example.vrjumpjump.p7a3c9e1b.game

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LeaderboardEntry(
    val id: Long,
    val playerName: String,
    val score: Int,
    val maxCombo: Int,
    val pawnLabel: String,
    val dateLabel: String,
    val isPresetTarget: Boolean = false,
)

/**
 * Pure ranking logic for Top-10 leaderboard management (unit-testable without Android).
 */
object LeaderboardRanker {
    const val MAX_ENTRIES = 10

    fun defaultBenchmarks(): List<LeaderboardEntry> = listOf(
        LeaderboardEntry(1L, "跳一跳大师 (标杆)", 50, 5, "水晶", "系统标杆", isPresetTarget = true),
        LeaderboardEntry(2L, "空间达人 (标杆)", 25, 3, "小火箭", "系统标杆", isPresetTarget = true),
        LeaderboardEntry(3L, "新手靶标 (标杆)", 10, 1, "机器人", "系统标杆", isPresetTarget = true),
    )

    fun insertAndRank(
        current: List<LeaderboardEntry>,
        newEntry: LeaderboardEntry,
    ): List<LeaderboardEntry> {
        if (newEntry.score <= 0) return current
        return (current + newEntry)
            .sortedWith(
                compareByDescending<LeaderboardEntry> { it.score }
                    .thenByDescending { it.maxCombo }
                    .thenByDescending { it.id }
            )
            .take(MAX_ENTRIES)
    }
}

/**
 * Persistent local leaderboard backed by SharedPreferences.
 * Structured with a clean player identity boundary so PICO Platform SDK account/leaderboard
 * can replace or sync with this store once an official AppID is configured.
 */
class LeaderboardStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val dateFormat = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

    fun loadEntries(): List<LeaderboardEntry> {
        val raw = prefs.getString(KEY_ENTRIES, null)
        if (raw.isNullOrBlank()) return LeaderboardRanker.defaultBenchmarks()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<LeaderboardEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    LeaderboardEntry(
                        id = o.optLong("id", i.toLong()),
                        playerName = o.optString("playerName", "PICO 玩家"),
                        score = o.optInt("score", 0),
                        maxCombo = o.optInt("maxCombo", 0),
                        pawnLabel = o.optString("pawnLabel", "经典"),
                        dateLabel = o.optString("dateLabel", ""),
                        isPresetTarget = o.optBoolean("isPresetTarget", false),
                    )
                )
            }
            if (list.isEmpty()) LeaderboardRanker.defaultBenchmarks() else list
        }.getOrElse { LeaderboardRanker.defaultBenchmarks() }
    }

    fun recordScore(
        playerName: String,
        score: Int,
        maxCombo: Int,
        pawnLabel: String,
    ): List<LeaderboardEntry> {
        val current = loadEntries()
        if (score <= 0) return current
        val entry = LeaderboardEntry(
            id = System.currentTimeMillis(),
            playerName = playerName,
            score = score,
            maxCombo = maxCombo,
            pawnLabel = pawnLabel,
            dateLabel = dateFormat.format(Date()),
            isPresetTarget = false,
        )
        val updated = LeaderboardRanker.insertAndRank(current, entry)
        saveEntries(updated)
        return updated
    }

    fun loadBestScore(): Int = loadEntries()
        .filterNot { it.isPresetTarget }
        .maxOfOrNull { it.score } ?: 0

    fun clearPlayerScores(): List<LeaderboardEntry> {
        val defaults = LeaderboardRanker.defaultBenchmarks()
        saveEntries(defaults)
        return defaults
    }

    private fun saveEntries(entries: List<LeaderboardEntry>) {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("playerName", e.playerName)
                    put("score", e.score)
                    put("maxCombo", e.maxCombo)
                    put("pawnLabel", e.pawnLabel)
                    put("dateLabel", e.dateLabel)
                    put("isPresetTarget", e.isPresetTarget)
                }
            )
        }
        prefs.edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "vr_jump_jump_leaderboard"
        private const val KEY_ENTRIES = "entries_v1"
    }
}
