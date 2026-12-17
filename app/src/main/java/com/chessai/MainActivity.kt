package com.chessai
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.opencv.android.OpenCVLoader
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        OpenCVLoader.initLocal()
        setContent { MaterialTheme(darkColorScheme()) { Surface(Modifier.fillMaxSize()) { App() } } }
    }
}

fun glyph(p: Char) = if (p == '.') "" else "♚♛♜♝♞♟"["kqrbnp".indexOf(p.lowercaseChar())] + "\uFE0E"

@Composable
fun App() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { lazy { Engine(ctx) } }
    var board by remember { mutableStateOf(START) }
    var white by remember { mutableStateOf(true) }
    var flipped by remember { mutableStateOf(false) }
    var lines by remember { mutableStateOf(listOf<Line>()) }
    var threat by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    var calibrating by remember { mutableStateOf(false) }
    val calib = remember { File(ctx.filesDir, "calib.png") }
    val calibFlip = remember { File(ctx.filesDir, "calib.flip") }

    fun reset() { lines = emptyList(); threat = ""; selected = null }
    fun process(bmp: Bitmap) {
        runCatching {
            if (calibrating) {
                Vision.calibrate(bmp, flipped)
                calib.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                calibFlip.writeText(flipped.toString())
                calibrating = false; status = "Фигуры запомнены"
            } else if (Vision.ready) {
                board = Vision.recognize(bmp, flipped); reset()
                status = "Распознано. Проверьте фигуры и очередь хода"
            } else status = "Сначала обучите: кнопка «Обучить» и скриншот начальной позиции"
        }.onFailure { status = "Ошибка распознавания: ${it.message}" }
    }
    LaunchedEffect(Unit) {
        if (calib.exists()) Vision.calibrate(BitmapFactory.decodeFile(calib.path), calibFlip.readText().toBoolean())
    }
    val shot = CaptureService.shot.value
    LaunchedEffect(shot) { if (shot != null) { process(shot); CaptureService.shot.value = null } }

    val pick = rememberLauncherForActivityResult(GetContent()) { uri ->
        if (uri != null) ctx.contentResolver.openInputStream(uri)?.use { s ->
            BitmapFactory.decodeStream(s)?.let { process(it) }
        }
    }
    val capture = rememberLauncherForActivityResult(StartActivityForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) {
            ctx.startForegroundService(Intent(ctx, CaptureService::class.java)
                .putExtra("code", r.resultCode).putExtra("data", r.data))
            status = "Откройте доску: снимок через 5 секунд"
        }
    }

    fun analyze() {
        if (board.count { it == 'K' } != 1 || board.count { it == 'k' } != 1 || inCheck(board, !white) ||
            board.indices.any { board[it] in "pP" && (it < 8 || it > 55) }) {
            status = "Недопустимая позиция: проверьте фигуры и очередь хода"; return
        }
        val b = board; val w = white
        reset(); busy = true; status = "Stockfish думает…"
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val main = engine.value.analyze(fen(b, w), 2000)
                    // Угроза: что сделал бы соперник, если бы ход был его
                    val t = if (inCheck(b, w)) "Вам шах!" else
                        engine.value.analyze(fen(b, !w), 700).firstOrNull()
                            ?.let { "Угроза соперника: " + explain(b, it.pv[0], !w) } ?: ""
                    main to t
                }
            }.onSuccess { (l, t) ->
                if (board == b && white == w) {
                    lines = l; threat = t
                    status = if (l.isEmpty()) "Нет ходов: мат или пат" else ""
                }
            }.onFailure { status = "Ошибка движка: ${it.message}" }
            busy = false
        }
    }

    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Chess AI Analyzer", style = MaterialTheme.typography.headlineSmall)
        val alpha by animateFloatAsState(if (lines.isEmpty()) 0f else 0.85f, tween(600), label = "arrow")
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val cell = maxWidth / 8
            val font = with(LocalDensity.current) { (cell * 0.75f).toSp() }
            for (v in 0..63) {
                val i = if (flipped) 63 - v else v
                Box(Modifier.offset(cell * (v % 8), cell * (v / 8)).size(cell)
                    .background(if (selected == i) Color(0xFF4CAF50)
                        else if ((v / 8 + v % 8) % 2 == 0) Color(0xFFB7C0D8) else Color(0xFF5B6785))
                    .clickable { selected = i; lines = emptyList() }, Alignment.Center) {
                    Text(glyph(board[i]), fontSize = font,
                        color = if (board[i].isUpperCase()) Color.White else Color.Black)
                }
            }
            lines.firstOrNull()?.pv?.firstOrNull()?.let { m ->
                Canvas(Modifier.fillMaxSize()) {
                    val c = size.width / 8
                    fun center(s: String): Offset {
                        val v = if (flipped) 63 - idx(s) else idx(s)
                        return Offset((v % 8 + .5f) * c, (v / 8 + .5f) * c)
                    }
                    val a = center(m.take(2)); val z = center(m.substring(2, 4))
                    val col = Color(0xFF00E676).copy(alpha = alpha)
                    drawLine(col, a, z, c * .18f, StrokeCap.Round)
                    drawCircle(col, c * .28f, z)
                }
            }
        }
        selected?.let { s ->
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                "KQRBNPkqrbnp.".forEach { p ->
                    TextButton({ board = board.substring(0, s) + p + board.substring(s + 1); reset() }) {
                        Text(if (p == '.') "✕" else glyph(p),
                            color = if (p.isUpperCase()) Color.White else Color.Gray,
                            style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(true, { white = !white; reset() }, { Text(if (white) "Ход белых" else "Ход чёрных") })
            FilterChip(flipped, { flipped = !flipped }, { Text("Перевернуть") })
            FilterChip(false, { board = START; white = true; reset() }, { Text("Сброс") })
        }
        Button(::analyze, Modifier.fillMaxWidth(), enabled = !busy) { Text("Куда ходить?") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ calibrating = false; pick.launch("image/*") }) { Text("Скриншот") }
            OutlinedButton({
                calibrating = false
                capture.launch(ctx.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
            }) { Text("Захват") }
            OutlinedButton({ calibrating = true; pick.launch("image/*") }) { Text("Обучить") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(status)
        Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lines.forEachIndexed { n, l ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("${n + 1}. ${l.pv[0].take(2)} → ${l.pv[0].substring(2)}   ${l.score}",
                            style = MaterialTheme.typography.titleMedium)
                        if (n == 0) Text(explain(board, l.pv[0], white))
                        Text("Вариант: " + l.pv.take(6).joinToString(" "))
                    }
                }
            }
            if (threat.isNotEmpty()) Text(threat, color = Color(0xFFFFB74D))
            Text("FEN: " + fen(board, white), style = MaterialTheme.typography.bodySmall)
        }
    }
}
