# Running (phase 3)

One user, everything stays on the phone. No accounts, no "Together", no map, no route kept (only the distance), no calories, no reminders.

## Plans
- The starter plan (12 weeks, up to an hour) and free runs are in the code.
- The user's marathon plan is bought. It comes from a private file (`sayedhelth-plan-1`) and is never in the code, the git history, a test or a screenshot. Tests use a made-up plan. Days that cannot be read are listed by week and day.
- Sessions go in order, not by date. The user picks run days; a missed session waits for the next of them. Move, skip, pick any session, go back a week or two after a long break. Strength never holds up the runs.
- A run counts for the plan from three quarters of its length; otherwise it is kept and the same session comes again.

## During a run
- `core/run/LiveRun`: pure, given the time and positions. `run/RunLive`: the one run going on, written to `run-going-on.json` every 5 s and at each change. Back within 10 minutes it goes on; after longer it waits, paused, at the last known moment.
- `run/RunService`: foreground service (location, with special use as the fallback), partial wake lock, GPS each second. Started only while the app is on screen, so "all the time" location is not needed.
- `run/RunCoach`: voice, beeps, vibration. Silent while an alarm rings; no speech in a phone call. The alarm code does not know about running and was not changed; `Notifications.kt` got one channel and two ids.

## Data
- Tables `runs` and `run_state` (database version 5). Imports only add. After an import the app shows the file's numbers next to those read back from the database.
