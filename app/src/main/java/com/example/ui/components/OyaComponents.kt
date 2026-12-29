package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FilterTiltShift
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.OyaCatalog
import com.example.ui.theme.LocalOyaColors
import com.example.ui.theme.OyaBackground
import com.example.ui.theme.OyaCard
import com.example.ui.theme.OyaCardElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun OyaBrandHeader(
    onLogoTripleTap: () -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: @Composable () -> Unit = {}
) {
    val accents = LocalOyaColors.current
    val haptics = LocalHapticFeedback.current
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    val now = System.currentTimeMillis()
                    tapCount = if (now - lastTapMs <= 1200L) tapCount + 1 else 1
                    lastTapMs = now
                    if (tapCount >= 3) {
                        tapCount = 0
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLogoTripleTap()
                    }
                }
                .padding(vertical = 4.dp, horizontal = 2.dp)
                .testTag("oya_brand_logo")
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        Brush.linearGradient(listOf(accents.lime, accents.orange))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = "Oya Play logo",
                    tint = OyaBackground,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "OYA PLAY",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = OyaCatalog.BOT_HANDLE,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailingContent()
    }
}

@Composable
fun AfroPatternBackground(modifier: Modifier = Modifier) {
    val accents = LocalOyaColors.current
    val diamondColor = accents.gold.copy(alpha = 0.045f)
    val dotColor = accents.lime.copy(alpha = 0.03f)

    Spacer(
        modifier = modifier
            .graphicsLayer()
            .drawWithCache {
                val stepPx = 56.dp.toPx().roundToInt().coerceAtLeast(16)
                val tileSizePx = stepPx * 2
                val halfDiamond = 14.dp.toPx()
                val dotRadius = 2.5.dp.toPx()
                val strokeWidth = 1.2.dp.toPx()

                val tile = ImageBitmap(tileSizePx, tileSizePx)
                val tileCanvas = ComposeCanvas(tile)
                val canvasDrawScope = CanvasDrawScope()
                canvasDrawScope.draw(
                    density = this,
                    layoutDirection = layoutDirection,
                    canvas = tileCanvas,
                    size = Size(tileSizePx.toFloat(), tileSizePx.toFloat())
                ) {
                    val stroke = Stroke(width = strokeWidth)
                    val diamondPath = Path()
                    val dotPath = Path()

                    for (row in 0..2) {
                        val cy = row * stepPx.toFloat()
                        val xOffset = if (row % 2 == 0) 0f else stepPx / 2f
                        for (col in -1..2) {
                            val cx = col * stepPx.toFloat() + xOffset
                            diamondPath.moveTo(cx, cy - halfDiamond)
                            diamondPath.lineTo(cx + halfDiamond, cy)
                            diamondPath.lineTo(cx, cy + halfDiamond)
                            diamondPath.lineTo(cx - halfDiamond, cy)
                            diamondPath.close()

                            dotPath.addOval(
                                Rect(
                                    left = cx - dotRadius,
                                    top = cy - dotRadius,
                                    right = cx + dotRadius,
                                    bottom = cy + dotRadius
                                )
                            )
                        }
                    }

                    drawPath(path = diamondPath, color = diamondColor, style = stroke)
                    drawPath(path = dotPath, color = dotColor)
                }

                val patternBrush = ShaderBrush(
                    ImageShader(tile, TileMode.Repeated, TileMode.Repeated)
                )

                onDrawBehind {
                    drawRect(brush = patternBrush)
                }
            }
    )
}

object OyaDrawableCache {
    private val cache = LruCache<Int, ImageBitmap>(6)

    fun get(resId: Int): ImageBitmap? = cache.get(resId)

    suspend fun loadOrGet(context: Context, @DrawableRes resId: Int): ImageBitmap? {
        cache.get(resId)?.let { return it }
        val appContext = context.applicationContext
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val options = BitmapFactory.Options().apply {
                    inScaled = false
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeResource(appContext.resources, resId, options)?.asImageBitmap()
            }.getOrNull()
        }
        if (decoded != null) {
            cache.put(resId, decoded)
        }
        return decoded
    }
}

@Composable
fun AsyncDrawableImage(
    @DrawableRes resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(
        initialValue = OyaDrawableCache.get(resId),
        key1 = resId
    ) {
        if (value == null) {
            value = OyaDrawableCache.loadOrGet(context, resId)
        }
    }

    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier.background(OyaCardElevated))
    }
}

@Composable
fun AvatarBadge(
    avatarId: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val preset = OyaCatalog.avatarById(avatarId)
    val accent = Color(preset.accentHex)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.35f), OyaCardElevated)
                )
            )
            .border(2.dp, accent, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = preset.badgeCode,
            style = MaterialTheme.typography.titleSmall,
            color = accent,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun OyaCoinPill(
    coins: Long,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    Surface(
        color = OyaCard,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier.border(1.dp, accents.gold.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.MonetizationOn,
                contentDescription = "OYA Coins",
                tint = accents.gold,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "$coins",
                style = MaterialTheme.typography.labelLarge,
                color = accents.gold
            )
        }
    }
}

@Composable
fun XpProgressBar(
    level: Long,
    xpIntoLevel: Long,
    xpForNext: Long,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    val progress = (xpIntoLevel.toFloat() / xpForNext.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LVL $level",
                style = MaterialTheme.typography.labelLarge,
                color = accents.lime
            )
            Text(
                text = "$xpIntoLevel / $xpForNext XP",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = accents.lime,
            trackColor = OyaCardElevated,
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
        )
    }
}

@Composable
fun OyaSectionHeader(
    title: String,
    accent: Color,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun OyaLoadingCard(message: String = "Syncing arena data...") {
    val accents = LocalOyaColors.current
    Surface(
        color = OyaCard,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accents.border, RoundedCornerShape(18.dp))
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(
                color = accents.lime,
                strokeWidth = 3.dp,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun OyaEmptyStateCard(
    title: String,
    subtitle: String,
    accent: Color = LocalOyaColors.current.purple,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Surface(
        color = OyaCard,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.HourglassEmpty,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = OyaBackground
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun OyaErrorCard(
    message: String,
    onRetry: (() -> Unit)? = null
) {
    val accents = LocalOyaColors.current
    Surface(
        color = accents.coral.copy(alpha = 0.12f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accents.coral.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = "Error",
                tint = accents.coral,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            if (onRetry != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.coral,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Retry", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
fun OyaDualBalanceRow(
    coins: Long,
    xp: Long,
    onCoinsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalOyaColors.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = OyaCard.copy(alpha = 0.94f),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .border(1.dp, accents.gold.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onCoinsClick)
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.MonetizationOn,
                    contentDescription = "OYA Coins",
                    tint = accents.gold,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = coins.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = accents.gold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(accents.purple),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Coins info",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Surface(
            color = OyaCard.copy(alpha = 0.94f),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(999.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Diamond,
                    contentDescription = "Arena XP",
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = xp.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFBAE6FD)
                )
            }
        }
    }
}

fun oyaGameIcon(gameId: String): androidx.compose.ui.graphics.vector.ImageVector = when (gameId) {
    "pop_the_balloon" -> Icons.Rounded.Casino
    "block_puzzle" -> Icons.Rounded.Extension
    "sky_climber", "climber" -> Icons.Rounded.FlightTakeoff
    "type_rush", "typing" -> Icons.Rounded.Keyboard
    "cannon_blocks" -> Icons.Rounded.RocketLaunch
    "screw_puzzle" -> Icons.Rounded.Build
    "hole_rush" -> Icons.Rounded.FilterTiltShift
    "runner_shooter" -> Icons.Rounded.Bolt
    "color_tap" -> Icons.Rounded.Palette
    "memory_match" -> Icons.Rounded.GridView
    else -> Icons.Rounded.Bolt
}
