package com.yugahashimoto.andcode

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.movn.mcode.v1.MCodeV1App
import com.yugahashimoto.andcode.core.locale.AppLanguage
import com.yugahashimoto.andcode.core.notification.RuntimeNotificationHelper
import com.yugahashimoto.andcode.ui.ChatDeepLink

/**
 * Single launcher activity. Always hosts the MCode v1.0 new UI; notification taps open the new
 * chat destination through [ChatDeepLink].
 */
class MainActivity : ComponentActivity() {
    private var chatDeepLink by mutableStateOf<ChatDeepLink?>(null)
    private var deepLinkToken = 0L

    private val app: AndCodeApplication
        get() = application as AndCodeApplication

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.applyTo(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Let Compose own system-bar and IME insets on API < 35 too (API 35+ enforces edge-to-edge).
        WindowCompat.setDecorFitsSystemWindows(window, false)
        handleDeepLink(intent)

        setContent {
            MCodeV1App(
                app = app,
                chatDeepLink = chatDeepLink,
                onChatDeepLinkConsumed = { chatDeepLink = null },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        intent ?: return
        val sessionId =
            intent.getStringExtra(RuntimeNotificationHelper.EXTRA_TARGET_SESSION_ID)
                ?.takeIf(String::isNotBlank) ?: return
        deepLinkToken += 1
        chatDeepLink =
            ChatDeepLink(
                sessionId = sessionId,
                runtimeId = intent.getStringExtra(RuntimeNotificationHelper.EXTRA_RUNTIME_ID),
                token = deepLinkToken,
                botId = intent.getStringExtra(RuntimeNotificationHelper.EXTRA_BOT_ID),
            )
        // Consume the extras at once so configuration changes do not reopen an old chat.
        intent.removeExtra(RuntimeNotificationHelper.EXTRA_TARGET_SESSION_ID)
        intent.removeExtra(RuntimeNotificationHelper.EXTRA_RUNTIME_ID)
        intent.removeExtra(RuntimeNotificationHelper.EXTRA_BOT_ID)
    }
}
