package com.example.game

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.R
import java.util.concurrent.ConcurrentHashMap

class OyaSoundEffects(
    context: Context,
    @Volatile var enabled: Boolean = true
) {
    private val loadedIds = ConcurrentHashMap.newKeySet<Int>()

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
        .apply {
            setOnLoadCompleteListener { _, sampleId, status ->
                if (status == 0) {
                    loadedIds.add(sampleId)
                }
            }
        }

    private val blockDropId: Int = runCatching {
        soundPool.load(context.applicationContext, R.raw.sfx_block_drop, 1)
    }.getOrDefault(0)

    private val lineClearId: Int = runCatching {
        soundPool.load(context.applicationContext, R.raw.sfx_line_clear, 1)
    }.getOrDefault(0)

    private val powerUpId: Int = runCatching {
        soundPool.load(context.applicationContext, R.raw.sfx_power_up, 1)
    }.getOrDefault(0)

    private val gameOverId: Int = runCatching {
        soundPool.load(context.applicationContext, R.raw.sfx_game_over, 1)
    }.getOrDefault(0)

    @Volatile
    private var released = false

    fun playBlockDrop() {
        playInternal(blockDropId, volume = 0.85f, rate = 1.0f)
    }

    fun playLineClear(comboMultiplier: Int = 1) {
        val pitchRate = (1.0f + ((comboMultiplier - 1).coerceAtLeast(0) * 0.08f)).coerceIn(1.0f, 1.36f)
        playInternal(lineClearId, volume = 0.95f, rate = pitchRate)
    }

    fun playPowerUp() {
        playInternal(powerUpId, volume = 0.9f, rate = 1.0f)
    }

    fun playGameOver() {
        playInternal(gameOverId, volume = 0.95f, rate = 1.0f)
    }

    private fun playInternal(soundId: Int, volume: Float, rate: Float) {
        if (!enabled || released || soundId == 0 || !loadedIds.contains(soundId)) return
        runCatching {
            soundPool.play(soundId, volume, volume, 1, 0, rate)
        }
    }

    fun release() {
        if (released) return
        released = true
        loadedIds.clear()
        runCatching {
            soundPool.release()
        }
    }
}

@Composable
fun rememberOyaSoundEffects(enabled: Boolean): OyaSoundEffects {
    val context = LocalContext.current
    val sfx = remember(context) { OyaSoundEffects(context, enabled) }
    sfx.enabled = enabled
    DisposableEffect(sfx) {
        onDispose {
            sfx.release()
        }
    }
    return sfx
}
