package com.example.ui.components

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.view.inputmethod.InputMethodManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.UserProfile
import com.example.data.settings.LocalKaiSettings
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.HomeObsidianCanvas
import com.example.ui.theme.MutedSlate
import com.example.ui.theme.ProfilePickerCyanGlow
import com.example.ui.theme.ProfilePickerFocusRing
import kotlinx.coroutines.delay

val LocalIsTv = staticCompositionLocalOf { false }

/**
 * Clickable modifier for custom-styled TV buttons, icons, avatars, and rounded cards that render
 * their own focus/press visuals. Disables Material's default unclipped rectangular overlay so
 * focusing or holding down OK/Select never paints a square box around rounded or circular elements.
 */
@Composable
fun Modifier.noIndicationClickable(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    onClick: () -> Unit
): Modifier = this.clickable(
    interactionSource = interactionSource,
    indication = null,
    enabled = enabled,
    onClick = onClick
)

fun detectIsTvDevice(context: Context): Boolean {
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val isTvMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    val pm = context.packageManager
    val hasLeanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    val hasTelevisionFeature = pm.hasSystemFeature("android.hardware.type.television")
    return isTvMode || hasLeanback || hasTelevisionFeature
}

/**
 * Click-to-Type Search Bar for Google TV:
 * - On Google TV, focusing this bar NEVER pops up the soft keyboard automatically, so users can
 *   freely glide across it to reach the Voice button or filters without getting trapped.
 * - Pressing Center OK explicitly enters typing mode and opens the keyboard.
 * - Pressing Search/Done or Back exits typing mode cleanly and returns focus to the bar.
 * - On phones/tablets, renders a standard immediate OutlinedTextField.
 */
@Composable
fun TvClickToTypeSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    tvPlaceholder: String,
    onSubmitSearch: () -> Unit,
    testTag: String,
    clearButtonTestTag: String,
    modifier: Modifier = Modifier,
    useClickToType: Boolean = LocalIsTv.current,
    dismissEditingNonce: Long = 0L
) {
    val colors = MaterialTheme.colorScheme
    val keyboardController = LocalSoftwareKeyboardController.current

    if (!useClickToType) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = placeholder,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            trailingIcon = if (value.isNotEmpty()) {
                {
                    IconButton(
                        onClick = { onValueChange("") },
                        modifier = Modifier.testTag(clearButtonTestTag)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                    }
                }
            } else null,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.outline.copy(alpha = 0.6f),
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface.copy(alpha = 0.85f)
            ),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
            shape = RoundedCornerShape(14.dp),
            modifier = modifier.testTag(testTag)
        )
        return
    }

    var isEditing by remember { mutableStateOf(false) }
    var entryClickGuardActive by remember { mutableStateOf(false) }

    LaunchedEffect(dismissEditingNonce) {
        if (dismissEditingNonce > 0L) {
            isEditing = false
            entryClickGuardActive = true
            keyboardController?.hide()
            withFrameNanos { }
            withFrameNanos { }
            entryClickGuardActive = false
        }
    }

    // Always keep the focusable search bar mounted so opening/closing the typing dialog
    // never evicts focus to the side menu, and focusing it NEVER auto-opens the keyboard.
    TvFocusableContainer(
        onClick = {
            if (!entryClickGuardActive) {
                isEditing = true
            }
        },
        shape = RoundedCornerShape(12.dp),
        defaultContainerColor = colors.surface,
        focusedContainerColor = colors.surfaceVariant,
        defaultBorderColor = Color.White.copy(alpha = 0.18f),
        focusedBorderColor = colors.primary,
        focusedScale = 1.015f,
        modifier = modifier
            .height(46.dp)
            .testTag(testTag)
    ) { isFocused ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search",
                tint = if (isFocused) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = value.ifBlank { tvPlaceholder },
                style = MaterialTheme.typography.bodyMedium,
                color = if (value.isNotBlank()) {
                    Color.White
                } else if (isFocused) {
                    Color.White.copy(alpha = 0.9f)
                } else {
                    colors.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isFocused) {
                Surface(
                    color = colors.primary.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Keyboard,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "OK to type",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.primary
                        )
                    }
                }
            }
        }
    }

    if (isEditing) {
        TvSearchTypingDialog(
            value = value,
            placeholder = placeholder,
            onValueChange = onValueChange,
            onSubmit = {
                isEditing = false
                onSubmitSearch()
            },
            onDismiss = {
                isEditing = false
            }
        )
    }
}

@Composable
private fun TvSearchTypingDialog(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val textFieldFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val view = LocalView.current

    Dialog(
        onDismissRequest = {
            keyboardController?.hide()
            onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        BackHandler {
            keyboardController?.hide()
            onDismiss()
        }

        LaunchedEffect(Unit) {
            delay(120L)
            runCatching { textFieldFocusRequester.requestFocus() }
            keyboardController?.show()
            runCatching {
                val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(top = 28.dp, start = 48.dp, end = 48.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.7f)),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Keyboard,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Type to Search",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }

                    OutlinedTextField(
                        value = value,
                        onValueChange = onValueChange,
                        placeholder = {
                            Text(
                                text = placeholder,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = colors.primary
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = colors.outline,
                            focusedContainerColor = colors.background,
                            unfocusedContainerColor = colors.background,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = colors.primary
                        ),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboardController?.hide()
                                onSubmit()
                            },
                            onDone = {
                                keyboardController?.hide()
                                onSubmit()
                            }
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(textFieldFocusRequester)
                            .testTag("tv_search_dialog_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (value.isNotEmpty()) {
                            TvActionPill(
                                text = "Clear",
                                icon = Icons.Default.Close,
                                onClick = {
                                    onValueChange("")
                                    runCatching { textFieldFocusRequester.requestFocus() }
                                },
                                modifier = Modifier.testTag("tv_search_dialog_clear")
                            )
                        }
                        TvActionPill(
                            text = "Cancel",
                            onClick = {
                                keyboardController?.hide()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("tv_search_dialog_cancel")
                        )
                        TvActionPill(
                            text = "Search",
                            icon = Icons.Default.Search,
                            primary = true,
                            onClick = {
                                keyboardController?.hide()
                                onSubmit()
                            },
                            modifier = Modifier.testTag("tv_search_dialog_submit")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TvActionPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
    compact: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String? = null
) {
    val isTv = LocalIsTv.current
    val colors = MaterialTheme.colorScheme
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused && enabled) 1.05f else 1f,
        animationSpec = spring(stiffness = 520f),
        label = "tvPillScale"
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surfaceVariant.copy(alpha = 0.5f)
            isFocused && primary -> Color.White
            isFocused -> accentColor
            primary -> accentColor
            else -> colors.surfaceVariant.copy(alpha = 0.88f)
        },
        label = "tvPillBg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            !enabled -> Color.White.copy(alpha = 0.45f)
            isFocused || primary -> colors.background
            else -> Color.White
        },
        label = "tvPillFg"
    )
    val borderColor = when {
        isFocused && primary -> accentColor
        isFocused -> Color.White
        primary -> Color.Transparent
        else -> Color.White.copy(alpha = 0.22f)
    }

    Surface(
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(if (compact) 9.dp else if (isTv) 11.dp else 14.dp),
        border = BorderStroke(if (isFocused) 2.5.dp else 1.dp, borderColor),
        shadowElevation = if (isFocused) 8.dp else 0.dp,
        modifier = modifier
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .noIndicationClickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = when {
                    compact -> 10.dp
                    isTv -> 13.dp
                    else -> 16.dp
                },
                vertical = when {
                    compact -> 6.dp
                    isTv -> 8.dp
                    else -> 11.dp
                }
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = contentColor,
                    modifier = Modifier.size(if (compact) 14.dp else if (isTv) 17.dp else 19.dp)
                )
            }
            Text(
                text = text,
                style = if (compact) {
                    MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = if (isFocused || primary) FontWeight.Bold else FontWeight.SemiBold
                    )
                } else {
                    MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (isFocused || primary) FontWeight.Bold else FontWeight.SemiBold
                    )
                },
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TvFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    compact: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val isTv = LocalIsTv.current
    val colors = MaterialTheme.colorScheme
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1f,
        animationSpec = spring(stiffness = 520f),
        label = "tvChipScale"
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            isFocused -> accentColor
            selected -> accentColor.copy(alpha = 0.22f)
            else -> colors.surfaceVariant.copy(alpha = 0.85f)
        },
        label = "tvChipBg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isFocused -> colors.background
            selected -> accentColor
            else -> Color.White.copy(alpha = 0.88f)
        },
        label = "tvChipFg"
    )
    val borderStroke = when {
        isFocused -> BorderStroke(2.dp, Color.White)
        selected -> BorderStroke(1.5.dp, accentColor)
        else -> BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(if (compact) 8.dp else 10.dp),
        border = borderStroke,
        shadowElevation = if (isFocused) 6.dp else 0.dp,
        modifier = modifier
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .noIndicationClickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = when {
                    compact -> 9.dp
                    isTv -> 12.dp
                    else -> 14.dp
                },
                vertical = when {
                    compact -> 4.dp
                    isTv -> 7.dp
                    else -> 9.dp
                }
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(if (compact) 13.dp else 15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = if (compact) 11.5.sp else 12.sp,
                    fontWeight = if (isFocused || selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Unmistakable TV-focusable ON/OFF switch pill that glows with a crisp white/cyan ring and scales
 * on D-pad focus so users never lose track of toggle switches on Google TV.
 */
@Composable
fun TvCompactTogglePill(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = EmeraldSuccess
) {
    val colors = MaterialTheme.colorScheme
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1f,
        animationSpec = spring(stiffness = 520f),
        label = "tvToggleScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused && checked -> accentColor
            isFocused -> Color.White
            checked -> accentColor.copy(alpha = 0.22f)
            else -> colors.surfaceVariant.copy(alpha = 0.85f)
        },
        label = "tvToggleBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            isFocused -> colors.background
            checked -> accentColor
            else -> Color.White.copy(alpha = 0.72f)
        },
        label = "tvToggleFg"
    )

    Surface(
        color = bgColor,
        shape = CircleShape,
        border = BorderStroke(
            width = if (isFocused) 2.5.dp else 1.25.dp,
            color = when {
                isFocused -> if (checked) Color.White else ProfilePickerFocusRing
                checked -> accentColor.copy(alpha = 0.80f)
                else -> Color.White.copy(alpha = 0.22f)
            }
        ),
        shadowElevation = if (isFocused) 8.dp else 0.dp,
        modifier = modifier
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .semantics {
                role = Role.Switch
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
            .noIndicationClickable { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (isFocused) colors.background else if (checked) accentColor else Color.White.copy(alpha = 0.42f))
            )
            Text(
                text = if (checked) "ON" else "OFF",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                ),
                color = fgColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TvFocusCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    iconSize: Dp = 22.dp,
    primary: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    defaultContainerColor: Color = MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
    defaultIconTint: Color = Color.White,
    onFocusedChanged: ((Boolean) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.12f else 1f,
        animationSpec = spring(stiffness = 520f),
        label = "tvCircleScale"
    )
    val containerColor by animateColorAsState(
        targetValue = when {
            isFocused && primary -> Color.White
            isFocused -> accentColor
            primary -> accentColor
            else -> defaultContainerColor
        },
        label = "tvCircleBg"
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            isFocused || primary -> colors.background
            else -> defaultIconTint
        },
        label = "tvCircleTint"
    )

    Surface(
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(
            width = if (isFocused) 2.5.dp else 1.dp,
            color = when {
                isFocused && primary -> accentColor
                isFocused -> Color.White
                primary -> Color.Transparent
                else -> Color.White.copy(alpha = 0.22f)
            }
        ),
        shadowElevation = if (isFocused) 10.dp else 0.dp,
        modifier = modifier
            .size(size)
            .scale(scale)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                onFocusedChanged?.invoke(state.isFocused)
            }
            .focusable()
            .noIndicationClickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun TvFocusableContainer(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    defaultContainerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    focusedContainerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    defaultBorderColor: Color = Color.White.copy(alpha = 0.14f),
    focusedBorderColor: Color = MaterialTheme.colorScheme.primary,
    focusedScale: Float = 1.03f,
    onFocused: (() -> Unit)? = null,
    content: @Composable (isFocused: Boolean) -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) focusedScale else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "tvContainerScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isFocused) focusedContainerColor else defaultContainerColor,
        label = "tvContainerBg"
    )

    Surface(
        shape = shape,
        color = bgColor,
        border = BorderStroke(
            width = if (isFocused) 2.5.dp else 1.dp,
            color = if (isFocused) focusedBorderColor else defaultBorderColor
        ),
        shadowElevation = if (isFocused) 10.dp else 0.dp,
        modifier = modifier
            .scale(scale)
            .onFocusChanged { state ->
                isFocused = state.isFocused
                if (state.isFocused) onFocused?.invoke()
            }
            .focusable()
            .noIndicationClickable(onClick = onClick)
    ) {
        content(isFocused)
    }
}

data class TvSidebarNavItem(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val selected: Boolean,
    val testTag: String,
    val onClick: () -> Unit
)

val TvSidebarCollapsedWidth = 72.dp

/**
 * Minimalist 72dp obsidian left navigation rail for Google TV & wide screens.
 * Pins the active user's glossy 42dp profile badge with luminous cyan-white border at the top
 * and vertically centers navigation icons with a 44dp translucent cyan-tinted active pill.
 */
@Composable
fun TvCollapsibleSidebar(
    profile: UserProfile,
    items: List<TvSidebarNavItem>,
    onSwitchProfile: () -> Unit,
    requestInitialSelectedFocus: Boolean = false,
    onInitialSelectedFocusHandled: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val kaiSettings = LocalKaiSettings.current
    var isRailFocused by remember { mutableStateOf(false) }
    val selectedNavFocusRequester = remember { FocusRequester() }
    val selectedIndex = remember(items) {
        items.indexOfFirst { it.selected }.takeIf { it >= 0 } ?: 0
    }

    LaunchedEffect(requestInitialSelectedFocus, selectedIndex) {
        if (requestInitialSelectedFocus && items.isNotEmpty()) {
            withFrameNanos { }
            runCatching { selectedNavFocusRequester.requestFocus() }
            onInitialSelectedFocusHandled()
        }
    }

    val railAlpha by animateFloatAsState(
        targetValue = if (isRailFocused) 1f else if (kaiSettings.autoHideSidebarOnTv) 0.88f else 1f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "tvSidebarAlpha"
    )

    Box(
        modifier = modifier
            .width(TvSidebarCollapsedWidth)
            .fillMaxHeight()
            .background(HomeObsidianCanvas)
            .alpha(railAlpha)
            .onFocusChanged { isRailFocused = it.hasFocus }
            .testTag("tv_collapsible_sidebar")
    ) {
        // Subtle vertical divider along the right edge of the rail
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(1.dp)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = 0.06f))
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp)
        ) {
            TvSidebarProfileRow(
                profile = profile,
                onClick = onSwitchProfile
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .testTag("tv_sidebar_nav_icons"),
            // 48dp accessible hit targets wrapping 44dp pills -> 16dp gap gives 20dp visual spacing
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items.forEachIndexed { index, item ->
                TvSidebarDestinationRow(
                    item = item,
                    modifier = if (index == selectedIndex) {
                        Modifier.focusRequester(selectedNavFocusRequester)
                    } else {
                        Modifier
                    }
                )
            }
        }
    }
}

@Composable
private fun TvSidebarProfileRow(
    profile: UserProfile,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.96f
            isFocused -> 1.10f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "tvProfileScale"
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .scale(scale)
            .drawBehind {
                if (size.maxDimension > 0f) {
                    val r = (size.maxDimension * 0.72f).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ProfilePickerCyanGlow.copy(alpha = if (isFocused) 0.45f else 0.24f),
                                ProfilePickerCyanGlow.copy(alpha = if (isFocused) 0.16f else 0.07f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = r
                        ),
                        radius = r
                    )
                }
            }
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .noIndicationClickable(interactionSource = interactionSource, onClick = onClick)
            .testTag("rail_switch_profile")
    ) {
        ProfileAvatarCircle(
            profile = profile,
            size = 42.dp,
            luminousBorder = true
        )
    }
}

@Composable
private fun TvSidebarDestinationRow(
    item: TvSidebarNavItem,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.94f
            isFocused -> 1.08f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "tvNavScale"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isFocused || item.selected -> Color.White
            else -> MutedSlate.copy(alpha = 0.50f)
        },
        animationSpec = tween(durationMillis = 180),
        label = "tvNavFg"
    )
    val pillFillColor by animateColorAsState(
        targetValue = when {
            isPressed -> ProfilePickerCyanGlow.copy(alpha = 0.30f)
            isFocused -> ProfilePickerCyanGlow.copy(alpha = 0.24f)
            item.selected -> ProfilePickerCyanGlow.copy(alpha = 0.16f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 180),
        label = "tvNavPillFill"
    )
    val pillBorderColor by animateColorAsState(
        targetValue = when {
            isFocused -> ProfilePickerFocusRing
            item.selected -> ProfilePickerCyanGlow.copy(alpha = 0.35f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 180),
        label = "tvNavPillBorder"
    )
    val glowAlpha by animateFloatAsState(
        targetValue = when {
            isFocused -> 0.44f
            item.selected -> 0.26f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "tvNavPillGlow"
    )

    val pillShape = RoundedCornerShape(12.dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .noIndicationClickable(interactionSource = interactionSource, onClick = item.onClick)
            .testTag(item.testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .drawBehind {
                    if (glowAlpha > 0.01f && size.maxDimension > 0f) {
                        val spread = 10.dp.toPx()
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ProfilePickerCyanGlow.copy(alpha = glowAlpha),
                                    ProfilePickerCyanGlow.copy(alpha = glowAlpha * 0.35f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = (size.maxDimension * 0.85f).coerceAtLeast(1f)
                            ),
                            topLeft = Offset(-spread, -spread),
                            size = androidx.compose.ui.geometry.Size(
                                width = size.width + spread * 2f,
                                height = size.height + spread * 2f
                            ),
                            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                        )
                    }
                }
                .clip(pillShape)
                .background(pillFillColor)
                .then(
                    if (item.selected || isFocused) {
                        Modifier.border(
                            width = if (isFocused) 1.5.dp else 1.dp,
                            color = pillBorderColor,
                            shape = pillShape
                        )
                    } else {
                        Modifier
                    }
                )
        ) {
            Icon(
                imageVector = item.unselectedIcon,
                contentDescription = item.label,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
