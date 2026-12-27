package com.lifetrack.app

import android.content.Intent
import com.lifetrack.app.ui.Routes
import com.lifetrack.app.widget.TodayWidget
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifetrack.app.ui.AppNav
import com.lifetrack.app.ui.components.BigButton
import com.lifetrack.app.ui.components.LocalHideAmounts
import com.lifetrack.app.ui.theme.LifeTrackTheme
import com.lifetrack.app.ui.theme.Lt

/** The one and only window of the app. It shows the lock screen or the app itself. */
class MainActivity : FragmentActivity() {
    private var locked by mutableStateOf(true)
    private var leftAt = 0L

    /** A screen to open straight away: set by the widget's buttons and by notifications. */
    private var openRoute by mutableStateOf<String?>(null)

    private fun readRoute(intent: Intent?) {
        openRoute = when (intent?.action) {
            // Health Connect asks the app to explain why it reads steps.
            "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE", "android.intent.action.VIEW_PERMISSION_USAGE" -> Routes.HEALTH_INFO
            else -> intent?.getStringExtra(TodayWidget.EXTRA_ROUTE)
        } ?: openRoute
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readRoute(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = dark, navigationBarStyle = dark)
        val app = application as App
        if (savedInstanceState == null) readRoute(intent)
        setContent {
            LifeTrackTheme {
                val settings by app.store.settings.collectAsStateWithLifecycle()
                val s = settings
                Box(Modifier.fillMaxSize().background(Lt.Bg)) {
                    when {
                        s == null -> Unit                       // settings still loading
                        s.appLock && locked -> LockScreen(onUnlock = ::unlock)
                        else -> CompositionLocalProvider(
                            LocalHideAmounts provides (s.hideAmounts && !app.revealed)
                        ) { AppNav(openRoute) { openRoute = null } }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        leftAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        // Lock again after the app was in the background for more than a minute.
        if (leftAt != 0L && SystemClock.elapsedRealtime() - leftAt > 60_000) {
            locked = true
            (application as App).revealed = false
        }
    }

    /** Asks for fingerprint, or the phone's PIN / pattern. */
    private fun unlock() {
        val allowed = BIOMETRIC_WEAK or DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            locked = false   // the phone has no screen lock at all, so there is nothing to ask for
            return
        }
        val prompt = BiometricPrompt(
            this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    locked = false
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Life Track")
                .setAllowedAuthenticators(allowed)
                .build()
        )
    }
}

@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    LaunchedEffect(Unit) { onUnlock() }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Life Track", style = MaterialTheme.typography.displaySmall, color = Lt.Text)
        Text("Locked", style = MaterialTheme.typography.bodyLarge, color = Lt.Muted)
        BigButton("Unlock", onClick = onUnlock)
    }
}
