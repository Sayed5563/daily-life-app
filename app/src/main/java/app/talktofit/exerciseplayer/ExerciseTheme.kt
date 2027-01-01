package app.talktofit.exerciseplayer

/** Colours of the body, the light and the backdrop: from behind the body to the edge. In the original a fixed list, here the app's own. */
class ExerciseTheme(internal val halo: Int, internal val middle: Int, internal val edge: Int, internal val rim: Int, internal val body: Int) {
    companion object {
        /** Until the app gives its colours. */
        val SOFT_BLUE = ExerciseTheme(halo = 0xffffff, middle = 0xe2ecfa, edge = 0xeff4fa, rim = 0x73b0ff, body = 0xcad5e1)
    }
}
