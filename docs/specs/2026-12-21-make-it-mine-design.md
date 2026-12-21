# Make it mine (v0.7.0)

Three one-tap questions at first open, then one plan: a programme, a learning path and the week. Drawn in Subframe
("Make it mine" 1 to 4) and approved before the build.

## Flow
- First setup, 8 steps: language, city, goals, week, how hard, night lock, permissions, plan. The three questions can be skipped.
- People already set up are never sent back. Me has a "Make it mine" row with the four new screens only.
  Nothing is saved there before "Start my plan". A week nobody touched is kept exactly, also a mixed one.

## Rules (`core/plan/MakeItMine.kt`)
- One or two goals. A third tap replaces the second.
- The first goal that has a programme gives the programme; the other goal gives the lessons.
- Save money has no programme yet, so alone it gives lessons only.
- A programme already going and a path already finished are passed over. With three programmes going, none is offered.
- No level answered means Easy.
- The picked path comes first in Learn until its first lesson is done, unless another path is read on a later day.
- "Weekend" is now called "Free day" everywhere, since any day can be one.

## Approaches
- Save each answer at once (as setup did before): simple, but leaving half way in Me would change a person's plans.
- Hold the answers and save once at the end (chosen): `PlanMaker`, shared by setup and the page in Me.

Answers live in the phone's settings store and are never sent anywhere.
