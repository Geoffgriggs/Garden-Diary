package com.example.garden

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

val FEEDS = listOf("Nitrogen based", "Potassium based", "Balanced", "Ericaceous")

// Names used by earlier versions
private fun rename(type: String) = when (type) {
    "Nitrogen heavy" -> "Nitrogen based"
    "Potassium heavy" -> "Potassium based"
    in FEEDS -> type
    else -> "Balanced"
}

fun load(c: Context): List<JSONObject> {
    val a = JSONArray(c.getSharedPreferences("garden", 0).getString("plants", "[]"))
    return (0 until a.length()).map { a.getJSONObject(it) }
}
fun save(c: Context, list: List<JSONObject>) =
    c.getSharedPreferences("garden", 0).edit().putString("plants", JSONArray(list).toString()).apply()

// Dates are stored as "MM-dd" and repeat every year
fun dates(p: JSONObject, key: String) = p.optString(key).split(",").filter { it.isNotEmpty() }
fun weekNumber(friday: LocalDate) = friday.toEpochDay() / 7
fun nextFriday(): LocalDate = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.FRIDAY))

private fun onDate(p: JSONObject, key: String, friday: LocalDate) =
    (0L..6L).any { friday.plusDays(it).toString().substring(5) in dates(p, key) }

val CATEGORIES = listOf("Vegetables", "Ornamentals")

// Fertilising schedules; a single schedule saved by version 2 is carried over
fun feeds(p: JSONObject): List<JSONObject> = savedFeeds(p).map { it.put("type", rename(it.optString("type"))) }

private fun savedFeeds(p: JSONObject): List<JSONObject> {
    val a = p.optJSONArray("feeds")
    if (a != null) return (0 until a.length()).map { a.getJSONObject(it) }
    if (p.optInt("feedEvery") == 0) return emptyList()
    return listOf(JSONObject().put("every", p.optInt("feedEvery")).put("from", p.optInt("feedFrom", 1))
        .put("to", p.optInt("feedTo", 12)).put("type", p.optString("feedType", "Balanced")))
}

private fun repeats(s: JSONObject, anchor: Long, friday: LocalDate): Boolean {
    val every = s.optInt("every")
    if (every == 0) return false
    val from = s.optInt("from", 1)
    val to = s.optInt("to", 12)
    val month = friday.monthValue
    val inSeason = if (from <= to) month in from..to else month >= from || month <= to
    return inSeason && Math.floorMod(weekNumber(friday) - anchor, every.toLong()) == 0L
}

// Tasks for the seven days starting on the given Friday
fun summary(plants: List<JSONObject>, friday: LocalDate): String {
    val lines = mutableListOf<String>()
    fun add(title: String, due: List<JSONObject>) {
        if (due.isNotEmpty()) lines.add("$title: ${due.joinToString { it.optString("name") }}")
    }
    add("Needs watering", plants.filter {
        repeats(JSONObject().put("every", it.optInt("waterEvery")).put("from", it.optInt("waterFrom", 1))
            .put("to", it.optInt("waterTo", 12)), it.optLong("anchor"), friday)
    })
    add("Needs mulching", plants.filter { onDate(it, "mulch", friday) })
    FEEDS.forEach { type ->
        add("Needs fertiliser ($type)", plants.filter { p ->
            feeds(p).any { it.optString("type") == type && repeats(it, p.optLong("anchor"), friday) }
        })
    }
    add("Needs sowing", plants.filter { onDate(it, "sow", friday) })
    add("Needs planting", plants.filter { onDate(it, "plant", friday) })
    add("Needs pruning", plants.filter { onDate(it, "prune", friday) })
    return lines.joinToString("\n")
}
