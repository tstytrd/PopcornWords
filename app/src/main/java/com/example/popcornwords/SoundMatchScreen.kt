package com.example.popcornwords

import android.speech.tts.TextToSpeech
import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.popcornwords.data.WordDao
import com.example.popcornwords.data.WordEntity
import com.example.popcornwords.ui.SuccessChime
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

// ─────────────────────────────────────────────
// SOUND MATCH (hear a word, tap its spelling)
// ─────────────────────────────────────────────

private const val BOARD_SIZE = 5

/** One color per matched pair, used in order. Matched boxes also show a ✓ so color isn't the only cue. */
private val MATCH_COLORS = listOf(
    Color(0xFFFF9800), // orange
    Color(0xFF4CAF50), // green
    Color(0xFF2196F3), // blue
    Color(0xFF9C27B0), // purple
    Color(0xFFE91E63)  // pink
)

/** Dolch words that sound the same; two words from one group can't be told apart by ear. */
internal val SOUND_ALIKE_GROUPS: List<Set<String>> = listOf(
    setOf("to", "two", "too"),
    setOf("for", "four"),
    setOf("no", "know"),
    setOf("red", "read"),
    setOf("right", "write"),
    setOf("there", "their"),
    setOf("buy", "by"),
    setOf("eight", "ate")
)

/**
 * Picks up to [count] distinct words from [pool] at random, never two from the same sound-alike group.
 */
internal fun pickSoundMatchWords(pool: List<String>, count: Int = BOARD_SIZE): List<String> {
    val picked = mutableListOf<String>()
    val seen = mutableSetOf<String>()
    val usedGroups = mutableSetOf<Int>()
    for (word in pool.shuffled()) {
        val key = word.trim().lowercase()
        if (key.isEmpty() || key in seen) continue
        val group = SOUND_ALIKE_GROUPS.indexOfFirst { key in it }.takeIf { it >= 0 }
        if (group != null && group in usedGroups) continue
        picked += word.trim()
        seen += key
        group?.let { usedGroups += it }
        if (picked.size == count) break
    }
    return picked
}

@Composable
fun SoundMatchScreen(navController: NavController, wordDao: WordDao) {
    val context = LocalContext.current
    // null until Room has answered, so the "No words" screen doesn't flash while loading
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

    // Board state
    var speakerOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    var wordOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    val matchedColor = remember { mutableStateMapOf<String, Int>() } // word -> index into MATCH_COLORS
    val shakeCount = remember { mutableStateMapOf<String, Int>() }   // word -> times shaken (drives the animation)
    var selectedSpeaker by remember { mutableStateOf<String?>(null) }
    var feedbackMessage by remember { mutableStateOf("") }
    var showStar by remember { mutableStateOf(false) }
    var sessionComplete by remember { mutableStateOf(false) }
    var rewardJob by remember { mutableStateOf<Job?>(null) }

    fun say(word: String) {
        if (ttsReady) tts.speak(word, TextToSpeech.QUEUE_FLUSH, null, "word_$word")
    }

    fun newBoard() {
        rewardJob?.cancel()
        val words = pickSoundMatchWords(activeEntities.orEmpty().map { it.word })
        speakerOrder = words.shuffled()
        wordOrder = words.shuffled()
        matchedColor.clear()
        shakeCount.clear()
        selectedSpeaker = null
        feedbackMessage = ""
        showStar = false
        sessionComplete = false
    }

    // Deal the first board once the words have loaded
    var boardDealt by remember { mutableStateOf(false) }
    LaunchedEffect(activeEntities) {
        if (activeEntities != null && !boardDealt) {
            newBoard()
            boardDealt = true
        }
    }
    if (!boardDealt) return // still loading the words

    if (speakerOrder.size < 2) {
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

    if (sessionComplete) {
        SessionCompleteScreen(
            onPlayAgain = { newBoard() },
            onGoHome = { navController.navigate("main_menu") { popUpTo("main_menu") { inclusive = true } } }
        )
        return
    }

    fun onSpeakerTap(word: String) {
        rewardJob?.cancel() // a new tap takes over from any pending "say the word again"
        say(word)
        if (word !in matchedColor) {
            selectedSpeaker = word
            feedbackMessage = ""
        }
    }

    fun onWordTap(word: String) {
        val speaker = selectedSpeaker ?: return     // listen first: words do nothing until a speaker is chosen
        if (word in matchedColor) return
        if (word == speaker) {
            matchedColor[word] = matchedColor.size % MATCH_COLORS.size
            selectedSpeaker = null
            feedbackMessage = "Great job! ⭐"
            tts.stop()
            chime.play()
            val allMatched = matchedColor.size == speakerOrder.size
            rewardJob = coroutineScope.launch {
                delay(chime.durationMs)
                say(word)
                if (allMatched) {
                    showStar = true
                    delay(1800)
                    showStar = false
                    sessionComplete = true
                }
            }
        } else {
            shakeCount[word] = (shakeCount[word] ?: 0) + 1
            feedbackMessage = "Almost! Try another word 💪"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { navController.navigateUp() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "🔊 Sound Match",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFE65100),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "${matchedColor.size} / ${speakerOrder.size}",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }

            Text(
                text = feedbackMessage.ifEmpty { if (selectedSpeaker == null) "Tap a speaker and listen!" else "Now tap the word you heard!" },
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = when {
                    feedbackMessage.startsWith("Great") -> Color(0xFF4CAF50)
                    feedbackMessage.isNotEmpty() -> Color(0xFF2196F3)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
            )

            // Board: speakers on the left, spellings on the right (each column shuffled on its own)
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
            ) {
                speakerOrder.indices.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 110.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val speakerWord = speakerOrder[row]
                        SpeakerBox(
                            number = row + 1,
                            matchColor = matchedColor[speakerWord]?.let { MATCH_COLORS[it] },
                            isSelected = selectedSpeaker == speakerWord,
                            onClick = { onSpeakerTap(speakerWord) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        val spelledWord = wordOrder[row]
                        WordBox(
                            word = spelledWord,
                            matchColor = matchedColor[spelledWord]?.let { MATCH_COLORS[it] },
                            shakes = shakeCount[spelledWord] ?: 0,
                            onClick = { onWordTap(spelledWord) },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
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
private fun SpeakerBox(
    number: Int,
    matchColor: Color?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedOutline = MaterialTheme.colorScheme.primary
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 72.dp),
        shape = RoundedCornerShape(20.dp),
        color = matchColor ?: if (isSelected) selectedOutline.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
        border = if (isSelected) BorderStroke(4.dp, selectedOutline) else null
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = "Play sound $number",
                tint = if (matchColor != null) Color.White else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            if (matchColor != null) MatchedCheck()
        }
    }
}

@Composable
private fun WordBox(
    word: String,
    matchColor: Color?,
    shakes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val offsetX = remember { Animatable(0f) }
    var flashing by remember { mutableStateOf(false) }
    LaunchedEffect(shakes) {
        if (shakes == 0) return@LaunchedEffect
        flashing = true
        for (target in listOf(-18f, 18f, -12f, 12f, -6f, 0f)) {
            offsetX.animateTo(target, tween(durationMillis = 45))
        }
        flashing = false
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 72.dp)
            .offset { IntOffset(offsetX.value.roundToInt(), 0) },
        shape = RoundedCornerShape(20.dp),
        color = when {
            matchColor != null -> matchColor
            flashing -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = word,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                color = if (matchColor != null) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
            )
            if (matchColor != null) MatchedCheck()
        }
    }
}

@Composable
private fun BoxScope.MatchedCheck() {
    Icon(
        imageVector = Icons.Filled.CheckCircle,
        contentDescription = "Matched",
        tint = Color.White,
        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(22.dp)
    )
}
