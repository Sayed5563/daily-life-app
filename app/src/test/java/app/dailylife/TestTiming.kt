package app.dailylife

/**
 * Upper bound for every wait in the UI tests. Waits end on their condition, never on this
 * deadline; it only stops a genuinely hung test. A short wall-clock deadline fails on a loaded
 * machine even when the code is right, so keep it generous.
 */
const val HANG_GUARD_MS = 120_000L
