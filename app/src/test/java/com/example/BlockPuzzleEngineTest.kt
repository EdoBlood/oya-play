package com.example

import com.example.game.blockpuzzle.BLOCK_GRID_COLS
import com.example.game.blockpuzzle.BLOCK_GRID_ROWS
import com.example.game.blockpuzzle.BlockColor
import com.example.game.blockpuzzle.BlockPuzzleEngine
import com.example.game.blockpuzzle.BlockShapeCatalog
import com.example.game.blockpuzzle.TrayPiece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockPuzzleEngineTest {

    @Test
    fun `identical seeds produce identical 3-piece trays for fair 1v1 duels`() {
        val p1 = BlockPuzzleEngine(randomSeed = 987654321L)
        val p2 = BlockPuzzleEngine(randomSeed = 987654321L)

        assertEquals(p1.tray.map { it.shape.id }, p2.tray.map { it.shape.id })

        // Place all 3 pieces cleanly in both engines to trigger refill
        val pos = listOf(0 to 0, 0 to 4, 4 to 0)
        for (slot in 0 until 3) {
            val r = pos[slot].first
            val c = pos[slot].second
            val res1 = p1.placePiece(slot, r, c)
            val res2 = p2.placePiece(slot, r, c)
            if (res1 != null && res2 != null) {
                assertEquals(res1.blocksPlaced, res2.blocksPlaced)
            }
        }
        assertEquals(p1.tray.map { it.shape.id }, p2.tray.map { it.shape.id })
    }

    @Test
    fun `line scoring values match 500 1500 3000 5000`() {
        assertEquals(0, BlockPuzzleEngine.basePointsForLines(0))
        assertEquals(500, BlockPuzzleEngine.basePointsForLines(1))
        assertEquals(1_500, BlockPuzzleEngine.basePointsForLines(2))
        assertEquals(3_000, BlockPuzzleEngine.basePointsForLines(3))
        assertEquals(5_000, BlockPuzzleEngine.basePointsForLines(4))
    }

    @Test
    fun `placing a single cell awards 5 points and clears both full row and column`() {
        val engine = BlockPuzzleEngine(randomSeed = 42L)
        engine.tray[0] = TrayPiece(0, BlockShapeCatalog.single, placed = false)

        // Fill row 3 except col 3, and col 3 except row 3 -> dropping single at (3, 3) clears BOTH!
        for (c in 0 until BLOCK_GRID_COLS) {
            if (c != 3) engine.grid[3][c] = BlockColor.CYAN
        }
        for (r in 0 until BLOCK_GRID_ROWS) {
            if (r != 3) engine.grid[r][3] = BlockColor.PURPLE
        }

        val summary = engine.placePiece(0, 3, 3)
        assertNotNull(summary)
        assertEquals(listOf(3), summary!!.clearedRows)
        assertEquals(listOf(3), summary.clearedCols)
        assertEquals(5, summary.blockPoints)
        assertEquals(1_500, summary.linePoints)
        assertEquals(0, summary.comboBonus)
        assertEquals(1_505, engine.score)
        assertEquals(2, engine.linesCleared)
        assertEquals(1, engine.comboCount)
        assertNull(engine.grid[3][3])
    }

    @Test
    fun `back to back line clears earn 250 times combo bonus and reset on non-clearing move`() {
        val engine = BlockPuzzleEngine(randomSeed = 77L)
        engine.tray[0] = TrayPiece(0, BlockShapeCatalog.single, placed = false)
        engine.tray[1] = TrayPiece(1, BlockShapeCatalog.single, placed = false)
        engine.tray[2] = TrayPiece(2, BlockShapeCatalog.single, placed = false)

        // Move 1: clears 1 row -> 5 + 500 = 505, combo = 1
        for (c in 0 until BLOCK_GRID_COLS - 1) engine.grid[0][c] = BlockColor.LIME
        val m1 = engine.placePiece(0, 0, BLOCK_GRID_COLS - 1)!!
        assertEquals(1, m1.comboCount)
        assertEquals(0, m1.comboBonus)
        assertEquals(505, m1.totalPointsEarned)

        // Move 2: clears 1 row -> 5 + 500 + (250 * 2) = 1005, combo = 2
        for (c in 0 until BLOCK_GRID_COLS - 1) engine.grid[1][c] = BlockColor.GOLD
        val m2 = engine.placePiece(1, 1, BLOCK_GRID_COLS - 1)!!
        assertEquals(2, m2.comboCount)
        assertEquals(500, m2.comboBonus)
        assertEquals(1_005, m2.totalPointsEarned)
        assertEquals(2, engine.longestCombo)

        // Move 3: non-clearing move -> combo resets to 0
        val m3 = engine.placePiece(2, 7, 7)!!
        assertEquals(0, m3.totalLinesCleared)
        assertEquals(0, m3.comboCount)
        assertEquals(5, m3.totalPointsEarned)
        assertEquals(0, engine.comboCount)
    }

    @Test
    fun `timer starts only on first piece pick and ends cleanly with time_up`() {
        val engine = BlockPuzzleEngine(randomSeed = 99L, timeLimitMs = 5_000L)
        assertFalse(engine.timerStarted)
        engine.advanceActiveTime(4_000L)
        assertEquals(5_000L, engine.remainingMs)
        assertFalse(engine.isGameOver)

        engine.startTimerOnFirstPick()
        assertTrue(engine.timerStarted)
        engine.advanceActiveTime(5_000L)
        assertTrue(engine.isGameOver)
        assertEquals("time_up", engine.endReason)
    }

    @Test
    fun `no remaining piece fitting anywhere triggers no_moves game over`() {
        val engine = BlockPuzzleEngine(randomSeed = 123L)
        val bigSquare = BlockShapeCatalog.largeShapes.first { it.id == "sq_3x3" }
        engine.tray[0] = TrayPiece(0, BlockShapeCatalog.single, placed = false)
        engine.tray[1] = TrayPiece(1, bigSquare, placed = false)
        engine.tray[2] = TrayPiece(2, bigSquare, placed = false)

        // Fill board leaving one empty cell per row/col on an offset diagonal so no line clears when (0,0) is placed
        // and no 3x3 square can fit anywhere on the board.
        for (r in 0 until BLOCK_GRID_ROWS) {
            for (c in 0 until BLOCK_GRID_COLS) {
                engine.grid[r][c] = BlockColor.BLUE
            }
            engine.grid[r][(r + 1) % BLOCK_GRID_COLS] = null
        }
        engine.grid[0][0] = null

        val res = engine.placePiece(0, 0, 0)
        assertNotNull(res)
        assertEquals(0, res!!.totalLinesCleared)
        assertTrue(engine.isGameOver)
        assertEquals("no_moves", engine.endReason)
    }
}
