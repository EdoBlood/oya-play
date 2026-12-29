package com.example.game.blockpuzzle

import com.example.game.GameResult
import com.example.game.TapEvent
import kotlin.random.Random

const val BLOCK_GRID_ROWS = 8
const val BLOCK_GRID_COLS = 8
const val BLOCK_GRID_SIZE = 8
const val BLOCK_TRAY_SIZE = 3
const val BLOCK_POINTS_PER_CELL = 5
const val BLOCK_COMBO_STEP_BONUS = 250
const val DEFAULT_BLOCK_TIME_LIMIT_MS = 180_000L

enum class BlockColor(
    val faceTopHex: Long,
    val faceBottomHex: Long,
    val bevelHex: Long,
    val glowHex: Long
) {
    LIME(0xFFD8FF3A, 0xFF9DE000, 0xFF5D8F00, 0xFFC6FF00),
    CYAN(0xFF5CF2FF, 0xFF00B8E6, 0xFF006E96, 0xFF22E5FF),
    PURPLE(0xFFC28CFF, 0xFF8B5CF6, 0xFF5128A8, 0xFFA855F7),
    GOLD(0xFFFFDE61, 0xFFFFB01E, 0xFFA86400, 0xFFFFC933),
    ORANGE(0xFFFF984A, 0xFFFF5E1A, 0xFFA63000, 0xFFFF7A2E),
    BLUE(0xFF66B2FF, 0xFF2E6BFF, 0xFF153AA6, 0xFF4D94FF),
    CORAL(0xFFFF7A9A, 0xFFFF3366, 0xFF9E0F35, 0xFFFF4D7D)
}

/**
 * Immutable block piece shape using (rowOffset, colOffset) pairs anchored at (0, 0).
 * No rotation is supported — pieces keep their exact shape.
 */
data class BlockShape(
    val id: String,
    val cells: List<Pair<Int, Int>>,
    val width: Int,
    val height: Int,
    val color: BlockColor
) {
    val cellCount: Int get() = cells.size
}

data class TrayPiece(
    val slotIndex: Int,
    val shape: BlockShape,
    val placed: Boolean = false
)

data class BlockMoveRecord(
    val slotIndex: Int,
    val row: Int,
    val col: Int,
    val timestampOffsetMs: Long
) {
    fun encode(): String = "$slotIndex:$row:$col:$timestampOffsetMs"

    companion object {
        fun encodeList(moves: List<BlockMoveRecord>): String =
            moves.joinToString(separator = ";") { it.encode() }

        fun decodeList(encoded: String): List<BlockMoveRecord> {
            if (encoded.isBlank()) return emptyList()
            return encoded.split(";").mapNotNull { token ->
                val parts = token.split(":")
                if (parts.size != 4) return@mapNotNull null
                val slot = parts[0].toIntOrNull() ?: return@mapNotNull null
                val row = parts[1].toIntOrNull() ?: return@mapNotNull null
                val col = parts[2].toIntOrNull() ?: return@mapNotNull null
                val ts = parts[3].toLongOrNull() ?: return@mapNotNull null
                BlockMoveRecord(slot, row, col, ts)
            }
        }
    }
}

data class PlacementSummary(
    val anchorRow: Int,
    val anchorCol: Int,
    val placedCells: List<Pair<Int, Int>>,
    val clearedRows: List<Int>,
    val clearedCols: List<Int>,
    val blocksPlaced: Int,
    val blockPoints: Int,
    val linePoints: Int,
    val comboBonus: Int,
    val totalPointsEarned: Int,
    val comboCount: Int,
    val trayRefilled: Boolean,
    val color: BlockColor
) {
    val totalLinesCleared: Int get() = clearedRows.size + clearedCols.size
}

object BlockShapeCatalog {
    private fun shape(id: String, color: BlockColor, vararg coords: Pair<Int, Int>): BlockShape {
        val cells = coords.toList()
        val maxR = cells.maxOf { it.first }
        val maxC = cells.maxOf { it.second }
        return BlockShape(
            id = id,
            cells = cells,
            width = maxC + 1,
            height = maxR + 1,
            color = color
        )
    }

    val single = shape("dot_1", BlockColor.GOLD, 0 to 0)

    val smallShapes: List<BlockShape> = listOf(
        single,
        shape("h_2", BlockColor.CYAN, 0 to 0, 0 to 1),
        shape("v_2", BlockColor.CYAN, 0 to 0, 1 to 0),
        shape("h_3", BlockColor.LIME, 0 to 0, 0 to 1, 0 to 2),
        shape("v_3", BlockColor.LIME, 0 to 0, 1 to 0, 2 to 0),
        shape("c2_tl", BlockColor.ORANGE, 0 to 0, 0 to 1, 1 to 0),
        shape("c2_tr", BlockColor.ORANGE, 0 to 0, 0 to 1, 1 to 1),
        shape("c2_bl", BlockColor.ORANGE, 0 to 0, 1 to 0, 1 to 1),
        shape("c2_br", BlockColor.ORANGE, 0 to 1, 1 to 0, 1 to 1)
    )

    val mediumShapes: List<BlockShape> = listOf(
        shape("sq_2x2", BlockColor.GOLD, 0 to 0, 0 to 1, 1 to 0, 1 to 1),
        shape("h_4", BlockColor.CYAN, 0 to 0, 0 to 1, 0 to 2, 0 to 3),
        shape("v_4", BlockColor.CYAN, 0 to 0, 1 to 0, 2 to 0, 3 to 0),
        shape("t_up", BlockColor.PURPLE, 0 to 1, 1 to 0, 1 to 1, 1 to 2),
        shape("t_dn", BlockColor.PURPLE, 0 to 0, 0 to 1, 0 to 2, 1 to 1),
        shape("t_lt", BlockColor.PURPLE, 0 to 1, 1 to 0, 1 to 1, 2 to 1),
        shape("t_rt", BlockColor.PURPLE, 0 to 0, 1 to 0, 1 to 1, 2 to 0),
        shape("l_a", BlockColor.BLUE, 0 to 0, 1 to 0, 2 to 0, 2 to 1),
        shape("l_b", BlockColor.BLUE, 0 to 1, 1 to 1, 2 to 0, 2 to 1),
        shape("l_c", BlockColor.ORANGE, 0 to 0, 0 to 1, 0 to 2, 1 to 0),
        shape("l_d", BlockColor.ORANGE, 0 to 0, 0 to 1, 0 to 2, 1 to 2),
        shape("s_h", BlockColor.LIME, 0 to 1, 0 to 2, 1 to 0, 1 to 1),
        shape("z_h", BlockColor.CORAL, 0 to 0, 0 to 1, 1 to 1, 1 to 2),
        shape("s_v", BlockColor.LIME, 0 to 0, 1 to 0, 1 to 1, 2 to 1),
        shape("z_v", BlockColor.CORAL, 0 to 1, 1 to 0, 1 to 1, 2 to 0)
    )

    val largeShapes: List<BlockShape> = listOf(
        shape("h_5", BlockColor.BLUE, 0 to 0, 0 to 1, 0 to 2, 0 to 3, 0 to 4),
        shape("v_5", BlockColor.BLUE, 0 to 0, 1 to 0, 2 to 0, 3 to 0, 4 to 0),
        shape("sq_3x3", BlockColor.CORAL, 0 to 0, 0 to 1, 0 to 2, 1 to 0, 1 to 1, 1 to 2, 2 to 0, 2 to 1, 2 to 2),
        shape("rect_2x3", BlockColor.PURPLE, 0 to 0, 0 to 1, 0 to 2, 1 to 0, 1 to 1, 1 to 2),
        shape("rect_3x2", BlockColor.PURPLE, 0 to 0, 0 to 1, 1 to 0, 1 to 1, 2 to 0, 2 to 1),
        shape("big_l_tl", BlockColor.ORANGE, 0 to 0, 0 to 1, 0 to 2, 1 to 0, 2 to 0),
        shape("big_l_tr", BlockColor.ORANGE, 0 to 0, 0 to 1, 0 to 2, 1 to 2, 2 to 2),
        shape("big_l_bl", BlockColor.LIME, 0 to 0, 1 to 0, 2 to 0, 2 to 1, 2 to 2),
        shape("big_l_br", BlockColor.LIME, 0 to 2, 1 to 2, 2 to 0, 2 to 1, 2 to 2)
    )

    val all: List<BlockShape> = smallShapes + mediumShapes + largeShapes
}

/**
 * Deterministic 8x8 Pick-and-Drop Block Puzzle engine.
 * - Zero gravity, zero rotation, zero power-ups.
 * - Identical randomSeed produces identical 3-piece tray sequences for fair 1v1 matches.
 * - Timer begins on the player's first piece pick.
 * - Ends on time_up or no_moves (when no remaining tray piece fits anywhere).
 */
class BlockPuzzleEngine(
    val randomSeed: Long,
    val timeLimitMs: Long = DEFAULT_BLOCK_TIME_LIMIT_MS
) {
    val grid: Array<Array<BlockColor?>> = Array(BLOCK_GRID_ROWS) {
        arrayOfNulls<BlockColor>(BLOCK_GRID_COLS)
    }

    private val rng = Random(randomSeed)

    val tray: Array<TrayPiece> = Array(BLOCK_TRAY_SIZE) { index ->
        TrayPiece(slotIndex = index, shape = BlockShapeCatalog.single, placed = false)
    }

    var score: Int = 0
        private set

    var linesCleared: Int = 0
        private set

    var piecesPlaced: Int = 0
        private set

    var comboCount: Int = 0
        private set

    var longestCombo: Int = 0
        private set

    var timerStarted: Boolean = false
        private set

    var activePlayTimeMs: Long = 0L
        private set

    val remainingMs: Long
        get() = (timeLimitMs - activePlayTimeMs).coerceAtLeast(0L)

    var isGameOver: Boolean = false
        private set

    var endReason: String = ""
        private set

    var moveCount: Int = 0
        private set

    private val _moveLog: MutableList<BlockMoveRecord> = mutableListOf()
    val moveLog: List<BlockMoveRecord> get() = _moveLog

    init {
        refillTray()
    }

    fun startTimerOnFirstPick() {
        if (!timerStarted && !isGameOver) {
            timerStarted = true
        }
    }

    fun advanceActiveTime(deltaMs: Long) {
        if (!timerStarted || isGameOver || deltaMs <= 0L) return
        activePlayTimeMs = (activePlayTimeMs + deltaMs).coerceAtMost(timeLimitMs)
        if (activePlayTimeMs >= timeLimitMs) {
            endGame("time_up")
        }
    }

    fun canPlace(shape: BlockShape, anchorRow: Int, anchorCol: Int): Boolean {
        for ((dr, dc) in shape.cells) {
            val r = anchorRow + dr
            val c = anchorCol + dc
            if (r !in 0 until BLOCK_GRID_ROWS || c !in 0 until BLOCK_GRID_COLS) {
                return false
            }
            if (grid[r][c] != null) {
                return false
            }
        }
        return true
    }

    fun canPlaceAnywhere(shape: BlockShape): Boolean {
        val maxRow = BLOCK_GRID_ROWS - shape.height
        val maxCol = BLOCK_GRID_COLS - shape.width
        for (r in 0..maxRow) {
            for (c in 0..maxCol) {
                if (canPlace(shape, r, c)) return true
            }
        }
        return false
    }

    fun hasAnyValidMove(): Boolean {
        return tray.any { !it.placed && canPlaceAnywhere(it.shape) }
    }

    /**
     * Returns (rowsToClear, colsToClear) that would complete if shape is placed at (anchorRow, anchorCol).
     */
    fun previewCompletedLines(shape: BlockShape, anchorRow: Int, anchorCol: Int): Pair<List<Int>, List<Int>> {
        if (!canPlace(shape, anchorRow, anchorCol)) return emptyList<Int>() to emptyList()
        val placedSet = shape.cells.map { (dr, dc) -> (anchorRow + dr) to (anchorCol + dc) }.toSet()

        val rows = mutableListOf<Int>()
        for (r in 0 until BLOCK_GRID_ROWS) {
            var full = true
            for (c in 0 until BLOCK_GRID_COLS) {
                if (grid[r][c] == null && (r to c) !in placedSet) {
                    full = false
                    break
                }
            }
            if (full) rows.add(r)
        }

        val cols = mutableListOf<Int>()
        for (c in 0 until BLOCK_GRID_COLS) {
            var full = true
            for (r in 0 until BLOCK_GRID_ROWS) {
                if (grid[r][c] == null && (r to c) !in placedSet) {
                    full = false
                    break
                }
            }
            if (full) cols.add(c)
        }
        return rows to cols
    }

    fun placePiece(slotIndex: Int, anchorRow: Int, anchorCol: Int): PlacementSummary? {
        if (isGameOver) return null
        if (slotIndex !in 0 until BLOCK_TRAY_SIZE) return null
        val piece = tray[slotIndex]
        if (piece.placed) return null
        val shape = piece.shape
        if (!canPlace(shape, anchorRow, anchorCol)) return null

        startTimerOnFirstPick()

        val placedCells = shape.cells.map { (dr, dc) -> (anchorRow + dr) to (anchorCol + dc) }
        for ((r, c) in placedCells) {
            grid[r][c] = shape.color
        }

        tray[slotIndex] = piece.copy(placed = true)
        piecesPlaced += 1
        moveCount += 1
        _moveLog.add(
            BlockMoveRecord(
                slotIndex = slotIndex,
                row = anchorRow,
                col = anchorCol,
                timestampOffsetMs = activePlayTimeMs
            )
        )

        // Detect full rows and columns simultaneously
        val clearedRows = mutableListOf<Int>()
        for (r in 0 until BLOCK_GRID_ROWS) {
            if ((0 until BLOCK_GRID_COLS).all { c -> grid[r][c] != null }) {
                clearedRows.add(r)
            }
        }
        val clearedCols = mutableListOf<Int>()
        for (c in 0 until BLOCK_GRID_COLS) {
            if ((0 until BLOCK_GRID_ROWS).all { r -> grid[r][c] != null }) {
                clearedCols.add(c)
            }
        }

        // Clear all completed lines in one pass so intersections behave cleanly
        for (r in clearedRows) {
            for (c in 0 until BLOCK_GRID_COLS) {
                grid[r][c] = null
            }
        }
        for (c in clearedCols) {
            for (r in 0 until BLOCK_GRID_ROWS) {
                grid[r][c] = null
            }
        }

        val totalCleared = clearedRows.size + clearedCols.size
        val blockPoints = shape.cellCount * BLOCK_POINTS_PER_CELL
        val linePoints = basePointsForLines(totalCleared)

        val comboBonus = if (totalCleared > 0) {
            comboCount += 1
            if (comboCount > longestCombo) longestCombo = comboCount
            linesCleared += totalCleared
            if (comboCount >= 2) BLOCK_COMBO_STEP_BONUS * comboCount else 0
        } else {
            comboCount = 0
            0
        }

        val totalEarned = blockPoints + linePoints + comboBonus
        score += totalEarned

        val refilled = if (tray.all { it.placed }) {
            refillTray()
            true
        } else {
            false
        }

        if (!hasAnyValidMove()) {
            endGame("no_moves")
        }

        return PlacementSummary(
            anchorRow = anchorRow,
            anchorCol = anchorCol,
            placedCells = placedCells,
            clearedRows = clearedRows,
            clearedCols = clearedCols,
            blocksPlaced = shape.cellCount,
            blockPoints = blockPoints,
            linePoints = linePoints,
            comboBonus = comboBonus,
            totalPointsEarned = totalEarned,
            comboCount = comboCount,
            trayRefilled = refilled,
            color = shape.color
        )
    }

    /**
     * Generates a balanced, deterministic 3-piece tray using the seeded RNG.
     * Ensures variety while keeping boards solvable and exciting for combos.
     */
    private fun refillTray() {
        val chosenIds = mutableSetOf<String>()
        for (slot in 0 until BLOCK_TRAY_SIZE) {
            val pool = when (slot) {
                0 -> BlockShapeCatalog.smallShapes
                1 -> BlockShapeCatalog.mediumShapes
                else -> {
                    val roll = rng.nextInt(100)
                    when {
                        roll < 35 -> BlockShapeCatalog.smallShapes
                        roll < 75 -> BlockShapeCatalog.mediumShapes
                        else -> BlockShapeCatalog.largeShapes
                    }
                }
            }
            var pick = pool[rng.nextInt(pool.size)]
            var attempts = 0
            while (pick.id in chosenIds && attempts < 6) {
                pick = pool[rng.nextInt(pool.size)]
                attempts++
            }
            chosenIds.add(pick.id)
            tray[slot] = TrayPiece(slotIndex = slot, shape = pick, placed = false)
        }
        // Deterministically shuffle slot order so the small piece isn't always on the left
        for (i in BLOCK_TRAY_SIZE - 1 downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmpShape = tray[i].shape
            tray[i] = TrayPiece(slotIndex = i, shape = tray[j].shape, placed = false)
            tray[j] = TrayPiece(slotIndex = j, shape = tmpShape, placed = false)
        }
    }

    fun endGame(reason: String) {
        if (isGameOver) return
        isGameOver = true
        endReason = reason
    }

    fun toGameResult(tapRecords: List<TapEvent>): GameResult = GameResult(
        score = score,
        timePlayedMs = activePlayTimeMs.coerceAtLeast(1_000L),
        tapRecord = tapRecords,
        extra = mapOf(
            "mode" to "pick_and_drop_8x8",
            "linesCleared" to linesCleared,
            "longestCombo" to longestCombo,
            "piecesPlaced" to piecesPlaced,
            "endReason" to endReason,
            "seed" to randomSeed,
            "moveLog" to BlockMoveRecord.encodeList(_moveLog)
        )
    )

    companion object {
        fun basePointsForLines(linesCleared: Int): Int = when {
            linesCleared <= 0 -> 0
            linesCleared == 1 -> 500
            linesCleared == 2 -> 1_500
            linesCleared == 3 -> 3_000
            linesCleared == 4 -> 5_000
            else -> 5_000 + (linesCleared - 4) * 2_000
        }
    }
}
