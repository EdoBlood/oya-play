package com.example

import com.example.game.OyaGameRegistry
import com.example.model.OyaCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class OyaPracticeRegistryTest {

    @Test
    fun allCatalogGamesHaveDedicatedPlayablePlugin() {
        assertEquals(10, OyaCatalog.games.size)
        OyaCatalog.games.forEach { game ->
            val plugin = OyaGameRegistry.resolvePlugin(game.id)
            assertEquals("Plugin gameId should match catalog id", game.id, plugin.gameId)
            assertNotEquals("Should not fall back to generic arena_sync", "arena_sync", plugin.gameId)
        }
    }
}
