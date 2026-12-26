package com.example.garden

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private const val BASE = "https://open.plantbook.io/api/v1/plant/"

private suspend fun get(path: String, key: String): JSONObject = withContext(Dispatchers.IO) {
    val con = URL(BASE + path).openConnection() as HttpURLConnection
    con.connectTimeout = 10000
    con.readTimeout = 10000
    con.setRequestProperty("Authorization", "Token $key")
    try {
        check(con.responseCode == 200) { "OpenPlantBook returned error ${con.responseCode}. Check your API key." }
        JSONObject(con.inputStream.bufferedReader().readText())
    } finally { con.disconnect() }
}

private fun describe(d: JSONObject): String {
    fun range(f: String) = "${d.optString("min_$f", "?")}–${d.optString("max_$f", "?")}"
    return "${d.optString("display_pid")}\nTemperature ${range("temp")} °C\nSoil moisture ${range("soil_moist")}%\n" +
        "Light ${range("light_lux")} lux\nHumidity ${range("env_humid")}%\nSoil conductivity ${range("soil_ec")} µS/cm\nData: OpenPlantBook"
}

@Composable
fun SpeciesSearch(picked: (String) -> Unit) {
    val prefs = LocalContext.current.getSharedPreferences("plantbook", Context.MODE_PRIVATE)
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(prefs.getString("key", "") ?: "") }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    var message by remember { mutableStateOf("") }
    fun run(block: suspend () -> Unit) = scope.launch {
        message = "Searching…"
        try { block() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { message = e.message ?: "Couldn't reach OpenPlantBook." }
    }
    Column {
        OutlinedTextField(key, { key = it.trim(); prefs.edit().putString("key", key).apply() },
            label = { Text("OpenPlantBook API key") }, visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(query, { query = it }, label = { Text("Species, e.g. Lavandula") })
        TextButton({
            run {
                val a = get("search?limit=15&alias=${Uri.encode(query.trim())}", key).getJSONArray("results")
                results = (0 until a.length()).map { a.getJSONObject(it).run { getString("pid") to getString("display_pid") } }
                message = if (results.isEmpty()) "No match. Try the Latin name." else ""
            }
        }, enabled = key.isNotBlank() && query.trim().length >= 3) { Text("Search species") }
        results.forEach { (pid, label) ->
            TextButton({
                run {
                    picked(describe(get("detail/${Uri.encode(pid)}/", key)))
                    results = emptyList()
                    message = "Added $label"
                }
            }) { Text(label) }
        }
        if (message.isNotEmpty()) Text(message)
    }
}
