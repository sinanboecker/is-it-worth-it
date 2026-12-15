package com.isitworthit.app.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isitworthit.app.data.Repository
import com.isitworthit.app.data.errorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

// One price for several things: bundles, and PC parts bought or sold together.

const val PROPORTIONAL = "proportional"
const val EQUAL = "equal"
const val MANUAL = "manual"

fun splitOptions(proportional: String) =
    listOf(EQUAL to "Equal shares", PROPORTIONAL to proportional, MANUAL to "Manual")

/** The share of each row, or why the price can't be split like this. */
class Split(val shares: List<Int>?, val error: String?) {
    /** Nothing to split, or a split that works. */
    fun isValid(rows: Int) = rows == 0 || shares?.size == rows
}

/** Asks the server for the shares while a price is being edited. */
@Composable
fun rememberSplit(repository: Repository, total: Int?, mode: String, references: List<Int?>, manual: List<Int?>): Split {
    var split by remember { mutableStateOf(Split(null, null)) }
    LaunchedEffect(total, mode, references, manual) {
        split = Split(null, null)
        if (total == null || references.isEmpty()) return@LaunchedEffect
        delay(250) // typing
        split = try {
            Split(repository.previewSplit(total, mode, references, manual), null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Split(null, errorMessage(e))
        }
    }
    return split
}

/** A row of the price split: tap to edit, with its share and a button to take it out. */
@Composable
fun SplitRow(title: String, detail: String?, share: Int?, onRemove: (() -> Unit)?, onClick: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f)) { EntryRow(title, detail, share?.let { money(it) } ?: "", onClick = onClick) }
        if (onRemove != null) {
            IconButton(onClick = onRemove) { Icon(Icons.Default.Close, contentDescription = "Remove $title", Modifier.size(18.dp)) }
        }
    }
}

@Composable
fun SplitError(split: Split) {
    split.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}
