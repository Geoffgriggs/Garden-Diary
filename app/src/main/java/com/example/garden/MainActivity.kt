package com.example.garden

import android.Manifest
import android.app.DatePickerDialog
import android.graphics.ImageDecoder
import android.os.Build
import android.os.Bundle
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import org.json.JSONObject
import org.json.JSONArray
import androidx.compose.ui.res.painterResource
import java.io.File
import java.time.LocalDate
import java.time.Month
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Reminders.schedule(this)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF9E0B20), secondary = Color(0xFF2E6B33))) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFFC5E3B5)) { Garden() }
            }
        }
    }
}

@Composable
fun Photo(path: String) {
    val img = remember(path) {
        runCatching { ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(path))) { d, info, _ ->
            d.setTargetSampleSize(maxOf(1, info.size.width / 1000)) }.asImageBitmap() }.getOrNull()
    }
    if (img != null) Image(img, "Plant photo", Modifier.fillMaxWidth().height(180.dp), contentScale = ContentScale.Crop)
}

@Composable
fun Banner() {
    Box(Modifier.fillMaxWidth().aspectRatio(1.8f).clip(RoundedCornerShape(24.dp))) {
        Image(painterResource(R.drawable.garden), "Garden Diary: cartoon flower and vegetable garden",
            Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
        Canvas(Modifier.fillMaxSize()) {
            val u = size.width / 360f
            val arch = Path().apply { moveTo(12 * u, 100 * u); quadTo(180 * u, -18 * u, 348 * u, 100 * u) }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create("casual", Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                textSize = 100f
            }
            paint.textSize = 100f * 300 * u / paint.measureText("Garden Diary")
            // dark green outline first, then white letters on top
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 7 * u
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = 0xFF1B5E20.toInt()
            drawContext.canvas.nativeCanvas.drawTextOnPath("Garden Diary", arch, 0f, 0f, paint)
            paint.style = Paint.Style.FILL
            paint.color = android.graphics.Color.WHITE
            drawContext.canvas.nativeCanvas.drawTextOnPath("Garden Diary", arch, 0f, 0f, paint)
        }
    }
}

@Composable
fun Bubble(text: String) {
    Surface(color = Color(0xFF1B5E20), shape = RoundedCornerShape(50)) {
        Text(text, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = Color.White,
            fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = casual)
    }
}

private val casual = FontFamily(Typeface.create("casual", Typeface.BOLD))

@Composable
fun Garden() {
    val c = LocalContext.current
    var plants by remember { mutableStateOf(load(c)) }
    var draft by rememberSaveable { mutableStateOf("") }
    val ask = rememberLauncherForActivityResult(RequestPermission()) {}
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }

    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (draft.isNotEmpty()) {
            Editor(draft, { draft = it }) { saved ->
                if (saved != null) {
                    val id = saved.getString("id")
                    plants = if (plants.any { it.getString("id") == id }) plants.map { if (it.getString("id") == id) saved else it } else plants + saved
                    save(c, plants)
                }
                draft = ""
            }
        } else {
            Banner()
            Button(modifier = Modifier.align(Alignment.CenterHorizontally), onClick = { draft = JSONObject().put("id", UUID.randomUUID().toString()).put("anchor", weekNumber(nextFriday())).toString() }) { Text("Add plant") }
            val friday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY))
            val week = summary(plants, friday)
            Bubble("Tasks for this week")
            Surface(Modifier.fillMaxWidth(), color = Color.White, shape = RoundedCornerShape(16.dp)) {
                var shown by remember { mutableStateOf<Pair<String, String>?>(null) }
                Column(Modifier.padding(16.dp)) {
                    if (week.isEmpty()) Text("Nothing due in the week from Friday ${friday.dayOfMonth}.")
                    tasks(plants, friday).forEach { (title, due) ->
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        due.forEach { d ->
                            TextButton({ shown = "$title: ${d.plant}" to d.note }) { Text(d.plant) }
                        }
                    }
                }
                shown?.let { (title, note) ->
                    AlertDialog(onDismissRequest = { shown = null }, title = { Text(title) },
                        text = { Text(note.ifBlank { "No specific notes" }, Modifier.verticalScroll(rememberScrollState())) },
                        confirmButton = { TextButton({ shown = null }) { Text("Close") } })
                }
            }
            if (week.isNotEmpty()) TextButton({ Reminders.notify(c, week) }) { Text("Send test notification") }
            CATEGORIES.forEach { category ->
                Bubble(category)
                val group = plants.filter { it.optString("category", CATEGORIES[1]) == category }
                if (group.isEmpty()) Text("No plants here yet.")
                group.forEach { p ->
                Card(Modifier.fillMaxWidth()) {
                    Photo(p.optString("photo"))
                    Text(p.optString("name"), Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
                    Row {
                        TextButton({ draft = p.toString() }) { Text("Edit") }
                        TextButton({ plants = plants - p; save(c, plants); File(p.optString("photo")).delete() }) { Text("Remove") }
                    }
                }
                }
            }
        }
    }
}

@Composable
fun Pick(label: String, options: List<String>, selected: Int, pick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ open = true }) { Text("$label: ${options[selected]}") }
        DropdownMenu(open, { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem({ Text(o) }, { pick(i); open = false }) }
        }
    }
}

@Composable
fun Editor(draft: String, change: (String) -> Unit, done: (JSONObject?) -> Unit) {
    val c = LocalContext.current
    val p = JSONObject(draft)
    fun set(key: String, value: Any) = change(JSONObject(draft).put(key, value).toString())
    var pending by rememberSaveable { mutableStateOf("") }
    fun newFile() = File(c.filesDir, "${UUID.randomUUID()}.jpg")
    val camera = rememberLauncherForActivityResult(TakePicture()) { if (it) set("photo", pending) }
    val gallery = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            val f = newFile()
            c.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { i.copyTo(it) } }
            set("photo", f.path)
        }
    }
    BackHandler { done(null) }
    OutlinedTextField(p.optString("name"), { set("name", it) }, label = { Text("Plant name") })
    Pick("Section", CATEGORIES, CATEGORIES.indexOf(p.optString("category", CATEGORIES[1])).coerceAtLeast(0)) { set("category", CATEGORIES[it]) }
    Photo(p.optString("photo"))
    Row {
        TextButton({
            val f = newFile(); pending = f.path
            camera.launch(FileProvider.getUriForFile(c, "com.example.garden.files", f))
        }) { Text("Take photo") }
        TextButton({ gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }) { Text("Choose photo") }
    }
    val months = Month.values().map { it.getDisplayName(TextStyle.FULL, Locale.UK) }
    val often = listOf(0, 1, 2, 3, 4, 6, 8)
    fun frequency(value: Int) = if (value == 0) "Never" else if (value == 1) "Weekly" else "Every $value weeks"
    Text("Watering", style = MaterialTheme.typography.titleMedium)
    Pick("How often", often.map(::frequency), often.indexOf(p.optInt("waterEvery")).coerceAtLeast(0)) { set("waterEvery", often[it]) }
    if (p.optInt("waterEvery") > 0) {
        Pick("From", months, p.optInt("waterFrom", 1) - 1) { set("waterFrom", it + 1) }
        Pick("Until end of", months, p.optInt("waterTo", 12) - 1) { set("waterTo", it + 1) }
        OutlinedTextField(p.optString("waterNote"), { set("waterNote", it) }, label = { Text("Watering note (optional)") })
    }
    val schedules = feeds(p)
    fun setFeeds(list: List<JSONObject>) = set("feeds", JSONArray(list))
    Text("Fertilising", style = MaterialTheme.typography.titleMedium)
    schedules.forEachIndexed { n, f ->
        fun update(key: String, value: Any) = setFeeds(schedules.mapIndexed { i, old ->
            if (i == n) JSONObject(old.toString()).put(key, value) else old })
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Pick("Fertiliser", FEEDS, FEEDS.indexOf(f.optString("type")).coerceAtLeast(0)) { update("type", FEEDS[it]) }
                Pick("How often", often.drop(1).map(::frequency), often.indexOf(f.optInt("every")).minus(1).coerceAtLeast(0)) { update("every", often[it + 1]) }
                Pick("From", months, f.optInt("from", 1) - 1) { update("from", it + 1) }
                Pick("Until end of", months, f.optInt("to", 12) - 1) { update("to", it + 1) }
                OutlinedTextField(f.optString("note"), { update("note", it) }, label = { Text("Note (optional)") })
                TextButton({ setFeeds(schedules.filterIndexed { i, _ -> i != n }) }) { Text("Remove schedule") }
            }
        }
    }
    OutlinedButton({ setFeeds(schedules + JSONObject().put("every", 2).put("from", 4).put("to", 9).put("type", "Balanced")) }) { Text("Add fertilising schedule") }
    listOf("sow" to "Sowing", "plant" to "Planting", "prune" to "Pruning", "mulch" to "Mulching").forEach { (key, title) ->
        Text("$title dates (repeat yearly)", style = MaterialTheme.typography.titleMedium)
        dates(p, key).forEach { d ->
            val (m, day) = d.split("-").map { it.toInt() }
            TextButton({
                change(JSONObject(draft).put(key, (dates(p, key) - d).joinToString(",")).apply { remove("note_${key}_$d") }.toString())
            }) { Text("$day ${months[m - 1]} (tap to remove)") }
            OutlinedTextField(p.optString("note_${key}_$d"), { set("note_${key}_$d", it) }, label = { Text("Note (optional)") })
        }
        OutlinedButton({
            val now = LocalDate.now()
            DatePickerDialog(c, { _, _, m, d ->
                val date = "%02d-%02d".format(Locale.UK, m + 1, if (m == 1 && d == 29) 28 else d)
                set(key, (dates(p, key) + date).distinct().sorted().joinToString(","))
            }, now.year, now.monthValue - 1, now.dayOfMonth).show()
        }) { Text("Add ${title.lowercase()} date") }
    }
    Row {
        Button({ done(p) }, enabled = p.optString("name").isNotBlank()) { Text("Save plant") }
        TextButton({ done(null) }) { Text("Cancel") }
    }
}
