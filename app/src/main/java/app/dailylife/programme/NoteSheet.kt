package app.dailylife.programme

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dailylife.R
import app.dailylife.ui.components.PrimaryPill
import app.dailylife.ui.components.SecondaryPill
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Area
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.cardTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Decodes a stored photo no larger than about [maxEdge] px on its long side; null while loading or if unreadable. */
@Composable
internal fun rememberPhoto(photos: PhotoStore, name: String?, maxEdge: Int): Bitmap? {
    val state = produceState<Bitmap?>(null, name) {
        value = if (name == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val f = photos.file(name)
                val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(f.path, b)
                var sample = 1
                while (maxOf(b.outWidth, b.outHeight) / (sample * 2) >= maxEdge) sample *= 2
                BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
            }.getOrNull()
        }
    }
    return state.value
}

/**
 * Today's note and photo. Marking Done opens this; Skip closes it with nothing added. The photo comes from the system
 * photo picker (no storage permission) and is copied, downsized, into the app's private files.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteSheet(
    day: Int,
    area: Area,
    initialNote: String?,
    initialPhoto: String?,
    photos: PhotoStore,
    onSave: (note: String?, photo: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var note by remember { mutableStateOf(initialNote.orEmpty()) }
    var photo by remember { mutableStateOf(initialPhoto) }
    var failed by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun close() {
        // A photo picked in this sheet but not saved must not stay behind.
        photo?.takeIf { it != initialPhoto }?.let(photos::delete)
        onDismiss()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val saved = context.contentResolver.openInputStream(uri)?.let { photos.save(it) }
            if (saved == null) failed = true else {
                failed = false
                photo?.takeIf { it != initialPhoto }?.let(photos::delete)
                photo = saved
            }
        }
    }

    ModalBottomSheet(onDismissRequest = ::close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp).testTag("note_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.note_sheet_title, day), style = MaterialTheme.typography.cardTitle, color = Ink)
            OutlinedTextField(
                value = note, onValueChange = { note = it },
                label = { Text(stringResource(R.string.note_hint)) },
                minLines = 3, maxLines = 6,
                modifier = Modifier.fillMaxWidth().testTag("note_input"),
            )
            val bitmap = rememberPhoto(photos, photo, 800)
            if (bitmap != null) {
                Image(
                    bitmap.asImageBitmap(), stringResource(R.string.note_photo_desc, day), contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(16.dp)).testTag("note_photo"),
                )
            }
            if (failed) Text(stringResource(R.string.note_photo_failed), fontSize = 13.sp, color = InkSecondary, modifier = Modifier.testTag("note_photo_failed"))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                SecondaryPill(
                    stringResource(if (photo == null) R.string.note_add_photo else R.string.note_change_photo), area,
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f).testTag("note_add_photo"),
                )
                if (photo != null) {
                    Text(
                        stringResource(R.string.note_remove_photo), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkSecondary,
                        modifier = Modifier.tap({
                            photo?.takeIf { it != initialPhoto }?.let(photos::delete)
                            photo = null
                        }, role = Role.Button).padding(12.dp).testTag("note_remove_photo"),
                    )
                }
            }
            PrimaryPill(
                stringResource(R.string.note_save),
                onClick = { onSave(note.trim().ifEmpty { null }, photo) },
                modifier = Modifier.fillMaxWidth().testTag("note_save"),
            )
            Text(
                stringResource(R.string.note_skip), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = InkSecondary,
                modifier = Modifier.fillMaxWidth().tap(::close, role = Role.Button).padding(12.dp).testTag("note_skip"),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
