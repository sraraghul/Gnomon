package com.example.gnomon.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gnomon.agent.ClipboardSummary
import com.example.gnomon.agent.EmailDraft
import com.example.gnomon.agent.GnomonActionRunner
import com.example.gnomon.agent.ReminderDraft
import com.example.gnomon.agent.SecretDuelTurn
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds


enum class SelectedBox(val label: String, val title: String, val restingAngleDeg: Float) {
    None("", "", 0f),
    A("✉️", "Smart Mail", -90f),
    B("📋", "Clipboard Brief", 30f),
    C("⏰", "Quick Reminder", 150f),
    Play("✦", "Play with Gnomon", 0f)
}

@Composable
fun GnomonHome(runner: GnomonActionRunner) {
    var selectedBox by remember { mutableStateOf(SelectedBox.None) }
    var isGameThinking by remember { mutableStateOf(false) }
    val launchSweepOffsetDeg = remember { Animatable(-180f) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surfaceVariant
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val ringColor = MaterialTheme.colorScheme.outline

    // Sequential eye animation
    val eyeLookDownOffset = remember { Animatable(0f) }
    val eyeScanX = remember { Animatable(0f) }

    LaunchedEffect(selectedBox, isGameThinking) {
        if (selectedBox == SelectedBox.Play) {

            eyeLookDownOffset.animateTo(
                targetValue = 16f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            )

            if (isGameThinking) {
                while (isGameThinking) {
                    eyeScanX.animateTo(-11f, tween(240, easing = FastOutSlowInEasing))
                    eyeScanX.animateTo(11f, tween(240, easing = FastOutSlowInEasing))
                }
            } else {
                eyeScanX.animateTo(0f, tween(200))
            }
        } else {
            eyeScanX.snapTo(0f)
            eyeLookDownOffset.animateTo(0f, tween(220))
        }
    }

    LaunchedEffect(Unit) {
        launchSweepOffsetDeg.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val maxH = maxHeight
            val density = LocalDensity.current
            val containerWidthPx = with(density) { maxWidth.toPx() }
            val containerHeightPx = with(density) { maxHeight.toPx() }

            val boxSizeDp = 56.dp
            val boxPx = with(density) { boxSizeDp.toPx() }
            var ringRadiusPx by remember { mutableFloatStateOf(0f) }

            val transition = updateTransition(targetState = selectedBox, label = "selected_box_transition")


            val guyOffsetY by transition.animateFloat(
                transitionSpec = { tween(durationMillis = 420, easing = FastOutSlowInEasing) },
                label = "guy_offset_y"
            ) { state ->
                when (state) {
                    SelectedBox.None -> 0f
                    SelectedBox.Play -> -containerHeightPx * 0.4f
                    else -> -containerHeightPx * 0.75f
                }
            }


            val ringOffsetY by transition.animateFloat(
                transitionSpec = { tween(durationMillis = 550, easing = FastOutSlowInEasing) },
                label = "ring_offset_y"
            ) { state ->
                when (state) {
                    SelectedBox.None -> 0f
                    SelectedBox.Play -> -containerHeightPx * 0.85f
                    else -> -(containerHeightPx * 0.7f - ringRadiusPx * 0.5f).coerceAtLeast(0f)
                }
            }


            val activeBoxAngleDeg by transition.animateFloat(
                transitionSpec = { tween(durationMillis = 550, easing = FastOutSlowInEasing) },
                label = "active_box_angle"
            ) { state ->
                when (state) {
                    SelectedBox.A -> -270f
                    SelectedBox.B, SelectedBox.C -> 90f
                    else -> 0f
                }
            }

            Box(modifier = Modifier.fillMaxWidth().height(maxH)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val centerX = size.width / 2f
                    val centerY = size.height / 2f

                    val baseDim = minOf(size.width, size.height)
                    val rectWidth = baseDim * 0.30f
                    val rectHeight = baseDim * 0.24f
                    ringRadiusPx = ((rectWidth + rectHeight) / 2f) * 1.25f

                    val currentRingCenterY = centerY + ringOffsetY
                    val currentGuyCenterY = centerY + guyOffsetY

                    // Sundial Orbital Ring
                    drawCircle(
                        color = ringColor.copy(alpha = 0.45f),
                        radius = ringRadiusPx,
                        center = Offset(centerX, currentRingCenterY),
                        style = Stroke(width = 10f)
                    )

                    // Gnomon Avatar Body
                    drawRoundRect(
                        color = surfaceColor,
                        topLeft = Offset(centerX - rectWidth / 2f, currentGuyCenterY - rectHeight / 2f),
                        size = Size(width = rectWidth, height = rectHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(42f, 42f)
                    )

                    val eyeRadius = (rectHeight / 2f) * 0.22f
                    val eyeY = currentGuyCenterY - rectHeight / 6f + eyeLookDownOffset.value
                    val scanShift = eyeScanX.value

                    // Eyes
                    drawCircle(
                        color = primaryColor,
                        radius = eyeRadius,
                        center = Offset(centerX - rectWidth / 4f + scanShift, eyeY)
                    )
                    drawCircle(
                        color = primaryColor,
                        radius = eyeRadius,
                        center = Offset(centerX + rectWidth / 4f + scanShift, eyeY)
                    )
                }

                // Render orbital nodes only when in None or A/B/C (hidden in Play mode)
                if (selectedBox != SelectedBox.Play) {
                    val cx = containerWidthPx / 2f
                    val cy = containerHeightPx / 2f + ringOffsetY
                    val candidateBoxes = listOf(SelectedBox.A, SelectedBox.B, SelectedBox.C)

                    candidateBoxes.forEach { boxOption ->
                        val isAnySelected = selectedBox != SelectedBox.None
                        val isThisSelected = selectedBox == boxOption

                        if (!isAnySelected || isThisSelected) {
                            val angleDeg = if (isThisSelected) {
                                activeBoxAngleDeg
                            } else {
                                boxOption.restingAngleDeg + launchSweepOffsetDeg.value
                            }

                            val rad = angleDeg * (kotlin.math.PI / 180.0)
                            val xPx = cx + ringRadiusPx * cos(rad).toFloat() - boxPx / 2f
                            val yPx = cy + ringRadiusPx * sin(rad).toFloat() - boxPx / 2f

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isThisSelected) MaterialTheme.colorScheme.primaryContainer else surfaceColor,
                                border = BorderStroke(1.5.dp, primaryColor),
                                modifier = Modifier
                                    .size(boxSizeDp)
                                    .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                                    .clickable {
                                        selectedBox = if (isThisSelected) SelectedBox.None else boxOption
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = boxOption.label,
                                        color = onSurfaceColor,
                                        fontSize = 24.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Home Footer: Subtle hint + Glowing "Play with Gnomon" pill (visible only on Ring Home)
        AnimatedVisibility(
            visible = selectedBox == SelectedBox.None,
            enter = fadeIn(tween(400)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp, start = 24.dp, end = 24.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Tap any capability on the ring to begin",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    onClick = { selectedBox = SelectedBox.Play },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.5.dp, primaryColor),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "✦",
                            color = primaryColor,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "Play with Gnomon",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Opened Destination Workspace (A/B/C or Play) with keyboard-aware imePadding()
        AnimatedVisibility(
            visible = selectedBox != SelectedBox.None,
            enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 5 },
            exit = fadeOut(tween(200))
        ) {
            val topClearance = if (selectedBox == SelectedBox.Play) 118.dp else 135.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .padding(top = topClearance, start = 16.dp, end = 16.dp, bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedBox.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(onClick = {
                        isGameThinking = false
                        selectedBox = SelectedBox.None
                    }) {
                        Text("← Back to Ring")
                    }
                }

                when (selectedBox) {
                    SelectedBox.A -> EmailWorkspaceCard(runner)
                    SelectedBox.B -> ClipboardWorkspaceCard(runner)
                    SelectedBox.C -> ReminderWorkspaceCard(runner)
                    SelectedBox.Play -> PlayWithGnomonWorkspace(
                        runner = runner,
                        onThinkingChange = { isGameThinking = it },
                        onExitToRing = {
                            isGameThinking = false
                            selectedBox = SelectedBox.None
                        }
                    )
                    SelectedBox.None -> Unit
                }
            }
        }
    }
}

@Composable
private fun PlayWithGnomonWorkspace(
    runner: GnomonActionRunner,
    onThinkingChange: (Boolean) -> Unit,
    onExitToRing: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var secretWord by remember { mutableStateOf(runner.pickRandomSecret()) }
    var history by remember { mutableStateOf<List<SecretDuelTurn>>(emptyList()) }
    var openingPrompt by remember {
        mutableStateOf("I've locked a secret object or concept in my local memory! Ask Yes/No questions or type your guess to crack it in 8 tries.")
    }
    var customInput by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    var isVictory by remember { mutableStateOf(false) }
    var isRevealed by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val maxAttempts = 8

    LaunchedEffect(history.size) {
        if (history.isNotEmpty()) {
            listState.animateScrollToItem(history.size)
        }
    }

    // Auto return to the sundial ring 3.2 seconds after a winning guess
    LaunchedEffect(isVictory) {
        if (isVictory) {
            kotlinx.coroutines.delay(3200.milliseconds)
            onExitToRing()
        }
    }

    fun resetRound() {
        secretWord = runner.pickRandomSecret()
        history = emptyList()
        isVictory = false
        isRevealed = false
        errorText = null
        openingPrompt = "New secret locked in! Ask a Yes/No question or type your guess."
    }

    fun isCorrectGuess(userInput: String, targetWord: String): Boolean {
        val cleanInput = userInput.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").trim()
        val target = targetWord.lowercase().trim()
        // Matches standalone word or plural ("telescope" or "telescopes") anywhere in the player's sentence
        val regex = Regex("\\b${Regex.escape(target)}s?\\b")
        return regex.containsMatchIn(cleanInput)
    }

    fun submitPlayerMessage(message: String) {
        val trimmed = message.trim()
        if (trimmed.isBlank() || isThinking || isVictory || isRevealed) return
        customInput = ""
        errorText = null

        // 1. Deterministic Kotlin check before calling the LLM
        if (isCorrectGuess(trimmed, secretWord)) {
            history = history + SecretDuelTurn(
                userQuestion = trimmed,
                gnomonReply = "Spot on! The secret word was indeed \"$secretWord\"!"
            )
            isVictory = true
            return
        }

        isThinking = true
        onThinkingChange(true)

        scope.launch {
            runner.respondToSecretWordQuestion(secretWord, history, trimmed)
                .onSuccess { reply ->
                    val updated = history + SecretDuelTurn(userQuestion = trimmed, gnomonReply = reply)
                    history = updated

                    // 2. Secondary check in case the model itself confirmed the guess
                    val modelConfirmedWin = reply.contains("spot on", ignoreCase = true) ||
                            reply.contains("you guessed it", ignoreCase = true) ||
                            reply.contains("correct!", ignoreCase = true)

                    if (modelConfirmedWin) {
                        isVictory = true
                    } else if (updated.size >= maxAttempts) {
                        isRevealed = true
                    }
                }
                .onFailure { err ->
                    errorText = "Model hiccup: ${err.message}"
                }
            isThinking = false
            onThinkingChange(false)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Compact How-to-Play + Attempts Counter Card
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                )
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Gnomon picked a secret word offline. Ask Yes/No questions or type your guess before turns run out!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Questions used: ${history.size} / $maxAttempts",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (!isVictory && !isRevealed && history.isNotEmpty()) {
                                Text(
                                    text = "Give Up",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.clickable { isRevealed = true }
                                )
                            }
                            Text(
                                text = "New Word",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.clickable { resetRound() }
                            )
                        }
                    }
                }
            }

            // 2. Scrollable Q&A Transcript
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Opening Gnomon prompt
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(0.9f)
                    ) {
                        Text(
                            text = openingPrompt,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                items(history.size) { index ->
                    val turn = history[index]
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        // Player's question / guess
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = turn.userQuestion,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        // Gnomon's answer
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(0.88f)
                        ) {
                            Text(
                                text = turn.gnomonReply,
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                if (isThinking) {
                    item {
                        Text(
                            text = "Gnomon is thinking...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }

                if (isRevealed && !isVictory) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Out of tries! My secret word was \"$secretWord\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Button(onClick = { resetRound() }) {
                                    Text("Play Another Round")
                                }
                            }
                        }
                    }
                }
            }

            errorText?.let { err ->
                Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
            }

            // 3. One Tap Question Chips
            Row(
                modifier = Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Is it alive?", "Can I hold it?", "Uses power?", "Clue!").forEach { chipText ->
                    FilterChip(
                        selected = false,
                        onClick = { submitPlayerMessage(chipText) },
                        enabled = !isThinking && !isVictory && !isRevealed,
                        label = { Text(chipText, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                    )
                }
            }

            // 4. Keyboard Aware Guess / Question Input Bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { customInput = it },
                    placeholder = { Text("Ask a question or guess the word...") },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    enabled = !isThinking && !isVictory && !isRevealed
                )
                Button(
                    onClick = { submitPlayerMessage(customInput) },
                    enabled = customInput.isNotBlank() && !isThinking && !isVictory && !isRevealed
                ) {
                    Text("Ask")
                }
            }
        }

        if (isVictory) {
            ConfettiCelebrationOverlay()
        }
    }
}

@Composable
private fun ConfettiCelebrationOverlay() {
    val progress = remember { Animatable(0f) }
    val colors = listOf(
        Color(0xFFFFB74D),
        Color(0xFF4DB6AC),
        Color(0xFFFF8A65),
        Color(0xFFBA68C8),
        Color(0xFF81C784)
    )

    LaunchedEffect(Unit) {
        progress.animateTo(1f, animationSpec = tween(durationMillis = 2800, easing = FastOutSlowInEasing))
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val particleCount = 48
            for (i in 0 until particleCount) {
                val angle = (i * 360f / particleCount) * (kotlin.math.PI / 180.0)
                val maxDist = minOf(size.width, size.height) * 0.55f * ((i % 3 + 1) / 3f)
                val dist = maxDist * progress.value
                val gravity = 180f * progress.value * progress.value
                val px = (size.width / 2f) + cos(angle).toFloat() * dist
                val py = (size.height / 2.5f) + sin(angle).toFloat() * dist + gravity

                drawCircle(
                    color = colors[i % colors.size].copy(alpha = (1f - progress.value * 0.75f).coerceIn(0f, 1f)),
                    radius = if (i % 2 == 0) 9f else 6f,
                    center = Offset(px, py)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("🎉", fontSize = 36.sp)
                Text(
                    "Gnomon Read Your Mind!",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    "Returning to sundial ring...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun EmailWorkspaceCard(runner: GnomonActionRunner) {
    val scope = rememberCoroutineScope()
    var prompt by remember { mutableStateOf("Email Rec Raghul that there is an upcoming presentation tomorrow") }
    var isLoading by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<EmailDraft?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Context-Grounded Email Drafter", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Looks up recipients & project context locally from your Room Context Vault before drafting.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("Who should Gnomon email & why?") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Button(
                        onClick = {
                            isLoading = true
                            statusBanner = null
                            scope.launch {
                                runner.generateEmailDraft(prompt)
                                    .onSuccess { draft = it }
                                    .onFailure { statusBanner = "Draft error: ${it.message}" }
                                isLoading = false
                            }
                        },
                        enabled = prompt.isNotBlank() && !isLoading
                    ) {
                        Text(if (isLoading) "Drafting locally..." else "Generate Email Draft")
                    }
                }
            }
        }

        // Editable Human-in-the-Loop Approval Card
        draft?.let { currentDraft ->
            item {
                Card(
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "ACTION APPROVAL REQUIRED • EDITABLE DRAFT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = currentDraft.toEmail,
                            onValueChange = { draft = currentDraft.copy(toEmail = it) },
                            label = { Text("To") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = currentDraft.subject,
                            onValueChange = { draft = currentDraft.copy(subject = it) },
                            label = { Text("Subject") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = currentDraft.body,
                            onValueChange = { draft = currentDraft.copy(body = it) },
                            label = { Text("Message Body") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                scope.launch {
                                    val res = runner.executeEmail(currentDraft)
                                    statusBanner = res.message
                                    if (res.success) draft = null
                                }
                            }) {
                                Text("Approve & Execute")
                            }
                            OutlinedButton(onClick = { draft = null }) {
                                Text("Discard")
                            }
                        }
                    }
                }
            }
        }

        statusBanner?.let { msg ->
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        msg,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipboardWorkspaceCard(runner: GnomonActionRunner) {
    val scope = rememberCoroutineScope()
    var focus by remember { mutableStateOf("key takeaways and action items") }
    var isLoading by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf<ClipboardSummary?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Instant OS Clipboard Brief", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Reads your system clipboard via KMP expect/actual and distills it completely offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = focus,
                        onValueChange = { focus = it },
                        label = { Text("Summary focus") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            isLoading = true
                            errorMsg = null
                            scope.launch {
                                runner.summarizeCurrentClipboard(focus)
                                    .onSuccess { summary = it }
                                    .onFailure { errorMsg = it.message }
                                isLoading = false
                            }
                        },
                        enabled = !isLoading
                    ) {
                        Text(if (isLoading) "Reading & Summarizing..." else "Read & Summarize Clipboard")
                    }
                }
            }
        }

        summary?.let { itemData ->
            item {
                Card(border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("TL;DR SUMMARY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                        Text(itemData.tldr, style = MaterialTheme.typography.bodyMedium)
                        if (itemData.actionItems.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text("ACTION ITEMS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            itemData.actionItems.forEach { bullet ->
                                Text("• $bullet", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        errorMsg?.let { err ->
            item {
                Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ReminderWorkspaceCard(runner: GnomonActionRunner) {
    val scope = rememberCoroutineScope()
    var prompt by remember { mutableStateOf("Remind me to submit the KMP project on Dec 6 at 8 PM") }
    var isLoading by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<ReminderDraft?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Natural-Language Calendar Extractor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Parses dates & tasks locally and writes to Android Calendar, iOS EventKit, or Desktop .ics.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text("What should Gnomon remind you about?") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Button(
                        onClick = {
                            isLoading = true
                            statusBanner = null
                            scope.launch {
                                runner.generateReminderDraft(prompt)
                                    .onSuccess { draft = it }
                                    .onFailure { statusBanner = "Extraction error: ${it.message}" }
                                isLoading = false
                            }
                        },
                        enabled = prompt.isNotBlank() && !isLoading
                    ) {
                        Text(if (isLoading) "Extracting schedule..." else "Extract Reminder")
                    }
                }
            }
        }

        draft?.let { currentDraft ->
            item {
                Card(border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "ACTION APPROVAL REQUIRED • CALENDAR EVENT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = currentDraft.title,
                            onValueChange = { draft = currentDraft.copy(title = it) },
                            label = { Text("Event Title") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = currentDraft.isoDateTime,
                            onValueChange = { draft = currentDraft.copy(isoDateTime = it) },
                            label = { Text("Date & Time (ISO-8601)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = currentDraft.notes,
                            onValueChange = { draft = currentDraft.copy(notes = it) },
                            label = { Text("Notes") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                scope.launch {
                                    val res = runner.executeReminder(currentDraft)
                                    statusBanner = res.message
                                    if (res.success) draft = null
                                }
                            }) {
                                Text("Approve & Execute")
                            }
                            OutlinedButton(onClick = { draft = null }) {
                                Text("Discard")
                            }
                        }
                    }
                }
            }
        }

        statusBanner?.let { msg ->
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        msg,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}


