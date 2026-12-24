# The final switch: from "Daily Life Test" to the real app

Only after Sayed says so, and with his step 0 copies safe.

## The real app must first have
- **A guided step for the phone's battery settings**, at the first start after the update and from Alarms at any time:
  1. notifications, exact alarms and full-screen alarms on;
  2. Battery: Unrestricted;
  3. Samsung: Background usage limits, Never auto sleeping apps, add Daily Life;
  4. a restart test: set an alarm, restart, do not unlock, it rings.
  Each step opens the right page and shows a tick when the phone reports it is done.
- **A warning on Today, not only in Alarms**, while an alarm is on and one of these is off, or when the last restart did not
  wake the app. It stays until it is fixed.
- Android cannot tell an app whether it is in Samsung's "Never auto sleeping apps" list. That step is ticked by hand, and
  the check that notices a restart the app slept through is what catches it.
- The fix for the first-start settings crash (DataStore 1.1.7).

## Order
1. Save alarms and meals to files in the Test app. Take a fresh copy of the old meal app.
2. Publish the real update and install it over the current app. Check its prayers, list and gaming time are still there.
3. Add the files in the real app and compare the numbers.
4. Go through the guided battery step. These settings belong to each app: the Test app's do not carry over.
5. Do the restart test in the real app.
6. Uninstall the Test app, so nothing rings twice.
7. Keep the old alarm app 10 minutes later for one to two weeks.
