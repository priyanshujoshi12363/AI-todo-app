package com.example.voicetodo.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

val DAY_LETTERS = DayOfWeek.entries.map { it.getDisplayName(TextStyle.NARROW, Locale.ENGLISH) }

fun clock(min: Int): String {
    val m = min % 1440
    val h = m / 60
    return "%d:%02d %s".format(Locale.ENGLISH, if (h % 12 == 0) 12 else h % 12, m % 60, if (h < 12) "am" else "pm")
}

fun duration(min: Int): String = when {
    min < 60 -> "$min min"
    min % 60 == 0 -> "${min / 60} h"
    else -> "${min / 60} h ${min % 60} min"
}

/** Current time, ticking exactly on each second. Read it as low in the tree as possible. */
@Composable
fun rememberNow(everyMinute: Boolean = false) = produceState(LocalDateTime.now(), everyMinute) {
    while (true) {
        value = LocalDateTime.now()
        val step = if (everyMinute) 60_000L else 1000L
        delay(step - System.currentTimeMillis() % step)
    }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = MaterialTheme.colorScheme.surface,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(shape = RoundedCornerShape(20.dp), color = color, contentColor = MaterialTheme.colorScheme.onSurface, modifier = modifier.fillMaxWidth()) {
        Column((if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(padding), content = content)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        trailing()
    }
}

@Composable
fun Quiet(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) = Text(
    text, modifier, style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = align
)

/** Round tick with a small spring and a haptic tap. */
@Composable
fun Tick(checked: Boolean, label: String, color: Color = MaterialTheme.colorScheme.primary, onChange: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val fill by animateColorAsState(if (checked) color else Color.Transparent, label = "tick")
    val pop by animateFloatAsState(if (checked) 1f else 0.4f, spring(Spring.DampingRatioMediumBouncy), label = "pop")
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .toggleable(checked, role = Role.Checkbox) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress); onChange()
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(fill)
                .border(2.dp, if (checked) color else MaterialTheme.colorScheme.outline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (checked) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp).scale(pop), tint = MaterialTheme.colorScheme.background)
        }
    }
}

@Composable
fun Meter(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessLow), label = "meter")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(CircleShape).background(color))
    }
}

@Composable
fun Pill(
    text: String, selected: Boolean, modifier: Modifier = Modifier,
    dot: Color? = null, icon: ImageVector? = null, onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) scheme.onSurface else scheme.surfaceVariant, label = "pill")
    val fg by animateColorAsState(if (selected) scheme.surface else scheme.onSurfaceVariant, label = "pillText")
    Row(
        modifier.height(40.dp).clip(CircleShape).background(bg)
            .selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        if (dot != null) Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = fg)
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
    }
}

@Composable
fun <T> Pills(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) { options.forEach { o -> Pill(label(o), o == selected) { onSelect(o) } } }
}

@Composable
fun DayPicker(days: Int, onChange: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        DAY_LETTERS.forEachIndexed { i, l ->
            val on = days and (1 shl i) != 0
            Box(
                Modifier.size(42.dp).clip(CircleShape)
                    .background(if (on) scheme.primary else scheme.surfaceVariant)
                    .toggleable(on, role = Role.Checkbox) { onChange(days xor (1 shl i)) }
                    .semantics { contentDescription = DayOfWeek.of(i + 1).getDisplayName(TextStyle.FULL, Locale.ENGLISH) },
                contentAlignment = Alignment.Center
            ) { Text(l, color = if (on) scheme.onPrimary else scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    placeholder: String? = null, lines: Int = 1
) = OutlinedTextField(
    value, onChange, modifier.fillMaxWidth(), label = { Text(label) },
    placeholder = placeholder?.let { { Text(it) } },
    singleLine = lines == 1, minLines = lines, shape = RoundedCornerShape(14.dp)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            content()
        }
    }
}

@Composable
fun <T> rememberEditing() = remember { mutableStateOf<T?>(null) }

@Composable
fun Modifier.horizontalScrollable() = this.horizontalScroll(rememberScrollState())
