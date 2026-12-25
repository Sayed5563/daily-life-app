package app.dailylife.core.wake

import kotlin.random.Random

enum class WakeVibration { OFF, SHORT, NORMAL, STRONG }
enum class WakeTaskKind { NONE, MATHS, CODE, ORDER, QR }
enum class WakeLevel { EASY, MEDIUM, HARD }

/** Everything about an alarm beyond when it rings. The defaults are the plain alarm: loud, at once, stopped with one tap. */
data class WakeExtras(
    /** A sound of the user's own; null is the built-in one. */
    val sound: String? = null,
    val volume: Int = 100,
    /** Seconds from quiet to full; 0 is loud at once. */
    val fadeSeconds: Int = 0,
    val vibration: WakeVibration = WakeVibration.NORMAL,
    /** A gentle sound this many minutes before; 0 is none. */
    val preMinutes: Int = 0,
    /** Played once after Stop: null is none, [BUILT_IN] the app's own, or a sound of the user's. */
    val after: String? = null,
    val task: WakeTaskKind = WakeTaskKind.NONE,
    val level: WakeLevel = WakeLevel.EASY,
    val rounds: Int = 1,
    /** The sound before the alarm, null for the gentle built-in one, and how loud it is. */
    val preSound: String? = null,
    val preVolume: Int = PRE_VOLUME,
    /** How loud the sound after Stop is; null is as loud as the alarm. */
    val afterVolume: Int? = null,
    /** The sound after Stop has to play to its end. */
    val afterMust: Boolean = false,
    /** It stops by itself after this many minutes. */
    val ringMinutes: Int = RING_MINUTES,
    /** What the scanned code has to say; null takes any code. */
    val qr: String? = null,
) {
    /** The same with every number inside its range, whatever a file or an old version said. */
    fun sane() = copy(
        volume = volume.coerceIn(VolumeRange), fadeSeconds = if (fadeSeconds in Fades) fadeSeconds else 0,
        preMinutes = preMinutes.coerceIn(PreRange), rounds = rounds.coerceIn(RoundRange),
        preVolume = preVolume.coerceIn(VolumeRange), afterVolume = afterVolume?.coerceIn(VolumeRange),
        ringMinutes = if (ringMinutes in RingMinutes) ringMinutes else RING_MINUTES, qr = qr?.take(MAX_QR)?.ifBlank { null },
    )

    companion object {
        /** How several alarms sound that ring at once: as loud, as soon and as strongly as any of them asks. */
        fun together(all: List<WakeExtras>) = WakeExtras(
            sound = all.firstNotNullOfOrNull { it.sound }, volume = all.maxOfOrNull { it.volume } ?: 100,
            fadeSeconds = all.minOfOrNull { it.fadeSeconds } ?: 0, vibration = all.maxOfOrNull { it.vibration } ?: WakeVibration.NORMAL,
            ringMinutes = all.maxOfOrNull { it.ringMinutes } ?: RING_MINUTES,
        )

        /** The one whose task has to be done before Stop, or null: the longest of them. */
        fun hardest(all: List<WakeExtras>): WakeExtras? =
            all.filter { it.task != WakeTaskKind.NONE }.maxWithOrNull(compareBy({ it.task == WakeTaskKind.QR }, { it.rounds }, { it.level }))

        const val PRE_VOLUME = 35
        const val RING_MINUTES = 15
        val RingMinutes = listOf(5, 10, 15, 30)
        const val MAX_QR = 500
        const val BUILT_IN = "built-in"
        const val STEP = 10
        const val PRE_STEP = 5
        /** Never 0: a silent alarm is not an alarm. */
        val VolumeRange = 20..100
        val PreRange = 0..30
        val RoundRange = 1..5
        val Fades = listOf(0, 10, 30, 60, 300)
    }
}

/** One round of a wake-up task. */
sealed interface WakeTask {
    data class Maths(val question: String, val answer: Int) : WakeTask
    data class Code(val code: String) : WakeTask
    /** Press the numbers in the order of [target]; the buttons lie as in [layout]. */
    data class Order(val target: List<Int>, val layout: List<Int>) : WakeTask

    companion object {
        fun next(kind: WakeTaskKind, level: WakeLevel, random: Random = Random.Default): WakeTask? {
            val size = 4 + level.ordinal
            return when (kind) {
                WakeTaskKind.NONE, WakeTaskKind.QR -> null
                WakeTaskKind.MATHS -> maths(level, random)
                WakeTaskKind.CODE -> Code(List(size) { random.nextInt(10) }.joinToString(""))
                WakeTaskKind.ORDER -> (1..size).toList().let { Order(it.shuffled(random), it.shuffled(random)) }
            }
        }

        private fun maths(level: WakeLevel, r: Random): Maths = when (level) {
            WakeLevel.EASY -> plus(r.nextInt(2, 20), r.nextInt(2, 20))
            WakeLevel.MEDIUM -> when (r.nextInt(3)) {
                0 -> plus(r.nextInt(12, 50), r.nextInt(12, 50))
                1 -> (r.nextInt(30, 90) to r.nextInt(5, 30)).let { (a, b) -> Maths("$a − $b", a - b) }
                else -> (r.nextInt(3, 13) to r.nextInt(3, 13)).let { (a, b) -> Maths("$a × $b", a * b) }
            }
            WakeLevel.HARD -> Triple(r.nextInt(4, 15), r.nextInt(4, 15), r.nextInt(5, 41)).let { (a, b, c) -> Maths("$a × $b + $c", a * b + c) }
        }

        private fun plus(a: Int, b: Int) = Maths("$a + $b", a + b)
    }
}
