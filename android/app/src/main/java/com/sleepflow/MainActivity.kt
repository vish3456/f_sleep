package com.sleepflow

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.sleepflow.core.design.theme.SleepFlowTheme
import com.sleepflow.domain.model.IncomingSharePayload
import com.sleepflow.features.navigation.SleepFlowNavHost
import com.sleepflow.features.sharing.ShareIntentParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {
    private val pendingShare = MutableStateFlow<IncomingSharePayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        handleIncomingShare(intent)
        val container = (application as SleepFlowApplication).container
        setContent {
            SleepFlowTheme {
                SleepFlowNavHost(
                    container = container,
                    pendingShareFlow = pendingShare.asStateFlow(),
                    onShareConsumed = { pendingShare.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShare(intent)
    }

    private fun handleIncomingShare(intent: Intent?) {
        if (intent == null) return
        val payload = ShareIntentParser.parse(
            action = intent.action,
            mimeType = intent.type,
            extraText = intent.getStringExtra(Intent.EXTRA_TEXT),
            extraSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT),
        )
        if (payload != null) {
            pendingShare.value = payload
        }
    }
}
