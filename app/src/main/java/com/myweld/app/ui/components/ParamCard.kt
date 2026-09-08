package com.myweld.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.myweld.app.data.model.WeldParams
import com.myweld.app.ui.theme.ValueSmallTextStyle
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Parameter wheel (P1, T, P2, S).
 *
 * Flick the wheel in 1-unit steps (wraps past the max back to 0 / OFF),
 * or tap the selected number to type it.
 */
@Composable
fun ParamCard(
    label: String,
    value: Float,
    unit: String,
    values: List<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    format: (Float) -> String = WeldParams::formatMs,
    minActive: Float = values.firstOrNull { it > 0f } ?: 0f,
    max: Float = values.lastOrNull() ?: 0f,
    allowOff: Boolean = values.firstOrNull() == 0f,
    decimal: Boolean = false,
    clamp: (Float) -> Float = { typed ->
        when {
            decimal -> WeldParams.clampDelay(typed)
            allowOff && max == WeldParams.PAUSE_MAX -> WeldParams.clampPause(typed)
            else -> WeldParams.clampPulse(typed, allowOff)
        }
    },
) {
    var showKeypad by remember { mutableStateOf(false) }

    val wheelValues = remember(values, value) {
        if (values.any { abs(it - value) < 0.05f }) values
        else (values + value).sorted()
    }

    val spoken = buildString {
        append(label)
        append(' ')
        append(format(value))
        if (unit.isNotEmpty()) {
            append(' ')
            append(unit)
        }
        append(". Swipe to change, tap the number to type.")
    }

    Surface(
        modifier = modifier.semantics { contentDescription = spoken },
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 1.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NumberWheel(
                values = wheelValues,
                selected = value,
                onSelectedChange = onValueChange,
                format = format,
                enabled = enabled,
                onCenterClick = { if (enabled) showKeypad = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
        }
    }

    if (showKeypad) {
        ValueInputDialog(
            title = label,
            unit = unit,
            initial = value,
            minActive = minActive,
            max = max,
            allowOff = allowOff,
            decimal = decimal,
            format = format,
            clamp = clamp,
            onConfirm = { typed ->
                onValueChange(typed)
                showKeypad = false
            },
            onDismiss = { showKeypad = false },
        )
    }
}

@Composable
private fun NumberWheel(
    values: List<Float>,
    selected: Float,
    onSelectedChange: (Float) -> Unit,
    format: (Float) -> String,
    enabled: Boolean,
    onCenterClick: () -> Unit,
    modifier: Modifier = Modifier,
    visibleCount: Int = 3,
    itemHeight: Dp = 36.dp,
) {
    val selectedIndex = remember(values, selected) {
        WeldParams.indexOfValue(values, selected)
    }
    var index by remember { mutableIntStateOf(selectedIndex) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val itemPx = with(LocalDensity.current) { itemHeight.toPx() }
    val valuesLatest = rememberUpdatedState(values)
    val enabledLatest = rememberUpdatedState(enabled)
    val itemPxLatest = rememberUpdatedState(itemPx)
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(selectedIndex) {
        if (!dragging) {
            index = selectedIndex
            dragOffset = 0f
        }
    }

    fun wrapIndex(i: Int, size: Int): Int {
        if (size <= 0) return 0
        return ((i % size) + size) % size
    }

    fun commitIndex(next: Int) {
        val size = values.size
        if (size <= 0) return
        val wrapped = wrapIndex(next, size)
        index = wrapped
        dragOffset = 0f
        val picked = values[wrapped]
        if (abs(picked - selected) >= 0.05f) {
            onSelectedChange(picked)
        }
    }

    val dragState = rememberDraggableState { delta ->
        val list = valuesLatest.value
        val px = itemPxLatest.value
        val size = list.size
        if (!enabledLatest.value || size <= 0) return@rememberDraggableState
        var nextOffset = dragOffset - delta
        var nextIndex = index
        while (nextOffset >= px) {
            nextOffset -= px
            nextIndex = wrapIndex(nextIndex + 1, size)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        while (nextOffset <= -px) {
            nextOffset += px
            nextIndex = wrapIndex(nextIndex - 1, size)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        dragOffset = nextOffset
        index = nextIndex
    }

    val lockParentScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                return Offset(0f, available.y)
            }
        }
    }

    Box(
        modifier = modifier
            .height(itemHeight * visibleCount)
            .clipToBounds()
            .nestedScroll(lockParentScroll)
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                enabled = enabled,
                onDragStarted = { dragging = true },
                onDragStopped = {
                    dragging = false
                    val snap = when {
                        dragOffset > itemPx / 2f -> 1
                        dragOffset < -itemPx / 2f -> -1
                        else -> 0
                    }
                    commitIndex(index + snap)
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .height(itemHeight)
                .background(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(8.dp),
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, -dragOffset.roundToInt()) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val rows = visibleCount / 2
            for (row in -rows..rows) {
                val itemIndex = wrapIndex(index + row, values.size)
                val isCenter = row == 0
                val label = if (values.isNotEmpty()) format(values[itemIndex]) else ""
                Text(
                    text = label,
                    style = if (isCenter) {
                        ValueSmallTextStyle.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = if (isCenter) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .alpha(if (label.isEmpty()) 0f else if (isCenter) 1f else 0.4f)
                        .clickable(enabled = enabled && label.isNotEmpty()) {
                            if (isCenter) onCenterClick()
                            else commitIndex(itemIndex)
                        }
                        .padding(vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun ValueInputDialog(
    title: String,
    unit: String,
    initial: Float,
    minActive: Float,
    max: Float,
    allowOff: Boolean,
    decimal: Boolean,
    format: (Float) -> String,
    clamp: (Float) -> Float,
    onConfirm: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember {
        mutableStateOf(
            if (initial == 0f && allowOff) "0" else format(initial).let { raw ->
                if (raw == "OFF") "0" else raw
            },
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    val rangeHint = buildString {
        if (allowOff) append("0 = off, or ")
        if (decimal) {
            append("%.1f–%.1f %s".format(minActive, max, unit))
        } else {
            append("${minActive.toInt()}–${max.toInt()} $unit")
        }
    }

    fun commit() {
        val parsed = text.replace(',', '.').toFloatOrNull()
        if (parsed == null) {
            error = "Enter a number"
            return
        }
        onConfirm(clamp(parsed))
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set $title") },
        text = {
            Column {
                Text(
                    text = rangeHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }
                        error = null
                    },
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    suffix = { Text(unit) },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { commit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { commit() }) { Text("Set") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
