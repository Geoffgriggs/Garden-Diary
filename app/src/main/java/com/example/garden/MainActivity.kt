package com.example.garden

import android.Manifest
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Reminders.schedule(this)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF234D2C),
                secondary = Color(0xFF8E2F5B), background = Color(0xFFF3F6F0))) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Garden() }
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
    if (img != null) Image(img, "Plant photo", Modifier.fillMaxWidth().height(200.dp), contentScale = ContentScale.Crop)
}

@Composable
fun Garden() {
    val c = LocalContext.current
    val store = remember { Store(c) }
    var plants by remember { mutableStateOf(store.plants()) }
    var tick by remember { mutableIntStateOf(0) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { if (it) Reminders.now(c) }
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }

    LazyColumn(Modifier.safeDrawingPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text("My garden", style = MaterialTheme.typography.displaySmall, fontFamily = FontFamily.Serif)
            Button({ adding = true }) { Text("Add plant") }
            if (plants.isEmpty()) Text("Add your first plant to see its care jobs.")
        }
        items(plants, key = { it.id }) { plant ->
            var year by remember { mutableStateOf(false) }
            Card(Modifier.fillMaxWidth()) {
                Photo(plant.photo)
                Column(Modifier.padding(16.dp)) {
                    Text(plant.name, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Serif)
                    Text(plant.type)
                    if (plant.info.isNotEmpty()) Text(plant.info, style = MaterialTheme.typography.bodySmall)
                    tick.let { _ ->
                        val jobs = due(plant)
                        if (jobs.isEmpty()) Text("Nothing to do this month.")
                        jobs.forEach { j ->
                            Text(j.title, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleMedium)
                            Text(j.advice)
                            val done = store.isDone(plant, j)
                            TextButton({ store.setDone(plant, j); tick++ }, enabled = !done) { Text(if (done) "Done this month" else "Mark as done") }
                        }
                    }
                    TextButton({ year = !year }) { Text(if (year) "Hide year plan" else "Show year plan") }
                    if (year) {
                        CARE[plant.type].orEmpty().forEach { j ->
                            val months = j.months.joinToString { Month.of(it).getDisplayName(TextStyle.SHORT, Locale.UK) }
                            Text("${j.title} ($months): ${j.advice}", Modifier.padding(bottom = 8.dp))
                        }
                        TextButton({ plants = plants - plant; store.save(plants); File(plant.photo).delete() }) { Text("Remove plant") }
                    }
                }
            }
        }
    }
    if (adding) AddPlant({ adding = false }) { plants = plants + it; store.save(plants); adding = false; Reminders.now(c) }
}

@Composable
fun AddPlant(close: () -> Unit, add: (Plant) -> Unit) {
    val c = LocalContext.current
    var name by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(CARE.keys.first()) }
    var photo by rememberSaveable { mutableStateOf("") }
    var pending by rememberSaveable { mutableStateOf("") }
    var info by rememberSaveable { mutableStateOf("") }
    var care by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    fun newFile() = File(c.filesDir, "${UUID.randomUUID()}.jpg")
    val camera = rememberLauncherForActivityResult(TakePicture()) { if (it) photo = pending }
    val gallery = rememberLauncherForActivityResult(PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            val f = newFile()
            c.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { i.copyTo(it) } }
            photo = f.path
        }
    }
    AlertDialog(onDismissRequest = close,
        title = { Text("Add plant") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("Name, e.g. Rose by the gate") })
                Box {
                    OutlinedButton({ menu = true }) { Text("Care plan: $type") }
                    DropdownMenu(menu, { menu = false }) {
                        CARE.keys.forEach { k -> DropdownMenuItem({ Text(k) }, { type = k; menu = false }) }
                    }
                }
                SpeciesSearch { i, k -> info = i; care = k }
                TextButton({
                    val f = newFile(); pending = f.path
                    camera.launch(FileProvider.getUriForFile(c, "com.example.garden.files", f))
                }) { Text("Take photo") }
                TextButton({ gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }) { Text("Choose from gallery") }
                Photo(photo)
            }
        },
        confirmButton = { TextButton({ add(Plant(UUID.randomUUID().toString(), name.trim(), type, photo, info, care)) }, enabled = name.isNotBlank()) { Text("Save plant") } },
        dismissButton = { TextButton(close) { Text("Cancel") } })
}
