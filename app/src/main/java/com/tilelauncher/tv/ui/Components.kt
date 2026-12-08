package com.tilelauncher.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Center / OK / Enter all select on a TV remote. */
internal fun isSelectKey(key: Key): Boolean =
    key == Key.Enter || key == Key.NumPadEnter || key == Key.DirectionCenter

/**
 * Mouse (and touchpad) activation for anything that was built for the remote.
 *
 * Compose focusables ignore pointer input, which is why a mouse could not click or
 * focus tiles. This adds a hand cursor on hover and turns a click into
 * "focus me, then activate" so the D-pad/keyboard carry on from where the mouse clicked.
 */
internal fun Modifier.pointerTap(
    enabled: Boolean = true,
    onTap: () -> Unit
): Modifier = composed {
    val current by rememberUpdatedState(onTap)
    if (!enabled) {
        this
    } else {
        this
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { current() })
            }
    }
}

/**
 * Tracks whether a text field currently owns the keyboard, so single-key launcher
 * shortcuts (C, MENU) don't fire while the user is typing a URL or widget code.
 */
internal object TextInputState {
    private val focused = mutableSetOf<Any>()

    var editing by mutableStateOf(false)
        private set

    fun set(id: Any, isFocused: Boolean) {
        if (isFocused) focused.add(id) else focused.remove(id)
        editing = focused.isNotEmpty()
    }

    fun release(id: Any) {
        focused.remove(id)
        editing = focused.isNotEmpty()
    }
}

/** A focusable TV tile: D-pad focus highlight, OK to activate, MENU for context actions. */
@Composable
fun TvTile(
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    containerColor: Color? = null,
    borderColor: Color? = null,
    onClick: () -> Unit,
    onMenu: (() -> Unit)? = null,
    content: @Composable (focused: Boolean) -> Unit
) {
    val colors = LocalLauncherColors.current
    var focused by remember { mutableStateOf(false) }
    val focus = remember(focusRequester) { focusRequester ?: FocusRequester() }
    val currentClick by rememberUpdatedState(onClick)
    val shape = RoundedCornerShape(16.dp)
    val ring = borderColor ?: colors.focusRing

    Box(
        modifier = modifier
            .graphicsLayer {
                val s = if (focused) 1.04f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(shape)
            .background(containerColor ?: colors.surface)
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) ring else colors.divider,
                shape = shape
            )
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .pointerTap {
                runCatching { focus.requestFocus() }
                currentClick()
            }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyUp) return@onKeyEvent false
                when {
                    isSelectKey(event.key) -> {
                        onClick(); true
                    }
                    onMenu != null && event.key == Key.Menu -> {
                        onMenu(); true
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        content(focused)
    }
}

@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true
) {
    val colors = LocalLauncherColors.current
    var focused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val currentClick by rememberUpdatedState(onClick)
    val bg = when {
        !enabled -> colors.surface.copy(alpha = 0.5f)
        primary -> colors.accent
        focused -> colors.surfaceElevated
        else -> colors.surface
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    !enabled -> colors.divider
                    focused -> colors.focusRing
                    else -> colors.divider
                },
                shape = RoundedCornerShape(10.dp)
            )
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .focusable(enabled)
            .pointerTap(enabled) {
                runCatching { focus.requestFocus() }
                currentClick()
            }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && isSelectKey(event.key) && enabled) {
                    onClick(); true
                } else {
                    false
                }
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (primary) Color.White else colors.text.copy(alpha = if (enabled) 1f else 0.4f),
            fontSize = 15.sp,
            maxLines = 1
        )
    }
}

/** `- 12 +` style row used for rows / icon size / refresh speed. */
@Composable
fun StepperRow(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    minusEnabled: Boolean = true,
    plusEnabled: Boolean = true,
    note: String? = null
) {
    val colors = LocalLauncherColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
            Text(label, color = colors.text, fontSize = 16.sp)
            if (note != null) Text(note, color = colors.textMuted, fontSize = 12.sp)
        }
        TvButton("−", onMinus, enabled = minusEnabled)
        Text(
            value,
            color = colors.text,
            fontSize = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        TvButton("+", onPlus, enabled = plusEnabled)
    }
}

@Composable
fun ToggleRow(label: String, value: Boolean, onToggle: () -> Unit, note: String? = null) {
    val colors = LocalLauncherColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
            Text(label, color = colors.text, fontSize = 16.sp)
            if (note != null) Text(note, color = colors.textMuted, fontSize = 12.sp)
        }
        TvButton(if (value) "On" else "Off", onToggle, primary = value)
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        color = LocalLauncherColors.current.textMuted,
        fontSize = 11.sp,
        letterSpacing = 1.5.sp,
        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
    )
}

/** Remote-friendly text field: D-pad to focus, click to focus, hardware keyboard to type. */
@Composable
fun TvTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 3,
    monospace: Boolean = false,
    onSubmit: (() -> Unit)? = null
) {
    val colors = LocalLauncherColors.current
    var focused by remember { mutableStateOf(false) }
    val fieldId = remember { Any() }
    DisposableEffect(fieldId) {
        onDispose { TextInputState.release(fieldId) }
    }
    androidx.compose.foundation.layout.Column(modifier = modifier) {
        Text(label, color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else minLines,
            textStyle = TextStyle(
                color = colors.text,
                fontSize = if (monospace) 12.sp else 15.sp,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif
            ),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = if (singleLine) ImeAction.Done else ImeAction.Default
            ),
            keyboardActions = KeyboardActions(onDone = { onSubmit?.invoke() }),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(colors.surfaceElevated.copy(alpha = 0.6f))
                .border(
                    if (focused) 2.dp else 1.dp,
                    if (focused) colors.focusRing else colors.divider,
                    RoundedCornerShape(8.dp)
                )
                .onFocusChanged {
                    focused = it.isFocused
                    TextInputState.set(fieldId, it.isFocused)
                }
                .padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}
