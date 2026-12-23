package com.example.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

internal fun isValidEmailAddress(email: String): Boolean {
    return EMAIL_REGEX.matches(email.trim())
}

internal fun mapFirebaseAuthError(error: Throwable, isSignUp: Boolean = false): String {
    return when (error) {
        is FirebaseAuthWeakPasswordException ->
            "Password must be at least 6 characters."
        is FirebaseAuthUserCollisionException ->
            "An account already exists for that email. Sign in, or use \"Forgot / Set Password\" if you previously signed in with Google."
        is FirebaseAuthInvalidUserException ->
            "No account found for that email address. Try Create Account or verify your email."
        is FirebaseAuthInvalidCredentialsException ->
            if (isSignUp) {
                "Please enter a valid email address and a password of at least 6 characters."
            } else {
                "Incorrect email or password. If you previously signed in with Google, use \"Forgot / Set Password\" to set a password."
            }
        is FirebaseNetworkException ->
            "Network error while contacting Firebase. Check your internet connection and try again."
        else -> error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Authentication failed. Please try again."
    }
}

suspend fun signInWithEmailPassword(
    email: String,
    password: String
): Result<FirebaseUser> {
    val trimmedEmail = email.trim()
    if (!isValidEmailAddress(trimmedEmail)) {
        return Result.failure(IllegalArgumentException("Please enter a valid email address."))
    }
    if (password.length < 6) {
        return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
    }
    return try {
        val result = Firebase.auth.signInWithEmailAndPassword(trimmedEmail, password).await()
        val user = result.user
        if (user != null) {
            Result.success(user)
        } else {
            Result.failure(IllegalStateException("Sign-in succeeded but no user profile was returned."))
        }
    } catch (t: Throwable) {
        Log.w("Auth", "Email sign-in failed: ${t.javaClass.simpleName}")
        Result.failure(IllegalStateException(mapFirebaseAuthError(t, isSignUp = false), t))
    }
}

suspend fun createAccountWithEmailPassword(
    email: String,
    password: String
): Result<FirebaseUser> {
    val trimmedEmail = email.trim()
    if (!isValidEmailAddress(trimmedEmail)) {
        return Result.failure(IllegalArgumentException("Please enter a valid email address."))
    }
    if (password.length < 6) {
        return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
    }
    return try {
        val result = Firebase.auth.createUserWithEmailAndPassword(trimmedEmail, password).await()
        val user = result.user
        if (user != null) {
            Result.success(user)
        } else {
            Result.failure(IllegalStateException("Account creation succeeded but no user profile was returned."))
        }
    } catch (t: Throwable) {
        Log.w("Auth", "Email account creation failed: ${t.javaClass.simpleName}")
        Result.failure(IllegalStateException(mapFirebaseAuthError(t, isSignUp = true), t))
    }
}

suspend fun sendFirebasePasswordResetEmail(email: String): Result<Unit> {
    val trimmedEmail = email.trim()
    if (!isValidEmailAddress(trimmedEmail)) {
        return Result.failure(IllegalArgumentException("Please enter a valid email address first."))
    }
    return try {
        Firebase.auth.sendPasswordResetEmail(trimmedEmail).await()
        Result.success(Unit)
    } catch (t: Throwable) {
        Log.w("Auth", "Password reset email failed: ${t.javaClass.simpleName}")
        Result.failure(IllegalStateException(mapFirebaseAuthError(t, isSignUp = false), t))
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    if (!PlayServicesAvailability.isAvailable(context) || credentialManager == null) {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Throwable) {
            onUnauthenticated()
        }
    }
}

@Composable
fun GoogleSignInButton(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier,
    secondaryStyle: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    var isLoading by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.03f else 1f,
        animationSpec = spring(stiffness = 520f),
        label = "googleSignInFocusScale"
    )
    val colors = MaterialTheme.colorScheme

    Button(
        onClick = {
            if (credentialManager == null) {
                onAuthError("Google Sign-In is not available on this device.")
                return@Button
            }
            isLoading = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    isLoading = false
                    onAuthError(msg)
                },
                scope = scope,
                onAuthCancelled = { isLoading = false }
            )
        },
        enabled = !isLoading,
        shape = RoundedCornerShape(12.dp),
        border = when {
            isFocused -> BorderStroke(2.5.dp, Color.White)
            secondaryStyle -> BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
            else -> null
        },
        colors = ButtonDefaults.buttonColors(
            containerColor = when {
                isFocused -> Color.White
                secondaryStyle -> colors.surfaceVariant
                else -> colors.primary
            },
            contentColor = when {
                isFocused -> colors.background
                secondaryStyle -> Color.White
                else -> colors.background
            }
        ),
        modifier = modifier
            .height(48.dp)
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .testTag("google_sign_in_button")
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = if (isFocused || !secondaryStyle) colors.background else colors.primary,
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = Icons.Default.AccountCircle,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.continue_with_google),
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    if (!PlayServicesAvailability.isAvailable(context)) {
        onAuthError("Google Play Services is not available on this device. Please sign in with Email & Password.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val activity = context as? Activity
    if (activity == null) {
        onAuthError("Activity context required for Google Sign-In")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (t: Throwable) {
            Log.e("Auth", "Google Sign-In failed", t)
            onAuthError(t.localizedMessage ?: "Sign in failed")
        }
    }
}

fun signOut(
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (t: Throwable) {
                Log.w("Auth", "Failed to clear credential state: ${t.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}
