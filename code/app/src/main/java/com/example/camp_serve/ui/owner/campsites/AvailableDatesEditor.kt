// Lets owners manage campsite availability as date ranges.
package com.example.camp_serve.ui.owner.campsites

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

private const val MAX_AVAILABLE_DAYS = 3660
private val utc = TimeZone.getTimeZone("UTC")

private fun dateFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
    isLenient = false
    timeZone = utc
}

private fun parseDate(value: String): Calendar? {
    if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(value)) return null
    val parsed = runCatching { dateFormat().parse(value) }.getOrNull() ?: return null
    return Calendar.getInstance(utc).apply { time = parsed }
}

/** Expands an inclusive range to the stored individual dates, with a bounded size. */
internal fun expandAvailableDates(start: String, end: String): List<String>? {
    val current = parseDate(start) ?: return null
    val last = parseDate(end) ?: return null
    if (current.after(last)) return null
    val result = mutableListOf<String>()
    val formatter = dateFormat()
    while (!current.after(last)) {
        if (result.size >= MAX_AVAILABLE_DAYS) return null
        result.add(formatter.format(current.time))
        current.add(Calendar.DAY_OF_MONTH, 1)
    }
    return result
}

/** Groups consecutive stored dates for display; unrecognized entries remain visible. */
internal fun groupAvailableDates(dates: List<String>): List<List<String>> {
    val groups = mutableListOf<MutableList<String>>()
    for (date in dates.distinct().sorted()) {
        val previous = groups.lastOrNull()?.lastOrNull()?.let(::parseDate)
        val current = parseDate(date)
        if (previous != null && current != null) {
            previous.add(Calendar.DAY_OF_MONTH, 1)
        }
        if (previous != null && current != null && previous.timeInMillis == current.timeInMillis) {
            groups.last().add(date)
        } else {
            groups.add(mutableListOf(date))
        }
    }
    return groups
}

/** Formats stored nights as consecutive inclusive ranges. */
internal fun formatAvailableDates(dates: List<String>): String =
    groupAvailableDates(dates).joinToString(", ") { range ->
        if (range.size == 1) range.first() else "${range.first()} to ${range.last()}"
    }

/** Edits availability as inclusive ranges while retaining the existing date-list format. */
@Composable
fun AvailableDatesEditor(
    dates: List<String>,
    onDatesChange: (List<String>) -> Unit,
    start: String,
    onStartChange: (String) -> Unit,
    end: String,
    onEndChange: (String) -> Unit,
    enabled: Boolean = true
) {
    var error by remember { mutableStateOf<String?>(null) }
    Column {
        Text("Available dates (optional)")
        Text("Each range includes both the first and last available night.")
        groupAvailableDates(dates).forEach { range ->
            Row {
                Text(if (range.size == 1) range.first() else "${range.first()} to ${range.last()}", Modifier.weight(1f))
                TextButton(enabled = enabled, onClick = {
                    val removed = range.toSet()
                    onDatesChange(dates.filterNot { it in removed })
                }) { Text("Remove") }
            }
        }
        DateChoice("First available night", start, onStartChange, enabled)
        DateChoice("Last available night", end, onEndChange, enabled)
        Button(enabled = enabled, onClick = {
            val added = expandAvailableDates(start, end)
            val merged = added?.let { (dates + it).distinct().sorted() }
            if (merged == null || merged.size > MAX_AVAILABLE_DAYS) {
                error = "Choose a valid range of up to 3,660 available nights."
            } else {
                onDatesChange(merged)
                onStartChange("")
                onEndChange("")
                error = null
            }
        }) { Text("Add date range") }
        if (start.isNotEmpty() || end.isNotEmpty()) {
            TextButton(enabled = enabled, onClick = {
                onStartChange("")
                onEndChange("")
                error = null
            }) { Text("Clear selected dates") }
        }
        error?.let { Text(it) }
    }
}

@Composable
private fun DateChoice(label: String, value: String, onChange: (String) -> Unit, enabled: Boolean) {
    val context = LocalContext.current
    TextButton(enabled = enabled, modifier = Modifier.fillMaxWidth(), onClick = {
        val initial = parseDate(value) ?: Calendar.getInstance()
        DatePickerDialog(context, { _, year, month, day ->
            onChange(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day))
        }, initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH)).show()
    }) { Text(if (value.isEmpty()) "Select $label" else "$label: $value") }
}
