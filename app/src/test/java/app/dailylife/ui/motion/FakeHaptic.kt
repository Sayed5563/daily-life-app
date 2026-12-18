package app.dailylife.ui.motion

/** Counts the ticks that important taps ask for. */
class FakeHaptic : Haptic {
    var ticks = 0
        private set

    override fun tick() { ticks++ }
}
