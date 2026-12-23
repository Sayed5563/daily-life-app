# The simple app (0.9.0)

After a few days of use the app told Sayed too much: what to do, at which minute. The part he uses is the prayer
countdown. So the app keeps that, and a short list of his own.

## What it is
- **Two tabs:** Today and Me.
- **Today**, top to bottom: the date; the next prayer counting down, with today's three prayers to tick; *My things*;
  *Gaming*; and, only if there are any, things that belong to other days.
- **A thing** has a name, any time (no reminder) or one set time (one reminder), and its days. Default: any time, every day.
  A tap ticks it, the pencil changes or deletes it (with Undo).
- **Gaming** is an amount a day (90 min at first, changed in Me). Play counts down what is left. *One thing first*: Play
  opens once something on today's list is ticked; on at first, can be turned off; a day with nothing on the list has
  nothing to wait for. It is a push only: it cannot stop a game opened outside the app.
- **Setup** is four steps: language, city, night, switches.

## What goes
The timetable, the daily challenge, programmes and lessons, their cards, badges and reminders. Nothing saved is deleted:
their tables, settings and screens stay in the code, only nothing opens or schedules them.

## How
- `AppSettings.things`, `gamingMinutes`, `gamingWaits` (JSON in DataStore; no database change).
- Ticks use the existing done-per-date table under the thing's id. Gaming sessions are logged as before, with id `gaming`.
- `core/things`: what is due, the coming reminders, the gaming budget. One alarm (code 160) for the next set time; each
  firing plans the next. Whether it is done is checked when it rings. The copy used before the first unlock has a week.
