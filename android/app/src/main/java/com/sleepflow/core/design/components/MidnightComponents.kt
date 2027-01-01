package com.sleepflow.core.design.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sleepflow.core.design.theme.DeepIndigo
import com.sleepflow.core.design.theme.Lavender
import com.sleepflow.core.design.theme.Midnight
import com.sleepflow.core.design.theme.MutedText
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SleepPurple
import com.sleepflow.core.design.theme.SleepPurpleMuted
import com.sleepflow.core.design.theme.SoftWhite
import com.sleepflow.core.design.theme.SubtleBorder
import com.sleepflow.core.design.theme.SurfaceNavy
import com.sleepflow.core.design.theme.SurfaceRaised
import kotlin.math.PI
import kotlin.math.sin

private data class StarDot(
    val xFraction: Float,
    val yFraction: Float,
    val radiusPx: Float,
    val baseAlpha: Float,
    val phase: Float,
)

private val SubtleStars = listOf(
    StarDot(0.14f, 0.12f, 2.4f, 0.42f, 0.0f),
    StarDot(0.82f, 0.10f, 1.9f, 0.34f, 1.1f),
    StarDot(0.72f, 0.21f, 1.5f, 0.28f, 2.3f),
    StarDot(0.24f, 0.28f, 1.4f, 0.24f, 3.0f),
    StarDot(0.89f, 0.34f, 2.1f, 0.30f, 4.2f),
    StarDot(0.11f, 0.48f, 1.6f, 0.22f, 5.1f),
    StarDot(0.51f, 0.14f, 1.3f, 0.25f, 1.9f),
    StarDot(0.64f, 0.42f, 1.2f, 0.16f, 0.7f),
    StarDot(0.85f, 0.78f, 1.7f, 0.24f, 2.8f),
    StarDot(0.18f, 0.84f, 2.2f, 0.30f, 3.7f),
    StarDot(0.62f, 0.89f, 1.4f, 0.22f, 4.8f),
    StarDot(0.36f, 0.72f, 1.2f, 0.18f, 1.5f),
)

@Composable
fun MidnightBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "midnight_aura")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "aura_drift",
    )
    val twinkle by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7500),
            repeatMode = RepeatMode.Restart,
        ),
        label = "star_twinkle",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepIndigo, Midnight, Color(0xFF050711)),
                ),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Soft breathing nebula aura in upper sky
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SleepPurple.copy(alpha = 0.16f + drift * 0.06f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * (0.25f + drift * 0.18f), size.height * 0.16f),
                    radius = size.maxDimension * 0.46f,
                ),
                center = Offset(size.width * (0.25f + drift * 0.18f), size.height * 0.16f),
                radius = size.maxDimension * 0.46f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Lavender.copy(alpha = 0.08f + (1f - drift) * 0.05f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * (0.82f - drift * 0.12f), size.height * 0.72f),
                    radius = size.maxDimension * 0.38f,
                ),
                center = Offset(size.width * (0.82f - drift * 0.12f), size.height * 0.72f),
                radius = size.maxDimension * 0.38f,
            )

            SubtleStars.forEach { star ->
                val pulse = 0.65f + 0.35f * sin(twinkle + star.phase)
                drawCircle(
                    color = Lavender.copy(alpha = (star.baseAlpha * pulse).coerceIn(0.05f, 0.75f)),
                    radius = star.radiusPx * (0.85f + 0.2f * pulse),
                    center = Offset(
                        x = size.width * star.xFraction,
                        y = size.height * star.yFraction,
                    ),
                )
            }
        }
        content()
    }
}

@Composable
fun SleepFlowPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val active = enabled && !isLoading
    val gradient = if (active) {
        Brush.horizontalGradient(listOf(SleepPurple, SleepPurpleMuted))
    } else {
        Brush.horizontalGradient(listOf(SurfaceRaised, SurfaceRaised))
    }

    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = active,
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(gradient),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = SoftWhite,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = MutedText,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = SoftWhite,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Composable
fun SleepFlowSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, SubtleBorder.copy(alpha = 0.9f)),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = SurfaceNavy.copy(alpha = 0.45f),
            contentColor = Lavender,
        ),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SleepFlowCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            Lavender.copy(alpha = 0.22f),
            SubtleBorder.copy(alpha = 0.65f),
            SleepPurple.copy(alpha = 0.14f),
        ),
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = SurfaceNavy.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, borderBrush),
    ) {
        Column(
            modifier = Modifier.padding(SleepFlowSpacing.md),
            content = content,
        )
    }
}

@Composable
fun SleepFlowQuickTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    accentColor: Color = SleepPurple,
) {
    val haptic = LocalHapticFeedback.current
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            accentColor.copy(alpha = 0.34f),
            SubtleBorder.copy(alpha = 0.55f),
        ),
    )
    Surface(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        shape = MaterialTheme.shapes.large,
        color = SurfaceNavy.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, borderBrush),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SleepFlowSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SleepFlowSpacing.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = Lavender,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (!badge.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = accentColor.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = Lavender,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = SoftWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SleepFlowTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    isError: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        isError = isError,
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        shape = MaterialTheme.shapes.medium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = SleepPurple,
            unfocusedBorderColor = SubtleBorder,
            focusedLabelColor = Lavender,
            unfocusedLabelColor = MutedText,
            focusedTextColor = SoftWhite,
            unfocusedTextColor = SoftWhite,
            cursorColor = Lavender,
            focusedContainerColor = SurfaceNavy.copy(alpha = 0.7f),
            unfocusedContainerColor = SurfaceNavy.copy(alpha = 0.5f),
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun SleepFlowSelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        shape = MaterialTheme.shapes.medium,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = SurfaceNavy,
            labelColor = MutedText,
            selectedContainerColor = SleepPurple.copy(alpha = 0.28f),
            selectedLabelColor = SoftWhite,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = SubtleBorder,
            selectedBorderColor = SleepPurple,
        ),
        modifier = modifier,
    )
}

@Composable
fun SleepFlowTopBar(
    title: String,
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = SleepFlowSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBackClick != null) {
            TextButton(onClick = onBackClick) {
                Text("Back", color = Lavender)
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = SoftWhite,
            modifier = Modifier.padding(start = if (onBackClick != null) SleepFlowSpacing.xs else 0.dp),
        )
    }
}
