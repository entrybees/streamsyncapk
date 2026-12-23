package com.example

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.PlayServicesAvailability
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.configureAppCheck
import com.example.auth.signOut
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

private const val PREFS_NAME = "streamsync_prefs"
private const val KEY_SKIP_SIGN_IN = "skip_sign_in"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashDiagnosticsStore.installOnce(applicationContext)
        configureAppCheck(this, intent)
        val isTvDevice = detectIsTvDevice(this)
        val kaiSettingsStore = KaiSettingsStore(applicationContext)
        enableEdgeToEdge()
        setContent {
            val kaiSettings by kaiSettingsStore.settings.collectAsStateWithLifecycle()
            CompositionLocalProvider(
                LocalIsTv provides isTvDevice,
                LocalKaiSettings provides kaiSettings
            ) {
                StreamSyncTheme(kaiSettings = kaiSettings) {
                    StreamSyncRoot(kaiSettingsStore = kaiSettingsStore)
                }
            }
        }
    }
}

@Composable
fun StreamSyncRoot(kaiSettingsStore: KaiSettingsStore) {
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
                    onSignOut = {
                        isLocalMode = false
                        prefs.edit().putBoolean(KEY_SKIP_SIGN_IN, false).apply()
                    }
                )
            }
        }
        else -> {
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
        }
    }
}
