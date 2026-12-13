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
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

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
        enableEdgeToEdge()
        setContent { AppTheme { App(this) } }
    }
}

val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)

@Composable fun AppTheme(content: @Composable () -> Unit) {
    val cs = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF818CF8), onPrimary = Color(0xFF1E1B4B), primaryContainer = Color(0xFF312E81),
        onPrimaryContainer = Color(0xFFE0E7FF), background = Color(0xFF0F172A), onBackground = Color(0xFFE2E8F0),
        surface = Color(0xFF1E293B), onSurface = Color(0xFFE2E8F0), surfaceVariant = Color(0xFF273449),
        onSurfaceVariant = Color(0xFF94A3B8), outlineVariant = Color(0xFF334155))
    else lightColorScheme(
        primary = Color(0xFF4F46E5), onPrimary = Color.White, primaryContainer = Color(0xFFE0E7FF),
        onPrimaryContainer = Color(0xFF1E1B4B), background = Color(0xFFF1F5F9), onBackground = Color(0xFF0F172A),
        surface = Color.White, onSurface = Color(0xFF0F172A), surfaceVariant = Color(0xFFE2E8F0),
        onSurfaceVariant = Color(0xFF475569), outlineVariant = Color(0xFFCBD5E1))
    MaterialTheme(colorScheme = cs, content = content)
}

// ---------- Componentes ----------
@Composable fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val shape = RoundedCornerShape(16.dp)
    if (onClick == null) OutlinedCard(modifier = modifier, shape = shape, colors = colors, border = border, content = content)
    else OutlinedCard(onClick = onClick, modifier = modifier, shape = shape, colors = colors, border = border, content = content)
}

@Composable fun Page(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {},
                     bottom: @Composable () -> Unit = {}, fab: @Composable () -> Unit = {},
                     content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        modifier = Modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar") } },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
        },
        bottomBar = bottom, floatingActionButton = fab, content = content)
}

@Composable fun BottomBar(content: @Composable ColumnScope.() -> Unit) =
    Surface(tonalElevation = 3.dp, shadowElevation = 8.dp) {
        Column(Modifier.navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }

@Composable fun VerdictCard(v: String, d: String) {
    val col = when (v) {
        "Accepted" -> Color(0xFF16A34A)
        "Presentation Error" -> Color(0xFFD97706)
        "Erro de conexão", "Erro do juiz", "Erro" -> Color(0xFF6B7280)
        else -> Color(0xFFDC2626)
    }
    Surface(shape = RoundedCornerShape(12.dp), color = col.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(v, color = col, fontWeight = FontWeight.Bold)
            if (d.isNotBlank()) Text(d, modifier = Modifier.heightIn(max = 140.dp).verticalScroll(rememberScrollState()).padding(top = 4.dp),
                style = Mono, color = MaterialTheme.colorScheme.onSurface)
        }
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
    when (val s = screen) {
        Screen.Home -> HomeScreen(c, problems) { screen = it }
        is Screen.Detail -> DetailScreen(c, s.p, { screen = Screen.Home }, { screen = Screen.Edit(s.p) },
            { persist(problems - s.p); screen = Screen.Home })
        is Screen.Edit -> EditScreen(s.p) { n ->
            if (n != null) persist(if (s.p == null) problems + n else problems.map { if (it.id == s.p.id) n else it })
            screen = if (n != null) Screen.Detail(n) else if (s.p != null) Screen.Detail(s.p) else Screen.Home
        }
        Screen.Import -> ImportScreen({ screen = Screen.Home }) { new ->
            val have = problems.map { it.title }.toSet()
            val add = new.filter { it.title !in have }
            persist(problems + add); screen = Screen.Home
            Toast.makeText(c, "${add.size} importados, ${new.size - add.size} já existiam", Toast.LENGTH_LONG).show()
        }
        Screen.Settings -> SettingsScreen(c) { screen = Screen.Home }
    }
}

// ---------- Telas ----------
@Composable fun HomeScreen(c: Context, ps: List<Problem>, go: (Screen) -> Unit) {
    val solved = ps.count { prefs(c).getBoolean("ok_${it.id}", false) }
    val sub = MaterialTheme.colorScheme.onSurfaceVariant
    Page("Juiz",
        actions = {
            TextButton({ go(Screen.Import) }) { Text("Importar") }
            IconButton({ go(Screen.Settings) }) { Icon(Icons.Default.Settings, "Configurações") }
        },
        fab = { ExtendedFloatingActionButton(text = { Text("Problema") }, icon = { Icon(Icons.Default.Add, null) },
            onClick = { go(Screen.Edit(null)) }) }
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp, pad.calculateTopPadding() + 8.dp, 16.dp, pad.calculateBottomPadding() + 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ps.isEmpty()) item {
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Nenhum problema ainda", style = MaterialTheme.typography.titleMedium)
                        Text("Importe um arquivo JSON ou cadastre manualmente.", color = sub, modifier = Modifier.padding(vertical = 8.dp))
                        Button({ go(Screen.Import) }) { Text("Importar arquivo") }
                    }
                }
            } else {
                item {
                    Panel(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("$solved de ${ps.size} resolvidos", style = MaterialTheme.typography.titleMedium)
                            LinearProgressIndicator(progress = { solved / ps.size.toFloat() },
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(50)))
                        }
                    }
                }
                items(ps) { p ->
                    val ok = prefs(c).getBoolean("ok_${p.id}", false)
                    Panel(Modifier.fillMaxWidth(), onClick = { go(Screen.Detail(p)) }) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("${p.timeLimit}s · ${p.memoryMb} MB · ${p.tests.size} casos", style = MaterialTheme.typography.bodySmall, color = sub)
                            }
                            if (ok) Icon(Icons.Default.CheckCircle, "Resolvido", tint = Color(0xFF16A34A))
                        }
                    }
                }
            }
        }
    }
}

@Composable fun EditScreen(p: Problem?, done: (Problem?) -> Unit) {
    var title by remember { mutableStateOf(p?.title ?: "") }
    var st by remember { mutableStateOf(p?.statement ?: "") }
    var tl by remember { mutableStateOf((p?.timeLimit ?: 1.0).toString()) }
    var mem by remember { mutableStateOf((p?.memoryMb ?: 256).toString()) }
    val tests = remember { mutableStateListOf<Test>().apply { addAll(p?.tests ?: listOf(Test("", ""))) } }
    val w = Modifier.fillMaxWidth()
    Page(if (p == null) "Novo problema" else "Editar problema", onBack = { done(null) },
        bottom = { BottomBar {
            Button({ done(Problem(p?.id ?: UUID.randomUUID().toString(), title, st, tl.toDoubleOrNull() ?: 1.0,
                mem.toIntOrNull() ?: 256, tests.toList())) }, w, enabled = title.isNotBlank()) { Text("Salvar") }
        } }
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(title, { title = it }, w, label = { Text("Título") })
            OutlinedTextField(st, { st = it }, w, label = { Text("Enunciado") }, minLines = 4)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(tl, { tl = it }, Modifier.weight(1f), label = { Text("Tempo (s)") })
                OutlinedTextField(mem, { mem = it }, Modifier.weight(1f), label = { Text("Memória (MB)") })
            }
            Text("Casos de teste", style = MaterialTheme.typography.titleSmall)
            tests.forEachIndexed { i, t ->
                Panel(w) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Caso ${i + 1}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            if (tests.size > 1) IconButton({ tests.removeAt(i) }) { Icon(Icons.Default.Delete, "Remover caso") }
                        }
                        OutlinedTextField(t.input, { tests[i] = t.copy(input = it) }, w, label = { Text("Entrada") }, textStyle = Mono)
                        OutlinedTextField(t.output, { tests[i] = t.copy(output = it) }, w, label = { Text("Saída esperada") }, textStyle = Mono)
                    }
                }
            }
            OutlinedButton({ tests.add(Test("", "")) }, w) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Adicionar caso") }
        }
    }
}

@Composable fun DetailScreen(c: Context, p: Problem, back: () -> Unit, edit: () -> Unit, del: () -> Unit) {
    var lang by remember { mutableStateOf(prefs(c).getString("lang", "python")!!) }
    var code by remember(lang) { mutableStateOf(prefs(c).getString("code_${p.id}_$lang", TEMPLATES[lang]!!)!!) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var res by remember { mutableStateOf<Pair<String, String>?>(null) }
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Excluir problema?") }, text = { Text(p.title) },
        confirmButton = { TextButton({ del() }) { Text("Excluir") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancelar") } })
    Page(p.title, onBack = back,
        actions = {
            IconButton(edit) { Icon(Icons.Default.Edit, "Editar") }
            IconButton({ confirm = true }) { Icon(Icons.Default.Delete, "Excluir") }
        },
        bottom = { BottomBar {
            res?.let { (v, d) -> VerdictCard(v, d) }
            Button({
                busy = true; res = null
                scope.launch {
                    val r = withContext(Dispatchers.IO) {
                        try {
                            val j = JSONObject(judge(prefs(c).getString("url", DEFAULT_URL)!!, p, lang, code))
                            j.getString("verdict") to j.optString("detail")
                        } catch (e: Exception) { "Erro de conexão" to (e.message ?: "O servidor do Termux está rodando?") }
                    }
                    res = r; busy = false
                    if (r.first == "Accepted") prefs(c).edit().putBoolean("ok_${p.id}", true).apply()
                }
            }, Modifier.fillMaxWidth().height(52.dp), enabled = !busy) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = cs.onPrimary, strokeWidth = 2.dp)
                else Icon(Icons.Default.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text(if (busy) "Julgando…" else "Enviar solução")
            }
        } }
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("${p.timeLimit}s · ${p.memoryMb} MB · ${p.tests.size} casos", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                    Text(p.statement, Modifier.padding(top = 8.dp))
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LANGS.forEach { (k, n) -> FilterChip(lang == k, { lang = k; prefs(c).edit().putString("lang", k).apply() }, { Text(n) }) }
            }
            val bg = if (isSystemInDarkTheme()) Color(0xFF0B1220) else Color(0xFFF8FAFC)
            OutlinedTextField(code, { code = it; prefs(c).edit().putString("code_${p.id}_$lang", it).apply() },
                Modifier.fillMaxWidth().heightIn(min = 280.dp), textStyle = Mono, shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = bg, unfocusedContainerColor = bg))
        }
    }
}

@Composable fun ImportScreen(back: () -> Unit, done: (List<Problem>) -> Unit) {
    val c = LocalContext.current
    var err by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) try {
            done(uris.flatMap { u ->
                val t = c.contentResolver.openInputStream(u)!!.bufferedReader().use { it.readText() }.trim().removePrefix("\uFEFF")
                val a = if (t.startsWith("{")) JSONArray().put(JSONObject(t)) else JSONArray(t)
                (0 until a.length()).map { a.getJSONObject(it).toProblem().copy(id = UUID.randomUUID().toString()) }
            })
        } catch (e: Exception) { err = e.message ?: "JSON inválido" }
    }
    Page("Importar problemas", onBack = back) { pad ->
        Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Escolha um ou mais arquivos .json", style = MaterialTheme.typography.titleMedium)
                    Text("Cada arquivo traz uma lista de problemas com title, statement, timeLimit, memoryMb e tests (input/output). Títulos que já existem são ignorados.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button({ picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("Escolher arquivo") }
                }
            }
            if (err.isNotEmpty()) VerdictCard("Arquivo inválido", err)
        }
    }
}

@Composable fun SettingsScreen(c: Context, back: () -> Unit) {
    var url by remember { mutableStateOf(prefs(c).getString("url", DEFAULT_URL)!!) }
    Page("Configurações", onBack = back) { pad ->
        Column(Modifier.padding(pad).padding(16.dp)) {
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Endereço do juiz", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(url, { url = it; prefs(c).edit().putString("url", it).apply() }, Modifier.fillMaxWidth(), singleLine = true)
                    Text("No Termux: python3 server.py (porta 8080).", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
