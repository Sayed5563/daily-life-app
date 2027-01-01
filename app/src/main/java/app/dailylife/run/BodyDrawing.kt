package app.dailylife.run

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.dailylife.R
import app.dailylife.core.train.Move
import app.dailylife.me.settings.SettingsPage
import app.dailylife.ui.components.ChoiceChip
import app.dailylife.ui.motion.LocalMotion
import app.dailylife.ui.theme.Accent
import app.dailylife.ui.theme.Ink
import app.dailylife.ui.theme.InkSecondary
import app.dailylife.ui.theme.Surface
import app.talktofit.exerciseplayer.Exercise
import app.talktofit.exerciseplayer.ExerciseLibrary
import app.talktofit.exerciseplayer.ExercisePlayerView
import app.talktofit.exerciseplayer.ExerciseSex
import app.talktofit.exerciseplayer.ExerciseTheme

/** A mistake that can be shown: its [id] and the [region] to look at are those of the clip. [fix]: what to do instead. */
internal class Slip(val id: String, val region: String, @StringRes val label: Int, @StringRes val fix: Int)

/** A group of muscles, in plain words. */
internal enum class Muscle(@StringRes val label: Int) {
    CHEST(R.string.train_muscle_chest),
    TRICEPS(R.string.train_muscle_triceps),
    BICEPS(R.string.train_muscle_biceps),
    FRONT_DELTS(R.string.train_muscle_front_delts),
    SIDE_DELTS(R.string.train_muscle_side_delts),
    REAR_DELTS(R.string.train_muscle_rear_delts),
    CORE(R.string.train_muscle_core),
    OBLIQUES(R.string.train_muscle_obliques),
    QUADS(R.string.train_muscle_quads),
    HAMSTRINGS(R.string.train_muscle_hamstrings),
    GLUTES(R.string.train_muscle_glutes),
    ADDUCTORS(R.string.train_muscle_adductors),
    ABDUCTORS(R.string.train_muscle_abductors),
    CALVES(R.string.train_muscle_calves),
    UPPER_BACK(R.string.train_muscle_upper_back),
    LATS(R.string.train_muscle_lats),
    LOWER_BACK(R.string.train_muscle_lower_back),
    TRAPS(R.string.train_muscle_traps),
    FOREARMS(R.string.train_muscle_forearms),
}

/** An exercise as a body in 3D, from assets/body. [muscles]: how hard each group works, in the order of the clip. [note]: where he does it in another way. */
internal class Body3d(val id: String, val frames: Int, val muscles: List<Pair<Muscle, Float>>, val slips: List<Slip>, @StringRes val note: Int? = null) {
    fun exercise(name: String) = Exercise(
        id, name, frames, 30, muscles.map { Exercise.Muscle("", it.second) }, slips.map { Exercise.Mistake(it.id, it.region, "") },
    )
}

/** Null for those that only have the drawn man. */
internal fun body(m: Move): Body3d? = when (m) {
    Move.WARM_ARMS -> Body3d(
        "arm-circles-front-back", 78, listOf(Muscle.SIDE_DELTS to 1.0f, Muscle.FRONT_DELTS to 0.7f, Muscle.REAR_DELTS to 0.7f, Muscle.TRAPS to 0.3f),
        listOf(
            Slip("arch", "back", R.string.train_slip_arch, R.string.train_fix_arch),
            Slip("neck", "neck", R.string.train_slip_neck, R.string.train_fix_neck),
        ),
    )
    Move.WARM_LUNGE -> Body3d(
        "forward-lunge", 168, listOf(Muscle.QUADS to 1.0f, Muscle.GLUTES to 0.9f, Muscle.HAMSTRINGS to 0.45f, Muscle.ADDUCTORS to 0.4f, Muscle.CALVES to 0.3f),
        listOf(
            Slip("knees", "knees", R.string.train_slip_knees, R.string.train_fix_knees),
            Slip("lean", "torso", R.string.train_slip_lean, R.string.train_fix_lean),
            Slip("half", "knees", R.string.train_slip_half_split, R.string.train_fix_half_split),
        ),
    )
    Move.SQUAT -> Body3d(
        "bodyweight-squat", 120, listOf(Muscle.QUADS to 1.0f, Muscle.GLUTES to 0.85f, Muscle.ADDUCTORS to 0.5f, Muscle.HAMSTRINGS to 0.35f),
        listOf(
            Slip("knees", "knees", R.string.train_slip_knees, R.string.train_fix_knees),
            Slip("heels", "feet", R.string.train_slip_heels, R.string.train_fix_heels),
            Slip("back", "back", R.string.train_slip_back, R.string.train_fix_back),
        ),
    )
    Move.PUSH_KNEES -> Body3d(
        "bodyweight-knee-push-ups", 90, listOf(Muscle.CHEST to 1.0f, Muscle.TRICEPS to 0.8f, Muscle.FRONT_DELTS to 0.7f, Muscle.CORE to 0.4f),
        listOf(
            Slip("sag", "hips", R.string.train_slip_sag, R.string.train_fix_sag),
            Slip("pike", "hips", R.string.train_slip_high, R.string.train_fix_high),
            Slip("half", "elbows", R.string.train_slip_half, R.string.train_fix_half),
        ),
    )
    Move.PUSH -> Body3d(
        "push-up", 90, listOf(Muscle.CHEST to 1.0f, Muscle.TRICEPS to 0.8f, Muscle.FRONT_DELTS to 0.7f, Muscle.CORE to 0.4f),
        listOf(
            Slip("sag", "hips", R.string.train_slip_sag, R.string.train_fix_sag),
            Slip("pike", "hips", R.string.train_slip_high, R.string.train_fix_high),
            Slip("half", "elbows", R.string.train_slip_half, R.string.train_fix_half),
        ),
    )
    Move.PUSH_FEET, Move.GYM_PUSH -> Body3d(
        "decline-push-up", 90, listOf(Muscle.CHEST to 0.9f, Muscle.FRONT_DELTS to 0.9f, Muscle.TRICEPS to 0.7f, Muscle.CORE to 0.5f),
        listOf(
            Slip("sag", "hips", R.string.train_slip_sag, R.string.train_fix_sag),
            Slip("pike", "hips", R.string.train_slip_high, R.string.train_fix_high),
            Slip("half", "elbows", R.string.train_slip_half, R.string.train_fix_half),
        ),
    )
    Move.BRIDGE -> Body3d(
        "glute-bridge", 96, listOf(Muscle.GLUTES to 1.0f, Muscle.HAMSTRINGS to 0.7f, Muscle.QUADS to 0.3f, Muscle.CORE to 0.3f),
        listOf(
            Slip("half", "hips", R.string.train_slip_half_bridge, R.string.train_fix_half_bridge),
            Slip("arch", "back", R.string.train_slip_arch, R.string.train_fix_arch),
        ),
    )
    Move.BRIDGE_ONE -> Body3d(
        "single-leg-glute-bridge", 96, listOf(Muscle.GLUTES to 1.0f, Muscle.HAMSTRINGS to 0.8f, Muscle.CORE to 0.4f, Muscle.ABDUCTORS to 0.3f),
        listOf(
            Slip("half", "hips", R.string.train_slip_half_bridge, R.string.train_fix_half_bridge),
            Slip("arch", "back", R.string.train_slip_arch, R.string.train_fix_arch),
        ),
    )
    Move.ROW -> Body3d(
        "towel-doorframe-row", 96, listOf(Muscle.UPPER_BACK to 1.0f, Muscle.LATS to 0.8f, Muscle.BICEPS to 0.7f, Muscle.REAR_DELTS to 0.5f, Muscle.FOREARMS to 0.5f),
        listOf(
            Slip("sag", "hips", R.string.train_slip_sag, R.string.train_fix_sag),
            Slip("half", "chest", R.string.train_slip_half_row, R.string.train_fix_half_row),
            Slip("neck", "neck", R.string.train_slip_neck, R.string.train_fix_neck),
        ),
    )
    Move.CALF_ONE -> Body3d(
        "single-leg-standing-calf-raise", 84, listOf(Muscle.CALVES to 1.0f),
        listOf(
            Slip("half", "feet", R.string.train_slip_half_calf, R.string.train_fix_half_calf),
            Slip("soft", "torso", R.string.train_slip_soft, R.string.train_fix_soft),
        ), R.string.train_note_step,
    )
    Move.CALF_STEP -> Body3d(
        "single-leg-standing-calf-raise", 84, listOf(Muscle.CALVES to 1.0f),
        listOf(
            Slip("half", "feet", R.string.train_slip_half_calf, R.string.train_fix_half_calf),
            Slip("soft", "torso", R.string.train_slip_soft, R.string.train_fix_soft),
        ),
    )
    Move.CALF_BENT -> Body3d(
        "bent-knee-soleus-raise", 84, listOf(Muscle.CALVES to 1.0f),
        listOf(
            Slip("half", "feet", R.string.train_slip_half_calf, R.string.train_fix_half_calf),
            Slip("soft", "torso", R.string.train_slip_soft, R.string.train_fix_soft),
        ), R.string.train_note_step,
    )
    Move.PLANK -> Body3d(
        "front-plank-on-elbows", 120, listOf(Muscle.CORE to 1.0f, Muscle.FRONT_DELTS to 0.4f, Muscle.GLUTES to 0.3f, Muscle.QUADS to 0.3f),
        listOf(
            Slip("sag", "hips", R.string.train_slip_sag, R.string.train_fix_sag),
            Slip("pike", "hips", R.string.train_slip_high, R.string.train_fix_high),
            Slip("neck", "neck", R.string.train_slip_neck, R.string.train_fix_neck),
        ),
    )
    Move.SPLIT -> Body3d(
        "dumbbell-goblet-split-squat", 114, listOf(Muscle.QUADS to 1.0f, Muscle.GLUTES to 0.9f, Muscle.HAMSTRINGS to 0.45f, Muscle.ADDUCTORS to 0.4f, Muscle.CALVES to 0.3f, Muscle.CORE to 0.3f),
        listOf(
            Slip("knees", "knees", R.string.train_slip_knees, R.string.train_fix_knees),
            Slip("lean", "torso", R.string.train_slip_lean, R.string.train_fix_lean),
            Slip("half", "knees", R.string.train_slip_half_split, R.string.train_fix_half_split),
        ),
    )
    Move.SPLIT_CHAIR, Move.GYM_SPLIT -> Body3d(
        "bulgarian-split-squat", 114, listOf(Muscle.QUADS to 1.0f, Muscle.GLUTES to 0.9f, Muscle.HAMSTRINGS to 0.45f, Muscle.ADDUCTORS to 0.4f, Muscle.CALVES to 0.3f),
        listOf(
            Slip("knees", "knees", R.string.train_slip_knees, R.string.train_fix_knees),
            Slip("lean", "torso", R.string.train_slip_lean, R.string.train_fix_lean),
            Slip("half", "knees", R.string.train_slip_half_split, R.string.train_fix_half_split),
        ),
    )
    Move.PIKE -> Body3d(
        "pike-push-up", 102, listOf(Muscle.FRONT_DELTS to 1.0f, Muscle.SIDE_DELTS to 0.6f, Muscle.TRICEPS to 0.8f, Muscle.TRAPS to 0.3f, Muscle.CORE to 0.3f),
        listOf(
            Slip("half", "elbows", R.string.train_slip_half_pike, R.string.train_fix_half_pike),
            Slip("flare", "elbows", R.string.train_slip_flare, R.string.train_fix_flare),
        ),
    )
    Move.SIDE -> Body3d(
        "elbow-side-plank", 120, listOf(Muscle.OBLIQUES to 1.0f, Muscle.CORE to 0.9f, Muscle.GLUTES to 0.4f, Muscle.ABDUCTORS to 0.5f),
        listOf(
            Slip("sag", "hips", R.string.train_slip_sag, R.string.train_fix_sag),
            Slip("roll", "torso", R.string.train_slip_roll, R.string.train_fix_roll),
            Slip("neck", "neck", R.string.train_slip_neck, R.string.train_fix_neck),
        ),
    )
    Move.GYM_ROW, Move.GYM_ROW_HIGH -> Body3d(
        "inverted-row", 96, listOf(Muscle.UPPER_BACK to 1.0f, Muscle.LATS to 0.8f, Muscle.REAR_DELTS to 0.7f, Muscle.BICEPS to 0.6f, Muscle.CORE to 0.4f),
        listOf(
            Slip("sag", "hips", R.string.train_slip_sag, R.string.train_fix_sag),
            Slip("half", "chest", R.string.train_slip_half_row, R.string.train_fix_half_row),
            Slip("neck", "neck", R.string.train_slip_neck, R.string.train_fix_neck),
        ),
    )
    Move.GYM_SPLIT_DB -> Body3d(
        "dumbbell-bulgarian-split-squat", 114, listOf(Muscle.QUADS to 1.0f, Muscle.GLUTES to 0.9f, Muscle.HAMSTRINGS to 0.45f, Muscle.ADDUCTORS to 0.4f, Muscle.CALVES to 0.3f, Muscle.FOREARMS to 0.3f),
        listOf(
            Slip("knees", "knees", R.string.train_slip_knees, R.string.train_fix_knees),
            Slip("lean", "torso", R.string.train_slip_lean, R.string.train_fix_lean),
            Slip("half", "knees", R.string.train_slip_half_split, R.string.train_fix_half_split),
        ),
    )
    Move.GYM_ONE_ROW -> Body3d(
        "dumbbell-single-arm-row", 96, listOf(Muscle.UPPER_BACK to 1.0f, Muscle.LATS to 0.9f, Muscle.REAR_DELTS to 0.6f, Muscle.BICEPS to 0.6f, Muscle.TRAPS to 0.5f, Muscle.LOWER_BACK to 0.4f),
        listOf(
            Slip("back", "back", R.string.train_slip_back, R.string.train_fix_back),
            Slip("swing", "back", R.string.train_slip_swing, R.string.train_fix_swing),
            Slip("half", "elbows", R.string.train_slip_half_pull, R.string.train_fix_half_pull),
        ),
    )
    Move.GYM_HINGE -> Body3d(
        "dumbbell-stiff-leg-deadlift", 120, listOf(Muscle.HAMSTRINGS to 1.0f, Muscle.GLUTES to 0.9f, Muscle.LOWER_BACK to 0.65f, Muscle.ADDUCTORS to 0.4f, Muscle.FOREARMS to 0.35f, Muscle.UPPER_BACK to 0.3f),
        listOf(
            Slip("back", "back", R.string.train_slip_back, R.string.train_fix_back),
            Slip("squat", "knees", R.string.train_slip_squat, R.string.train_fix_squat),
            Slip("over", "back", R.string.train_slip_over, R.string.train_fix_over),
        ),
    )
    else -> null
}

/** The player was made for Android 12 and later, and draws with OpenGL ES 3 (0: the phone doesn't say). */
@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
internal fun showsBodies(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && context.getSystemService(ActivityManager::class.java).deviceConfigurationInfo.reqGlEsVersion.let { it == 0 || it >= 0x30000 }

private fun Color.rgb() = toArgb() and 0xffffff

/** The body, moving. [turns]: a finger turns it, two make it bigger. [onFail]: it can't be shown on this phone. */
@RequiresApi(Build.VERSION_CODES.S)
@Composable
internal fun BodyDrawing(
    body: Body3d, name: String, slow: Boolean, moving: Boolean, modifier: Modifier = Modifier, slip: Slip? = null, turns: Boolean = false, onFail: () -> Unit,
) {
    val exercise = remember(body, name) { body.exercise(name) }
    val still = LocalMotion.current.reduced || !ValueAnimator.areAnimatorsEnabled()
    val ground = Surface.rgb()
    val look = remember(ground) { ExerciseTheme(ground, ground, ground, ExerciseTheme.SOFT_BLUE.rim, ExerciseTheme.SOFT_BLUE.body) }
    val accent = Accent.toArgb()
    AndroidView(
        factory = { ExercisePlayerView(it) },
        modifier = modifier,
        update = { view ->
            view.onError = { error -> Log.w("BodyDrawing", "No 3D body", error); onFail() }
            view.turns = turns
            view.theme = look
            view.accent = accent
            view.speed = if (slow) 0.5f else 1f
            view.playing = moving && !still
            val shown = view.tag as? Shown
            if (shown?.exercise != exercise) view.load(exercise, ExerciseSex.MALE, ExerciseLibrary(view.context.assets, "body"))
            if (shown?.slip != slip?.id) view.compare(slip?.let { s -> exercise.mistakes.first { it.id == s.id } })
            view.tag = Shown(exercise, slip?.id)
        },
    )
}

/** What the view was last asked for: an update comes for every change, but only another exercise has to load. */
private class Shown(val exercise: Exercise, val slip: String?)

/** How to do an exercise: the body from all sides, the right way, and what often goes wrong. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HowScreen(move: Move, onBack: () -> Unit) {
    val name = stringResource(moveName(move))
    val body = remember(move) { body(move) }
    var failed by remember { mutableStateOf(false) }
    var slow by rememberSaveable { mutableStateOf(false) }
    var wrong by rememberSaveable { mutableStateOf<String?>(null) }
    val slip = body?.slips?.firstOrNull { it.id == wrong }
    SettingsPage(name, "train_how", onBack) {
        Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val able = showsBodies(LocalContext.current)
            val can = body != null && able && !failed
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Surface).padding(8.dp)) {
                if (can && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BodyDrawing(body!!, name, slow, true, Modifier.fillMaxWidth().height(340.dp).testTag("train_body"), slip, turns = true) { failed = true }
                else if (film(move) != null) MoveDrawing(move, slow, true, Modifier.fillMaxWidth().height(224.dp).testTag("train_picture"))
            }
            if (can) Text(stringResource(R.string.train_turn), style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (can) {
                    ChoiceChip(stringResource(R.string.train_right), slip == null, "train_right") { wrong = null }
                    body!!.slips.forEach { s -> ChoiceChip(stringResource(s.label), slip == s, "train_slip_${s.id}") { wrong = s.id } }
                }
                ChoiceChip(stringResource(R.string.train_slowly), slow, "train_slow", Role.Checkbox) { slow = !slow }
            }
            Text(
                stringResource(if (can && slip != null) slip.fix else moveTip(move)), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Ink,
                modifier = Modifier.testTag("train_how_tip"),
            )
            if (can) body!!.note?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyLarge, color = InkSecondary) }
            if (body != null) Text(works(body), style = MaterialTheme.typography.bodyLarge, color = InkSecondary, modifier = Modifier.testTag("train_works"))
        }
    }
}

@Composable
private fun works(body: Body3d): String {
    val comma = stringResource(R.string.train_comma)
    val (most, also) = body.muscles.partition { it.second >= MOST }.toList().map { all -> all.map { stringResource(it.first.label) }.joinToString(comma) }
    return stringResource(R.string.train_works_most, most) + if (also.isEmpty()) "" else " " + stringResource(R.string.train_works_also, also)
}

private const val MOST = 0.7f
