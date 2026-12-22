package com.sleepflow.features.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.sleepflow.core.design.components.MidnightBackground
import com.sleepflow.core.design.components.SleepFlowCard
import com.sleepflow.core.design.components.SleepFlowPrimaryButton
import com.sleepflow.core.design.components.SleepFlowSecondaryButton
import com.sleepflow.core.design.theme.SleepFlowSpacing

@Composable
fun WelcomeScreen(
    onGetStartedClick: () -> Unit,
    onSignInClick: () -> Unit,
) {
    MidnightBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = SleepFlowSpacing.lg, vertical = SleepFlowSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.height(SleepFlowSpacing.md))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = "✦", color = MaterialTheme.colorScheme.primary, fontSize = 32.sp)
                Spacer(Modifier.height(SleepFlowSpacing.md))
                Text(
                    text = "SleepFlow",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(SleepFlowSpacing.sm))
                Text(
                    text = "Your interests. Your stories. Your quiet time. Without the endless scrolling.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(SleepFlowSpacing.xl))
                SleepFlowCard {
                    Text(
                        text = "Built for calm & privacy",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(SleepFlowSpacing.xs))
                    Text(
                        text = "• No always-on microphone or wake-word listening.\n" +
                            "• Raw voice recordings are not stored by default.\n" +
                            "• Timers stop playback; they do not power off your phone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SleepFlowPrimaryButton(
                    text = "Get started",
                    onClick = onGetStartedClick,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(SleepFlowSpacing.sm))
                SleepFlowSecondaryButton(
                    text = "I already have an account",
                    onClick = onSignInClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
