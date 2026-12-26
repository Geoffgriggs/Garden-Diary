package com.example.garden

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class Job(val title: String, val months: List<Int>, val advice: String)
data class Plant(val id: String, val name: String, val type: String, val photo: String, val info: String = "", val care: String = "")

private fun job(t: String, vararg m: Int, a: () -> String) = Job(t, m.toList(), a())

// General UK guidance. Edit or add to suit your garden.
val CARE: Map<String, List<Job>> = linkedMapOf(
  "Rose (bush)" to listOf(
    job("Prune", 2, 3) { "Remove dead, weak and crossing stems. Cut back to outward-facing buds." },
    job("Mulch", 3) { "5–8 cm of garden compost or well-rotted manure, clear of the stems." },
    job("Feed", 4, 6) { "Rose fertiliser (high in potassium). Stop after July." },
    job("Deadhead", 6, 7, 8, 9) { "Remove faded blooms to encourage more." }),
  "Lavender" to listOf(
    job("Trim", 8) { "After flowering, trim stems and a little leafy growth. Don't cut into old bare wood." },
    job("Check drainage", 11) { "No rich mulch or feed needed. Grit around the base helps in wet winters." }),
  "Hydrangea (mophead)" to listOf(
    job("Prune", 4) { "Cut old flower heads back to the first pair of strong buds." },
    job("Feed and mulch", 4) { "General-purpose fertiliser, then compost mulch." },
    job("Water", 6, 7, 8) { "Water deeply in dry spells." }),
  "Clematis (late-flowering, group 3)" to listOf(
    job("Prune", 2) { "Cut all stems to strong buds about 30 cm above ground." },
    job("Mulch", 3) { "Compost around the base, not touching the stems." },
    job("Feed", 4, 5) { "Potassium-rich feed such as rose fertiliser." }),
  "Apple tree" to listOf(
    job("Winter prune", 12, 1, 2) { "Remove dead, diseased and crossing branches. Keep the centre open." },
    job("Feed", 2) { "Sulphate of potash; add general fertiliser if growth is weak." },
    job("Mulch", 3) { "Compost or manure, leaving a gap round the trunk." },
    job("Thin fruit", 6, 7) { "Thin crowded clusters to one or two apples." }),
  "Tomato" to listOf(
    job("Sow", 3) { "Sow indoors somewhere warm." },
    job("Plant out", 6) { "Plant outside once frosts have passed, in a sunny spot." },
    job("Feed and water", 6, 7, 8, 9) { "High-potassium tomato feed weekly once flowering. Water evenly." },
    job("Pinch out", 6, 7, 8) { "Cordon types: remove side shoots." }),
  "Strawberry" to listOf(
    job("Feed", 4, 5, 6) { "High-potassium liquid feed every 1–2 weeks when flowering." },
    job("Mulch", 5) { "Tuck straw under developing fruit." },
    job("Cut back", 8) { "Remove old leaves and straw after fruiting." }),
  "Raspberry (summer)" to listOf(
    job("Feed and mulch", 3) { "General-purpose fertiliser, then compost mulch." },
    job("Prune", 8, 9) { "Cut fruited canes to the ground. Tie in this year's new canes." }),
  "Fuchsia (hardy)" to listOf(
    job("Prune", 3, 4) { "Cut back to healthy new buds." },
    job("Feed", 5, 6, 7, 8) { "Balanced liquid feed every few weeks." },
    job("Protect", 11) { "Mulch thickly over the roots for winter." }),
  "Japanese maple" to listOf(
    job("Light prune", 12) { "Only if needed, while dormant: dead or crossing twigs." },
    job("Mulch", 3) { "Leaf mould or composted bark." },
    job("Water", 6, 7, 8) { "Keep soil moist, ideally with rainwater." }),
  "Other" to listOf(
    job("Mulch", 3) { "Compost on moist soil." },
    job("Feed", 4) { "General-purpose fertiliser." },
    job("Check water", 6, 7, 8) { "Water if the soil is dry a few cm down." })
)

class Store(c: Context) {
    private val p = c.getSharedPreferences("garden", Context.MODE_PRIVATE)
    fun plants(): List<Plant> {
        val a = JSONArray(p.getString("plants", "[]"))
        return (0 until a.length()).map { a.getJSONObject(it).run {
            Plant(getString("id"), getString("name"), getString("type"), getString("photo"), optString("info"), optString("care")) } }
    }
    fun save(list: List<Plant>) = p.edit().putString("plants", JSONArray(list.map {
        JSONObject().put("id", it.id).put("name", it.name).put("type", it.type).put("photo", it.photo).put("info", it.info).put("care", it.care) }).toString()).apply()
    private fun key(plant: Plant, j: Job) = "${plant.id}|${j.title}|${LocalDate.now().toString().take(7)}"
    fun isDone(plant: Plant, j: Job) = p.getBoolean(key(plant, j), false)
    fun setDone(plant: Plant, j: Job) = p.edit().putBoolean(key(plant, j), true).apply()
    // true at most once every 7 days for each job
    fun shouldNotify(plant: Plant, j: Job): Boolean {
        val k = "sent|" + key(plant, j)
        val today = LocalDate.now().toEpochDay()
        if (today - p.getLong(k, 0) < 7) return false
        p.edit().putLong(k, today).apply()
        return true
    }
}
// Timing comes from the care plan; OpenPlantBook's text is added to the matching jobs.
fun due(plant: Plant): List<Job> {
    val care = JSONObject(plant.care.ifEmpty { "{}" })
    return CARE[plant.type].orEmpty().filter { LocalDate.now().monthValue in it.months }.map { j ->
        val t = j.title.lowercase()
        val extra = care.optString(when {
            "prune" in t || "trim" in t -> "pruning"
            "feed" in t -> "fertilization"
            "water" in t -> "watering"
            else -> ""
        })
        if (extra.isEmpty()) j else j.copy(advice = "${j.advice}\nOpenPlantBook: $extra")
    }
}
