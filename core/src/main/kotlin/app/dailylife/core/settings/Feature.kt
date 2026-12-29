package app.dailylife.core.settings

/** What can be taken off the screen. Hiding never touches what is saved. The alarm itself is not in here. */
enum class Feature(
    /** It can ring, block or notify, so hiding it also turns that off. */
    val speaks: Boolean = false,
) {
    MEALS, RUNNING(true), THINGS(true), GAMING(true), NIGHT_LOCK(true), FOCUS(true), TIMER(true), QUICK_ALARMS, PROFILES(true),
    QUIET_HOURS(true), HISTORY, RINGING_LOOK, QR_TASK(true), MONTH,

    /** Only the lines on Today; the pages stay. */
    TODAY_ALARM, TODAY_MEALS, TODAY_RUN, TODAY_START, TODAY_WEEK,

    /** Times to wake up at, offered in the evening. */
    WAKE_IDEAS,

    /** The body exercises on the page of the runs. */
    WORKOUTS,
}
