package io.github.wizard302.chesswise

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.IntentCompat
import io.github.wizard302.chesswise.core.ui.theme.ChesswiseTheme
import io.github.wizard302.chesswise.ui.ChesswiseApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The app is dark-only until the theme setting exists, so system bar icons stay light.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // After a configuration change the intent has already been dealt with.
        if (savedInstanceState == null) receive(intent)
        setContent {
            ChesswiseTheme {
                ChesswiseApp()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    /** A PGN file opened with the app, or a game or position shared with it. */
    private fun receive(intent: Intent) {
        val incoming = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { Incoming.Document(it.toString()) }
            Intent.ACTION_SEND ->
                intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }?.let { Incoming.Text(it) }
                    ?: IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                        ?.let { Incoming.Document(it.toString()) }
            else -> null
        } ?: return
        (application as ChesswiseApplication).container.incoming.value = incoming
    }
}
