# Meals (phase 2)

Status: waiting for Sayed's approval. No code before that. Built in "Daily Life Test" first.

## In
- The five meals with their times, and every option of each, word for word in Arabic. English names for meals and buttons.
- The option's foods as a list. Choose one option a day; change it any time.
- Tick as eaten and untick. A choice comes first, as in the old app.
- Earlier days: see and correct them, back to the first saved day.
- The nine general instructions with a daily tick, the healthy plate picture, and the points to clarify.
- The last 7 days, and full days in a row.
- Today: a meals card with the next meal, its option, and a tick.
- New: add the old app's copy, and save meals to a file.

## Out
Together, accounts and cloud copy; six colour themes, light/dark and its own language switch; install and update notices;
greeting, cover drawings and the percent ring ("2 of 5" replaces it); most-chosen options; reset day (untick instead);
meal reminders and calorie counting (the old app has neither).

## Data
- One record per date: chosen option per meal, meals eaten, instructions ticked, time of last change. A new Room table
  (version 4) with a migration test; no existing table changes.
- Meals and options keep the old app's ids and order, so old choices point at the same food.

## Import
- Reads the step 0 file (`oldAppCopy: 1`, part `hooreya-plan-v1`) and our own meals file. Meals only; runs wait for phase 3.
- Only adds. A date that Daily Life already has is kept as it is and listed. Adding a file twice adds nothing.
- All or nothing: if saving fails half-way, nothing is added.
- What cannot be read is counted and named by date, never dropped in silence.
- After saving, every date is read back and compared with the file. The result shows days, first and last date, meals
  eaten, choices and instruction ticks, in the file and in the app.

## Never
The old app is not changed. No saved data, copy or file goes into the repository. The alarm code is not touched.
