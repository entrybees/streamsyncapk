package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.GoogleSignInButton
import com.example.auth.PlayServicesAvailability
import com.example.auth.createAccountWithEmailPassword
import com.example.auth.sendFirebasePasswordResetEmail
import com.example.auth.signInWithEmailPassword
import com.example.ui.components.EmbeddedAuthPhoneQrCard
import com.example.ui.components.LocalIsTv
import com.example.ui.components.StreamSyncBrandBadge
import com.example.ui.components.TvActionPill
import com.example.ui.components.TvFilterChip
import com.example.ui.theme.BroadcastAmber
import com.example.ui.theme.CinemaCyan
import com.example.ui.theme.EmeraldSuccess
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AuthCardMode {
    SIGN_IN,
    CREATE_ACCOUNT,
    RESET_PASSWORD
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    onSkipSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    isGooglePlayServicesAvailable: Boolean? = null,
    onEmailSignIn: suspend (String, String) -> Result<Unit> = { email, password ->
        signInWithEmailPassword(email, password).map { Unit }
    },
    onEmailSignUp: suspend (String, String) -> Result<Unit> = { email, password ->
        createAccountWithEmailPassword(email, password).map { Unit }
    },
    onSendPasswordReset: suspend (String) -> Result<Unit> = { email ->
        sendFirebasePasswordResetEmail(email)
    }
) {
    val context = LocalContext.current
    val hasPlayServices = isGooglePlayServicesAvailable ?: remember(context) {
        PlayServicesAvailability.isAvailable(context)
    }
    val isTv = LocalIsTv.current
    val colors = MaterialTheme.colorScheme
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var showTvManualForm by remember { mutableStateOf(false) }
    val tvPrimaryFocusRequester = remember { FocusRequester() }
    val manualFocusRequester = remember { FocusRequester() }

    BackHandler(enabled = showTvManualForm) {
        showTvManualForm = false
        errorMessage = null
        statusMessage = null
    }

    LaunchedEffect(isTv, showTvManualForm) {
        if (isTv) {
            delay(120L)
            runCatching {
                if (showTvManualForm) {
                    manualFocusRequester.requestFocus()
                } else {
                    tvPrimaryFocusRequester.requestFocus()
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        colors.primary.copy(alpha = 0.22f),
                        colors.background
                    ),
                    radius = 1100f
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = if (isTv) 36.dp else 20.dp, vertical = if (isTv) 14.dp else 18.dp),
        contentAlignment = Alignment.Center
    ) {
        val useWideLayout = isTv || maxWidth >= 700.dp

        if (useWideLayout && !showTvManualForm) {
            // TV / WIDE DEFAULT: Instant Phone QR Sign-In — zero text fields, zero accidental keyboard popups
            TvQrFirstAuthLayout(
                availableHeight = maxHeight,
                hasPlayServices = hasPlayServices,
                errorMessage = errorMessage,
                onErrorMessage = { errorMessage = it },
                onAuthSuccess = {
                    errorMessage = null
                    statusMessage = null
                    onAuthSuccess()
                },
                onEmailSignIn = onEmailSignIn,
                onEmailSignUp = onEmailSignUp,
                onSendPasswordReset = onSendPasswordReset,
                onUseTvRemoteForm = {
                    errorMessage = null
                    statusMessage = null
                    showTvManualForm = true
                },
                onSkipSignIn = onSkipSignIn,
                primaryFocusRequester = tvPrimaryFocusRequester
            )
        } else if (useWideLayout) {
            // OPTIONAL TV FALLBACK: Manual Email/Password form with clear "Back to Phone QR Code"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 960.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(0.90f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    StreamSyncBrandBadge()

                    Text(
                        text = "Sign In with TV Remote",
                        style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.onBackground
                    )

                    Text(
                        text = "Prefer typing on your phone instead? Return to the QR code anytime.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )

                    TvActionPill(
                        text = stringResource(R.string.auth_back_to_qr),
                        icon = Icons.Default.QrCode2,
                        primary = true,
                        accentColor = CinemaCyan,
                        onClick = {
                            errorMessage = null
                            statusMessage = null
                            showTvManualForm = false
                        },
                        modifier = Modifier
                            .focusRequester(manualFocusRequester)
                            .testTag("auth_back_to_qr_button")
                    )

                    SpamAndGoogleTipCard()
                }

                AuthActionCard(
                    hasPlayServices = hasPlayServices,
                    errorMessage = errorMessage,
                    statusMessage = statusMessage,
                    onClearMessages = {
                        errorMessage = null
                        statusMessage = null
                    },
                    onErrorMessage = { msg ->
                        statusMessage = null
                        errorMessage = msg
                    },
                    onStatusMessage = { msg ->
                        errorMessage = null
                        statusMessage = msg
                    },
                    onAuthSuccess = {
                        errorMessage = null
                        statusMessage = null
                        onAuthSuccess()
                    },
                    onEmailSignIn = onEmailSignIn,
                    onEmailSignUp = onEmailSignUp,
                    onSendPasswordReset = onSendPasswordReset,
                    onSkipSignIn = onSkipSignIn,
                    compact = true,
                    showInlineExistingGoogleHint = false,
                    modifier = Modifier
                        .weight(1.10f)
                        .verticalScroll(rememberScrollState())
                )
            }
        } else {
            // PHONE / NARROW LAYOUT: Direct touch-friendly form
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                StreamSyncBrandBadge()

                Text(
                    text = "One Streaming Hub.\nEvery Profile. Every TV.",
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.onBackground,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource(R.string.tagline_welcome),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FeaturePill(icon = Icons.Default.People, label = "Household Profiles")
                    FeaturePill(icon = Icons.Default.Extension, label = "Stremio Add-ons")
                    FeaturePill(icon = Icons.Default.LiveTv, label = "IPTV Live TV", highlightAmber = true)
                }

                AuthActionCard(
                    hasPlayServices = hasPlayServices,
                    errorMessage = errorMessage,
                    statusMessage = statusMessage,
                    onClearMessages = {
                        errorMessage = null
                        statusMessage = null
                    },
                    onErrorMessage = { msg ->
                        statusMessage = null
                        errorMessage = msg
                    },
                    onStatusMessage = { msg ->
                        errorMessage = null
                        statusMessage = msg
                    },
                    onAuthSuccess = {
                        errorMessage = null
                        statusMessage = null
                        onAuthSuccess()
                    },
                    onEmailSignIn = onEmailSignIn,
                    onEmailSignUp = onEmailSignUp,
                    onSendPasswordReset = onSendPasswordReset,
                    onSkipSignIn = onSkipSignIn,
                    compact = false,
                    showInlineExistingGoogleHint = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun TvQrFirstAuthLayout(
    availableHeight: Dp,
    hasPlayServices: Boolean,
    errorMessage: String?,
    onErrorMessage: (String) -> Unit,
    onAuthSuccess: () -> Unit,
    onEmailSignIn: suspend (String, String) -> Result<Unit>,
    onEmailSignUp: suspend (String, String) -> Result<Unit>,
    onSendPasswordReset: suspend (String) -> Result<Unit>,
    onUseTvRemoteForm: () -> Unit,
    onSkipSignIn: () -> Unit,
    primaryFocusRequester: FocusRequester
) {
    val colors = MaterialTheme.colorScheme
    val compactHeight = availableHeight < 520.dp
    val qrBoxSize = if (compactHeight) 164.dp else 184.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 1020.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // LEFT COLUMN: Clear phone-scan guide + compact D-pad buttons sized to fit 540dp TV screens with zero top clipping
        Column(
            modifier = Modifier
                .weight(1.10f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(if (compactHeight) 7.dp else 9.dp),
            horizontalAlignment = Alignment.Start
        ) {
            StreamSyncBrandBadge(modifier = Modifier.testTag("auth_brand_badge"))

            Text(
                text = stringResource(R.string.auth_tv_qr_headline),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.onBackground
            )

            Text(
                text = stringResource(R.string.auth_tv_qr_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )

            // Clear bullet breakdown of what scanning the QR code lets you do
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "What you can do on your phone:",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = CinemaCyan
                    )
                    QrCapabilityRow(
                        number = "1",
                        title = "Sign In or Create Account",
                        detail = "Type your email & password on your phone — this TV signs in automatically."
                    )
                    QrCapabilityRow(
                        number = "2",
                        title = "Existing Google User? Set a Password",
                        detail = "Tap Set / Reset with your same Gmail to keep all existing profiles & data."
                    )
                }
            }

            SpamAndGoogleTipCard(compact = true)

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                    modifier = Modifier.testTag("auth_error_message")
                )
            }

            // Simple, flat D-pad actions (never pops up a keyboard)
            Column(
                verticalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (hasPlayServices) {
                    GoogleSignInButton(
                        onAuthSuccess = onAuthSuccess,
                        onAuthError = onErrorMessage,
                        secondaryStyle = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(primaryFocusRequester)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TvActionPill(
                            text = stringResource(R.string.auth_use_tv_keyboard_short),
                            icon = Icons.Default.Keyboard,
                            primary = false,
                            compact = true,
                            accentColor = CinemaCyan,
                            onClick = onUseTvRemoteForm,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("auth_use_tv_keyboard_button")
                        )

                        TvActionPill(
                            text = stringResource(R.string.continue_locally_short),
                            primary = false,
                            compact = true,
                            onClick = onSkipSignIn,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("skip_sign_in_button")
                        )
                    }
                } else {
                    TvActionPill(
                        text = stringResource(R.string.auth_use_tv_keyboard),
                        icon = Icons.Default.Keyboard,
                        primary = false,
                        accentColor = CinemaCyan,
                        onClick = onUseTvRemoteForm,
                        modifier = Modifier
                            .focusRequester(primaryFocusRequester)
                            .fillMaxWidth()
                            .testTag("auth_use_tv_keyboard_button")
                    )

                    TvActionPill(
                        text = stringResource(R.string.continue_locally),
                        primary = false,
                        onClick = onSkipSignIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("skip_sign_in_button")
                    )
                }
            }
        }

        // RIGHT COLUMN: Live QR Code — active immediately!
        EmbeddedAuthPhoneQrCard(
            onEmailSignIn = onEmailSignIn,
            onEmailSignUp = onEmailSignUp,
            onSendPasswordReset = onSendPasswordReset,
            onAuthSuccess = onAuthSuccess,
            onPasswordResetSent = { /* Status shown live inside the QR card */ },
            qrBoxSize = qrBoxSize,
            modifier = Modifier.weight(0.90f)
        )
    }
}

@Composable
private fun QrCapabilityRow(
    number: String,
    title: String,
    detail: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = CinemaCyan.copy(alpha = 0.18f),
            border = BorderStroke(1.dp, CinemaCyan.copy(alpha = 0.45f))
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = CinemaCyan,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SpamAndGoogleTipCard(
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = BroadcastAmber.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, BroadcastAmber.copy(alpha = 0.38f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("auth_spam_folder_tip")
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                horizontal = if (compact) 10.dp else 12.dp,
                vertical = if (compact) 7.dp else 9.dp
            )
        ) {
            Icon(
                imageVector = Icons.Default.MarkEmailUnread,
                contentDescription = null,
                tint = BroadcastAmber,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Check your Spam / Junk folder: password setup & reset emails often land there instead of your main inbox.",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.92f)
            )
        }
    }
}

@Composable
private fun AuthActionCard(
    hasPlayServices: Boolean,
    errorMessage: String?,
    statusMessage: String?,
    onClearMessages: () -> Unit,
    onErrorMessage: (String) -> Unit,
    onStatusMessage: (String) -> Unit,
    onAuthSuccess: () -> Unit,
    onEmailSignIn: suspend (String, String) -> Result<Unit>,
    onEmailSignUp: suspend (String, String) -> Result<Unit>,
    onSendPasswordReset: suspend (String) -> Result<Unit>,
    onSkipSignIn: () -> Unit,
    compact: Boolean,
    showInlineExistingGoogleHint: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var mode by remember { mutableStateOf(AuthCardMode.SIGN_IN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }

    fun submitCurrentAction() {
        if (isSubmitting) return
        keyboardController?.hide()
        onClearMessages()
        isSubmitting = true
        scope.launch {
            try {
                when (mode) {
                    AuthCardMode.SIGN_IN -> {
                        onEmailSignIn(email, password)
                            .onSuccess { onAuthSuccess() }
                            .onFailure { onErrorMessage(it.message ?: "Sign-in failed.") }
                    }
                    AuthCardMode.CREATE_ACCOUNT -> {
                        onEmailSignUp(email, password)
                            .onSuccess { onAuthSuccess() }
                            .onFailure { onErrorMessage(it.message ?: "Account creation failed.") }
                    }
                    AuthCardMode.RESET_PASSWORD -> {
                        val trimmed = email.trim()
                        onSendPasswordReset(trimmed)
                            .onSuccess {
                                onStatusMessage(
                                    "Password link sent to $trimmed. Check your inbox (and Spam/Junk folder) to set your password, then return here to sign in."
                                )
                            }
                            .onFailure {
                                onErrorMessage(it.message ?: "Could not send password reset email.")
                            }
                    }
                }
            } finally {
                isSubmitting = false
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = modifier.testTag("auth_action_card")
    ) {
        Column(
            modifier = Modifier.padding(if (compact) 18.dp else 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 11.dp)
        ) {
            Text(
                text = when (mode) {
                    AuthCardMode.SIGN_IN -> "Sign in to sync across every TV"
                    AuthCardMode.CREATE_ACCOUNT -> "Create a StreamSync account"
                    AuthCardMode.RESET_PASSWORD -> "Set or Reset Your Password"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.onSurface,
                textAlign = TextAlign.Center
            )

            // Mode switcher (Sign In / Create Account)
            if (mode != AuthCardMode.RESET_PASSWORD) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TvFilterChip(
                        label = stringResource(R.string.auth_tab_sign_in),
                        selected = mode == AuthCardMode.SIGN_IN,
                        onClick = {
                            mode = AuthCardMode.SIGN_IN
                            onClearMessages()
                        },
                        modifier = Modifier.testTag("auth_mode_sign_in")
                    )
                    TvFilterChip(
                        label = stringResource(R.string.auth_tab_create_account),
                        selected = mode == AuthCardMode.CREATE_ACCOUNT,
                        onClick = {
                            mode = AuthCardMode.CREATE_ACCOUNT
                            onClearMessages()
                        },
                        modifier = Modifier.testTag("auth_mode_create_account")
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CinemaCyan.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, CinemaCyan.copy(alpha = 0.30f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.auth_existing_google_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                SpamAndGoogleTipCard()
            }

            // Email input
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(stringResource(R.string.auth_email_label)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Email,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                singleLine = true,
                enabled = !isSubmitting,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = if (mode == AuthCardMode.RESET_PASSWORD) ImeAction.Done else ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    onDone = { submitCurrentAction() }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                    focusedContainerColor = colors.surfaceVariant.copy(alpha = 0.55f),
                    unfocusedContainerColor = colors.surfaceVariant.copy(alpha = 0.35f),
                    focusedLabelColor = colors.primary,
                    unfocusedLabelColor = colors.onSurfaceVariant,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_email_input")
            )

            // Password input (hidden in Reset Password mode)
            AnimatedVisibility(visible = mode != AuthCardMode.RESET_PASSWORD) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.auth_password_label)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.testTag("auth_toggle_password_visibility")
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    singleLine = true,
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { submitCurrentAction() }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                        focusedContainerColor = colors.surfaceVariant.copy(alpha = 0.55f),
                        unfocusedContainerColor = colors.surfaceVariant.copy(alpha = 0.35f),
                        focusedLabelColor = colors.primary,
                        unfocusedLabelColor = colors.onSurfaceVariant,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_password_input")
                )
            }

            // Primary Submit Action
            TvActionPill(
                text = when {
                    isSubmitting && mode == AuthCardMode.RESET_PASSWORD -> "Sending Link..."
                    isSubmitting && mode == AuthCardMode.CREATE_ACCOUNT -> "Creating Account..."
                    isSubmitting -> "Signing In..."
                    mode == AuthCardMode.SIGN_IN -> stringResource(R.string.auth_tab_sign_in)
                    mode == AuthCardMode.CREATE_ACCOUNT -> stringResource(R.string.auth_tab_create_account)
                    else -> stringResource(R.string.auth_send_reset_link)
                },
                icon = when (mode) {
                    AuthCardMode.SIGN_IN -> Icons.AutoMirrored.Filled.Login
                    AuthCardMode.CREATE_ACCOUNT -> Icons.Default.PersonAdd
                    AuthCardMode.RESET_PASSWORD -> Icons.Default.Key
                },
                primary = true,
                enabled = !isSubmitting,
                onClick = { submitCurrentAction() },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("auth_submit_button")
            )

            // Forgot / Set Password (Existing Google Users) toggle
            if (mode != AuthCardMode.RESET_PASSWORD) {
                TvActionPill(
                    text = stringResource(R.string.auth_forgot_set_password),
                    icon = Icons.Default.Key,
                    primary = false,
                    accentColor = CinemaCyan,
                    enabled = !isSubmitting,
                    onClick = {
                        mode = AuthCardMode.RESET_PASSWORD
                        onClearMessages()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forgot_set_password_button")
                )

                if (showInlineExistingGoogleHint) {
                    Text(
                        text = stringResource(R.string.auth_existing_google_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                TvActionPill(
                    text = stringResource(R.string.auth_back_to_sign_in),
                    primary = false,
                    enabled = !isSubmitting,
                    onClick = {
                        mode = AuthCardMode.SIGN_IN
                        onClearMessages()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_back_to_sign_in_button")
                )
            }

            // Feedback messages
            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldSuccess.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_status_message")
                ) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldSuccess,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("auth_error_message")
                )
            }

            // Optional "Continue with Google" — ONLY shown when Google Play Services is available
            if (hasPlayServices && mode != AuthCardMode.RESET_PASSWORD) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = Color.White.copy(alpha = 0.12f)
                    )
                    Text(
                        text = "or",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = Color.White.copy(alpha = 0.12f)
                    )
                }

                GoogleSignInButton(
                    onAuthSuccess = onAuthSuccess,
                    onAuthError = onErrorMessage,
                    secondaryStyle = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Offline Local Fallback
            TvActionPill(
                text = stringResource(R.string.continue_locally),
                primary = false,
                enabled = !isSubmitting,
                onClick = onSkipSignIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("skip_sign_in_button")
            )
        }
    }
}

@Composable
private fun FeaturePill(
    icon: ImageVector,
    label: String,
    highlightAmber: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(50.dp),
        color = colors.surfaceVariant,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlightAmber) BroadcastAmber else colors.primary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurface
            )
        }
    }
}
