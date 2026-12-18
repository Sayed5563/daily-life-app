package app.dailylife.grow

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.dailylife.R
import app.dailylife.ui.motion.tap
import app.dailylife.ui.theme.Slate
import app.dailylife.ui.theme.TabSelected
import app.dailylife.ui.theme.TextDisabled

/** A skill the sheet will accept. */
data class NewSkill(val name: String, val steps: List<String>)

/** A trimmed non-blank name and 1..20 steps, one per line with blank lines dropped; null when anything is wrong. */
fun parseNewSkill(name: String, stepsText: String): NewSkill? {
    val n = name.trim()
    val steps = stepsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (n.isEmpty() || steps.isEmpty() || steps.size > MAX_SKILL_STEPS) return null
    return NewSkill(n, steps)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSkillSheet(onSave: (NewSkill) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    val parsed = parseNewSkill(name, steps)
    val tooMany = steps.lines().count { it.isNotBlank() } > MAX_SKILL_STEPS

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.skill_sheet_title), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = name, onValueChange = { name = it }, singleLine = true,
                label = { Text(stringResource(R.string.skill_name_label)) },
                modifier = Modifier.fillMaxWidth().testTag("skill_name"),
            )
            OutlinedTextField(
                value = steps, onValueChange = { steps = it }, minLines = 4, isError = tooMany,
                label = { Text(stringResource(R.string.skill_steps_label)) },
                supportingText = if (tooMany) ({ Text(stringResource(R.string.skill_too_many_steps)) }) else null,
                modifier = Modifier.fillMaxWidth().testTag("skill_steps"),
            )
            Box(
                Modifier.tap({
                        onSave(parsed!!)
                        onDismiss()
                    }, enabled = parsed != null, focusShape = CircleShape).fillMaxWidth().clip(CircleShape)
                    .background(if (parsed != null) Slate else TabSelected)
                    
                    .padding(vertical = 14.dp).testTag("skill_save"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.skill_save),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (parsed != null) Color.White else TextDisabled,
                )
            }
        }
    }
}
