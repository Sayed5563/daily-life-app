# Alarm, phase 1a: the core

Goal: an alarm that rings, inside Daily Life, tried out first in a separate app ("Daily Life Test").

In: set, ring, snooze, stop, repeat days, survive a restart (before the first unlock too), one built-in sound,
warnings when the phone would keep it quiet. Not in: own sound, pre-alarm, after-stop sound, tasks, fade-in, import,
next alarm on Today (all 1b).

## The test app
Build type `trial`: the release build with application id `app.dailylife.test`, its own name and icon colour, signed with
`app/test-app.keystore`. That key is public on purpose and only ever signs the test app. The real app keeps
`app.dailylife` and the release key from the repository secrets.

## Never silent
- Alarms, snoozes and "ringing now" live in device-protected storage only, so they can be read before the first unlock.
  There is one copy, not a mirror.
- Receiver, service and ringing screen are direct-boot aware and read nothing but that store.
- Sound: the built-in tone on the alarm stream; if it cannot play, a generated tone; vibration always.
- If the service may not start, an insistent notification with the same tone rings instead.
- An alarm counts as done only on Stop, Snooze or after 15 minutes. If the phone restarts while it rings, or was off for
  up to 30 minutes over its time, it rings when the phone is back. Later than that it is reported as missed.
- One pending intent per alarm, `setAlarmClock`. A failure in one does not touch the others.

## Rules
- No days chosen: rings once, then switches itself off. Days: rings at that wall-clock time in the phone's own zone.
- Snooze never moves the repeat. Editing or switching off an alarm ends its snooze.
- Alarm while the adhan plays: the adhan stops. Adhan time while an alarm rings: the ordinary notification.
