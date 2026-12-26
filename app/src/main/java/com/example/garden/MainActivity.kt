package com.example.garden

import android.Manifest
import android.app.DatePickerDialog
import android.graphics.ImageDecoder
import android.os.Build
import android.os.Bundle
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import org.json.JSONObject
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
                Surface(Modifier.fillMaxSize()) { Garden() }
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
            Text("My garden", style = MaterialTheme.typography.displaySmall)
            Button({ draft = JSONObject().put("id", UUID.randomUUID().toString()).put("anchor", weekNumber(nextFriday())).toString() }) { Text("Add plant") }
            val friday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY))
            val week = summary(plants, friday)
            Text(week.ifEmpty { "Nothing due in the week from Friday ${friday.dayOfMonth}." })
            if (week.isNotEmpty()) TextButton({ Reminders.notify(c, week) }) { Text("Send test notification") }
            plants.forEach { p ->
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
    listOf("water" to "Watering", "feed" to "Fertilising").forEach { (key, title) ->
        Text(title, style = MaterialTheme.typography.titleMedium)
        val every = often.indexOf(p.optInt("${key}Every")).coerceAtLeast(0)
        Pick("How often", often.map { if (it == 0) "Never" else if (it == 1) "Weekly" else "Every $it weeks" }, every) { set("${key}Every", often[it]) }
        if (every > 0) {
            Pick("From", months, p.optInt("${key}From", 1) - 1) { set("${key}From", it + 1) }
            Pick("Until end of", months, p.optInt("${key}To", 12) - 1) { set("${key}To", it + 1) }
            if (key == "feed") Pick("Fertiliser", FEEDS, FEEDS.indexOf(p.optString("feedType")).coerceAtLeast(0)) { set("feedType", FEEDS[it]) }
        }
    }
    listOf("prune" to "Pruning", "mulch" to "Mulching").forEach { (key, title) ->
        Text("$title dates (repeat yearly)", style = MaterialTheme.typography.titleMedium)
        dates(p, key).forEach { d ->
            val (m, day) = d.split("-").map { it.toInt() }
            TextButton({ set(key, (dates(p, key) - d).joinToString(",")) }) { Text("$day ${months[m - 1]} (tap to remove)") }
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
