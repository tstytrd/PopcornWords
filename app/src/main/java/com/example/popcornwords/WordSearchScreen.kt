package com.example.popcornwords

import android.speech.tts.TextToSpeech
import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.popcornwords.data.GridCell
import com.example.popcornwords.data.WordDao
import com.example.popcornwords.data.WordEntity
import com.example.popcornwords.data.WordSearchGenerator
import com.example.popcornwords.data.WordSearchLevel
import com.example.popcornwords.data.WordSearchPuzzle
import com.example.popcornwords.ui.SuccessChime
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

// ─────────────────────────────────────────────
// WORD SEARCH (drag across letters to find the listed words)
// ─────────────────────────────────────────────

private val DragHighlight = Color(0xFFFFEB3B).copy(alpha = 0.5f)
private val FoundCircle = Color(0xFFE53935)
private val WordSearchGreen = Color(0xFF2E7D32)

@Composable
fun WordSearchScreen(navController: NavController, wordDao: WordDao) {
    val context = LocalContext.current
    val activeEntities: List<WordEntity>? by wordDao.getAllActiveWords().collectAsState(initial = null)
    val coroutineScope = rememberCoroutineScope()

    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.US
                engine?.setSpeechRate(0.88f)
                ttsReady = true
            }
        }
        engine
    }
    val chime = remember { SuccessChime() }
    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
            chime.release()
        }
    }

    var level by remember { mutableStateOf<WordSearchLevel?>(null) }
    var puzzle by remember { mutableStateOf<WordSearchPuzzle?>(null) }
    val found = remember { mutableStateMapOf<String, Pair<GridCell, GridCell>>() } // word -> line the child traced
    var dragStart by remember { mutableStateOf<GridCell?>(null) }
    var dragEnd by remember { mutableStateOf<GridCell?>(null) }
    var showStar by remember { mutableStateOf(false) }
    var sessionComplete by remember { mutableStateOf(false) }
    var rewardJob by remember { mutableStateOf<Job?>(null) }

    fun say(word: String) {
        if (ttsReady) tts.speak(word, TextToSpeech.QUEUE_FLUSH, null, "ws_$word")
    }

    fun newPuzzle(forLevel: WordSearchLevel) {
        rewardJob?.cancel()
        level = forLevel
        puzzle = WordSearchGenerator.generate(forLevel, activeEntities.orEmpty())
        found.clear()
        dragStart = null
        dragEnd = null
        showStar = false
        sessionComplete = false
    }

    fun finishDrag() {
        val p = puzzle
        val start = dragStart
        val end = dragEnd
        dragStart = null
        dragEnd = null
        if (p == null || start == null || end == null) return
        val remaining = p.words.map { it.word }.filter { it !in found }
        val word = p.wordAlong(start, end, remaining) ?: return // a wrong line just fades away
        found[word] = start to end
        rewardJob?.cancel()
        tts.stop()
        chime.play()
        val allFound = found.size == p.words.size
        rewardJob = coroutineScope.launch {
            delay(chime.durationMs)
            say(word)
            if (allFound) {
                showStar = true
                delay(1800)
                showStar = false
                sessionComplete = true
            }
        }
    }

    if (activeEntities == null) return // still loading the words

    if (sessionComplete) {
        SessionCompleteScreen(
            onPlayAgain = { level?.let { newPuzzle(it) } },
            onGoHome = { navController.navigate("main_menu") { popUpTo("main_menu") { inclusive = true } } }
        )
        return
    }

    val currentPuzzle = puzzle
    if (level == null || currentPuzzle == null) {
        WordSearchLevelPicker(onBack = { navController.navigateUp() }, onPick = { newPuzzle(it) })
        return
    }

    if (currentPuzzle.words.size < 2) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No words selected!", fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Go to Parent Mode to turn on some words first.", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(24.dp))
                Button(onClick = { navController.navigateUp() }) { Text("Go Back") }
            }
        }
        return
    }

    val dragLine = dragStart?.let { s -> dragEnd?.let { e -> s to e } }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            // Top bar
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { navController.navigateUp() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "🔍 Level ${currentPuzzle.level.number}",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = WordSearchGreen,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${found.size} / ${currentPuzzle.words.size}",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            // Sideways: grid on the left, list on the right. Upright: grid on top, list underneath.
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val wide = maxWidth > maxHeight
                val grid = @Composable { mod: Modifier ->
                    WordGrid(
                        puzzle = currentPuzzle,
                        found = found.values.toList(),
                        dragLine = dragLine,
                        onDragStart = { cell -> dragStart = cell; dragEnd = cell },
                        onDragMove = { cell -> dragStart?.let { dragEnd = snapToLine(it, cell, currentPuzzle.size) } },
                        onDragEnd = { finishDrag() },
                        modifier = mod
                    )
                }
                val list = @Composable { mod: Modifier ->
                    WordList(
                        words = currentPuzzle.words.map { it.word }.sorted(),
                        found = found.keys,
                        onHear = { say(it) },
                        modifier = mod
                    )
                }
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        grid(Modifier.fillMaxHeight().aspectRatio(1f))
                        list(Modifier.weight(1f).fillMaxHeight())
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        grid(Modifier.fillMaxWidth().aspectRatio(1f))
                        list(Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showStar,
            enter = scaleIn(initialScale = 0.3f) + fadeIn(),
            exit = scaleOut(targetScale = 2f) + fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Text("⭐", fontSize = 160.sp)
        }
    }
}

@Composable
private fun WordSearchLevelPicker(onBack: () -> Unit, onPick: (WordSearchLevel) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Text("🔍 Word Search", fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = WordSearchGreen, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(12.dp))
        Text("Pick a level!", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(32.dp))
        WordSearchLevel.entries.forEach { lvl ->
            Button(
                onClick = { onPick(lvl) },
                modifier = Modifier.fillMaxWidth(0.8f).height(68.dp).padding(vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF43A047))
            ) {
                Text("Level ${lvl.number}  ·  ${lvl.wordCount} words", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

/** Snaps a drag to the nearest straight line (across, down or diagonal, any way) from [start], kept inside the grid. */
private fun snapToLine(start: GridCell, raw: GridCell, size: Int): GridCell {
    val dr = raw.row - start.row
    val dc = raw.col - start.col
    if (dr == 0 && dc == 0) return start
    val octant = ((atan2(dr.toDouble(), dc.toDouble()) / (PI / 4)).roundToInt() + 8) % 8
    val (stepR, stepC) = listOf(0 to 1, 1 to 1, 1 to 0, 1 to -1, 0 to -1, -1 to -1, -1 to 0, -1 to 1)[octant]
    var length = max(abs(dr), abs(dc))
    while (length > 0) {
        val r = start.row + stepR * length
        val c = start.col + stepC * length
        if (r in 0 until size && c in 0 until size) return GridCell(r, c)
        length--
    }
    return start
}

@Composable
private fun WordGrid(
    puzzle: WordSearchPuzzle,
    found: List<Pair<GridCell, GridCell>>,
    dragLine: Pair<GridCell, GridCell>?,
    onDragStart: (GridCell) -> Unit,
    onDragMove: (GridCell) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val size = puzzle.size
    BoxWithConstraints(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        val side = minOf(maxWidth, maxHeight)
        val cellDp = side / size
        val letterSize = with(LocalDensity.current) { (cellDp * 0.6f).toSp() }

        Box(
            modifier = Modifier
                .size(side)
                .align(Alignment.Center)
                .pointerInput(puzzle) {
                    val cellPx = this.size.width.toFloat() / size
                    fun cellAt(offset: Offset) = GridCell(
                        (offset.y / cellPx).toInt().coerceIn(0, size - 1),
                        (offset.x / cellPx).toInt().coerceIn(0, size - 1)
                    )
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        onDragStart(cellAt(down.position))
                        down.consume()
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            onDragMove(cellAt(change.position))
                            change.consume()
                        }
                        onDragEnd()
                    }
                }
        ) {
            // Live drag highlight, under the letters
            Canvas(modifier = Modifier.fillMaxSize()) {
                dragLine?.let { (s, e) -> drawWordOval(s, e, size, DragHighlight, filled = true) }
            }
            // Letters
            Column(modifier = Modifier.fillMaxSize()) {
                puzzle.grid.forEach { rowLetters ->
                    Row(modifier = Modifier.weight(1f)) {
                        rowLetters.forEach { letter ->
                            Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = letter.toString(),
                                    fontSize = letterSize,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
            // Red circles around found words, over the letters
            Canvas(modifier = Modifier.fillMaxSize()) {
                found.forEach { (s, e) -> drawWordOval(s, e, size, FoundCircle, filled = false) }
            }
        }
    }
}

/** Draws a capsule around the cells from [start] to [end]. */
private fun DrawScope.drawWordOval(start: GridCell, end: GridCell, gridSize: Int, color: Color, filled: Boolean) {
    val cell = this.size.width / gridSize
    val a = Offset((start.col + 0.5f) * cell, (start.row + 0.5f) * cell)
    val b = Offset((end.col + 0.5f) * cell, (end.row + 0.5f) * cell)
    val length = sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y))
    val angle = Math.toDegrees(atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())).toFloat()
    val radius = cell * 0.44f
    rotate(degrees = angle, pivot = a) {
        drawRoundRect(
            color = color,
            topLeft = Offset(a.x - radius, a.y - radius),
            size = Size(length + 2 * radius, 2 * radius),
            cornerRadius = CornerRadius(radius),
            style = if (filled) androidx.compose.ui.graphics.drawscope.Fill else Stroke(width = cell * 0.09f)
        )
    }
}

@Composable
private fun WordList(
    words: List<String>,
    found: Set<String>,
    onHear: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 150.dp),
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(words) { word ->
            val isFound = word in found
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onHear(word) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Hear the word $word",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = word,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    textDecoration = if (isFound) TextDecoration.LineThrough else null,
                    color = if (isFound) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
