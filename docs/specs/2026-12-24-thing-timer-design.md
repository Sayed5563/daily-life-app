# Timers on the list (0.12.0)

The gaming timer says stop; this one says keep going until it is done.

- A thing can have a timer: 5 to 180 minutes, in steps of 5. Without one it stays a plain tick.
- On Today it shows its minutes and **Start**; while it runs, the minutes left and **Stop**.
- When the time is up the phone rings, the thing ticks itself (on the day it was started) and Play opens.
- Stopping early keeps the whole minutes done, for that day.
- Ticking by hand is always allowed, and stops the timer. So does deleting the thing.
- One timer at a time: starting one stops the other, gaming included.
- Its minutes are logged as `thing:<id>` and never count as gaming time.
