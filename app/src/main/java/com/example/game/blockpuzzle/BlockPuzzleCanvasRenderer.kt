package com.example.game.blockpuzzle

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

internal data class ClearFlashLine(
    val isRow: Boolean,
    val index: Int,
    val color: Color,
    val life: Float,
    val maxLife: Float
)

internal data class NeonParticle(
    val xNorm: Float,
    val yNorm: Float,
    val vxNorm: Float,
    val vyNorm: Float,
    val sizeDp: Float,
    val color: Color,
    val life: Float,
    val maxLife: Float
)

internal data class ShockRing(
    val xNorm: Float,
    val yNorm: Float,
    val color: Color,
    val life: Float,
    val maxLife: Float,
    val isMega: Boolean = false
)

internal data class FloatingScorePopup(
    val xNorm: Float,
    val yNorm: Float,
    val primaryText: String,
    val secondaryText: String = "",
    val color: Color,
    val life: Float,
    val maxLife: Float
)

internal enum class BlockPuzzleTheme(
    val id: String,
    val label: String,
    val screenBgTop: Color,
    val screenBgBottom: Color,
    val boardBgTop: Color,
    val boardBgBottom: Color,
    val socketFill: Color,
    val socketEdge: Color,
    val accent: Color,
    val frameStart: Color,
    val frameEnd: Color,
    val trayBg: Color,
    val slotBg: Color,
    val slotEmptyBg: Color
) {
    NEON_ARENA(
        id = "neon_arena",
        label = "Neon Arena",
        screenBgTop = Color(0xFF0E1226),
        screenBgBottom = Color(0xFF080B18),
        boardBgTop = Color(0xFF10152A),
        boardBgBottom = Color(0xFF0A0D1B),
        socketFill = Color(0xFF171D36),
        socketEdge = Color(0xFF232B4D),
        accent = Color(0xFFC6FF00),
        frameStart = Color(0xFF8B5CF6),
        frameEnd = Color(0xFFC6FF00),
        trayBg = Color(0xFF13182E),
        slotBg = Color(0xFF1A203B),
        slotEmptyBg = Color(0xFF111629)
    ),
    SUNSET_PULSE(
        id = "sunset_pulse",
        label = "Sunset Pulse",
        screenBgTop = Color(0xFF231126),
        screenBgBottom = Color(0xFF120815),
        boardBgTop = Color(0xFF261329),
        boardBgBottom = Color(0xFF140917),
        socketFill = Color(0xFF331B38),
        socketEdge = Color(0xFF4C2854),
        accent = Color(0xFFFFB703),
        frameStart = Color(0xFFFF6B4A),
        frameEnd = Color(0xFFFFD166),
        trayBg = Color(0xFF241227),
        slotBg = Color(0xFF311936),
        slotEmptyBg = Color(0xFF1A0D1E)
    ),
    CYBER_MINT(
        id = "cyber_mint",
        label = "Cyber Mint",
        screenBgTop = Color(0xFF091E24),
        screenBgBottom = Color(0xFF051115),
        boardBgTop = Color(0xFF0B2229),
        boardBgBottom = Color(0xFF061318),
        socketFill = Color(0xFF11313B),
        socketEdge = Color(0xFF1C4B59),
        accent = Color(0xFF2AF5C7),
        frameStart = Color(0xFF0EA5E9),
        frameEnd = Color(0xFF2AF5C7),
        trayBg = Color(0xFF0B2128),
        slotBg = Color(0xFF12303A),
        slotEmptyBg = Color(0xFF08181D)
    );

    fun next(): BlockPuzzleTheme {
        val list = entries
        return list[(ordinal + 1) % list.size]
    }

    companion object {
        fun fromId(id: String?): BlockPuzzleTheme =
            entries.firstOrNull { it.id == id } ?: NEON_ARENA
    }
}

private val GhostInvalidRed = Color(0xFFFF3B5C)

internal fun Color(colorSpec: BlockColor): Color = Color(colorSpec.glowHex)

/**
 * Draws a single chunky rounded 3D-style neon block cell.
 */
internal fun DrawScope.drawChunkyBlockCell(
    left: Float,
    top: Float,
    cellSize: Float,
    blockColor: BlockColor,
    alpha: Float = 1f,
    popScale: Float = 1f
) {
    val gap = (cellSize * 0.06f).coerceAtLeast(1.5f)
    val baseSize = cellSize - gap * 2f
    val drawSize = baseSize * popScale
    val offsetAdjust = (baseSize - drawSize) / 2f
    val x = left + gap + offsetAdjust
    val y = top + gap + offsetAdjust
    val corner = CornerRadius(drawSize * 0.24f, drawSize * 0.24f)

    val topCol = Color(blockColor.faceTopHex).copy(alpha = alpha)
    val bottomCol = Color(blockColor.faceBottomHex).copy(alpha = alpha)
    val bevelCol = Color(blockColor.bevelHex).copy(alpha = alpha)
    val glowCol = Color(blockColor.glowHex).copy(alpha = alpha * 0.28f)

    // Subtle soft glow under the block
    drawRoundRect(
        color = glowCol,
        topLeft = Offset(x - 1.5f, y + 1.5f),
        size = Size(drawSize + 3f, drawSize + 3f),
        cornerRadius = CornerRadius(drawSize * 0.28f, drawSize * 0.28f)
    )

    // Deep bottom 3D bevel base
    drawRoundRect(
        color = bevelCol,
        topLeft = Offset(x, y + drawSize * 0.08f),
        size = Size(drawSize, drawSize * 0.94f),
        cornerRadius = corner
    )

    // Main chunky vertical gradient face
    val faceHeight = drawSize * 0.88f
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(topCol, bottomCol),
            startY = y,
            endY = y + faceHeight
        ),
        topLeft = Offset(x, y),
        size = Size(drawSize, faceHeight),
        cornerRadius = corner
    )

    // Inner glossy highlight bar across top third
    val inset = drawSize * 0.13f
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = alpha * 0.42f),
                Color.White.copy(alpha = 0f)
            ),
            startY = y + inset * 0.6f,
            endY = y + faceHeight * 0.48f
        ),
        topLeft = Offset(x + inset, y + inset * 0.55f),
        size = Size(drawSize - inset * 2f, faceHeight * 0.36f),
        cornerRadius = CornerRadius(drawSize * 0.14f, drawSize * 0.14f)
    )

    // Crisp inner rim edge
    drawRoundRect(
        color = Color.White.copy(alpha = alpha * 0.18f),
        topLeft = Offset(x + 1f, y + 1f),
        size = Size(drawSize - 2f, faceHeight - 2f),
        cornerRadius = corner,
        style = Stroke(width = (drawSize * 0.032f).coerceAtLeast(1f))
    )
}

@Composable
internal fun BlockPuzzleBoardCanvas(
    engine: BlockPuzzleEngine,
    theme: BlockPuzzleTheme,
    renderTick: Int,
    dragShape: BlockShape?,
    ghostRow: Int,
    ghostCol: Int,
    ghostValid: Boolean,
    previewRows: List<Int>,
    previewCols: List<Int>,
    flashLines: List<ClearFlashLine>,
    particles: List<NeonParticle>,
    shockRings: List<ShockRing>,
    lastPlacedCells: Set<Pair<Int, Int>>,
    lastPlacePulse: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        // Read renderTick so Canvas redraws smoothly every frame when animated
        @Suppress("UNUSED_EXPRESSION")
        renderTick

        val w = size.width
        val h = size.height
        val cellW = w / BLOCK_GRID_COLS
        val cellH = h / BLOCK_GRID_ROWS
        val cellSize = minOf(cellW, cellH)
        val gridW = cellSize * BLOCK_GRID_COLS
        val gridH = cellSize * BLOCK_GRID_ROWS
        val originX = (w - gridW) / 2f
        val originY = (h - gridH) / 2f

        // Recessed board interior gradient
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(theme.boardBgTop, theme.boardBgBottom)),
            topLeft = Offset(0f, 0f),
            size = Size(w, h),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
        )

        val previewRowSet = previewRows.toSet()
        val previewColSet = previewCols.toSet()
        val previewPulse = 0.75f + 0.25f * kotlin.math.sin((renderTick * 0.24f).toDouble()).toFloat()

        // 1. 8x8 rounded socket grid
        val socketGap = (cellSize * 0.06f).coerceAtLeast(1.5f)
        val socketCorner = CornerRadius(cellSize * 0.2f, cellSize * 0.2f)
        for (r in 0 until BLOCK_GRID_ROWS) {
            for (c in 0 until BLOCK_GRID_COLS) {
                val x = originX + c * cellSize + socketGap
                val y = originY + r * cellSize + socketGap
                val s = cellSize - socketGap * 2f

                drawRoundRect(
                    color = theme.socketFill,
                    topLeft = Offset(x, y),
                    size = Size(s, s),
                    cornerRadius = socketCorner
                )
                drawRoundRect(
                    color = theme.socketEdge.copy(alpha = 0.74f),
                    topLeft = Offset(x, y),
                    size = Size(s, s),
                    cornerRadius = socketCorner,
                    style = Stroke(width = 1f)
                )

                // Pulsing highlight for rows/cols about to clear
                if (ghostValid && (r in previewRowSet || c in previewColSet)) {
                    drawRoundRect(
                        color = theme.accent.copy(alpha = 0.26f * previewPulse),
                        topLeft = Offset(x, y),
                        size = Size(s, s),
                        cornerRadius = socketCorner
                    )
                }
            }
        }

        // 2. Placed chunky 3D blocks
        for (r in 0 until BLOCK_GRID_ROWS) {
            for (c in 0 until BLOCK_GRID_COLS) {
                val blockColor = engine.grid[r][c] ?: continue
                val isPreviewClear = ghostValid && (r in previewRowSet || c in previewColSet)
                val isJustPlaced = lastPlacePulse > 0f && (r to c) in lastPlacedCells
                val popScale = if (isJustPlaced) 1f + (lastPlacePulse * 0.13f) else 1f
                drawChunkyBlockCell(
                    left = originX + c * cellSize,
                    top = originY + r * cellSize,
                    cellSize = cellSize,
                    blockColor = blockColor,
                    alpha = 1f,
                    popScale = popScale
                )
                if (isPreviewClear) {
                    val x = originX + c * cellSize + socketGap
                    val y = originY + r * cellSize + socketGap
                    val s = cellSize - socketGap * 2f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.30f * previewPulse),
                        topLeft = Offset(x, y),
                        size = Size(s, s),
                        cornerRadius = socketCorner
                    )
                    drawRoundRect(
                        color = theme.accent.copy(alpha = 0.92f),
                        topLeft = Offset(x, y),
                        size = Size(s, s),
                        cornerRadius = socketCorner,
                        style = Stroke(width = 2.6f)
                    )
                }
            }
        }

        // 3. Dragged piece ghost preview on grid (theme accent when valid, vivid red when invalid)
        if (dragShape != null) {
            val ghostColor = if (ghostValid) dragShape.color else null
            for ((dr, dc) in dragShape.cells) {
                val r = ghostRow + dr
                val c = ghostCol + dc
                if (r !in 0 until BLOCK_GRID_ROWS || c !in 0 until BLOCK_GRID_COLS) continue

                val x = originX + c * cellSize + socketGap
                val y = originY + r * cellSize + socketGap
                val s = cellSize - socketGap * 2f

                if (ghostValid && ghostColor != null) {
                    // Subtle snapping bloom under valid ghost cell
                    drawRoundRect(
                        color = theme.accent.copy(alpha = 0.18f),
                        topLeft = Offset(x - 2f, y - 2f),
                        size = Size(s + 4f, s + 4f),
                        cornerRadius = socketCorner
                    )
                    drawChunkyBlockCell(
                        left = originX + c * cellSize,
                        top = originY + r * cellSize,
                        cellSize = cellSize,
                        blockColor = ghostColor,
                        alpha = 0.46f
                    )
                    drawRoundRect(
                        color = theme.accent.copy(alpha = 0.95f),
                        topLeft = Offset(x, y),
                        size = Size(s, s),
                        cornerRadius = socketCorner,
                        style = Stroke(width = 2.8f)
                    )
                } else {
                    drawRoundRect(
                        color = GhostInvalidRed.copy(alpha = 0.34f),
                        topLeft = Offset(x, y),
                        size = Size(s, s),
                        cornerRadius = socketCorner
                    )
                    drawRoundRect(
                        color = GhostInvalidRed.copy(alpha = 0.95f),
                        topLeft = Offset(x, y),
                        size = Size(s, s),
                        cornerRadius = socketCorner,
                        style = Stroke(width = 2.6f)
                    )
                }
            }
        }

        // 4. Dual-layer line-clear laser sweep animations (rows & columns)
        flashLines.forEach { flash ->
            val t = (flash.life / flash.maxLife).coerceIn(0f, 1f)
            val haloExpand = cellSize * (0.28f + (1f - t) * 0.25f)
            if (flash.isRow) {
                val top = originY + flash.index * cellSize
                // Soft outer neon halo
                drawRoundRect(
                    color = flash.color.copy(alpha = t * 0.34f),
                    topLeft = Offset(originX, top - haloExpand),
                    size = Size(gridW, cellSize + haloExpand * 2f),
                    cornerRadius = CornerRadius(cellSize * 0.35f, cellSize * 0.35f)
                )
                // Bright core laser sweep
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            flash.color.copy(alpha = t * 0.92f),
                            Color.White.copy(alpha = t),
                            flash.color.copy(alpha = t * 0.92f),
                            Color.Transparent
                        ),
                        startY = top,
                        endY = top + cellSize
                    ),
                    topLeft = Offset(originX, top),
                    size = Size(gridW, cellSize),
                    cornerRadius = CornerRadius(cellSize * 0.25f, cellSize * 0.25f)
                )
            } else {
                val left = originX + flash.index * cellSize
                drawRoundRect(
                    color = flash.color.copy(alpha = t * 0.34f),
                    topLeft = Offset(left - haloExpand, originY),
                    size = Size(cellSize + haloExpand * 2f, gridH),
                    cornerRadius = CornerRadius(cellSize * 0.35f, cellSize * 0.35f)
                )
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color.Transparent,
                            flash.color.copy(alpha = t * 0.92f),
                            Color.White.copy(alpha = t),
                            flash.color.copy(alpha = t * 0.92f),
                            Color.Transparent
                        ),
                        startX = left,
                        endX = left + cellSize
                    ),
                    topLeft = Offset(left, originY),
                    size = Size(cellSize, gridH),
                    cornerRadius = CornerRadius(cellSize * 0.25f, cellSize * 0.25f)
                )
            }
        }

        // 5. Shockwave rings (dual-ring burst on multi-line/combo clears)
        shockRings.forEach { ring ->
            val progress = 1f - (ring.life / ring.maxLife).coerceIn(0f, 1f)
            val alpha = (1f - progress).coerceIn(0f, 1f)
            val maxR = if (ring.isMega) gridW * 0.56f else gridW * 0.30f
            val center = Offset(originX + ring.xNorm * gridW, originY + ring.yNorm * gridH)
            drawCircle(
                color = ring.color.copy(alpha = alpha * 0.80f),
                radius = maxR * (0.16f + progress * 0.84f),
                center = center,
                style = Stroke(width = (if (ring.isMega) 8f else 4.5f) * (1f - progress * 0.55f))
            )
            if (ring.isMega) {
                drawCircle(
                    color = Color.White.copy(alpha = alpha * 0.55f),
                    radius = maxR * (0.08f + progress * 0.60f),
                    center = center,
                    style = Stroke(width = 3.5f * (1f - progress * 0.6f))
                )
            }
        }

        // 6. Sparks & confetti particles
        particles.forEach { p ->
            val alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
            val r = p.sizeDp.dp.toPx() * (0.4f + alpha * 0.68f)
            val pos = Offset(originX + p.xNorm * gridW, originY + p.yNorm * gridH)
            drawCircle(
                color = p.color.copy(alpha = alpha * 0.38f),
                radius = r * 1.75f,
                center = pos
            )
            drawCircle(
                color = p.color.copy(alpha = alpha),
                radius = r,
                center = pos
            )
        }
    }
}

/**
 * Draws any BlockShape centered at a chosen cell size (used in both tray slots and floating dragged piece).
 */
@Composable
internal fun BlockShapePreviewCanvas(
    shape: BlockShape,
    cellSizeOverridePx: Float? = null,
    alpha: Float = 1f,
    canFitAnywhere: Boolean = true,
    showDropShadow: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val maxSpan = 5f
        val cellPx = cellSizeOverridePx ?: minOf(
            size.width / maxOf(shape.width.toFloat(), maxSpan * 0.85f),
            size.height / maxOf(shape.height.toFloat(), maxSpan * 0.85f)
        ).coerceAtMost(minOf(size.width, size.height) / 3.4f)

        val pieceW = shape.width * cellPx
        val pieceH = shape.height * cellPx
        val startX = (size.width - pieceW) / 2f
        val startY = (size.height - pieceH) / 2f
        val effectiveAlpha = if (canFitAnywhere) alpha else alpha * 0.42f

        if (showDropShadow) {
            val shadowOffsetY = cellPx * 0.20f
            val corner = CornerRadius(cellPx * 0.24f, cellPx * 0.24f)
            for ((r, c) in shape.cells) {
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.38f),
                    topLeft = Offset(startX + c * cellPx + 2f, startY + r * cellPx + shadowOffsetY),
                    size = Size(cellPx - 4f, cellPx - 4f),
                    cornerRadius = corner
                )
            }
        }

        for ((r, c) in shape.cells) {
            drawChunkyBlockCell(
                left = startX + c * cellPx,
                top = startY + r * cellPx,
                cellSize = cellPx,
                blockColor = shape.color,
                alpha = effectiveAlpha
            )
        }
    }
}
