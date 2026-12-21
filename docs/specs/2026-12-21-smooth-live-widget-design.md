# Smoothness, bug fixes, live countdown and widget (v0.6.0)

Source: Sayed's written request of 2026-12-21. Colours, fonts, sizes, spacing, icons, text and layout do not change;
only movement, bugs, and two new surfaces outside the app.

## Decisions
- **Language** lives in app state (`ui/AppLanguage.kt`). It drives the strings (a wrapped resources context), layout
  direction and typography. No activity recreation; the system per-app locale is synced after the switch. A snapshot of
  the old screen fades out over the new one (220 ms). View models apply the language last, so nothing is recalculated.
- **City name** is stored per language; a missing one is looked up with the phone's geocoder the first time it is needed.
- **Tabs** fade through (90 ms out, 210 ms in from 98 %). **Sub-pages** slide in from the end side, back out the same way.
- **Night lock "no apps"**: `<queries>` was already right. The text was shown while the list was still loading, and every
  app name was read again on every visit. Loading now shows placeholder rows, and names are cached for the process.
- **Today header**: the hero card pins and shrinks as a pure function of scroll, read only in layout and draw.
- **Live countdown**: one pure decision (`core/live/LiveCountdown.kt`) says what should show now and when that changes.
  Order: running challenge, then prayer, then night lock. One exact alarm for the next change and a non-waking
  once-a-minute alarm for the progress line. No all-day service. The challenge has a short foreground service.
- **Challenge length** stays the app's 15 minutes (the request said 10; the app has always used 15).
- **Widget**: Jetpack Glance, a `Chronometer` for the countdown, refreshed by events only.

## Not possible or skipped
- Custom fonts in widgets and notifications: Android does not load an app's fonts there. System font used.
- Dark mode: the app has none, so the widget is light like the app.
