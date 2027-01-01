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

/** An exercise as a body in 3D, from assets/body. [muscles]: how hard each group works, in the order of the clip. */
internal class Body3d(val id: String, val frames: Int, val muscles: List<Float>, @StringRes val works: Int, val slips: List<Slip>) {
    fun exercise(name: String) = Exercise(
        id, name, frames, 30, muscles.map { Exercise.Muscle("", it) }, slips.map { Exercise.Mistake(it.id, it.region, "") },
    )
}

/** Null for those that only have the drawn man. */
internal fun body(m: Move): Body3d? = when (m) {
    Move.PUSH -> Body3d(
        "push-up", 90, listOf(1f, 0.8f, 0.7f, 0.4f), R.string.train_works_push,
        listOf(
            Slip("sag", "hips", R.string.train_slip_sag, R.string.train_fix_sag),
            Slip("pike", "hips", R.string.train_slip_high, R.string.train_fix_high),
            Slip("half", "elbows", R.string.train_slip_half, R.string.train_fix_half),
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
                else MoveDrawing(move, slow, true, Modifier.fillMaxWidth().height(224.dp).testTag("train_picture"))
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
            if (body != null) Text(stringResource(body.works), style = MaterialTheme.typography.bodyLarge, color = InkSecondary)
        }
    }
}
