# Leeds prayer-time check and phone check

## 1. Prayer times: app against the Najaf office timetable

**App settings:** Leeds (53.8008, −1.5491), Europe/London, Ja'fari method (Fajr 16°, Maghrib 4°, Isha 14°), high-latitude rule `ANGLE_BASED`, no nudges. App times were produced by running `PrayerCalculator.times` (the same code the Task 2 reference test uses) on 18 December 2026.

**Reference:** the Imam Ali Foundation (Sistani's office, London) annual Leeds timetable, https://najaf.org/english/prayer/united-kingdom?ct=leeds, read on **18 December 2026**. Every reference number below comes from that page.

Notes on the reference:
- The page is a 12-month table with no year printed. Its clock change falls between 28 and 29 March and its return to GMT is before 30 October, which matches 2026's clock changes, so it is a 2026 table. Times move by at most a minute or two between years, but the clock-change days differ, so 30 October (BST in 2027) is not like-for-like. I added 31 October (GMT in both years) as the fair comparison.
- The page's columns are Imsaak, Dawn, Sunrise, Noon, Sunset, Maghrib and Midnight. I compare the app's Fajr with **Dawn**, and show Imsaak too.
- The page's Maghrib is sunset + 20 minutes in March, October and December, and sunset + 25 minutes in June. The page's Midnight does not match the app's Ja'fari midnight (the app uses halfway from sunset to the next Fajr).

All times are local clock time (GMT or BST). "Diff" is app minus reference, in minutes.

### 20 March 2027 (GMT)
| | App | Najaf (Leeds) | Diff |
|---|---|---|---|
| Fajr | 04:24 | Dawn 04:52 (Imsaak 04:37) | −28 FAIL |
| Sunrise | 06:09 | 06:09 | 0 |
| Dhuhr | 12:14 | 12:13 | +1 pass |
| Sunset | 18:19 | 18:19 | 0 |
| Maghrib | 18:41 | 18:39 | +2 pass |
| Isha | 19:50 | not published | n/a |
| Midnight | 23:22 | 23:35 | −13 |

### 21 June 2027 (BST)
| | App | Najaf (Leeds) | Diff |
|---|---|---|---|
| Fajr | 02:45 | Dawn 01:58 (Imsaak 01:38) | +47 FAIL |
| Sunrise | 04:35 | 04:34 | +1 |
| Dhuhr | 13:08 | 13:07 | +1 pass |
| Sunset | 21:41 | 21:40 | +1 |
| Maghrib | 22:09 | 22:05 | +4 FAIL |
| Isha | 23:18 | not published | n/a |
| Midnight | 00:13 (22 Jun) | 23:49 | +24 |

### 30 October 2027 (BST)
Not like-for-like: the 2026 table is already on GMT on 30 October, so its numbers sit one hour earlier on the clock. I have not converted them. Status: **pending: Sayed to check against his centre's timetable**, or use the 31 October row below.

For information only, the raw page row for 30 October (GMT): Imsaak 05:28, Dawn 05:43, Sunrise 07:01, Noon 11:49, Sunset 16:37, Maghrib 16:57, Midnight 23:10. App for 30 October (BST): Fajr 06:16, Sunrise 08:02, Dhuhr 12:50, Sunset 17:37, Maghrib 18:00, Isha 19:09, Midnight 23:57.

### 31 October 2027 (GMT, added as the fair comparison)
| | App | Najaf (Leeds) | Diff |
|---|---|---|---|
| Fajr | 05:18 | Dawn 05:44 (Imsaak 05:29) | −26 FAIL |
| Sunrise | 07:04 | 07:03 | +1 |
| Dhuhr | 11:50 | 11:49 | +1 pass |
| Sunset | 16:35 | 16:35 | 0 |
| Maghrib | 16:58 | 16:55 | +3 FAIL |
| Isha | 18:07 | not published | n/a |
| Midnight | 22:56 | 23:09 | −13 |

### 21 December 2027 (GMT)
| | App | Najaf (Leeds) | Diff |
|---|---|---|---|
| Fajr | 06:23 | Dawn 06:52 (Imsaak 06:37) | −29 FAIL |
| Sunrise | 08:22 | 08:21 | +1 |
| Dhuhr | 12:04 | 12:04 | 0 pass |
| Sunset | 15:47 | 15:46 | +1 |
| Maghrib | 16:14 | 16:06 | +8 FAIL |
| Isha | 17:31 | not published | n/a |
| Midnight | 23:05 | 23:19 | −14 |

### The app's three slot starts and ends (no nudges)
| Date | Fajr slot | Dhuhr/Asr slot | Maghrib/Isha slot |
|---|---|---|---|
| 20 Mar | 04:24 to 06:09 | 12:14 to 18:19 | 18:41 to 23:22 |
| 21 Jun | 02:45 to 04:35 | 13:08 to 21:41 | 22:09 to 00:13 |
| 30 Oct | 06:16 to 08:02 | 12:50 to 17:37 | 18:00 to 23:57 |
| 21 Dec | 06:23 to 08:22 | 12:04 to 15:47 | 16:14 to 23:05 |

Other high-latitude rules, for June only (they equal `ANGLE_BASED` on the other dates): `ONE_SEVENTH` gives Fajr 03:36, Maghrib 22:13, Isha 22:40, midnight 00:38. `NIGHT_MIDDLE` gives Fajr 01:08, Maghrib 22:13.

### Result against the pass rule (Fajr, Dhuhr and Maghrib starts within 2 minutes)
| Date | Fajr | Dhuhr | Maghrib | Overall |
|---|---|---|---|---|
| 20 Mar | −28 | +1 | +2 | FAIL (Fajr) |
| 21 Jun | +47 | +1 | +4 | FAIL (Fajr, Maghrib) |
| 30 Oct | pending | pending | pending | pending |
| 31 Oct | −26 | +1 | +3 | FAIL (Fajr, Maghrib) |
| 21 Dec | −29 | 0 | +8 | FAIL (Fajr, Maghrib) |

**Dhuhr matches on every date.** Sunrise and sunset match to a minute, so the sun maths is sound. The differences are in how the office defines Fajr and Maghrib.

### What this means, and the decision for Sayed
- The failure is not June-only, so Step 2 (try `ONE_SEVENTH` / `NIGHT_MIDDLE`) does not apply. Those rules only change times where the night is short, so they cannot fix March, October or December. **I have changed no defaults.**
- **Maghrib:** the office publishes Maghrib as sunset + 20 minutes in March, October and December, and sunset + 25 minutes in June. The app's 4° rule gives sunset + 22 minutes in March, +28 in June and +27 in December, +23 in October. The 4° angle is a deliberate plan choice (it waits for the redness to pass), but the office's timetable is not an angle. Within the app's ±30 minute nudge range, a Maghrib nudge cannot fit all seasons.
- **Fajr:** the office's "Dawn" differs from the app's 16° Fajr by 26 to 29 minutes (office later) in March, October and December, and by 47 minutes (office earlier) in June. The office's own guidance (https://imam-us.org/prayer-time-apps, read 18 December 2026) says it uses 18° and suggests waiting about 15 minutes to be safe, which it says equals 16°. The numbers on the Leeds page do not look like either angle, and the gap is much bigger in June. This needs a person who knows the community's practice.
- **Sayed to decide** before sharing the app: should the app follow the office's published table (Fajr = Dawn, Maghrib = sunset + 20, or + 25 in June), keep the plan's angles, or use his local centre's timetable? Whichever he picks, a follow-up task would change the calculator and the Task 2 reference rows. If he sends his centre's timetable, add it here and re-run the comparison.

## 2. Phone check on the Galaxy S22 Ultra (Sayed)

Tick a box when it works. Write what happened in the result box.

- [ ] **1. Install and language.** Install the APK, finish setup in Arabic, then switch to English.
  Result: ______
- [ ] **2. Time's up alarm.** Set a block 3 minutes ahead with a 2-minute limit, lock the phone, and check the Time's up alarm rings.
  Result: ______
- [ ] **3. Night lock.** Set bedtime 2 minutes ahead, open YouTube, and check the block screen appears.
  - [ ] Press Home during the wait: the wait restarts. Result: ______
  - [ ] Complete one unlock. Result: ______
  - [ ] A second unlock the same night is refused. Result: ______
- [ ] **4. Restart.** Restart the phone and check the next prayer reminder still arrives.
  Result: ______
- [ ] **5. Overnight.** Leave the phone idle overnight and check the Fajr notification arrives on time.
  Result: ______

Extra lock checks (from the lock task):
- [ ] **6. Split-screen or pop-up view.** Put the block screen in one pane and another app in the other. Result: ______
- [ ] **7. Other locked apps.** Add YouTube and Instagram as locked apps and check each one is blocked at night. Result: ______
  - [ ] Chrome (and other browsers) is not listed as an app that can be locked. Result: ______
- [ ] **8. Link from a browser.** Open a YouTube link from a browser tab and check the block screen still appears. Result: ______
- [ ] **9. Reliability.** Does the block screen appear every time, quickly? Result: ______
  If not reliably, the lock task has an overlay fallback to switch on.
- [ ] **10. Release build.** Everything above was done on the signed release APK (not a debug one), since the release build is shrunk by R8. Result: ______
