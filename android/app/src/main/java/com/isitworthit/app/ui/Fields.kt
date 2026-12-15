package com.isitworthit.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.ceil

/** `12,99` or `12.99` → 1299 cents; null for anything that isn't a non-negative amount. */
fun parseCents(input: String): Int? = input.trim().replace(',', '.').toBigDecimalOrNull()
    ?.takeIf { it.signum() >= 0 }
    ?.let { it.multiply(BigDecimal(100)).toInt() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Dropdown(label: String, value: String, options: List<String>, enabled: Boolean = true, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it && enabled }) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(text = { Text(option) }, onClick = { onPick(index); open = false })
            }
        }
    }
}

/** Free text with suggestions, e.g. the stores already used. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuggestField(label: String, value: String, suggestions: List<String>, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val matches = suggestions.filter { it.contains(value.trim(), ignoreCase = true) && !it.equals(value.trim(), ignoreCase = true) }
    ExposedDropdownMenuBox(expanded = open && matches.isNotEmpty(), onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it); open = true },
            label = { Text(label) },
            singleLine = true,
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = open && matches.isNotEmpty(), onDismissRequest = { open = false }) {
            matches.take(8).forEach { s ->
                DropdownMenuItem(text = { Text(s) }, onClick = { onChange(s); open = false })
            }
        }
    }
}

@Composable
fun MoneyField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier, enabled: Boolean = true) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        enabled = enabled,
        suffix = { Text("€") },
        singleLine = true,
        isError = value.isNotBlank() && parseCents(value) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    iso: String,
    onChange: (String) -> Unit,
    modifier: Modifier,
    enabled: Boolean = true,
    clearable: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = if (iso.isBlank()) "" else date(iso),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
        )
        // The read-only field swallows taps; this layer opens the picker instead.
        Box(
            Modifier.matchParentSize()
                .semantics { contentDescription = if (iso.isBlank()) label else "$label: ${date(iso)}" }
                .clickable(enabled = enabled, role = Role.Button) { open = true },
        )
    }
    if (open) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = (if (iso.isBlank()) LocalDate.now() else LocalDate.parse(iso)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                    open = false
                }) { Text("OK") }
            },
            dismissButton = {
                if (clearable && iso.isNotBlank()) TextButton(onClick = { onChange(""); open = false }) { Text("Clear") }
                TextButton(onClick = { open = false }) { Text("Cancel") }
            },
        ) { DatePicker(picker) }
    }
}

/** Half-star rating: tap a star's left half for a half, its right half for the whole; tap the current rating to clear it. */
@Composable
fun Stars(value: Double?, size: Dp = 32.dp, onChange: (Double?) -> Unit) {
    Row(
        Modifier
            .semantics { contentDescription = value?.let { "Rating ${numberText(it)} of 5" } ?: "Not rated" }
            .pointerInput(value) {
                detectTapGestures { offset ->
                    val tapped = (ceil(offset.x / this.size.width * 10) / 2).toDouble().coerceIn(0.5, 5.0)
                    onChange(if (tapped == value) null else tapped)
                }
            },
    ) {
        (1..5).forEach { star ->
            val icon = when {
                (value ?: 0.0) >= star -> Icons.Default.Star
                (value ?: 0.0) >= star - 0.5 -> Icons.AutoMirrored.Filled.StarHalf
                else -> Icons.Default.StarBorder
            }
            Icon(icon, contentDescription = null, tint = StarYellow, modifier = Modifier.size(size))
        }
    }
}
