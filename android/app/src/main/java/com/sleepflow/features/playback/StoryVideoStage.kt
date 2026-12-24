package com.sleepflow.features.playback

import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.domain.model.SessionStage
import com.sleepflow.domain.model.StoryVideo
import com.sleepflow.domain.model.StoryVideoScene
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun parseHexColor(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching { Color(AndroidColor.parseColor(hex.trim())) }.getOrDefault(fallback)
}

@Composable
fun StoryVideoStage(
    video: StoryVideo,
    currentChunkIndex: Int,
    stage: SessionStage,
    isPlaying: Boolean,
    isFadingOut: Boolean,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    isFullscreen: Boolean = false,
) {
    val activeScene = remember(video.scenes, currentChunkIndex) {
        video.scenes.firstOrNull { it.chunkIndex == currentChunkIndex }
            ?: video.scenes.getOrNull(currentChunkIndex.coerceIn(0, (video.scenes.size - 1).coerceAtLeast(0)))
            ?: StoryVideoScene(
                chunkIndex = 0,
                sceneTitle = video.title,
                caption = video.title,
                visualPrompt = "",
                atmosphere = "starfield",
                palette = listOf("#070A16", "#141B38", "#C4BCFF"),
            )
    }

    val shape = if (isFullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .then(
                if (isFullscreen) Modifier.fillMaxSize()
                else Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
            .clip(shape)
            .background(Color(0xFF060914)),
    ) {
        if (!video.videoUrl.isNullOrBlank()) {
            CloudVideoLoopSurface(
                videoUrl = video.videoUrl,
                isPlaying = isPlaying,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AmbientCinemaCanvas(
                scene = activeScene,
                stage = stage,
                isPlaying = isPlaying,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Smooth nocturnal fade scrim so visuals dim toward black during fade-out.
        val dimAlpha = if (isFadingOut) 0.58f else if (isPlaying) 0.0f else 0.25f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.28f + dimAlpha * 0.6f),
                            Color.Black.copy(alpha = dimAlpha * 0.45f),
                            Color.Black.copy(alpha = 0.68f + dimAlpha * 0.25f),
                        ),
                    ),
                ),
        )

        // Top overlay badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(horizontal = SleepFlowSpacing.sm, vertical = SleepFlowSpacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (!video.videoUrl.isNullOrBlank()) {
                    "AI Video · ${activeScene.sceneTitle}"
                } else {
                    "Ambient Cinema · ${activeScene.sceneTitle}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE6E1FF),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onToggleFullscreen) {
                Text(
                    text = if (isFullscreen) "Exit" else "Full screen",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFC4BCFF),
                )
            }
        }

        // Bottom caption synced with current story chapter
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(horizontal = SleepFlowSpacing.md, vertical = SleepFlowSpacing.sm),
        ) {
            Text(
                text = activeScene.caption,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFF3F0FF).copy(alpha = 0.92f),
                maxLines = if (isFullscreen) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun StoryVideoFullscreenDialog(
    video: StoryVideo,
    currentChunkIndex: Int,
    chunkCount: Int,
    stage: SessionStage,
    isPlaying: Boolean,
    isFadingOut: Boolean,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPreviousChunk: () -> Unit,
    onNextChunk: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF050711))) {
            StoryVideoStage(
                video = video,
                currentChunkIndex = currentChunkIndex,
                stage = stage,
                isPlaying = isPlaying,
                isFadingOut = isFadingOut,
                onToggleFullscreen = onDismiss,
                isFullscreen = true,
                modifier = Modifier.fillMaxSize(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(horizontal = SleepFlowSpacing.lg, vertical = 56.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onPreviousChunk, enabled = currentChunkIndex > 0) {
                    Text("Prev", color = Color(0xFFC4BCFF))
                }
                TextButton(onClick = onTogglePlayPause) {
                    Text(if (isPlaying) "Pause" else "Play", color = Color(0xFFFFFFFF))
                }
                TextButton(
                    onClick = onNextChunk,
                    enabled = currentChunkIndex < chunkCount - 1,
                ) {
                    Text("Next", color = Color(0xFFC4BCFF))
                }
            }
        }
    }
}

@Composable
fun StoryVideoLoadingCard(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0B1024)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Text(
                text = "Directing story visuals...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CloudVideoLoopSurface(
    videoUrl: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember(context, videoUrl) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUrl))
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f
            prepare()
        }
    }

    LaunchedEffect(player, isPlaying) {
        player.playWhenReady = isPlaying
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                this.player = player
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
        },
        update = { view ->
            if (view.player !== player) view.player = player
        },
    )
}

@Composable
private fun AmbientCinemaCanvas(
    scene: StoryVideoScene,
    stage: SessionStage,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val topTarget = parseHexColor(scene.palette.getOrNull(0), Color(0xFF070A16))
    val midTarget = parseHexColor(scene.palette.getOrNull(1), Color(0xFF141B38))
    val accentTarget = parseHexColor(scene.palette.getOrNull(2), Color(0xFFC4BCFF))

    val topColor by animateColorAsState(topTarget, tween(2200), label = "videoTop")
    val midColor by animateColorAsState(midTarget, tween(2200), label = "videoMid")
    val accentColor by animateColorAsState(accentTarget, tween(2200), label = "videoAccent")

    // Slow down animation gracefully as the user moves toward wind-down / final stage.
    val cycleMs = when (stage) {
        SessionStage.BEGINNING -> 16000
        SessionStage.MIDDLE -> 20000
        SessionStage.WIND_DOWN -> 26000
        SessionStage.FINAL -> 32000
    }
    val infinite = rememberInfiniteTransition(label = "ambientCinema")
    val rawPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = cycleMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )
    val phase = if (isPlaying) rawPhase else 0.18f

    Canvas(modifier = modifier) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(topColor, midColor, topColor),
            ),
        )

        val breath = 0.85f + 0.15f * sin(phase * 2f * PI).toFloat()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = 0.24f * breath), Color.Transparent),
                center = Offset(size.width * 0.52f, size.height * 0.42f),
                radius = size.maxDimension * 0.58f,
            ),
            radius = size.maxDimension * 0.58f,
            center = Offset(size.width * 0.52f, size.height * 0.42f),
        )

        when (scene.atmosphere) {
            "ocean_drift" -> drawOceanDrift(accentColor, phase)
            "lantern_rain" -> drawLanternRain(accentColor, phase)
            "forest_mist", "desert_dusk" -> drawLayeredHorizons(midColor, accentColor, phase)
            "aurora_veil" -> drawAuroraRibbons(accentColor, phase)
            "temple_moon" -> {
                drawDriftingStars(accentColor, phase)
                drawMoonAndLanternGlow(accentColor, phase)
            }
            else -> {
                drawDriftingStars(accentColor, phase)
                drawNebulaOrb(accentColor, phase)
            }
        }
    }
}

private fun DrawScope.drawDriftingStars(accent: Color, phase: Float) {
    val count = 28
    for (i in 0 until count) {
        val baseX = ((i * 73 % 100) / 100f) * size.width
        val baseY = ((i * 41 % 80) / 100f) * size.height
        val driftX = (baseX + phase * size.width * (0.04f + (i % 3) * 0.015f)) % size.width
        val twinkle = 0.25f + 0.65f * ((sin((phase * 2f * PI) + i * 1.3) + 1.0) / 2.0).toFloat()
        val radius = 1.1f + (i % 4) * 0.7f
        drawCircle(
            color = accent.copy(alpha = twinkle * 0.75f),
            radius = radius,
            center = Offset(driftX, baseY),
        )
    }
}

private fun DrawScope.drawNebulaOrb(accent: Color, phase: Float) {
    val cx = size.width * (0.48f + 0.08f * sin(phase * 2f * PI).toFloat())
    val cy = size.height * (0.44f + 0.05f * cos(phase * 2f * PI).toFloat())
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent),
            center = Offset(cx, cy),
            radius = size.minDimension * 0.55f,
        ),
        radius = size.minDimension * 0.55f,
        center = Offset(cx, cy),
    )
}

private fun DrawScope.drawMoonAndLanternGlow(accent: Color, phase: Float) {
    val moonX = size.width * 0.72f
    val moonY = size.height * 0.28f
    val moonR = size.minDimension * 0.14f
    drawCircle(color = accent.copy(alpha = 0.78f), radius = moonR, center = Offset(moonX, moonY))
    drawCircle(
        color = Color(0xFF0A0B1C),
        radius = moonR * 0.85f,
        center = Offset(moonX + moonR * 0.34f, moonY - moonR * 0.18f),
    )
    // Gentle horizon silhouette
    val sway = sin(phase * 2f * PI).toFloat() * 4f
    drawRect(
        color = Color.Black.copy(alpha = 0.35f),
        topLeft = Offset(0f, size.height * 0.74f + sway * 0.2f),
        size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.28f),
    )
}

private fun DrawScope.drawOceanDrift(accent: Color, phase: Float) {
    drawDriftingStars(accent, phase * 0.5f)
    for (wave in 0 until 4) {
        val baseY = size.height * (0.58f + wave * 0.09f)
        val amp = size.height * (0.025f + wave * 0.006f)
        val path = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, baseY)
            var x = 0f
            while (x <= size.width + 24f) {
                val angle = (x / size.width) * 2f * PI + (phase * 2f * PI) + wave * 1.1
                val y = baseY + sin(angle).toFloat() * amp
                lineTo(x, y)
                x += 24f
            }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path = path, color = accent.copy(alpha = 0.08f + wave * 0.045f))
    }
}

private fun DrawScope.drawLanternRain(accent: Color, phase: Float) {
    // Soft falling raindrops
    for (i in 0 until 26) {
        val x = ((i * 59 % 100) / 100f) * size.width
        val y = (((i * 29 / 100f) + phase * (1.2f + (i % 3) * 0.3f)) % 1.1f) * size.height
        val len = 18f + (i % 3) * 8f
        drawLine(
            color = accent.copy(alpha = 0.24f),
            start = Offset(x, y),
            end = Offset(x - 3f, y + len),
            strokeWidth = 1.6f,
            cap = StrokeCap.Round,
        )
    }
    // Warm distant lantern orbs
    val lanterns = listOf(0.24f to 0.62f, 0.54f to 0.56f, 0.78f to 0.66f)
    lanterns.forEachIndexed { idx, (fx, fy) ->
        val pulse = 0.8f + 0.2f * sin(phase * 2f * PI + idx * 1.8).toFloat()
        val center = Offset(size.width * fx, size.height * fy)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.42f * pulse), Color.Transparent),
                center = center,
                radius = size.minDimension * 0.24f,
            ),
            radius = size.minDimension * 0.24f,
            center = center,
        )
    }
}

private fun DrawScope.drawLayeredHorizons(mid: Color, accent: Color, phase: Float) {
    drawDriftingStars(accent, phase * 0.4f)
    for (layer in 0 until 3) {
        val shift = sin(phase * 2f * PI + layer * 0.9).toFloat() * 14f
        val baseY = size.height * (0.58f + layer * 0.11f)
        val path = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, baseY)
            cubicTo(
                size.width * 0.28f + shift,
                baseY - size.height * (0.09f - layer * 0.02f),
                size.width * 0.66f - shift,
                baseY + size.height * 0.06f,
                size.width,
                baseY - size.height * 0.03f,
            )
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path = path, color = if (layer == 2) Color.Black.copy(alpha = 0.38f) else mid.copy(alpha = 0.55f + layer * 0.12f))
    }
}

private fun DrawScope.drawAuroraRibbons(accent: Color, phase: Float) {
    drawDriftingStars(accent, phase * 0.35f)
    for (ribbon in 0 until 3) {
        val yBase = size.height * (0.30f + ribbon * 0.14f)
        val path = Path().apply {
            moveTo(0f, yBase)
            cubicTo(
                size.width * 0.30f,
                yBase - 36f * sin(phase * 2f * PI + ribbon).toFloat(),
                size.width * 0.70f,
                yBase + 36f * cos(phase * 2f * PI + ribbon).toFloat(),
                size.width,
                yBase - 12f,
            )
        }
        drawPath(
            path = path,
            color = accent.copy(alpha = 0.18f + ribbon * 0.05f),
            style = Stroke(width = 28f - ribbon * 6f, cap = StrokeCap.Round),
        )
    }
}
