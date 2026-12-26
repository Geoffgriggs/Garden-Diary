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

data class Due(val plant: String, val note: String)

// Notes for this week's dates, or null if none of the dates falls in the week
private fun onDate(p: JSONObject, key: String, friday: LocalDate): String? {
    val week = (0L..6L).map { friday.plusDays(it).toString().substring(5) }
    val due = dates(p, key).filter { it in week }
    if (due.isEmpty()) return null
    return due.map { p.optString("note_${key}_$it") }.filter { it.isNotBlank() }.joinToString("\n")
}

// Tasks for the seven days starting on the given Friday, as heading to plants
fun tasks(plants: List<JSONObject>, friday: LocalDate): List<Pair<String, List<Due>>> {
    val out = mutableListOf<Pair<String, List<Due>>>()
    fun add(title: String, note: (JSONObject) -> String?) {
        val due = plants.mapNotNull { p -> note(p)?.let { Due(p.optString("name"), it) } }
        if (due.isNotEmpty()) out.add(title to due)
    }
    add("Needs watering") { p ->
        val water = JSONObject().put("every", p.optInt("waterEvery")).put("from", p.optInt("waterFrom", 1))
            .put("to", p.optInt("waterTo", 12))
        if (repeats(water, p.optLong("anchor"), friday)) p.optString("waterNote") else null
    }
    add("Needs mulching") { onDate(it, "mulch", friday) }
    FEEDS.forEach { type ->
        add("Needs fertiliser ($type)") { p ->
            val due = feeds(p).filter { it.optString("type") == type && repeats(it, p.optLong("anchor"), friday) }
            if (due.isEmpty()) null else due.map { it.optString("note") }.filter { it.isNotBlank() }.joinToString("\n")
        }
    }
    add("Needs sowing") { onDate(it, "sow", friday) }
    add("Needs planting") { onDate(it, "plant", friday) }
    add("Needs pruning") { onDate(it, "prune", friday) }
    return out
}

fun summary(plants: List<JSONObject>, friday: LocalDate) = tasks(plants, friday)
    .joinToString("\n") { (title, due) -> "$title: ${due.joinToString { it.plant }}" }
