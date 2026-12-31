package com.xteink.vpet

import android.content.Context
import org.json.JSONObject

data class CareState(
    val schemaVersion: Int = 1,
    val monsterId: String = "botamon",
    val stage: String = "EGG", // EGG, BABY, CHILD, ADULT, PERFECT, ULTIMATE
    val hunger: Int = 40, // 0..100 (càng cao càng đói)
    val strength: Int = 5,
    val waste: Int = 0, // 0..5
    val ageMinutes: Int = 0,
    val careMistakes: Int = 0,
    val trainingCount: Int = 0,
    val overfeedCount: Int = 0,
    val battles: Int = 0,
    val wins: Int = 0,
    val evoBranchCursor: Int = 0,
    val sleeping: Boolean = false,
    val sick: Boolean = false,
    val injured: Boolean = false,
    val dead: Boolean = false,
    val lastUpdateMs: Long = System.currentTimeMillis(),
    val posX: Float = 48f,
    val posY: Float = 110f
) {
    fun checksum(): Int {
        val raw = "$schemaVersion|$monsterId|$stage|$hunger|$strength|$waste|$ageMinutes|" +
            "$careMistakes|$trainingCount|$overfeedCount|$battles|$wins|$evoBranchCursor|" +
            "$sleeping|$sick|$injured|$dead"
        var h = 2166136261.toInt()
        for (ch in raw) {
            h = h xor ch.code
            h *= 16777619
        }
        return h
    }

    fun toJson(): String = JSONObject().apply {
        put("schemaVersion", schemaVersion)
        put("monsterId", monsterId)
        put("stage", stage)
        put("hunger", hunger)
        put("strength", strength)
        put("waste", waste)
        put("ageMinutes", ageMinutes)
        put("careMistakes", careMistakes)
        put("trainingCount", trainingCount)
        put("overfeedCount", overfeedCount)
        put("battles", battles)
        put("wins", wins)
        put("evoBranchCursor", evoBranchCursor)
        put("sleeping", sleeping)
        put("sick", sick)
        put("injured", injured)
        put("dead", dead)
        put("lastUpdateMs", lastUpdateMs)
        put("posX", posX.toDouble())
        put("posY", posY.toDouble())
        put("checksum", checksum())
    }.toString()

    companion object {
        private const val PREFS_NAME = "vpet_state_v1"
        private const val KEY_JSON = "care_json"

        fun load(context: Context): CareState {
            return try {
                val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_JSON, null) ?: return CareState()
                val obj = JSONObject(raw)
                val state = CareState(
                    schemaVersion = obj.optInt("schemaVersion", 1),
                    monsterId = obj.optString("monsterId", "botamon"),
                    stage = obj.optString("stage", "EGG"),
                    hunger = obj.optInt("hunger", 40).coerceIn(0, 100),
                    strength = obj.optInt("strength", 5).coerceAtLeast(1),
                    waste = obj.optInt("waste", 0).coerceIn(0, 5),
                    ageMinutes = obj.optInt("ageMinutes", 0).coerceAtLeast(0),
                    careMistakes = obj.optInt("careMistakes", 0).coerceAtLeast(0),
                    trainingCount = obj.optInt("trainingCount", 0).coerceAtLeast(0),
                    overfeedCount = obj.optInt("overfeedCount", 0).coerceAtLeast(0),
                    battles = obj.optInt("battles", 0).coerceAtLeast(0),
                    wins = obj.optInt("wins", 0).coerceAtLeast(0),
                    evoBranchCursor = obj.optInt("evoBranchCursor", 0).coerceAtLeast(0),
                    sleeping = obj.optBoolean("sleeping", false),
                    sick = obj.optBoolean("sick", false),
                    injured = obj.optBoolean("injured", false),
                    dead = obj.optBoolean("dead", false),
                    lastUpdateMs = obj.optLong("lastUpdateMs", System.currentTimeMillis()),
                    posX = obj.optDouble("posX", 48.0).toFloat(),
                    posY = obj.optDouble("posY", 110.0).toFloat()
                )
                val savedSum = obj.optInt("checksum", Int.MIN_VALUE)
                if (savedSum != Int.MIN_VALUE && savedSum != state.checksum()) {
                    CareState()
                } else {
                    state
                }
            } catch (_: Exception) {
                CareState()
            }
        }

        fun save(context: Context, state: CareState) {
            try {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_JSON, state.toJson())
                    .apply()
            } catch (_: Exception) {
            }
        }
    }
}
