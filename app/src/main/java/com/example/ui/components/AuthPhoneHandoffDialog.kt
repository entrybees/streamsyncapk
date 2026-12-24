package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.auth.AuthHandoffAction
import com.example.auth.AuthHandoffResult
import com.example.auth.AuthPhoneHandoffServer
import com.example.auth.AuthPhoneHandoffSession
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBackground
import com.example.ui.theme.SlateSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class LivePhoneQrState(
    val session: AuthPhoneHandoffSession?,
    val qrBitmap: ImageBitmap?,
    val serverError: String?,
    val statusText: String,
    val statusIsSuccess: Boolean,
    val refresh: () -> Unit
)

@Composable
private fun rememberLivePhoneQrState(
    onEmailSignIn: suspend (String, String) -> Result<Unit>,
    onEmailSignUp: suspend (String, String) -> Result<Unit>,
    onSendPasswordReset: suspend (String) -> Result<Unit>,
    onAuthSuccess: () -> Unit,
    onPasswordResetSent: (String) -> Unit
): LivePhoneQrState {
    val scope = rememberCoroutineScope()
    var restartGeneration by remember { mutableIntStateOf(0) }
    var session by remember { mutableStateOf<AuthPhoneHandoffSession?>(null) }
    var serverError by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf("Waiting for your phone...") }
    var statusIsSuccess by remember { mutableStateOf(false) }

    DisposableEffect(restartGeneration) {
        statusIsSuccess = false
        statusText = "Waiting for your phone..."
        serverError = null

        val server = AuthPhoneHandoffServer { submission ->
            withContext(Dispatchers.Main) {
                statusIsSuccess = false
                statusText = when (submission.action) {
                    AuthHandoffAction.SIGN_IN -> "Signing in ${submission.email}..."
                    AuthHandoffAction.CREATE_ACCOUNT -> "Creating account for ${submission.email}..."
                    AuthHandoffAction.RESET_PASSWORD -> "Sending password link to ${submission.email}..."
                }
            }

            when (submission.action) {
                AuthHandoffAction.SIGN_IN -> {
                    val res = onEmailSignIn(submission.email, submission.password)
                    if (res.isSuccess) {
                        withContext(Dispatchers.Main) {
                            statusIsSuccess = true
                            statusText = "Signed in! Loading your profiles..."
                            onAuthSuccess()
                        }
                        AuthHandoffResult(
                            ok = true,
                            message = "Signed in! Look at your TV.",
                            authCompleted = true
                        )
                    } else {
                        val msg = res.exceptionOrNull()?.message ?: "Sign-in failed."
                        withContext(Dispatchers.Main) {
                            statusIsSuccess = false
                            statusText = msg
                        }
                        AuthHandoffResult(ok = false, message = msg)
                    }
                }
                AuthHandoffAction.CREATE_ACCOUNT -> {
                    val res = onEmailSignUp(submission.email, submission.password)
                    if (res.isSuccess) {
                        withContext(Dispatchers.Main) {
                            statusIsSuccess = true
                            statusText = "Account created! Loading StreamSync..."
                            onAuthSuccess()
                        }
                        AuthHandoffResult(
                            ok = true,
                            message = "Account created and signed in! Look at your TV.",
                            authCompleted = true
                        )
                    } else {
                        val msg = res.exceptionOrNull()?.message ?: "Account creation failed."
                        withContext(Dispatchers.Main) {
                            statusIsSuccess = false
                            statusText = msg
                        }
                        AuthHandoffResult(ok = false, message = msg)
                    }
                }
                AuthHandoffAction.RESET_PASSWORD -> {
                    val res = onSendPasswordReset(submission.email)
                    if (res.isSuccess) {
                        withContext(Dispatchers.Main) {
                            statusIsSuccess = true
                            statusText =
                                "Password link sent to ${submission.email}! Check your inbox (and Spam/Junk folder), set your password, then use Sign In on your phone."
                            onPasswordResetSent(submission.email)
                        }
                        AuthHandoffResult(
                            ok = true,
                            message = "Password link sent to ${submission.email}! Check your inbox (and Spam/Junk folder) to set your password, then switch to the Sign In tab above.",
                            authCompleted = false
                        )
                    } else {
                        val msg = res.exceptionOrNull()?.message ?: "Could not send password link."
                        withContext(Dispatchers.Main) {
                            statusIsSuccess = false
                            statusText = msg
                        }
                        AuthHandoffResult(ok = false, message = msg)
                    }
                }
            }
        }

        server.start(scope)
            .onSuccess {
                session = it
                serverError = null
            }
            .onFailure { err ->
                session = null
                serverError = err.localizedMessage ?: "Unable to start local Wi-Fi sign-in page."
            }

        onDispose {
            server.stop()
        }
    }

    val qrBitmap = remember(session?.qrUrl) {
        session?.qrUrl?.let { generateQrImageBitmap(it, 512) }
    }

    return LivePhoneQrState(
        session = session,
        qrBitmap = qrBitmap,
        serverError = serverError,
        statusText = statusText,
        statusIsSuccess = statusIsSuccess,
        refresh = { restartGeneration++ }
    )
}

/**
 * Embedded, immediately active TV QR sign-in card displayed directly on the TV login screen
 * so Fire TV / Android TV users can scan right away without navigating through text inputs.
 */
@Composable
fun EmbeddedAuthPhoneQrCard(
    onEmailSignIn: suspend (String, String) -> Result<Unit>,
    onEmailSignUp: suspend (String, String) -> Result<Unit>,
    onSendPasswordReset: suspend (String) -> Result<Unit>,
    onAuthSuccess: () -> Unit,
    onPasswordResetSent: (String) -> Unit,
    modifier: Modifier = Modifier,
    qrBoxSize: Dp = 184.dp
) {
    val qrState = rememberLivePhoneQrState(
        onEmailSignIn = onEmailSignIn,
        onEmailSignUp = onEmailSignUp,
        onSendPasswordReset = onSendPasswordReset,
        onAuthSuccess = onAuthSuccess,
        onPasswordResetSent = onPasswordResetSent
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, CinemaCyan.copy(alpha = 0.45f)),
        modifier = modifier.testTag("auth_tv_qr_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.QrCode2,
                    contentDescription = null,
                    tint = CinemaCyan,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Scan with Phone Camera",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }

            if (qrState.serverError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = qrState.serverError,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                TvActionPill(
                    text = stringResource(R.string.auth_refresh_qr),
                    icon = Icons.Default.Refresh,
                    primary = true,
                    accentColor = CinemaCyan,
                    onClick = qrState.refresh,
                    modifier = Modifier.testTag("auth_refresh_qr_button")
                )
            } else if (qrState.session == null || qrState.qrBitmap == null) {
                Box(
                    modifier = Modifier
                        .size(qrBoxSize)
                        .clip(RoundedCornerShape(18.dp))
                        .background(SlateSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            color = CinemaCyan,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Preparing QR code...",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            } else {
                AuthQrCodeCard(
                    qrBitmap = qrState.qrBitmap,
                    displayUrl = qrState.session.displayUrl,
                    qrBoxSize = qrBoxSize
                )
            }

            AuthQrStatusBanner(
                statusText = qrState.statusText,
                statusIsSuccess = qrState.statusIsSuccess
            )

            Text(
                text = "Same home Wi-Fi required • Closes automatically after sign-in",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun AuthPhoneHandoffDialog(
    onEmailSignIn: suspend (String, String) -> Result<Unit>,
    onEmailSignUp: suspend (String, String) -> Result<Unit>,
    onSendPasswordReset: suspend (String) -> Result<Unit>,
    onAuthSuccess: () -> Unit,
    onPasswordResetSent: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val closeFocusRequester = remember { FocusRequester() }
    val qrState = rememberLivePhoneQrState(
        onEmailSignIn = onEmailSignIn,
        onEmailSignUp = onEmailSignUp,
        onSendPasswordReset = onSendPasswordReset,
        onAuthSuccess = onAuthSuccess,
        onPasswordResetSent = onPasswordResetSent
    )

    LaunchedEffect(Unit) {
        runCatching { closeFocusRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = ObsidianBackground,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, CinemaCyan.copy(alpha = 0.55f)),
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 780.dp)
                .fillMaxWidth()
                .testTag("auth_phone_handoff_dialog")
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val wideLayout = maxWidth >= 540.dp
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCode2,
                                contentDescription = null,
                                tint = CinemaCyan,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Text(
                                    text = "Sign In From Your Phone",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = "Private home Wi-Fi page • closes automatically after sign-in",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TvActionPill(
                            text = "Close",
                            icon = Icons.Default.Close,
                            onClick = onDismiss,
                            modifier = Modifier
                                .focusRequester(closeFocusRequester)
                                .testTag("auth_phone_handoff_close_button")
                        )
                    }

                    if (qrState.serverError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.30f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = qrState.serverError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else if (qrState.session == null || qrState.qrBitmap == null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(vertical = 20.dp)
                        ) {
                            CircularProgressIndicator(
                                color = CinemaCyan,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Starting private Wi-Fi sign-in session...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }
                    } else {
                        if (wideLayout) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AuthQrCodeCard(qrBitmap = qrState.qrBitmap, displayUrl = qrState.session.displayUrl)
                                AuthQrStepsColumn(
                                    statusText = qrState.statusText,
                                    statusIsSuccess = qrState.statusIsSuccess,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                AuthQrCodeCard(qrBitmap = qrState.qrBitmap, displayUrl = qrState.session.displayUrl)
                                AuthQrStepsColumn(
                                    statusText = qrState.statusText,
                                    statusIsSuccess = qrState.statusIsSuccess,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthQrCodeCard(
    qrBitmap: ImageBitmap,
    displayUrl: String,
    qrBoxSize: Dp = 216.dp
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(qrBoxSize)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White)
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = qrBitmap,
                contentDescription = "QR code to sign in to StreamSync from your phone",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(qrBoxSize - 24.dp)
            )
        }
        Surface(
            color = SlateSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Wifi,
                    contentDescription = null,
                    tint = CinemaCyan,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = displayUrl,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
private fun AuthQrStepsColumn(
    statusText: String,
    statusIsSuccess: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "How it works",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
        Text(
            text = "1. Make sure your phone is on the same home Wi-Fi network as this TV.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.88f)
        )
        Text(
            text = "2. Scan the QR code with your phone camera to open the private sign-in form.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.88f)
        )
        Text(
            text = "3. Sign In, Create Account, or tap Set / Reset (for existing Google users — check Spam/Junk for the email).",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.88f)
        )

        AuthQrStatusBanner(
            statusText = statusText,
            statusIsSuccess = statusIsSuccess
        )
    }
}

@Composable
private fun AuthQrStatusBanner(
    statusText: String,
    statusIsSuccess: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (statusIsSuccess) EmeraldSuccess.copy(alpha = 0.15f) else SlateSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            if (statusIsSuccess) EmeraldSuccess.copy(alpha = 0.5f) else CinemaCyan.copy(alpha = 0.3f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("auth_phone_handoff_status")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(
                imageVector = if (statusIsSuccess) Icons.Default.CheckCircle else Icons.Default.Wifi,
                contentDescription = null,
                tint = if (statusIsSuccess) EmeraldSuccess else CinemaCyan,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = if (statusIsSuccess) EmeraldSuccess else Color.White.copy(alpha = 0.9f)
            )
        }
    }
}
