package app.dailylife.reading

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.cardTitle

/** A book the sheet will accept. */
data class NewBook(val title: String, val totalPages: Int, val currentPage: Int)

/**
 * Checks what was typed: a non-blank title, total pages as a positive whole number, and a current page
 * (blank means 0) from 0 up to the total. Null when anything is wrong.
 */
fun parseNewBook(title: String, totalText: String, currentText: String): NewBook? {
    val name = title.trim()
    val total = totalText.trim().toIntOrNull()?.takeIf { it > 0 } ?: return null
    val current = if (currentText.isBlank()) 0 else currentText.trim().toIntOrNull() ?: return null
    if (name.isEmpty() || current !in 0..total) return null
    return NewBook(name, total, current)
}

/** Add the book being read; it becomes the current book. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookSheet(onSave: (NewBook) -> Unit, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var current by remember { mutableStateOf("") }
    val parsed = parseNewBook(title, total, current)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.book_sheet_title), style = MaterialTheme.typography.cardTitle, color = Ink)
            OutlinedTextField(
                value = title, onValueChange = { title = it }, singleLine = true,
                label = { Text(stringResource(R.string.book_title_label)) },
                modifier = Modifier.fillMaxWidth().testTag("book_title"),
            )
            OutlinedTextField(
                value = total, onValueChange = { total = it }, singleLine = true,
                isError = total.isNotEmpty() && total.trim().toIntOrNull()?.let { it > 0 } != true,
                label = { Text(stringResource(R.string.book_total_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("book_total"),
            )
            OutlinedTextField(
                value = current, onValueChange = { current = it }, singleLine = true,
                isError = current.isNotBlank() && parsed == null && total.isNotBlank() && title.isNotBlank(),
                label = { Text(stringResource(R.string.book_current_label)) },
                placeholder = { Text("0") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("book_current"),
            )
            PrimaryPill(
                stringResource(R.string.book_save),
                {
                    onSave(parsed!!)
                    onDismiss()
                },
                Modifier.fillMaxWidth().testTag("book_save"), enabled = parsed != null,
            )
        }
    }
}
