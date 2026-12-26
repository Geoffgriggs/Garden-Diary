package com.example.garden

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

val FEEDS = listOf("Balanced", "Nitrogen heavy", "Potassium heavy", "Phosphorus heavy", "Organic")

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

private fun repeats(p: JSONObject, key: String, friday: LocalDate): Boolean {
    val every = p.optInt("${key}Every")
    if (every == 0) return false
    val from = p.optInt("${key}From", 1)
    val to = p.optInt("${key}To", 12)
    val month = friday.monthValue
    val inSeason = if (from <= to) month in from..to else month >= from || month <= to
    return inSeason && Math.floorMod(weekNumber(friday) - p.optLong("anchor"), every.toLong()) == 0L
}

// Tasks for the seven days starting on the given Friday
fun summary(plants: List<JSONObject>, friday: LocalDate): String {
    val lines = mutableListOf<String>()
    fun add(title: String, due: List<JSONObject>) {
        if (due.isNotEmpty()) lines.add("$title: ${due.joinToString { it.optString("name") }}")
    }
    add("Needs watering", plants.filter { repeats(it, "water", friday) })
    add("Needs mulching", plants.filter { onDate(it, "mulch", friday) })
    plants.filter { repeats(it, "feed", friday) }.groupBy { it.optString("feedType", FEEDS[0]) }
        .forEach { (type, due) -> add("Needs fertiliser ($type)", due) }
    add("Needs pruning", plants.filter { onDate(it, "prune", friday) })
    return lines.joinToString("\n")
}
