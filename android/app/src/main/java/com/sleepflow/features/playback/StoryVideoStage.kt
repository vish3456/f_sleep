package com.sleepflow.features.playback

import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.network.NetworkConfig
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

private fun resolvePlaybackUrl(video: StoryVideo): String? {
    val streamPath = video.streamUrl?.trim()?.takeIf { it.isNotEmpty() }
    if (streamPath != null) {
        if (streamPath.startsWith("http://") || streamPath.startsWith("https://")) {
            return streamPath
        }
        val origin = NetworkConfig.apiBaseUrl.substringBefore("/api/v1").trimEnd('/')
        return "$origin$streamPath"
    }
    return video.videoUrl?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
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
    sceneImages: Map<Int, ByteArray> = emptyMap(),
    onSelectScene: (Int) -> Unit = {},
    authAccessToken: String? = null,
) {
    val safeScenes = video.scenes.ifEmpty {
        listOf(
            StoryVideoScene(
                chunkIndex = 0,
                sceneTitle = video.title,
                caption = video.title,
                visualPrompt = "",
                atmosphere = "starfield",
                palette = listOf("#0C1230", "#1E2A5E", "#C4BCFF"),
            ),
        )
    }
    val activeScene = remember(safeScenes, currentChunkIndex) {
        safeScenes.firstOrNull { it.chunkIndex == currentChunkIndex }
            ?: safeScenes[currentChunkIndex.coerceIn(0, safeScenes.lastIndex)]
    }
    val activeImageBytes = sceneImages[activeScene.chunkIndex]
    val playableMp4Url = remember(video.streamUrl, video.videoUrl) { resolvePlaybackUrl(video) }
    val usesAuthProxy = !video.streamUrl.isNullOrBlank()

    val cycleMs = when (stage) {
        SessionStage.BEGINNING -> 10000
        SessionStage.MIDDLE -> 12500
        SessionStage.WIND_DOWN -> 16000
        SessionStage.FINAL -> 20000
    }
    val infinite = rememberInfiniteTransition(label = "storyCinemaMotion")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isPlaying) cycleMs else cycleMs * 2,
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "storyCinemaPhase",
    )

    val modeLabel = when {
        playableMp4Url != null -> "AI Video"
        activeImageBytes != null -> "AI Illustrated"
        else -> "Story Cinema"
    }

    val shape = if (isFullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .then(
                if (isFullscreen) Modifier.fillMaxSize()
                else Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
            .clip(shape)
            .background(Color(0xFF0B1028)),
    ) {
        when {
            playableMp4Url != null -> {
                CloudVideoLoopSurface(
                    videoUrl = playableMp4Url,
                    authAccessToken = if (usesAuthProxy) authAccessToken else null,
                    isPlaying = isPlaying,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            else -> {
                Crossfade(
                    targetState = activeScene.chunkIndex,
                    animationSpec = tween(durationMillis = 900),
                    label = "sceneCrossfade",
                ) { targetIdx ->
                    val scene = safeScenes.firstOrNull { it.chunkIndex == targetIdx } ?: activeScene
                    val imgBytes = sceneImages[targetIdx]
                    val bitmap = remember(imgBytes) {
                        imgBytes?.let { bytes ->
                            runCatching {
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                            }.getOrNull()
                        }
                    }

                    if (bitmap != null) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            // Ken Burns cinematic zoom + gentle pan drift
                            val zoom = 1.03f + 0.12f * ((sin(phase * 2f * PI).toFloat() + 1f) / 2f)
                            val panX = sin(phase * 2f * PI + targetIdx).toFloat() * 24f
                            val panY = cos(phase * 2f * PI + targetIdx * 0.7f).toFloat() * 12f
                            Image(
                                bitmap = bitmap,
                                contentDescription = scene.sceneTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = zoom
                                        scaleY = zoom
                                        translationX = panX
                                        translationY = panY
                                    },
                            )
                            // Subtle drifting sparkle / rain overlay over the painted artwork
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val accent = parseHexColor(scene.palette.getOrNull(2), Color(0xFFD8D0FF))
                                if (scene.atmosphere == "lantern_rain") {
                                    drawRainOverlay(accent, phase, count = 24)
                                } else {
                                    drawSparkleParticles(accent, phase, count = 18)
                                }
                            }
                        }
                    } else {
                        VividStorybookCanvas(
                            scene = scene,
                            phase = phase,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // Light edge gradients only (keeps center artwork vivid and bright enough to see clearly).
        val fadeDim = if (isFadingOut) 0.55f else 0f
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xFF060918).copy(alpha = 0.55f + fadeDim * 0.35f),
                        0.25f to Color.Transparent,
                        0.68f to Color.Black.copy(alpha = fadeDim * 0.45f),
                        1.0f to Color(0xFF060918).copy(alpha = 0.78f + fadeDim * 0.2f),
                    ),
                ),
        )

        // Top HUD: Scene number, title, mode badge, and Fullscreen toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(horizontal = SleepFlowSpacing.sm, vertical = SleepFlowSpacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$modeLabel · Scene ${currentChunkIndex + 1}/${safeScenes.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFC4BCFF),
                    maxLines = 1,
                )
                Text(
                    text = activeScene.sceneTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFF7F4FF),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onToggleFullscreen) {
                Text(
                    text = if (isFullscreen) "Exit" else "Full screen",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFE4DFFF),
                )
            }
        }

        // Bottom HUD: Caption + animated progress strip + tappable scene dots
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(horizontal = SleepFlowSpacing.md, vertical = SleepFlowSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = activeScene.caption,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFF6F4FF),
                maxLines = if (isFullscreen) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            // Subtle progress bar pulsing smoothly across the active chapter
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
            ) {
                val frac = ((currentChunkIndex.toFloat() + phase * 0.99f) / safeScenes.size.toFloat())
                    .coerceIn(0.04f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth(frac)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF8B7CFF), Color(0xFFDCD6FF)),
                            ),
                        ),
                )
            }
            if (safeScenes.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    safeScenes.forEachIndexed { idx, scene ->
                        val active = idx == currentChunkIndex
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(if (active) 22.dp else 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) Color(0xFFE4DFFF)
                                    else Color.White.copy(alpha = 0.38f),
                                )
                                .clickable { onSelectScene(scene.chunkIndex) },
                        )
                    }
                }
            }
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
    sceneImages: Map<Int, ByteArray> = emptyMap(),
    onSelectScene: (Int) -> Unit = {},
    authAccessToken: String? = null,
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
                sceneImages = sceneImages,
                onSelectScene = onSelectScene,
                authAccessToken = authAccessToken,
                modifier = Modifier.fillMaxSize(),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(horizontal = SleepFlowSpacing.lg, vertical = 72.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onPreviousChunk, enabled = currentChunkIndex > 0) {
                    Text("Prev", color = Color(0xFFC4BCFF))
                }
                TextButton(onClick = onTogglePlayPause) {
                    Text(if (isPlaying) "Pause" else "Play", color = Color.White)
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
            .background(
                Brush.verticalGradient(listOf(Color(0xFF101738), Color(0xFF1C1642))),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(SleepFlowSpacing.xs))
            Text(
                text = "Preparing story visuals...",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFE4DFFF),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun CloudVideoLoopSurface(
    videoUrl: String,
    authAccessToken: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember(context, videoUrl, authAccessToken) {
        val dataSourceFactory = DefaultHttpDataSource.Factory().apply {
            if (!authAccessToken.isNullOrBlank()) {
                setDefaultRequestProperties(mapOf("Authorization" to "Bearer $authAccessToken"))
            }
        }
        val mediaSource = ProgressiveMediaSource.Factory(dataSourceFactory)
            .createMediaSource(MediaItem.fromUri(videoUrl))
        ExoPlayer.Builder(context).build().apply {
            setMediaSource(mediaSource)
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
private fun VividStorybookCanvas(
    scene: StoryVideoScene,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    val skyTarget = parseHexColor(scene.palette.getOrNull(0), Color(0xFF0E1535))
    val midTarget = parseHexColor(scene.palette.getOrNull(1), Color(0xFF282064))
    val accentTarget = parseHexColor(scene.palette.getOrNull(2), Color(0xFFC4BCFF))

    val skyColor by animateColorAsState(skyTarget, tween(1600), label = "sky")
    val midColor by animateColorAsState(midTarget, tween(1600), label = "mid")
    val accentColor by animateColorAsState(accentTarget, tween(1600), label = "accent")

    Canvas(modifier = modifier) {
        // Rich visible nocturnal gradient sky
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to skyColor,
                0.55f to midColor,
                1.0f to Color(0xFF090D22),
            ),
        )

        val breath = 0.85f + 0.15f * sin(phase * 2f * PI).toFloat()
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentColor.copy(alpha = 0.48f * breath), Color.Transparent),
                center = Offset(size.width * 0.56f, size.height * 0.36f),
                radius = size.maxDimension * 0.52f,
            ),
            radius = size.maxDimension * 0.52f,
            center = Offset(size.width * 0.56f, size.height * 0.36f),
        )

        when (scene.atmosphere) {
            "ocean_drift" -> drawVividOcean(accentColor, midColor, phase)
            "lantern_rain" -> drawVividLanternRain(accentColor, phase)
            "forest_mist", "desert_dusk" -> drawVividMountainsAndFireflies(midColor, accentColor, phase)
            "aurora_veil" -> drawVividAurora(accentColor, phase)
            "temple_moon" -> drawVividTempleMoon(accentColor, phase)
            else -> drawVividCosmos(accentColor, phase)
        }
    }
}

private fun DrawScope.drawSparkleParticles(accent: Color, phase: Float, count: Int) {
    for (i in 0 until count) {
        val bx = ((i * 67 + 11) % 100) / 100f * size.width
        val by = ((i * 37 + 7) % 85) / 100f * size.height
        val dx = (bx + phase * size.width * (0.05f + (i % 3) * 0.02f)) % size.width
        val dy = by + sin(phase * 2f * PI + i).toFloat() * 10f
        val twinkle = 0.35f + 0.65f * ((sin(phase * 2f * PI * 2 + i * 1.4) + 1.0) / 2.0).toFloat()
        drawCircle(
            color = accent.copy(alpha = twinkle * 0.85f),
            radius = 1.8f + (i % 4) * 1.1f,
            center = Offset(dx, dy),
        )
    }
}

private fun DrawScope.drawRainOverlay(accent: Color, phase: Float, count: Int) {
    for (i in 0 until count) {
        val x = ((i * 47 + 5) % 100) / 100f * size.width
        val y = (((i * 31) / 100f) + phase * (1.8f + (i % 3) * 0.45f)) % 1.15f * size.height
        drawLine(
            color = accent.copy(alpha = 0.50f),
            start = Offset(x, y),
            end = Offset(x - 10f, y + 28f),
            strokeWidth = 2.2f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawVividCosmos(accent: Color, phase: Float) {
    drawSparkleParticles(Color(0xFFF3EEFF), phase, count = 34)

    // Drifting glowing crescent moon
    val mx = size.width * (0.70f + 0.03f * sin(phase * 2f * PI).toFloat())
    val my = size.height * 0.30f
    val mr = size.minDimension * 0.16f
    drawCircle(
        brush = Brush.radialGradient(
            listOf(accent.copy(alpha = 0.55f), Color.Transparent),
            center = Offset(mx, my),
            radius = mr * 2.4f,
        ),
        radius = mr * 2.4f,
        center = Offset(mx, my),
    )
    drawCircle(color = Color(0xFFF3EEFF), radius = mr, center = Offset(mx, my))
    drawCircle(color = Color(0xFF1A1948), radius = mr * 0.82f, center = Offset(mx + mr * 0.36f, my - mr * 0.16f))

    // Distant ringed planet gliding gently on the left
    val px = size.width * (0.25f + 0.05f * cos(phase * 2f * PI).toFloat())
    val py = size.height * (0.48f + 0.03f * sin(phase * 2f * PI).toFloat())
    val pr = size.minDimension * 0.13f
    drawCircle(
        brush = Brush.radialGradient(listOf(accent, Color(0xFF473A9C))),
        radius = pr,
        center = Offset(px, py),
    )
    drawOval(
        color = Color(0xFFE6E0FF).copy(alpha = 0.7f),
        topLeft = Offset(px - pr * 1.65f, py - pr * 0.25f),
        size = Size(pr * 3.3f, pr * 0.5f),
        style = Stroke(width = 4f),
    )

    // Animated shooting star gliding smoothly across the sky
    val shootT = (phase * 1.5f) % 1f
    if (shootT < 0.45f) {
        val sx = size.width * (0.1f + shootT * 1.8f)
        val sy = size.height * (0.12f + shootT * 0.65f)
        drawLine(
            brush = Brush.linearGradient(
                listOf(Color.Transparent, Color(0xFFFFFFFF).copy(alpha = 0.9f)),
                start = Offset(sx - 68f, sy - 24f),
                end = Offset(sx, sy),
            ),
            start = Offset(sx - 68f, sy - 24f),
            end = Offset(sx, sy),
            strokeWidth = 3f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawVividOcean(accent: Color, mid: Color, phase: Float) {
    drawSparkleParticles(Color(0xFFEAF4FF), phase * 0.6f, count = 20)
    // Bright full moon & shimmer column
    val mx = size.width * 0.5f
    val my = size.height * 0.27f
    val mr = size.minDimension * 0.15f
    drawCircle(color = Color(0xFFF0F6FF), radius = mr, center = Offset(mx, my))
    for (r in 0 until 6) {
        val ry = size.height * (0.56f + r * 0.065f)
        val rw = size.width * (0.12f + r * 0.045f + 0.03f * sin(phase * 2f * PI + r).toFloat())
        drawLine(
            color = Color(0xFFDFF0FF).copy(alpha = 0.45f - r * 0.05f),
            start = Offset(mx - rw, ry),
            end = Offset(mx + rw, ry),
            strokeWidth = 4f,
            cap = StrokeCap.Round,
        )
    }
    // Layered rolling moonlit waves
    for (wave in 0 until 4) {
        val baseY = size.height * (0.54f + wave * 0.10f)
        val amp = size.height * (0.045f + wave * 0.01f)
        val path = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, baseY)
            var x = 0f
            while (x <= size.width + 20f) {
                val a = (x / size.width) * 2f * PI + phase * 2f * PI * (if (wave % 2 == 0) 1f else -1f) + wave
                lineTo(x, baseY + sin(a).toFloat() * amp)
                x += 20f
            }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(
            path = path,
            color = if (wave == 3) Color(0xFF0A1B2E) else accent.copy(alpha = 0.22f + wave * 0.12f).compositeOn(mid),
        )
    }
}

private fun Color.compositeOn(bg: Color): Color = Color(
    red = red * alpha + bg.red * (1f - alpha),
    green = green * alpha + bg.green * (1f - alpha),
    blue = blue * alpha + bg.blue * (1f - alpha),
    alpha = 1f,
)

private fun DrawScope.drawVividLanternRain(accent: Color, phase: Float) {
    drawRainOverlay(Color(0xFFCDE0FF), phase, count = 32)
    val lanterns = listOf(0.22f to 0.56f, 0.50f to 0.46f, 0.78f to 0.58f)
    lanterns.forEachIndexed { idx, (fx, fy) ->
        val floatY = sin(phase * 2f * PI + idx * 1.9).toFloat() * 14f
        val center = Offset(size.width * fx, size.height * fy + floatY)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFFFD89B).copy(alpha = 0.75f), accent.copy(alpha = 0.25f), Color.Transparent),
                center = center,
                radius = size.minDimension * 0.30f,
            ),
            radius = size.minDimension * 0.30f,
            center = center,
        )
        drawCircle(color = Color(0xFFFFECC4), radius = 14f, center = center)
    }
}

private fun DrawScope.drawVividMountainsAndFireflies(mid: Color, accent: Color, phase: Float) {
    drawSparkleParticles(Color(0xFFE7F6F2), phase * 0.45f, count = 16)
    for (layer in 0 until 3) {
        val drift = sin(phase * 2f * PI + layer).toFloat() * 22f
        val baseY = size.height * (0.50f + layer * 0.13f)
        val path = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, baseY)
            cubicTo(
                size.width * 0.25f + drift,
                baseY - size.height * 0.15f,
                size.width * 0.65f - drift,
                baseY + size.height * 0.08f,
                size.width,
                baseY - size.height * 0.05f,
            )
            lineTo(size.width, size.height)
            close()
        }
        val shade = when (layer) {
            0 -> accent.copy(alpha = 0.28f).compositeOn(mid)
            1 -> mid
            else -> Color(0xFF0A1416)
        }
        drawPath(path = path, color = shade)
    }
    // Warm glowing fireflies gently bobbing across the valley
    for (i in 0 until 12) {
        val fx = ((i * 53 + phase * 18f) % 100f) / 100f * size.width
        val fy = size.height * (0.45f + (i % 5) * 0.08f) + sin(phase * 4f * PI + i * 1.3).toFloat() * 16f
        val glow = 0.45f + 0.55f * ((sin(phase * 4f * PI + i) + 1.0) / 2.0).toFloat()
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFFFE59D).copy(alpha = glow), Color.Transparent),
                center = Offset(fx, fy),
                radius = 18f,
            ),
            radius = 18f,
            center = Offset(fx, fy),
        )
    }
}

private fun DrawScope.drawVividAurora(accent: Color, phase: Float) {
    drawSparkleParticles(Color.White, phase * 0.5f, count = 24)
    val colors = listOf(Color(0xFF6EF2E0), accent, Color(0xFFB39DFF))
    for (ribbon in 0 until 3) {
        val yBase = size.height * (0.28f + ribbon * 0.14f)
        val path = Path().apply {
            moveTo(0f, yBase)
            cubicTo(
                size.width * 0.32f,
                yBase - 58f * sin(phase * 2f * PI + ribbon * 1.2).toFloat(),
                size.width * 0.68f,
                yBase + 58f * cos(phase * 2f * PI + ribbon * 1.2).toFloat(),
                size.width,
                yBase - 16f * sin(phase * 2f * PI + ribbon).toFloat(),
            )
        }
        drawPath(
            path = path,
            color = colors[ribbon].copy(alpha = 0.44f),
            style = Stroke(width = 46f - ribbon * 8f, cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawVividTempleMoon(accent: Color, phase: Float) {
    drawVividCosmos(accent, phase)
    // Peaceful layered moonlight silhouettes along bottom
    val baseY = size.height * 0.72f
    drawRect(color = Color(0xFF0A0B1D), topLeft = Offset(0f, baseY), size = Size(size.width, size.height - baseY))
    for (i in 0 until 3) {
        val ax = size.width * (0.22f + i * 0.28f)
        drawCircle(
            color = accent.copy(alpha = 0.20f),
            radius = 28f,
            center = Offset(ax, baseY + 12f),
        )
    }
}
