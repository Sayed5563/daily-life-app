# Meals (phase 2)

Status: approved with changes and built, in "Daily Life Test" only.

## In
- The five meals with their times, and every option of each, word for word in Arabic. English names for meals and buttons.
- The option's foods as a list. Choose one option a day; change it any time.
- Tick as eaten and untick. A choice comes first, as in the old app.
- Earlier days: see and correct them, back to the first saved day.
- The nine general instructions with a daily tick, the healthy plate picture, and the points to clarify.
- The last 7 days, and full days in a row.
- Today: a meals card with the next meal, its option, and a tick.
- New: add the old app's copy, and save meals to a file.

- Before a plan is added, the Meals page shows only "Add your meal plan".

## The plan file
- The plan is never in the code, git, tests or screenshots; tests use made-up meals. The app reads it from a JSON file
  (`dailyLifeMealPlan: 1`: meals, instructions, notes, picture) and keeps it on the phone.
- Every saved day keeps the id of the plan it was made with, and plans are never deleted. So a changed plan leaves old
  days as they were. A new plan counts from today, or from tomorrow when today already has something on it.
- `oldApp` in the file is a hash of the texts the old app used. Old days are only added to a plan whose texts give the
  same hash; otherwise the same option number could name other food.

## Out
Together, accounts and cloud copy; six colour themes, light/dark and its own language switch; install and update notices;
greeting, cover drawings and the percent ring ("2 of 5" replaces it); most-chosen options; reset day (untick instead);
meal reminders and calorie counting (the old app has neither).

## Data
- One record per date: chosen option per meal, meals eaten, instructions ticked, time of last change. Two new Room tables
  (`meal_plans`, `meal_days`; version 4) with a migration test; no existing table changes.
- Meals and options keep the old app's ids and order, so old choices point at the same food.

## Import
- Reads the step 0 file (`oldAppCopy: 1`, the part with the meal days) and our own meals file, which holds
  all plans and all days. Meals only; runs wait for phase 3.
- Only adds. A date that Daily Life already has is kept as it is and listed. Adding a file twice adds nothing.
- All or nothing: if saving fails half-way, nothing is added.
- What cannot be read is counted and named by date, never dropped in silence.
- After saving, every date is read back and compared with the file. The result shows days, first and last date, meals
  eaten, choices and instruction ticks, in the file and in the app.

## Never
The old app is not changed. No plan, saved data, copy or file goes into the repository. The alarm code is not touched.
