package org.allpick.autoclicker

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class TargetPoint(
    val id: Int,
    var x: Int,
    var y: Int,
    var delayMs: Long = 200L,
    var holdMs: Long = 45L,
    var enabled: Boolean = true
)

data class ClickerSettings(
    val defaultIntervalMs: Long = 200L,
    val defaultHoldMs: Long = 45L,
    val jitterMs: Long = 15L,
    val jitterPx: Int = 3,
    val infiniteLoop: Boolean = true,
    val maxCycles: Int = 100
)

object ClickPrefs {
    const val MAX_TARGETS = 5
    const val MIN_INTERVAL_MS = 40L
    const val MIN_HOLD_MS = 20L

    private const val PREF_NAME = "allpick_autoclicker_prefs"
    private const val KEY_SETTINGS = "settings_json"
    private const val KEY_TARGETS = "targets_json"

    fun loadSettings(context: Context): ClickerSettings {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return ClickerSettings()
        return try {
            val obj = JSONObject(raw)
            ClickerSettings(
                defaultIntervalMs = obj.optLong("defaultIntervalMs", 200L).coerceAtLeast(MIN_INTERVAL_MS),
                defaultHoldMs = obj.optLong("defaultHoldMs", 45L).coerceAtLeast(MIN_HOLD_MS),
                jitterMs = obj.optLong("jitterMs", 15L).coerceIn(0L, 500L),
                jitterPx = obj.optInt("jitterPx", 3).coerceIn(0, 20),
                infiniteLoop = obj.optBoolean("infiniteLoop", true),
                maxCycles = obj.optInt("maxCycles", 100).coerceIn(1, 100000)
            )
        } catch (_: Exception) {
            ClickerSettings()
        }
    }

    fun saveSettings(context: Context, settings: ClickerSettings) {
        val obj = JSONObject().apply {
            put("defaultIntervalMs", settings.defaultIntervalMs.coerceAtLeast(MIN_INTERVAL_MS))
            put("defaultHoldMs", settings.defaultHoldMs.coerceAtLeast(MIN_HOLD_MS))
            put("jitterMs", settings.jitterMs.coerceIn(0L, 500L))
            put("jitterPx", settings.jitterPx.coerceIn(0, 20))
            put("infiniteLoop", settings.infiniteLoop)
            put("maxCycles", settings.maxCycles.coerceIn(1, 100000))
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SETTINGS, obj.toString())
            .apply()
    }

    fun loadTargets(context: Context): MutableList<TargetPoint> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_TARGETS, null) ?: return mutableListOf()
        val list = mutableListOf<TargetPoint>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until minOf(arr.length(), MAX_TARGETS)) {
                val o = arr.getJSONObject(i)
                list.add(
                    TargetPoint(
                        id = i + 1,
                        x = o.optInt("x", 300),
                        y = o.optInt("y", 500 + i * 140),
                        delayMs = o.optLong("delayMs", 200L).coerceAtLeast(MIN_INTERVAL_MS),
                        holdMs = o.optLong("holdMs", 45L).coerceAtLeast(MIN_HOLD_MS),
                        enabled = o.optBoolean("enabled", true)
                    )
                )
            }
        } catch (_: Exception) {
            // ignore corrupted data
        }
        return list
    }

    fun saveTargets(context: Context, targets: List<TargetPoint>) {
        val arr = JSONArray()
        targets.take(MAX_TARGETS).forEachIndexed { idx, t ->
            val o = JSONObject().apply {
                put("id", idx + 1)
                put("x", t.x)
                put("y", t.y)
                put("delayMs", t.delayMs.coerceAtLeast(MIN_INTERVAL_MS))
                put("holdMs", t.holdMs.coerceAtLeast(MIN_HOLD_MS))
                put("enabled", t.enabled)
            }
            arr.put(o)
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TARGETS, arr.toString())
            .apply()
    }
}
