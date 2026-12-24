package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.PlayServicesAvailability
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.configureAppCheck
import com.example.auth.signOut
import com.example.data.remote.StremioDeepLinkParser
import com.example.data.settings.KaiSettingsStore
import com.example.data.settings.LocalKaiSettings
import com.example.diagnostics.CrashDiagnosticsStore
import com.example.ui.components.LocalIsTv
import com.example.ui.components.detectIsTvDevice
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.MainAppShell
import com.example.ui.theme.StreamSyncTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val PREFS_NAME = "streamsync_prefs"
private const val KEY_SKIP_SIGN_IN = "skip_sign_in"

class MainActivity : ComponentActivity() {
    private val _pendingAddonUrl = MutableStateFlow<String?>(null)
    private val pendingAddonUrl = _pendingAddonUrl.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashDiagnosticsStore.installOnce(applicationContext)
        configureAppCheck(this, intent)
        captureStremioDeepLink(intent)
        val isTvDevice = detectIsTvDevice(this)
        val kaiSettingsStore = KaiSettingsStore(applicationContext)
        enableEdgeToEdge()
        setContent {
            val kaiSettings by kaiSettingsStore.settings.collectAsStateWithLifecycle()
            val pendingDeepLink by pendingAddonUrl.collectAsStateWithLifecycle()
            CompositionLocalProvider(
                LocalIsTv provides isTvDevice,
                LocalKaiSettings provides kaiSettings
            ) {
                StreamSyncTheme(kaiSettings = kaiSettings) {
                    StreamSyncRoot(
                        kaiSettingsStore = kaiSettingsStore,
                        pendingAddonUrl = pendingDeepLink,
                        onConsumePendingAddonUrl = { _pendingAddonUrl.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureStremioDeepLink(intent)
    }

    private fun captureStremioDeepLink(intent: Intent?) {
        val extracted = StremioDeepLinkParser.extractAddonManifestUrl(intent?.dataString)
        if (!extracted.isNullOrBlank()) {
            _pendingAddonUrl.value = extracted
        }
    }
}

@Composable
fun StreamSyncRoot(
    kaiSettingsStore: KaiSettingsStore,
    pendingAddonUrl: String? = null,
    onConsumePendingAddonUrl: () -> Unit = {}
) {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasPlayServices = remember(context) { PlayServicesAvailability.isAvailable(context) }
    val credentialManager = remember(context, hasPlayServices) {
        if (hasPlayServices) {
            runCatching { CredentialManager.create(context) }.getOrNull()
        } else {
            null
        }
    }
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    var isLocalMode by remember {
        mutableStateOf(prefs.getBoolean(KEY_SKIP_SIGN_IN, false))
    }

    LaunchedEffect(currentUser) {
        if (currentUser != null && isLocalMode) {
            isLocalMode = false
            prefs.edit().putBoolean(KEY_SKIP_SIGN_IN, false).apply()
        }
    }

    LaunchedEffect(hasPlayServices) {
        if (hasPlayServices && credentialManager != null && auth.currentUser == null && !isLocalMode) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isLocalMode = false
                    prefs.edit().putBoolean(KEY_SKIP_SIGN_IN, false).apply()
                },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    when {
        user != null -> {
            key(user.uid) {
                MainAppShell(
                    currentUserId = user.uid,
                    userDisplayName = user.displayName.orEmpty(),
                    userEmail = user.email.orEmpty(),
                    kaiSettingsStore = kaiSettingsStore,
                    isLocalMode = false,
                    pendingAddonUrl = pendingAddonUrl,
                    onConsumePendingAddonUrl = onConsumePendingAddonUrl,
                    onSignOut = {
                        isLocalMode = false
                        prefs.edit().putBoolean(KEY_SKIP_SIGN_IN, false).apply()
                        signOut(credentialManager = credentialManager, scope = scope)
                    }
                )
            }
        }
        isLocalMode -> {
            key("local_device") {
                MainAppShell(
                    currentUserId = "local_device",
                    userDisplayName = "Local Household",
                    userEmail = "",
                    kaiSettingsStore = kaiSettingsStore,
                    isLocalMode = true,
                    pendingAddonUrl = pendingAddonUrl,
                    onConsumePendingAddonUrl = onConsumePendingAddonUrl,
                    onSignOut = {
                        isLocalMode = false
                        prefs.edit().putBoolean(KEY_SKIP_SIGN_IN, false).apply()
                    }
                )
            }
        }
        else -> {
            Box(modifier = Modifier.fillMaxSize()) {
                AuthScreen(
                    onAuthSuccess = {
                        isLocalMode = false
                        prefs.edit().putBoolean(KEY_SKIP_SIGN_IN, false).apply()
                    },
                    onSkipSignIn = {
                        isLocalMode = true
                        prefs.edit().putBoolean(KEY_SKIP_SIGN_IN, true).apply()
                    },
                    isGooglePlayServicesAvailable = hasPlayServices
                )
                if (!pendingAddonUrl.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .testTag("pending_deeplink_auth_notice")
                    ) {
                        Text(
                            text = stringResource(R.string.stremio_deeplink_pending_sign_in),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}
