package com.example.game.blockpuzzle

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.GameLaunchParams
import com.example.game.GameResult
import com.example.game.OyaGamePlugin
import com.example.game.PracticeStatsStore
import com.example.game.TapEvent
import com.example.game.rememberOyaSoundEffects
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val BP_PREFS = "oya_block_puzzle_prefs"
private const val KEY_TUTORIAL_SEEN = "tutorial_drag_seen"
private const val KEY_BOARD_THEME = "board_theme"

class BlockPuzzlePlugin : OyaGamePlugin {
    override val gameId: String = "block_puzzle"
    override val displayName: String = "Block Puzzle"

    @Composable
    override fun GameCanvas(
        params: GameLaunchParams,
        hapticsEnabled: Boolean,
        onLiveScoreChange: (Int) -> Unit,
        onGameComplete: (GameResult) -> Unit
    ) {
        BlockPuzzleScreen(
            params = params,
            hapticsEnabled = hapticsEnabled,
            onLiveScoreChange = onLiveScoreChange,
            onGameComplete = onGameComplete
        )
    }
}

@Composable
fun BlockPuzzleScreen(
    params: GameLaunchParams,
    hapticsEnabled: Boolean,
    onLiveScoreChange: (Int) -> Unit,
    onGameComplete: (GameResult) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val soundEffects = rememberOyaSoundEffects(enabled = params.soundEnabled)

    val isMatchMode = remember(params.matchId) { !params.matchId.startsWith("practice_") }
    val practiceStore = remember(context) { PracticeStatsStore(context) }
    val bpPrefs = remember(context) { context.getSharedPreferences(BP_PREFS, Context.MODE_PRIVATE) }

    // Supports Play Again inside Practice mode without touching outer screens
    var localRunNumber by remember(params.matchId) { mutableIntStateOf(0) }
    val activeSeed = remember(params.randomSeed, localRunNumber) {
        if (localRunNumber == 0) params.randomSeed else params.randomSeed + localRunNumber * 7919L
    }
    val engine = remember(params.matchId, activeSeed, params.timeLimitMs) {
        BlockPuzzleEngine(
            randomSeed = activeSeed,
            timeLimitMs = params.timeLimitMs
        )
    }

    val tapRecords = remember(params.matchId, localRunNumber) { mutableStateListOf<TapEvent>() }
    val flashLines = remember(params.matchId, localRunNumber) { mutableStateListOf<ClearFlashLine>() }
    val particles = remember(params.matchId, localRunNumber) { mutableStateListOf<NeonParticle>() }
    val shockRings = remember(params.matchId, localRunNumber) { mutableStateListOf<ShockRing>() }
    val floatingPopups = remember(params.matchId, localRunNumber) { mutableStateListOf<FloatingScorePopup>() }
    val fxRng = remember(activeSeed) { Random(activeSeed xor 0x2468ACE1) }

    var showLoading by remember(params.matchId) { mutableStateOf(true) }
    var loadingProgress by remember(params.matchId) { mutableFloatStateOf(0f) }
    var showTutorial by remember(params.matchId) {
        mutableStateOf(!bpPrefs.getBoolean(KEY_TUTORIAL_SEEN, false))
    }
    var selectedTheme by remember(params.matchId) {
        mutableStateOf(BlockPuzzleTheme.fromId(bpPrefs.getString(KEY_BOARD_THEME, null)))
    }
    var themeBadgeText by remember { mutableStateOf<String?>(null) }
    var isPaused by remember(params.matchId, localRunNumber) { mutableStateOf(false) }
    var submitted by remember(params.matchId) { mutableStateOf(false) }
    var renderTick by remember(params.matchId, localRunNumber) { mutableIntStateOf(0) }
    var lastPlacedCells by remember(params.matchId, localRunNumber) { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    var lastPlacePulse by remember(params.matchId, localRunNumber) { mutableFloatStateOf(0f) }
    var shakeIntensity by remember(params.matchId, localRunNumber) { mutableFloatStateOf(0f) }
    var shakeX by remember(params.matchId, localRunNumber) { mutableFloatStateOf(0f) }
    var shakeY by remember(params.matchId, localRunNumber) { mutableFloatStateOf(0f) }

    var previousBestScore by remember(params.matchId, localRunNumber) {
        mutableIntStateOf(practiceStore.getRecord("block_puzzle").bestScore)
    }

    // Root-coordinate layout tracking for exact touch drag snapping
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    var boardRectInRoot by remember { mutableStateOf(Rect.Zero) }
    val traySlotRects = remember { Array(BLOCK_TRAY_SIZE) { Rect.Zero } }

    // Drag state
    var draggingSlot by remember(params.matchId, localRunNumber) { mutableIntStateOf(-1) }
    var dragFingerRoot by remember { mutableStateOf(Offset.Zero) }
    var ghostRow by remember { mutableIntStateOf(-1) }
    var ghostCol by remember { mutableIntStateOf(-1) }
    var ghostVisible by remember { mutableStateOf(false) }
    var ghostValid by remember { mutableStateOf(false) }
    var previewRows by remember { mutableStateOf<List<Int>>(emptyList()) }
    var previewCols by remember { mutableStateOf<List<Int>>(emptyList()) }

    // Smooth snap-back animation when a piece is dropped in an invalid spot
    var returningShape by remember { mutableStateOf<BlockShape?>(null) }
    val returningOffset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var returningCellPx by remember { mutableFloatStateOf(40f) }

    val boardCellPx = if (boardRectInRoot.width > 0f) boardRectInRoot.width / BLOCK_GRID_COLS else 0f

    // Short loading bar transition
    LaunchedEffect(params.matchId) {
        val steps = 12
        repeat(steps) { idx ->
            loadingProgress = (idx + 1).toFloat() / steps.toFloat()
            delay(48L)
        }
        showLoading = false
    }

    fun dismissTutorial() {
        if (!showTutorial) return
        showTutorial = false
        bpPrefs.edit().putBoolean(KEY_TUTORIAL_SEEN, true).apply()
    }

    fun finishAndSubmit() {
        if (submitted) return
        submitted = true
        if (!engine.isGameOver) engine.endGame("time_up")
        onGameComplete(engine.toGameResult(tapRecords.toList()))
    }

    fun restartPractice() {
        if (isMatchMode) {
            finishAndSubmit()
            return
        }
        if (engine.score > previousBestScore) {
            practiceStore.recordRun("block_puzzle", engine.score)
        }
        localRunNumber += 1
    }

    fun emitEffects(summary: PlacementSummary) {
        val totalLines = summary.totalLinesCleared
        val avgR = (summary.placedCells.map { it.first }.average().toFloat() + 0.5f) / BLOCK_GRID_ROWS
        val avgC = (summary.placedCells.map { it.second }.average().toFloat() + 0.5f) / BLOCK_GRID_COLS
        val color = Color(summary.color)

        // Small placement popup when no line was cleared
        if (totalLines == 0) {
            floatingPopups.add(
                FloatingScorePopup(
                    xNorm = avgC.coerceIn(0.18f, 0.82f),
                    yNorm = avgR.coerceIn(0.16f, 0.84f),
                    primaryText = "+${summary.blockPoints}",
                    color = color,
                    life = 0.72f,
                    maxLife = 0.72f
                )
            )
            return
        }

        val isCombo = summary.comboCount >= 2
        val intensity = (totalLines + if (isCombo) 1 else 0).coerceAtMost(5)
        shakeIntensity = maxOf(shakeIntensity, 4f + intensity * 3.5f)

        // Row & column laser flashes
        summary.clearedRows.forEach { r ->
            flashLines.add(
                ClearFlashLine(
                    isRow = true,
                    index = r,
                    color = if (isCombo) selectedTheme.accent else color,
                    life = 0.38f,
                    maxLife = 0.38f
                )
            )
            repeat(14 + intensity * 4) {
                val px = fxRng.nextFloat()
                val py = (r + 0.5f) / BLOCK_GRID_ROWS
                val angle = fxRng.nextFloat() * 6.283f
                val speed = 0.28f + fxRng.nextFloat() * (0.48f + intensity * 0.09f)
                particles.add(
                    NeonParticle(
                        xNorm = px,
                        yNorm = py,
                        vxNorm = cos(angle) * speed,
                        vyNorm = sin(angle) * speed - 0.16f,
                        sizeDp = 3f + fxRng.nextFloat() * 3.8f,
                        color = if (fxRng.nextBoolean()) selectedTheme.accent else color,
                        life = 0.50f + fxRng.nextFloat() * 0.35f,
                        maxLife = 0.85f
                    )
                )
            }
        }
        summary.clearedCols.forEach { c ->
            flashLines.add(
                ClearFlashLine(
                    isRow = false,
                    index = c,
                    color = if (isCombo) selectedTheme.accent else color,
                    life = 0.38f,
                    maxLife = 0.38f
                )
            )
            repeat(14 + intensity * 4) {
                val px = (c + 0.5f) / BLOCK_GRID_COLS
                val py = fxRng.nextFloat()
                val angle = fxRng.nextFloat() * 6.283f
                val speed = 0.28f + fxRng.nextFloat() * (0.48f + intensity * 0.09f)
                particles.add(
                    NeonParticle(
                        xNorm = px,
                        yNorm = py,
                        vxNorm = cos(angle) * speed,
                        vyNorm = sin(angle) * speed - 0.16f,
                        sizeDp = 3f + fxRng.nextFloat() * 3.8f,
                        color = if (fxRng.nextBoolean()) selectedTheme.accent else selectedTheme.frameStart,
                        life = 0.50f + fxRng.nextFloat() * 0.35f,
                        maxLife = 0.85f
                    )
                )
            }
        }

        shockRings.add(
            ShockRing(
                xNorm = avgC.coerceIn(0.2f, 0.8f),
                yNorm = avgR.coerceIn(0.2f, 0.8f),
                color = if (isCombo) selectedTheme.accent else color,
                life = 0.46f,
                maxLife = 0.46f,
                isMega = totalLines >= 2 || isCombo
            )
        )

        val primaryLabel = "+${String.format(Locale.US, "%,d", summary.totalPointsEarned)}"
        val secondaryLabel = when {
            isCombo && totalLines >= 2 -> "${totalLines}x LINES • Combo x${summary.comboCount}!"
            isCombo -> "Combo x${summary.comboCount}!"
            totalLines == 2 -> "DOUBLE!"
            totalLines == 3 -> "TRIPLE!"
            totalLines >= 4 -> "MEGA CLEAR!"
            else -> ""
        }
        floatingPopups.add(
            FloatingScorePopup(
                xNorm = avgC.coerceIn(0.22f, 0.78f),
                yNorm = avgR.coerceIn(0.18f, 0.78f),
                primaryText = primaryLabel,
                secondaryText = secondaryLabel,
                color = if (isCombo) Color(0xFFC6FF00) else Color(0xFFFFD84D),
                life = 1.05f,
                maxLife = 1.05f
            )
        )
    }

    fun updateGhostFromFinger(shape: BlockShape, fingerRoot: Offset) {
        if (boardCellPx <= 0f || boardRectInRoot.width <= 0f) {
            ghostVisible = false
            return
        }
        val liftPx = (shape.height * boardCellPx * 0.5f) + with(density) { 64.dp.toPx() }
        val centerRoot = Offset(fingerRoot.x, fingerRoot.y - liftPx)
        val pieceW = shape.width * boardCellPx
        val pieceH = shape.height * boardCellPx
        val topLeftRoot = Offset(centerRoot.x - pieceW / 2f, centerRoot.y - pieceH / 2f)

        val relX = topLeftRoot.x - boardRectInRoot.left
        val relY = topLeftRoot.y - boardRectInRoot.top
        val col = (relX / boardCellPx).roundToInt()
        val row = (relY / boardCellPx).roundToInt()

        // Show ghost whenever piece overlaps the board (even partly, so invalid spot turns red!)
        val overlaps = shape.cells.any { (dr, dc) ->
            val r = row + dr
            val c = col + dc
            r in 0 until BLOCK_GRID_ROWS && c in 0 until BLOCK_GRID_COLS
        }

        ghostVisible = overlaps
        ghostRow = row
        ghostCol = col
        if (overlaps && engine.canPlace(shape, row, col)) {
            ghostValid = true
            val (pRows, pCols) = engine.previewCompletedLines(shape, row, col)
            previewRows = pRows
            previewCols = pCols
        } else {
            ghostValid = false
            previewRows = emptyList()
            previewCols = emptyList()
        }
    }

    fun animateReturnToTray(shape: BlockShape, fromRoot: Offset, slotIndex: Int) {
        val slotRect = traySlotRects[slotIndex]
        val liftPx = (shape.height * boardCellPx * 0.5f) + with(density) { 64.dp.toPx() }
        val startCenter = Offset(fromRoot.x, fromRoot.y - liftPx)
        val targetCenter = slotRect.center
        returningShape = shape
        returningCellPx = boardCellPx.coerceAtLeast(24f)
        scope.launch {
            returningOffset.snapTo(startCenter)
            returningOffset.animateTo(
                targetValue = targetCenter,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
            returningShape = null
        }
    }

    // Lean 60fps frame loop for timer countdown and transient visual effects
    LaunchedEffect(params.matchId, localRunNumber, isPaused, showLoading, engine.isGameOver) {
        var lastNanos = 0L
        var hadGameOver = engine.isGameOver
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos == 0L) {
                    lastNanos = frameNanos
                    return@withFrameNanos
                }
                val dtMs = ((frameNanos - lastNanos) / 1_000_000L).coerceIn(1L, 80L)
                val dtSec = dtMs / 1000f
                lastNanos = frameNanos

                if (!isPaused && !showLoading) {
                    engine.advanceActiveTime(dtMs)
                }

                if (engine.isGameOver && !hadGameOver) {
                    hadGameOver = true
                    soundEffects.playGameOver()
                    if (hapticsEnabled) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    onLiveScoreChange(engine.score)
                    scope.launch {
                        delay(420L)
                        finishAndSubmit()
                    }
                }

                var needsTick = engine.timerStarted && !engine.isGameOver && !isPaused
                if (previewRows.isNotEmpty() || previewCols.isNotEmpty()) {
                    needsTick = true
                }

                if (lastPlacePulse > 0f) {
                    lastPlacePulse = (lastPlacePulse - dtSec * 4.5f).coerceAtLeast(0f)
                    needsTick = true
                }

                if (shakeIntensity > 0.1f) {
                    shakeIntensity *= (1f - dtSec * 12f).coerceAtLeast(0f)
                    shakeX = (fxRng.nextFloat() * 2f - 1f) * shakeIntensity
                    shakeY = (fxRng.nextFloat() * 2f - 1f) * shakeIntensity
                    needsTick = true
                } else if (shakeX != 0f || shakeY != 0f) {
                    shakeX = 0f
                    shakeY = 0f
                    needsTick = true
                }

                if (flashLines.isNotEmpty()) {
                    for (i in flashLines.lastIndex downTo 0) {
                        val f = flashLines[i]
                        val nextLife = f.life - dtSec
                        if (nextLife <= 0f) flashLines.removeAt(i) else flashLines[i] = f.copy(life = nextLife)
                    }
                    needsTick = true
                }

                if (particles.isNotEmpty()) {
                    for (i in particles.lastIndex downTo 0) {
                        val p = particles[i]
                        val nextLife = p.life - dtSec
                        if (nextLife <= 0f) {
                            particles.removeAt(i)
                        } else {
                            particles[i] = p.copy(
                                xNorm = p.xNorm + p.vxNorm * dtSec,
                                yNorm = p.yNorm + p.vyNorm * dtSec,
                                vyNorm = p.vyNorm + 0.9f * dtSec,
                                life = nextLife
                            )
                        }
                    }
                    needsTick = true
                }

                if (shockRings.isNotEmpty()) {
                    for (i in shockRings.lastIndex downTo 0) {
                        val r = shockRings[i]
                        val nextLife = r.life - dtSec
                        if (nextLife <= 0f) shockRings.removeAt(i) else shockRings[i] = r.copy(life = nextLife)
                    }
                    needsTick = true
                }

                if (floatingPopups.isNotEmpty()) {
                    for (i in floatingPopups.lastIndex downTo 0) {
                        val pop = floatingPopups[i]
                        val nextLife = pop.life - dtSec
                        if (nextLife <= 0f) {
                            floatingPopups.removeAt(i)
                        } else {
                            floatingPopups[i] = pop.copy(
                                yNorm = pop.yNorm - dtSec * 0.14f,
                                life = nextLife
                            )
                        }
                    }
                    needsTick = true
                }

                if (needsTick) {
                    renderTick += 1
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(selectedTheme.screenBgTop, selectedTheme.screenBgBottom)
                )
            )
            .onGloballyPositioned { coords ->
                rootOrigin = coords.boundsInRoot().topLeft
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Score, 3-minute countdown timer, theme toggle, and Pause button
            BlockPuzzleTopBar(
                score = engine.score,
                remainingMs = engine.remainingMs,
                timerStarted = engine.timerStarted,
                theme = selectedTheme,
                onCycleTheme = {
                    val next = selectedTheme.next()
                    selectedTheme = next
                    bpPrefs.edit().putString(KEY_BOARD_THEME, next.id).apply()
                    themeBadgeText = next.label
                    scope.launch {
                        delay(1100L)
                        if (themeBadgeText == next.label) {
                            themeBadgeText = null
                        }
                    }
                },
                onPause = { if (!engine.isGameOver && !showLoading) isPaused = true }
            )

            // 2. Big square 8x8 board filling most of the screen width
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .graphicsLayer {
                            translationX = shakeX
                            translationY = shakeY
                        }
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    selectedTheme.frameStart.copy(alpha = 0.34f),
                                    selectedTheme.frameEnd.copy(alpha = 0.28f)
                                )
                            )
                        )
                        .padding(3.dp)
                        .onGloballyPositioned { coords ->
                            boardRectInRoot = coords.boundsInRoot()
                        }
                ) {
                    BlockPuzzleBoardCanvas(
                        engine = engine,
                        theme = selectedTheme,
                        renderTick = renderTick,
                        dragShape = if (draggingSlot >= 0 && ghostVisible) engine.tray[draggingSlot].shape else null,
                        ghostRow = ghostRow,
                        ghostCol = ghostCol,
                        ghostValid = ghostValid,
                        previewRows = previewRows,
                        previewCols = previewCols,
                        flashLines = flashLines,
                        particles = particles,
                        shockRings = shockRings,
                        lastPlacedCells = lastPlacedCells,
                        lastPlacePulse = lastPlacePulse,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(19.dp))
                            .testTag("bp_board_canvas")
                    )

                    // Floating score & combo popups over the board
                    floatingPopups.forEach { pop ->
                        val alpha = (pop.life / pop.maxLife).coerceIn(0f, 1f)
                        val popScale = 0.9f + (1f - alpha) * 0.25f
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset {
                                    IntOffset(
                                        x = ((pop.xNorm - 0.16f) * boardRectInRoot.width).roundToInt(),
                                        y = ((pop.yNorm - 0.06f) * boardRectInRoot.height).roundToInt()
                                    )
                                }
                                .graphicsLayer {
                                    this.alpha = alpha
                                    scaleX = popScale
                                    scaleY = popScale
                                }
                        ) {
                            Text(
                                text = pop.primaryText,
                                style = TextStyle(
                                    fontSize = if (pop.secondaryText.isNotEmpty()) 22.sp else 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = pop.color,
                                    shadow = Shadow(
                                        color = Color(0xCC000000),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 8f
                                    )
                                )
                            )
                            if (pop.secondaryText.isNotEmpty()) {
                                Text(
                                    text = pop.secondaryText,
                                    style = TextStyle(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        shadow = Shadow(
                                            color = Color(0xDD000000),
                                            offset = Offset(0f, 2f),
                                            blurRadius = 6f
                                        )
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // 3. Clean 3-piece tray under the board (NO rotation, NO hold, NO power-ups)
            Surface(
                color = selectedTheme.trayBg,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .testTag("bp_piece_tray")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    engine.tray.forEachIndexed { slotIndex, trayPiece ->
                        val isHiddenForDrag = draggingSlot == slotIndex
                        val canFit = !trayPiece.placed && engine.canPlaceAnywhere(trayPiece.shape)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (!trayPiece.placed && !isHiddenForDrag) selectedTheme.slotBg
                                    else selectedTheme.slotEmptyBg
                                )
                                .onGloballyPositioned { coords ->
                                    traySlotRects[slotIndex] = coords.boundsInRoot()
                                }
                                .pointerInput(engine, slotIndex, isPaused, showLoading, showTutorial) {
                                    awaitEachGesture {
                                        if (isPaused || showLoading || showTutorial || engine.isGameOver) return@awaitEachGesture
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val currentPiece = engine.tray[slotIndex]
                                        if (currentPiece.placed) return@awaitEachGesture

                                        val slotTopLeft = traySlotRects[slotIndex].topLeft
                                        val startRoot = slotTopLeft + down.position

                                        engine.startTimerOnFirstPick()
                                        draggingSlot = slotIndex
                                        dragFingerRoot = startRoot
                                        updateGhostFromFinger(currentPiece.shape, startRoot)
                                        if (hapticsEnabled) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }

                                        val pointerId = down.id
                                        var lastRoot = startRoot

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                            lastRoot = slotTopLeft + change.position
                                            dragFingerRoot = lastRoot
                                            if (change.pressed) {
                                                change.consume()
                                                updateGhostFromFinger(currentPiece.shape, lastRoot)
                                            } else {
                                                // Released finger!
                                                val placed = if (ghostVisible && ghostValid) {
                                                    engine.placePiece(slotIndex, ghostRow, ghostCol)
                                                } else null

                                                if (placed != null) {
                                                    lastPlacedCells = placed.placedCells.toSet()
                                                    lastPlacePulse = 1f
                                                    tapRecords.add(
                                                        TapEvent(
                                                            timestampOffsetMs = engine.activePlayTimeMs,
                                                            xNorm = (ghostCol.toFloat() / BLOCK_GRID_COLS).coerceIn(0f, 1f),
                                                            yNorm = (ghostRow.toFloat() / BLOCK_GRID_ROWS).coerceIn(0f, 1f),
                                                            action = if (placed.totalLinesCleared > 0) "clear_${placed.totalLinesCleared}" else "drop"
                                                        )
                                                    )
                                                    soundEffects.playBlockDrop()
                                                    if (placed.totalLinesCleared > 0) {
                                                        soundEffects.playLineClear(placed.comboCount.coerceAtLeast(1))
                                                        if (hapticsEnabled) {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        }
                                                    } else if (hapticsEnabled) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    }
                                                    emitEffects(placed)
                                                    onLiveScoreChange(engine.score)
                                                    renderTick += 1
                                                } else {
                                                    animateReturnToTray(currentPiece.shape, lastRoot, slotIndex)
                                                }

                                                draggingSlot = -1
                                                ghostVisible = false
                                                ghostValid = false
                                                previewRows = emptyList()
                                                previewCols = emptyList()
                                                break
                                            }
                                        }
                                    }
                                }
                                .testTag("bp_tray_slot_$slotIndex"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!trayPiece.placed && !isHiddenForDrag) {
                                BlockShapePreviewCanvas(
                                    shape = trayPiece.shape,
                                    canFitAnywhere = canFit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
        }

        // Brief theme switch badge toast
        AnimatedVisibility(
            visible = themeBadgeText != null && !showLoading,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(240)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 86.dp)
        ) {
            Surface(
                color = selectedTheme.slotBg.copy(alpha = 0.94f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = "Theme: ${themeBadgeText.orEmpty()}",
                    color = selectedTheme.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Floating dragged piece rendered ABOVE the finger at true board scale with lifted shadow & pop
        if (draggingSlot >= 0 && boardCellPx > 0f) {
            val activeShape = engine.tray[draggingSlot].shape
            val liftPx = (activeShape.height * boardCellPx * 0.5f) + with(density) { 64.dp.toPx() }
            val drawW = activeShape.width * boardCellPx
            val drawH = activeShape.height * boardCellPx
            val localTopLeft = Offset(
                x = dragFingerRoot.x - rootOrigin.x - drawW / 2f,
                y = dragFingerRoot.y - rootOrigin.y - liftPx - drawH / 2f
            )

            BlockShapePreviewCanvas(
                shape = activeShape,
                cellSizeOverridePx = boardCellPx,
                alpha = 0.98f,
                showDropShadow = true,
                modifier = Modifier
                    .size(
                        width = with(density) { drawW.toDp() },
                        height = with(density) { drawH.toDp() }
                    )
                    .offset {
                        IntOffset(localTopLeft.x.roundToInt(), localTopLeft.y.roundToInt())
                    }
                    .graphicsLayer {
                        scaleX = 1.06f
                        scaleY = 1.06f
                    }
            )
        }

        // Smooth return-to-tray animation when dropped on an invalid spot
        returningShape?.let { shape ->
            val drawW = shape.width * returningCellPx
            val drawH = shape.height * returningCellPx
            val center = returningOffset.value
            val localTopLeft = Offset(
                x = center.x - rootOrigin.x - drawW / 2f,
                y = center.y - rootOrigin.y - drawH / 2f
            )
            BlockShapePreviewCanvas(
                shape = shape,
                cellSizeOverridePx = returningCellPx,
                alpha = 0.85f,
                modifier = Modifier
                    .size(
                        width = with(density) { drawW.toDp() },
                        height = with(density) { drawH.toDp() }
                    )
                    .offset {
                        IntOffset(localTopLeft.x.roundToInt(), localTopLeft.y.roundToInt())
                    }
            )
        }

        // First-time drag tutorial with animated hand icon
        AnimatedVisibility(
            visible = !showLoading && showTutorial && !engine.isGameOver,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            BlockPuzzleTutorialOverlay(onDismiss = ::dismissTutorial)
        }

        // Pause dialog
        AnimatedVisibility(
            visible = isPaused && !engine.isGameOver && !showLoading,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150))
        ) {
            BlockPuzzlePauseOverlay(
                allowRestart = !isMatchMode,
                onResume = { isPaused = false },
                onRestart = {
                    isPaused = false
                    restartPractice()
                },
                onExit = {
                    isPaused = false
                    finishAndSubmit()
                }
            )
        }

        // Game Over is ALWAYS rendered by the single shared OyaGameOverModal in PracticeFlowScreen / MatchFlowScreens

        // Short loading screen with progress bar
        AnimatedVisibility(
            visible = showLoading,
            enter = fadeIn(tween(1)),
            exit = fadeOut(tween(260))
        ) {
            BlockPuzzleLoadingOverlay(progress = loadingProgress)
        }
    }
}
