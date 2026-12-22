package com.sleepflow.core.design.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.sleepflow.core.design.theme.DeepIndigo
import com.sleepflow.core.design.theme.Lavender
import com.sleepflow.core.design.theme.Midnight
import com.sleepflow.core.design.theme.MutedText
import com.sleepflow.core.design.theme.SleepFlowSpacing
import com.sleepflow.core.design.theme.SleepPurple
import com.sleepflow.core.design.theme.SoftWhite
import com.sleepflow.core.design.theme.SubtleBorder
import com.sleepflow.core.design.theme.SurfaceNavy
import com.sleepflow.core.design.theme.SurfaceRaised

private data class StarDot(val xFraction: Float, val yFraction: Float, val radiusPx: Float, val alpha: Float)

private val SubtleStars = listOf(
    StarDot(0.14f, 0.12f, 2.2f, 0.35f),
    StarDot(0.82f, 0.10f, 1.8f, 0.28f),
    StarDot(0.72f, 0.21f, 1.4f, 0.22f),
    StarDot(0.24f, 0.28f, 1.3f, 0.20f),
    StarDot(0.89f, 0.34f, 2.0f, 0.24f),
    StarDot(0.11f, 0.48f, 1.5f, 0.18f),
    StarDot(0.85f, 0.78f, 1.6f, 0.20f),
    StarDot(0.18f, 0.84f, 2.1f, 0.26f),
    StarDot(0.62f, 0.89f, 1.3f, 0.18f),
)

@Composable
fun MidnightBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepIndigo, Midnight, Midnight),
                ),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            SubtleStars.forEach { star ->
                drawCircle(
                    color = Lavender.copy(alpha = star.alpha),
                    radius = star.radiusPx,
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
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = SoftWhite,
            disabledContainerColor = SurfaceRaised,
            disabledContentColor = MutedText,
        ),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = SoftWhite,
                strokeWidth = 2.dp,
                modifier = Modifier.padding(2.dp),
            )
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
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
        border = BorderStroke(1.dp, SubtleBorder),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        colors = ButtonDefaults.outlinedButtonColors(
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
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = SurfaceNavy.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, SubtleBorder),
    ) {
        Column(
            modifier = Modifier.padding(SleepFlowSpacing.md),
            content = content,
        )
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
