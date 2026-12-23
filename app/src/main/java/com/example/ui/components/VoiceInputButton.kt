package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ui.theme.CrimsonError
import kotlinx.coroutines.delay
import java.util.Locale

@Stable
class VoiceInputController(
    val isListening: Boolean,
    val isInlineListening: Boolean,
    val isReadyForSpeech: Boolean,
    val partialTranscript: String,
    val rmsLevel: Float,
    val errorMessage: String?,
    val onToggleListening: () -> Unit,
    val onRetryListening: () -> Unit,
    val onStopListening: () -> Unit,
    val onDismissError: () -> Unit
)

@Composable
fun rememberVoiceInputController(
    promptText: String,
    onPartialResult: (String) -> Unit,
    onFinalResult: (String) -> Unit,
    preferSystemDialog: Boolean = false
): VoiceInputController {
    val context = LocalContext.current
    val unavailableMessage = stringResource(R.string.voice_search_unavailable)

    val latestPartial by rememberUpdatedState(onPartialResult)
    val latestFinal by rememberUpdatedState(onFinalResult)
    val latestPrompt by rememberUpdatedState(promptText)

    var isListening by remember { mutableStateOf(false) }
    var isInlineListening by remember { mutableStateOf(false) }
    var isReadyForSpeech by remember { mutableStateOf(false) }
    var partialTranscript by remember { mutableStateOf("") }
    var rmsLevel by remember { mutableFloatStateOf(0f) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    val buildRecognizerIntent: () -> Intent = remember(context) {
        {
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                // Must be a BCP-47 String (e.g. "en-US"), NOT a Locale object!
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PROMPT, latestPrompt)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            }
        }
    }

    val destroyRecognizer: () -> Unit = remember {
        {
            try {
                recognizer?.cancel()
                recognizer?.destroy()
            } catch (_: Exception) {
            }
            recognizer = null
        }
    }

    val systemVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isListening = false
        isReadyForSpeech = false
        rmsLevel = 0f
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                partialTranscript = spoken
                errorMessage = null
                latestFinal(spoken)
            } else {
                errorMessage = "Didn't catch that. Click Voice to try again."
            }
        }
    }

    val launchSystemRecognizer: () -> Boolean = remember(systemVoiceLauncher, buildRecognizerIntent) {
        {
            try {
                errorMessage = null
                isListening = true
                isInlineListening = false
                isReadyForSpeech = true
                systemVoiceLauncher.launch(buildRecognizerIntent())
                true
            } catch (_: ActivityNotFoundException) {
                isListening = false
                isInlineListening = false
                isReadyForSpeech = false
                false
            } catch (_: Exception) {
                isListening = false
                isInlineListening = false
                isReadyForSpeech = false
                false
            }
        }
    }

    val stopInlineListening: () -> Unit = remember(destroyRecognizer) {
        {
            destroyRecognizer()
            isListening = false
            isInlineListening = false
            isReadyForSpeech = false
            rmsLevel = 0f
        }
    }

    val createBestSpeechRecognizer: () -> SpeechRecognizer? = remember(context) {
        {
            when {
                SpeechRecognizer.isRecognitionAvailable(context) -> {
                    SpeechRecognizer.createSpeechRecognizer(context)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(context) -> {
                    SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                }
                else -> null
            }
        }
    }

    val startInlineListening: () -> Unit = remember(
        context,
        createBestSpeechRecognizer,
        destroyRecognizer,
        launchSystemRecognizer,
        unavailableMessage
    ) {
        {
            // Always tear down any prior recognizer instance so Android TV remote mic binds fresh
            destroyRecognizer()
            partialTranscript = ""
            rmsLevel = 0f
            errorMessage = null

            val created = try {
                createBestSpeechRecognizer()
            } catch (_: Exception) {
                null
            }

            if (created == null) {
                if (!launchSystemRecognizer()) {
                    errorMessage = unavailableMessage
                }
            } else {
                try {
                    created.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            isListening = true
                            isReadyForSpeech = true
                            errorMessage = null
                        }

                        override fun onBeginningOfSpeech() {
                            isListening = true
                            isReadyForSpeech = true
                        }

                        override fun onRmsChanged(rmsdB: Float) {
                            // Normalize typical speech rmsdB (-2f..10f) into 0f..1f for live ring animation
                            rmsLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        }

                        override fun onBufferReceived(buffer: ByteArray?) = Unit

                        override fun onEndOfSpeech() {
                            isReadyForSpeech = false
                            rmsLevel = 0f
                        }

                        override fun onError(error: Int) {
                            isListening = false
                            isInlineListening = false
                            isReadyForSpeech = false
                            rmsLevel = 0f
                            destroyRecognizer()
                            when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH,
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                                    errorMessage = "Didn't hear anything. Hold your remote close and try again."
                                }
                                SpeechRecognizer.ERROR_NETWORK,
                                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                                    errorMessage = "Voice search needs an internet connection."
                                }
                                SpeechRecognizer.ERROR_AUDIO -> {
                                    errorMessage = "Couldn't access the microphone. Check remote connection or mic permission."
                                }
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                    errorMessage = "Microphone permission is required for voice search."
                                }
                                SpeechRecognizer.ERROR_CLIENT,
                                SpeechRecognizer.ERROR_SERVER,
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                                    if (!launchSystemRecognizer()) {
                                        errorMessage = unavailableMessage
                                    }
                                }
                                else -> {
                                    errorMessage = "Voice search stopped (code $error). Try again."
                                }
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            isListening = false
                            isInlineListening = false
                            isReadyForSpeech = false
                            rmsLevel = 0f
                            val spoken = results
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                            destroyRecognizer()
                            if (!spoken.isNullOrBlank()) {
                                partialTranscript = spoken
                                errorMessage = null
                                latestFinal(spoken)
                            } else {
                                errorMessage = "Didn't catch that. Click Voice to try again."
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val partial = partialResults
                                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                                ?.firstOrNull()
                                ?.trim()
                            if (!partial.isNullOrBlank()) {
                                partialTranscript = partial
                                latestPartial(partial)
                            }
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    })

                    recognizer = created
                    isListening = true
                    isInlineListening = true
                    isReadyForSpeech = false
                    created.startListening(buildRecognizerIntent())
                } catch (_: Exception) {
                    isListening = false
                    isInlineListening = false
                    isReadyForSpeech = false
                    destroyRecognizer()
                    if (!launchSystemRecognizer()) {
                        errorMessage = unavailableMessage
                    }
                }
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startInlineListening()
        } else {
            if (!launchSystemRecognizer()) {
                errorMessage = "Allow Microphone permission in Settings to use voice search."
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            destroyRecognizer()
        }
    }

    val startVoiceFlow: () -> Unit = {
        errorMessage = null
        if (preferSystemDialog) {
            if (!launchSystemRecognizer()) {
                val hasRecordPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (hasRecordPermission) {
                    startInlineListening()
                } else {
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        } else {
            val hasRecordPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasRecordPermission) {
                startInlineListening()
            } else {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val toggleListening: () -> Unit = {
        if (isListening) {
            stopInlineListening()
        } else {
            startVoiceFlow()
        }
    }

    return VoiceInputController(
        isListening = isListening,
        isInlineListening = isInlineListening,
        isReadyForSpeech = isReadyForSpeech,
        partialTranscript = partialTranscript,
        rmsLevel = rmsLevel,
        errorMessage = errorMessage,
        onToggleListening = toggleListening,
        onRetryListening = startVoiceFlow,
        onStopListening = stopInlineListening,
        onDismissError = { errorMessage = null }
    )
}

@Composable
fun VoiceSearchIconButton(
    controller: VoiceInputController,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val pulseTransition = rememberInfiniteTransition(label = "voice_mic_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_mic_scale"
    )

    IconButton(
        onClick = controller.onToggleListening,
        modifier = modifier.testTag(testTag)
    ) {
        if (controller.isListening) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .scale(pulseScale)
                    .background(CrimsonError.copy(alpha = 0.24f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = stringResource(R.string.voice_search_stop),
                    tint = CrimsonError,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = stringResource(R.string.voice_search_start),
                tint = colors.primary
            )
        }
    }
}

/**
 * Standalone D-pad focusable Voice / Microphone action button placed outside text fields
 * so Google TV remote navigation can land directly on it and trigger voice search in 1 click.
 */
@Composable
fun TvVoiceActionButton(
    controller: VoiceInputController,
    testTag: String,
    showLabel: Boolean = LocalIsTv.current,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val focusScale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1f,
        animationSpec = spring(stiffness = 520f),
        label = "tvVoiceFocusScale"
    )
    val pulseTransition = rememberInfiniteTransition(label = "tv_voice_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 620, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tv_voice_pulse_scale"
    )

    val isTv = LocalIsTv.current
    val colors = MaterialTheme.colorScheme
    val containerColor by animateColorAsState(
        targetValue = when {
            controller.isListening -> CrimsonError
            isFocused -> colors.primary
            else -> colors.surfaceVariant
        },
        label = "tvVoiceBg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            controller.isListening -> Color.White
            isFocused -> colors.background
            else -> colors.primary
        },
        label = "tvVoiceFg"
    )

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(if (isTv) 12.dp else 14.dp),
        border = BorderStroke(
            width = if (isFocused) 2.5.dp else 1.dp,
            color = when {
                isFocused -> Color.White
                controller.isListening -> CrimsonError
                else -> colors.primary.copy(alpha = 0.5f)
            }
        ),
        shadowElevation = if (isFocused) 8.dp else 0.dp,
        modifier = modifier
            .height(if (isTv) 46.dp else 54.dp)
            .scale(if (controller.isListening) pulseScale else focusScale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .noIndicationClickable(onClick = controller.onToggleListening)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (showLabel) 14.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = if (controller.isListening) Icons.Default.GraphicEq else Icons.Default.Mic,
                contentDescription = stringResource(
                    if (controller.isListening) R.string.voice_search_stop else R.string.voice_search_start
                ),
                tint = contentColor,
                modifier = Modifier.size(if (isTv) 20.dp else 22.dp)
            )
            if (showLabel) {
                Text(
                    text = stringResource(
                        if (controller.isListening) R.string.voice_listening_short else R.string.voice_button_label
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = contentColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun VoiceStatusBanner(
    controller: VoiceInputController,
    listeningHint: String = stringResource(R.string.voice_search_listening),
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    val colors = MaterialTheme.colorScheme

    // On Google TV, render a dedicated focusable in-app Voice Listening Dialog with
    // live mic-level feedback and working Stop/Cancel controls instead of a dead overlay.
    if (isTv && controller.isInlineListening) {
        TvVoiceListeningDialog(
            controller = controller,
            listeningHint = listeningHint
        )
    }

    val showBanner = (!isTv && controller.isListening) || !controller.errorMessage.isNullOrBlank()
    AnimatedVisibility(visible = showBanner, modifier = modifier) {
        val isError = !controller.isListening && !controller.errorMessage.isNullOrBlank()
        val accent = if (isError) CrimsonError else colors.primary
        Surface(
            color = colors.surface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("voice_status_banner")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (controller.isListening) Icons.Default.GraphicEq else Icons.Default.Mic,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (controller.isListening) {
                        controller.partialTranscript.ifBlank { listeningHint }
                    } else {
                        controller.errorMessage.orEmpty()
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) Color.White else colors.primary,
                    modifier = Modifier.weight(1f)
                )
                if (controller.isListening) {
                    TextButton(onClick = controller.onStopListening) {
                        Text("Stop", color = CrimsonError)
                    }
                } else {
                    if (isTv) {
                        TvActionPill(
                            text = "Retry",
                            icon = Icons.Default.Refresh,
                            onClick = controller.onRetryListening,
                            modifier = Modifier.testTag("voice_banner_retry")
                        )
                        TvActionPill(
                            text = "Dismiss",
                            onClick = controller.onDismissError,
                            modifier = Modifier.testTag("voice_banner_dismiss")
                        )
                    } else {
                        IconButton(
                            onClick = controller.onDismissError,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvVoiceListeningDialog(
    controller: VoiceInputController,
    listeningHint: String
) {
    val colors = MaterialTheme.colorScheme
    val stopFocusRequester = remember { FocusRequester() }

    val rmsScale by animateFloatAsState(
        targetValue = if (controller.isReadyForSpeech) {
            1f + (controller.rmsLevel * 0.45f)
        } else {
            1f
        },
        animationSpec = spring(stiffness = 400f),
        label = "tvVoiceRmsScale"
    )
    val idlePulseTransition = rememberInfiniteTransition(label = "tv_voice_dialog_pulse")
    val idlePulse by idlePulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tv_voice_dialog_idle_pulse"
    )

    Dialog(
        onDismissRequest = controller.onStopListening,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        BackHandler {
            controller.onStopListening()
        }

        LaunchedEffect(Unit) {
            delay(100L)
            runCatching { stopFocusRequester.requestFocus() }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.7f)),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .widthIn(min = 360.dp, max = 480.dp)
                    .padding(24.dp)
                    .testTag("tv_voice_listening_dialog")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(96.dp)
                    ) {
                        // Outer audio-reactive halo
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .scale(if (controller.rmsLevel > 0.05f) rmsScale else idlePulse)
                                .background(
                                    color = if (controller.isReadyForSpeech) {
                                        colors.primary.copy(alpha = 0.24f)
                                    } else {
                                        Color.White.copy(alpha = 0.12f)
                                    },
                                    shape = CircleShape
                                )
                        )
                        Surface(
                            color = if (controller.isReadyForSpeech) colors.primary else colors.surfaceVariant,
                            shape = CircleShape,
                            modifier = Modifier.size(58.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (controller.isReadyForSpeech) Icons.Default.GraphicEq else Icons.Default.Mic,
                                    contentDescription = "Listening",
                                    tint = if (controller.isReadyForSpeech) colors.background else Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = if (controller.isReadyForSpeech) {
                            "Listening — Speak Now"
                        } else {
                            "Connecting to Microphone…"
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = controller.partialTranscript.ifBlank { listeningHint },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (controller.partialTranscript.isNotBlank()) {
                            colors.primary
                        } else {
                            colors.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvActionPill(
                            text = "Cancel",
                            icon = Icons.Default.Close,
                            onClick = controller.onStopListening,
                            modifier = Modifier
                                .focusRequester(stopFocusRequester)
                                .testTag("tv_voice_dialog_cancel")
                        )
                    }
                }
            }
        }
    }
}
