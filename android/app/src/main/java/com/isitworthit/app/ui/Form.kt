package com.isitworthit.app.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.errorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

// Every "add" and "edit" in the app is a full-screen form on top of the current page. A form is described by its
// fields; the values are kept as text and turned into the JSON body the API expects when it is saved.

enum class FieldKind { Text, Lines, Url, Money, Number, Int, Date, Switch, Choice, Id, Suggest, Rating }

typealias FormValues = Map<String, String>

/**
 * One input. [key] is the JSON name in the request body, [options] are value/label pairs for a choice ([FieldKind.Id]
 * is a choice whose value is a number, [FieldKind.Suggest] is free text with the options as suggestions). An optional field left blank is sent as null.
 */
class FormField(
    val key: String,
    val label: String,
    val kind: FieldKind = FieldKind.Text,
    val required: Boolean = false,
    val options: List<Pair<String, String>> = emptyList(),
    val hint: String? = null,
    val enabled: (FormValues) -> Boolean = { true },
    val visible: (FormValues) -> Boolean = { true },
) {
    fun isValid(value: String?): Boolean = when {
        value.isNullOrBlank() -> !required
        kind == FieldKind.Money -> parseCents(value) != null
        kind == FieldKind.Number -> parseNumber(value) != null
        kind == FieldKind.Int -> value.trim().toIntOrNull() != null
        kind == FieldKind.Url -> value.trim().matches(Regex("https?://\\S+"))
        else -> true
    }

    fun toJson(value: String?): JsonElement = when {
        kind == FieldKind.Switch -> JsonPrimitive(value == "true")
        value.isNullOrBlank() -> JsonNull
        kind == FieldKind.Money -> JsonPrimitive(parseCents(value))
        kind == FieldKind.Number || kind == FieldKind.Rating -> JsonPrimitive(parseNumber(value))
        kind == FieldKind.Id || kind == FieldKind.Int -> JsonPrimitive(value.trim().toInt())
        else -> JsonPrimitive(value.trim())
    }
}

fun parseNumber(input: String): Double? = input.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 }

/** Cents as text for a money field: 1299 → `12,99`. */
fun centsText(cents: Int?): String = cents?.let { "%d,%02d".format(it / 100, it % 100) } ?: ""

/** A number as text for a number field, without a needless `,0`. */
fun numberText(value: Double?): String =
    value?.let { if (it == it.toLong().toDouble()) "${it.toLong()}" else "$it".replace('.', ',') } ?: ""

/** The request body for [values]; fields that aren't shown are left out. */
fun formBody(fields: List<FormField>, values: FormValues): JsonObject =
    JsonObject(fields.filter { it.visible(values) }.associate { it.key to it.toJson(values[it.key]) })

fun formValid(fields: List<FormField>, values: FormValues): Boolean =
    fields.filter { it.visible(values) }.all { it.isValid(values[it.key]) }

/** A text value of a form's body. */
fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull

/** A whole-number value of a form's body. */
fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull

/** What a delete button asks before it runs. */
class Delete(val question: String, val detail: String?, val action: suspend () -> Unit)

/** The full-screen pages on top of the app; the last one is in front. */
class Overlays {
    private var nextId = 0
    val pages = mutableStateListOf<Pair<Int, @Composable (close: () -> Unit) -> Unit>>()

    fun open(page: @Composable (close: () -> Unit) -> Unit) {
        pages.add(nextId++ to page)
    }

    /** A form; [save] gets the request body and closes the form unless it throws. */
    fun form(
        title: String,
        fields: List<FormField>,
        initial: FormValues = emptyMap(),
        saveLabel: String = "Save",
        delete: Delete? = null,
        onChange: (changed: String, values: FormValues) -> FormValues = { _, values -> values },
        valid: (FormValues) -> Boolean = { true },
        footer: (@Composable (close: () -> Unit) -> Unit)? = null,
        save: suspend (JsonObject) -> Unit,
    ) = open { close ->
        var values by remember { mutableStateOf(initial) }
        FormPage(
            title = title,
            close = close,
            canSave = formValid(fields, values) && valid(values),
            saveLabel = saveLabel,
            delete = delete,
            save = { save(formBody(fields, values)) },
        ) {
            FormFields(fields, values) { key, value -> values = onChange(key, values + (key to value)) }
            footer?.invoke(close)
        }
    }
}

val LocalOverlays = staticCompositionLocalOf<Overlays> { error("no overlays") }

@Composable
fun OverlayHost(overlays: Overlays) {
    overlays.pages.forEach { page ->
        key(page.first) {
            val close: () -> Unit = { overlays.pages.remove(page) }
            BackHandler(onBack = close)
            Surface(Modifier.fillMaxSize()) { page.second(close) }
        }
    }
}

/** The frame of a full-screen form: title, close, delete and save, with the error of a failed save. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormPage(
    title: String,
    close: () -> Unit,
    canSave: Boolean,
    saveLabel: String = "Save",
    delete: Delete? = null,
    /** Shown after saving, where the page below doesn't show the result. */
    success: String? = null,
    save: suspend () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }

    fun run(success: String? = null, action: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                action()
                close()
                success?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = errorMessage(e)
            } finally {
                busy = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = close) { Icon(Icons.Default.Close, contentDescription = "Cancel") } },
                actions = {
                    if (delete != null) {
                        IconButton(onClick = { deleting = true }, enabled = !busy) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                    }
                    TextButton(onClick = { run(success, save) }, enabled = canSave && !busy) { Text(saveLabel) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            content()
        }
    }
    if (deleting && delete != null) {
        ConfirmDialog(delete.question, delete.detail, "Delete", onDismiss = { deleting = false }) { run(action = delete.action) }
    }
}

@Composable
fun ConfirmDialog(question: String, detail: String?, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(question) },
        text = detail?.let { { Text(it) } },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun FormFields(fields: List<FormField>, values: FormValues, set: (String, String) -> Unit) {
    fields.filter { it.visible(values) }.forEach { field ->
        val value = values[field.key] ?: ""
        val enabled = field.enabled(values)
        val change = { v: String -> set(field.key, v) }
        val label = if (field.required || field.kind == FieldKind.Switch) field.label else "${field.label} (optional)"
        Column {
            when (field.kind) {
                FieldKind.Money -> MoneyField(label, value, change, Modifier.fillMaxWidth(), enabled)
                FieldKind.Date -> DateField(label, value, change, Modifier.fillMaxWidth(), enabled, clearable = !field.required)
                FieldKind.Suggest -> SuggestField(label, value, field.options.map { it.first }, change)
                FieldKind.Rating -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(field.label, Modifier.weight(1f))
                    Stars(parseNumber(value)) { change(numberText(it)) }
                }
                FieldKind.Switch -> Row(
                    Modifier.toggleable(value == "true", enabled, Role.Switch) { change("$it") },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, Modifier.weight(1f))
                    Switch(checked = value == "true", onCheckedChange = null, enabled = enabled)
                }
                FieldKind.Choice, FieldKind.Id -> {
                    // an optional choice can be taken back
                    val options = if (field.required) field.options else listOf("" to "–") + field.options
                    Dropdown(
                        label, options.find { it.first == value }?.second ?: "", options.map { it.second },
                        enabled = enabled, onPick = { change(options[it].first) },
                    )
                }
                else -> OutlinedTextField(
                    value = value,
                    onValueChange = change,
                    label = { Text(label) },
                    enabled = enabled,
                    singleLine = field.kind != FieldKind.Lines,
                    minLines = if (field.kind == FieldKind.Lines) 3 else 1,
                    isError = value.isNotBlank() && !field.isValid(value),
                    keyboardOptions = when (field.kind) {
                        FieldKind.Number -> KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        FieldKind.Int -> KeyboardOptions(keyboardType = KeyboardType.Number)
                        FieldKind.Url -> KeyboardOptions(keyboardType = KeyboardType.Uri)
                        else -> KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            field.hint?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Runs an action from a button and shows its outcome as a short message. */
class Actions(private val scope: CoroutineScope, private val context: Context) {
    fun run(success: String? = null, action: suspend () -> Unit) {
        scope.launch {
            val message = try {
                action()
                success
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage(e)
            }
            message?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        }
    }
}

@Composable
fun rememberActions(): Actions {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    return remember(scope, context) { Actions(scope, context) }
}
