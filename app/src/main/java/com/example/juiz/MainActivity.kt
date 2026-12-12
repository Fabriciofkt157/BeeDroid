@file:OptIn(ExperimentalMaterial3Api::class)
package com.example.juiz

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

// ---------- Modelo e armazenamento local ----------
data class Test(val input: String, val output: String)
data class Problem(val id: String, val title: String, val statement: String,
                   val timeLimit: Double, val memoryMb: Int, val tests: List<Test>)

fun testsJson(t: List<Test>) = JSONArray(t.map { JSONObject().put("input", it.input).put("output", it.output) })
fun Problem.toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("statement", statement)
    .put("timeLimit", timeLimit).put("memoryMb", memoryMb).put("tests", testsJson(tests))
fun JSONObject.toProblem(): Problem {
    val a = getJSONArray("tests")
    return Problem(optString("id", UUID.randomUUID().toString()), getString("title"), optString("statement"),
        optDouble("timeLimit", 1.0), optInt("memoryMb", 256),
        (0 until a.length()).map { Test(a.getJSONObject(it).getString("input"), a.getJSONObject(it).getString("output")) })
}
fun prefs(c: Context) = c.getSharedPreferences("juiz", 0)
fun load(c: Context): List<Problem> = JSONArray(prefs(c).getString("problems", "[]")).let { a ->
    (0 until a.length()).map { a.getJSONObject(it).toProblem() } }
fun save(c: Context, l: List<Problem>) =
    prefs(c).edit().putString("problems", JSONArray(l.map { it.toJson() }).toString()).apply()

// ---------- Cliente do juiz (servidor no Termux) ----------
const val DEFAULT_URL = "http://127.0.0.1:8080"
fun judge(url: String, p: Problem, lang: String, code: String): String {
    val body = JSONObject().put("language", lang).put("code", code).put("timeLimit", p.timeLimit)
        .put("memoryMb", p.memoryMb).put("tests", testsJson(p.tests))
    val c = URL("$url/judge").openConnection() as HttpURLConnection
    c.requestMethod = "POST"; c.doOutput = true; c.readTimeout = 300000
    c.setRequestProperty("Content-Type", "application/json")
    c.outputStream.use { it.write(body.toString().toByteArray()) }
    return c.inputStream.bufferedReader().readText()
}

val LANGS = listOf("python" to "Python", "cpp" to "C++", "kotlin" to "Kotlin", "csharp" to "C#")
val TEMPLATES = mapOf(
    "python" to "n = int(input())\nprint(n)\n",
    "cpp" to "#include <bits/stdc++.h>\nusing namespace std;\n\nint main() {\n    return 0;\n}\n",
    "kotlin" to "fun main() {\n    val n = readLine()!!.trim().toInt()\n    println(n)\n}\n",
    "csharp" to "using System;\n\nclass Program {\n    static void Main() {\n        Console.WriteLine(Console.ReadLine());\n    }\n}\n")

class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setContent { MaterialTheme { Surface { App(this) } } }
    }
}

sealed interface Screen {
    object Home : Screen; object Settings : Screen; object Import : Screen
    class Detail(val p: Problem) : Screen; class Edit(val p: Problem?) : Screen
}

@Composable fun App(c: Context) {
    var problems by remember { mutableStateOf(load(c)) }
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    fun persist(l: List<Problem>) { problems = l; save(c, l) }
    BackHandler(screen != Screen.Home) { screen = Screen.Home }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(12.dp)) {
        when (val s = screen) {
            Screen.Home -> Home(c, problems) { screen = it }
            is Screen.Detail -> Detail(c, s.p, { screen = Screen.Edit(s.p) }, { persist(problems - s.p); screen = Screen.Home })
            is Screen.Edit -> Edit(s.p) { n ->
                if (n != null) persist(if (s.p == null) problems + n else problems.map { if (it.id == s.p.id) n else it })
                screen = if (n != null) Screen.Detail(n) else Screen.Home
            }
            Screen.Import -> ImportScreen { persist(problems + it); screen = Screen.Home }
            Screen.Settings -> SettingsScreen(c)
        }
    }
}

@Composable fun Home(c: Context, ps: List<Problem>, go: (Screen) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ go(Screen.Edit(null)) }) { Text("+ Problema") }
        OutlinedButton({ go(Screen.Import) }) { Text("Importar") }
        OutlinedButton({ go(Screen.Settings) }) { Text("⚙") }
    }
    if (ps.isEmpty()) Text("Nenhum problema ainda. Cadastre um ou importe um JSON.", Modifier.padding(top = 16.dp))
    LazyColumn(Modifier.padding(top = 8.dp)) {
        items(ps) { p ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { go(Screen.Detail(p)) }) {
                val ok = prefs(c).getBoolean("ok_${p.id}", false)
                Text((if (ok) "✓ " else "") + p.title, Modifier.padding(16.dp))
            }
        }
    }
}

@Composable fun Edit(p: Problem?, done: (Problem?) -> Unit) {
    var title by remember { mutableStateOf(p?.title ?: "") }
    var st by remember { mutableStateOf(p?.statement ?: "") }
    var tl by remember { mutableStateOf((p?.timeLimit ?: 1.0).toString()) }
    var mem by remember { mutableStateOf((p?.memoryMb ?: 256).toString()) }
    val tests = remember { mutableStateListOf<Test>().apply { addAll(p?.tests ?: listOf(Test("", ""))) } }
    val w = Modifier.fillMaxWidth()
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(title, { title = it }, w, label = { Text("Título") })
        OutlinedTextField(st, { st = it }, w, label = { Text("Enunciado") }, minLines = 4)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(tl, { tl = it }, Modifier.weight(1f), label = { Text("Tempo (s)") })
            OutlinedTextField(mem, { mem = it }, Modifier.weight(1f), label = { Text("Memória (MB)") })
        }
        tests.forEachIndexed { i, t ->
            Text("Caso ${i + 1}")
            OutlinedTextField(t.input, { tests[i] = t.copy(input = it) }, w, label = { Text("Entrada") })
            OutlinedTextField(t.output, { tests[i] = t.copy(output = it) }, w, label = { Text("Saída esperada") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ tests.add(Test("", "")) }) { Text("+ Caso") }
            Button({ done(Problem(p?.id ?: UUID.randomUUID().toString(), title, st, tl.toDoubleOrNull() ?: 1.0,
                mem.toIntOrNull() ?: 256, tests.toList())) }, enabled = title.isNotBlank()) { Text("Salvar") }
            TextButton({ done(null) }) { Text("Cancelar") }
        }
    }
}

@Composable fun Detail(c: Context, p: Problem, edit: () -> Unit, del: () -> Unit) {
    var lang by remember { mutableStateOf(prefs(c).getString("lang", "python")!!) }
    var code by remember(lang) { mutableStateOf(prefs(c).getString("code_${p.id}_$lang", TEMPLATES[lang]!!)!!) }
    var busy by remember { mutableStateOf(false) }
    var res by remember { mutableStateOf<Pair<String, String>?>(null) }
    val scope = rememberCoroutineScope()
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(p.title, style = MaterialTheme.typography.titleLarge)
        Text("${p.timeLimit}s · ${p.memoryMb} MB · ${p.tests.size} casos", style = MaterialTheme.typography.bodySmall)
        Text(p.statement)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LANGS.forEach { (k, n) ->
                FilterChip(lang == k, { lang = k; prefs(c).edit().putString("lang", k).apply() }, { Text(n) })
            }
        }
        OutlinedTextField(code, { code = it; prefs(c).edit().putString("code_${p.id}_$lang", it).apply() },
            Modifier.fillMaxWidth().heightIn(min = 240.dp), textStyle = mono)
        Button({
            busy = true; res = null
            scope.launch {
                val r = withContext(Dispatchers.IO) {
                    try {
                        val j = JSONObject(judge(prefs(c).getString("url", DEFAULT_URL)!!, p, lang, code))
                        j.getString("verdict") to j.optString("detail")
                    } catch (e: Exception) { "Erro de conexão" to (e.message ?: "Servidor do Termux está rodando?") }
                }
                res = r; busy = false
                if (r.first == "Accepted") prefs(c).edit().putBoolean("ok_${p.id}", true).apply()
            }
        }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (busy) "Julgando…" else "Enviar") }
        res?.let { (v, d) ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(v, style = MaterialTheme.typography.titleMedium)
                    if (d.isNotBlank()) Text(d, style = mono)
                }
            }
        }
        Row { TextButton(edit) { Text("Editar") }; TextButton(del) { Text("Excluir") } }
    }
}

@Composable fun ImportScreen(done: (List<Problem>) -> Unit) {
    var txt by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Cole um array JSON de problemas (title, statement, timeLimit, memoryMb, tests[{input, output}]).")
        OutlinedTextField(txt, { txt = it }, Modifier.fillMaxWidth().heightIn(min = 280.dp))
        if (err.isNotEmpty()) Text(err)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                try {
                    val a = JSONArray(txt)
                    done((0 until a.length()).map { a.getJSONObject(it).toProblem().copy(id = UUID.randomUUID().toString()) })
                } catch (e: Exception) { err = "JSON inválido: ${e.message}" }
            }) { Text("Importar") }
            TextButton({ done(emptyList()) }) { Text("Cancelar") }
        }
    }
}

@Composable fun SettingsScreen(c: Context) {
    var url by remember { mutableStateOf(prefs(c).getString("url", DEFAULT_URL)!!) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Endereço do juiz", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(url, { url = it; prefs(c).edit().putString("url", it).apply() }, Modifier.fillMaxWidth())
        Text("No Termux: python3 server.py (porta 8080).")
    }
}
