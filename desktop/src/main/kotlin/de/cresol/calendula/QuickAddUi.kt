package de.cresol.calendula

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.cresol.calendula.core.quickadd.QuickAddParse
import java.time.LocalDate

/**
 * One-line event entry: type a title with `@date`, `@time` or `@14-15` and
 * `+calendar`; chips preview where it lands. Enter or the tick saves it,
 * Expand opens the full editor with what is typed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickAddBar(
    text: String,
    parse: QuickAddParse<QuickAddTarget>,
    defaultDate: LocalDate,
    onTextChange: (String) -> Unit,
    onSubmit: (QuickAddParse<QuickAddTarget>) -> Unit,
    onExpand: (QuickAddParse<QuickAddTarget>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val canSubmit = parse.title.isNotBlank()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(modifier = modifier.fillMaxWidth()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp),
        ) {
            val locale = LocalFormatLocale.current
            val use24Hour = LocalUse24HourFormat.current
            val day = formatWeekdayMonthDay(parse.due?.date ?: defaultDate, locale)
            val start = parse.due?.time?.let { formatClockTime(it, use24Hour, locale) }
            val end = parse.due?.endTime?.let { formatClockTime(it, use24Hour, locale) }
            val dueLabel =
                when {
                    start == null -> day
                    end == null -> "$day · $start"
                    else -> "$day · $start–$end"
                }
            QuickChip(
                label = dueLabel,
                leading = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp)) },
                highlighted = parse.due != null,
            )
            parse.list?.let { target ->
                QuickChip(
                    label = target.name,
                    leading = {
                        Box(
                            Modifier
                                .size(10.dp)
                                .background(Color(target.colorArgb), CircleShape),
                        )
                    },
                    highlighted = true,
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
            ) {
                Icon(
                    Icons.Default.Event,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                InlineTextField(
                    value = text,
                    onValueChange = onTextChange,
                    placeholder = "New event — try @tomorrow 14:00 +Calendar",
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier =
                        Modifier
                            .weight(1f)
                            .focusRequester(focus)
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.Enter) {
                                    if (canSubmit) {
                                        onSubmit(parse)
                                    } else {
                                        onExpand(parse)
                                    }
                                    true
                                } else {
                                    false
                                }
                            },
                )
                IconButton(onClick = { onExpand(parse) }) {
                    Icon(Icons.Default.OpenInFull, contentDescription = "Open full editor")
                }
                IconButton(onClick = { onSubmit(parse) }, enabled = canSubmit) {
                    Icon(Icons.Default.Check, contentDescription = "Add event")
                }
            }
        }
    }
}

@Composable
private fun QuickChip(
    label: String,
    leading: @Composable () -> Unit,
    highlighted: Boolean,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color =
            if (highlighted) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        contentColor =
            if (highlighted) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = 32.dp).padding(horizontal = 8.dp),
        ) {
            leading()
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
