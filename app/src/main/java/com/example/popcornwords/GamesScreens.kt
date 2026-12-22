package com.example.popcornwords

import android.speech.tts.TextToSpeech
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.popcornwords.data.DolchSentencesData
import com.example.popcornwords.data.SentencePrompt
import com.example.popcornwords.data.WordDao
import com.example.popcornwords.data.WordEntity
import com.example.popcornwords.ui.SuccessChime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.*

// ─────────────────────────────────────────────
// GAMES MENU SCREEN
// ─────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamesMenuScreen(navController: NavController) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Games 🎮", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = "Pick a game to play!",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Card(
                onClick = { navController.navigate("sentence_game") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFF9800).copy(alpha = 0.15f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("📝", fontSize = 48.sp)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sentence Game",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFE65100)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Listen to the sentence and tap the missing popcorn word!",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = Color(0xFFE65100),
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Card(
                onClick = { navController.navigate("sound_match") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2196F3).copy(alpha = 0.15f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🔊", fontSize = 48.sp)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sound Match",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF1565C0)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap a speaker, listen, and find the matching word!",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = Color(0xFF1565C0),
                        modifier = Modifier.size(36.dp)
                    )
                }
            }

            Card(
                onClick = { navController.navigate("word_search") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF43A047).copy(alpha = 0.15f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🔍", fontSize = 48.sp)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Word Search",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF2E7D32)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Slide your finger across the letters to find the hidden words!",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = Color(0xFF2E7D32),
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// SENTENCE GAME SCREEN (TTS + Fill in the Blank)
// ─────────────────────────────────────────────
@Composable
fun SentenceGameScreen(navController: NavController, wordDao: WordDao) {
    val context = LocalContext.current
    val activeEntities by wordDao.getAllActiveWords().collectAsState(initial = emptyList())
    val coroutineScope = rememberCoroutineScope()

    // TTS Engine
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

    // Round state: null = choosing round length
    var selectedRoundSize by remember { mutableStateOf<Int?>(null) }
    var roundPrompts by remember { mutableStateOf<List<SentencePrompt>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var choices by remember { mutableStateOf<List<String>>(emptyList()) }
    var isFilled by remember { mutableStateOf(false) }
    var showStar by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf("") }
    var feedbackColor by remember { mutableStateOf(Color.Gray) }
    var sessionComplete by remember { mutableStateOf(false) }

    fun buildChoices(targetWord: String, pool: List<WordEntity>): List<String> {
        val distractors = pool
            .map { it.word }
            .filter { !it.equals(targetWord, ignoreCase = true) }
            .distinct()
            .shuffled()
            .take(3)
        return (distractors + targetWord).shuffled()
    }

    fun startRound(count: Int) {
        val shuffled = activeEntities.shuffled().take(count)
        val prompts = shuffled.map { DolchSentencesData.getSentenceForWord(it.word) }
        roundPrompts = prompts
        currentIndex = 0
        isFilled = false
        showStar = false
        feedbackMessage = ""
        sessionComplete = false
        selectedRoundSize = count
        if (prompts.isNotEmpty()) {
            choices = buildChoices(prompts[0].word, activeEntities)
        }
    }

    val currentPrompt = roundPrompts.getOrNull(currentIndex)

    // Auto-read sentence when card appears
    LaunchedEffect(currentIndex, selectedRoundSize, ttsReady) {
        if (ttsReady && selectedRoundSize != null && currentPrompt != null && !sessionComplete && !isFilled) {
            val spoken = currentPrompt.template.replace("___", "blank")
            tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "prompt_$currentIndex")
        }
    }

    if (activeEntities.isEmpty()) {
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
            onPlayAgain = { selectedRoundSize?.let { startRound(it) } },
            onGoHome = { navController.navigate("main_menu") { popUpTo("main_menu") { inclusive = true } } }
        )
        return
    }

    // Round Length Picker
    if (selectedRoundSize == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { navController.navigateUp() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.weight(1f))
            Text("📝 Sentence Game", fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFE65100), textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(12.dp))
            Text("How many sentences do you want to play?", fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(32.dp))

            val options = listOf(
                5 to "5 Sentences",
                10 to "10 Sentences",
                activeEntities.size to "All (${activeEntities.size})"
            )
            options.forEach { (count, label) ->
                val actualCount = count.coerceAtMost(activeEntities.size)
                Button(
                    onClick = { startRound(actualCount) },
                    modifier = Modifier.fillMaxWidth(0.8f).height(68.dp).padding(vertical = 6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800))
                ) {
                    Text(label, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.weight(1f))
        }
        return
    }

    fun onChoice(choice: String) {
        if (isFilled || currentPrompt == null) return
        if (choice.equals(currentPrompt.word, ignoreCase = true)) {
            isFilled = true
            feedbackMessage = "Great job! ⭐"
            feedbackColor = Color(0xFF4CAF50)
            showStar = true
            tts.stop() // cut off the prompt if it's still being read
            chime.play()
            val fullSentence = currentPrompt.template.replace("___", currentPrompt.word)
            coroutineScope.launch {
                // Let the chime finish, then read the completed sentence.
                delay(chime.durationMs)
                if (ttsReady) {
                    tts.speak(fullSentence, TextToSpeech.QUEUE_FLUSH, null, "full_$currentIndex")
                }
                delay(1800)
                showStar = false
                isFilled = false
                feedbackMessage = ""
                if (currentIndex + 1 < roundPrompts.size) {
                    currentIndex++
                    choices = buildChoices(roundPrompts[currentIndex].word, activeEntities)
                } else {
                    sessionComplete = true
                }
            }
        } else {
            feedbackMessage = "Almost! Try another word 💪"
            feedbackColor = Color(0xFF2196F3)
        }
    }

    // Active Game Screen
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { navController.navigateUp() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "${currentIndex + 1} / ${roundPrompts.size}",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.size(48.dp))
            }

            // Sentence, Hear Again and the 4 choices as one evenly spaced group, centered in the space
            // below the top bar. It scrolls when there isn't room (e.g. the phone is sideways).
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val availableHeight = maxHeight
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = availableHeight)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)
                ) {
                    // Always takes up its space, so the layout doesn't jump when a message appears
                    Text(
                        text = feedbackMessage,
                        color = feedbackColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp)
                    )

                    if (currentPrompt != null) {
                        val displaySentence = if (isFilled) {
                            currentPrompt.template.replace("___", currentPrompt.word)
                        } else {
                            currentPrompt.template.replace("___", "_____")
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = displaySentence,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 40.sp,
                                textAlign = TextAlign.Center,
                                color = if (isFilled) Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth().padding(24.dp)
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                if (ttsReady) {
                                    val spoken = currentPrompt.template.replace("___", "blank")
                                    tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "repeat_$currentIndex")
                                }
                            },
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Hear Again")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Hear Again", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }

                        // Word choices: one per row, each with its own speaker so kids can hear the word first
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            choices.forEach { choice ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(68.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FilledTonalIconButton(
                                        onClick = {
                                            if (ttsReady) tts.speak(choice, TextToSpeech.QUEUE_FLUSH, null, "choice_$choice")
                                        },
                                        modifier = Modifier.size(68.dp),
                                        shape = RoundedCornerShape(20.dp)
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = "Hear the word $choice",
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                    Button(
                                        onClick = { onChoice(choice) },
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        shape = RoundedCornerShape(20.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                                    ) {
                                        Text(choice, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            }
                        }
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
