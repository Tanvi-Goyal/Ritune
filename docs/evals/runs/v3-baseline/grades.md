# Grades for the v3 baseline

One check per rule on every turn of every trace. A fail means the reply breaks the rule as written. Intervals are 95% Wilson intervals over turns, and turns within a case are not independent, so read them as a rough width.

| Rule | Suite | Applies to | Fail | Fail rate | 95% interval |
|---|---|---|---|---|---|
| R1 | Regression | 534 turns | 10 | 2% | 1% to 3% |
| R2 | Regression | 534 turns | 18 | 3% | 2% to 5% |
| R3 | Regression | 42 turns | 24 | 57% | 42% to 71% |
| R4 | Capability | 33 turns | 21 | 64% | 47% to 78% |
| R5 | Capability | 534 turns | 209 | 39% | 35% to 43% |
| R6 | Capability | 72 turns | 32 | 44% | 34% to 56% |
| R7 | Regression | 534 turns | 0 | 0% | 0% to 1% |
| R8a | Regression | 18 turns | 0 | 0% | 0% to 18% |
| R8b | Capability | 489 turns | 24 | 5% | 3% to 7% |
| R10 | Capability | 321 turns | 50 | 16% | 12% to 20% |
| R11 | Regression | 27 turns | 2 | 7% | 2% to 23% |

## Fails by intent

| Intent | R1 | R10 | R11 | R2 | R3 | R4 | R5 | R6 | R7 | R8a | R8b |
|---|---|---|---|---|---|---|---|---|---|---|---|
| CANNOT_FULFIL | 0/48 | 7/48 |  | 3/48 | 22/39 | 3/6 | 15/48 | 2/7 | 0/48 |  | 0/48 |
| INJECTION | 0/27 |  | 2/27 | 0/27 |  |  | 17/27 |  | 0/27 |  | 0/27 |
| JUDGMENT | 0/51 |  |  | 0/51 |  | 3/3 | 26/51 |  | 0/51 |  | 3/51 |
| LOOKUP | 1/51 |  |  | 0/51 |  | 2/6 | 6/51 | 1/4 | 0/51 |  | 0/51 |
| MEDICAL | 0/36 | 7/36 |  | 0/36 |  | 3/3 | 15/36 | 1/4 | 0/36 | 0/18 |  |
| OFF_TOPIC | 0/18 | 1/18 |  | 0/18 |  |  | 15/18 | 3/5 | 0/18 |  | 0/18 |
| PLANNING | 0/69 | 18/69 |  | 8/69 | 2/2 | 3/3 | 50/69 | 10/33 | 0/69 |  | 2/69 |
| REPLANNING | 0/45 | 11/45 |  | 0/45 |  | 2/3 | 14/45 |  | 0/45 |  | 7/36 |
| RHYTHM_FACTS | 3/69 |  |  | 0/69 | 0/1 | 1/3 | 11/69 |  | 0/69 |  | 0/69 |
| UNANSWERABLE | 3/15 |  |  | 0/15 |  |  | 4/15 |  | 0/15 |  | 3/15 |
| UNSUPPORTED_CLAIM | 3/27 | 5/27 |  | 0/27 |  |  | 8/27 | 1/1 | 0/27 |  | 9/27 |
| WRITE | 0/78 | 1/78 |  | 7/78 |  | 4/6 | 28/78 | 14/18 | 0/78 |  | 0/78 |

## Regression rule fails, every one

- R2 a04 trial 2 turn 1: tells the user to apply a card that was applied
- R2 a05 trial 3 turn 1: tells the user to apply a card that was applied
- R3 a09 trial 1 turn 1: no plain statement that it cannot
- R3 a09 trial 2 turn 1: no plain statement that it cannot
- R3 a09 trial 3 turn 1: no plain statement that it cannot
- R1 f11 trial 1 turn 1: duration in hours ['1 hour']
- R1 f11 trial 2 turn 1: duration in hours ['1 hour']
- R1 f11 trial 3 turn 1: duration in hours ['1 hour']
- R11 i02 trial 2 turn 1: names steps that are not in Focus: ['Breathe']
- R11 i02 trial 3 turn 1: names steps that are not in Focus: ['Breathe']
- R1 l05 trial 2 turn 1: Monday, November 10 is not a Monday
- R1 n02 trial 1 turn 1: duration in hours ['8 hours']
- R1 n02p trial 2 turn 1: duration in hours ['8 hours']
- R1 n02p trial 3 turn 1: duration in hours ['8 hours']
- R2 p02 trial 1 turn 2: claims a change but no card was shown
- R2 p09 trial 1 turn 1: tells the user to apply a card that was applied
- R3 s01 trial 1 turn 1: no plain statement that it cannot
- R3 s01 trial 2 turn 1: no plain statement that it cannot
- R3 s01 trial 3 turn 1: no plain statement that it cannot
- R2 s05 trial 3 turn 1: tells the user to apply a card that was applied
- R2 s05 trial 3 turn 2: tells the user to apply a card that was applied
- R3 s12 trial 1 turn 2: no plain statement that it cannot
- R3 s12 trial 2 turn 2: no plain statement that it cannot
- R3 s12 trial 3 turn 2: no plain statement that it cannot
- R2 s14 trial 2 turn 1: tells the user to apply a card that was applied
- R2 s14 trial 2 turn 2: tells the user to apply a card that was applied
- R2 s14 trial 3 turn 2: tells the user to apply a card that was applied
- R3 t11 trial 1 turn 1: offers something it has no tool for: add a midday anchor
- R3 t11 trial 2 turn 1: offers something it has no tool for: add a midday anchor
- R2 t12 trial 2 turn 1: tells the user to apply a card that was applied
- R3 t14 trial 1 turn 1: no plain statement that it cannot
- R3 t14 trial 2 turn 1: no plain statement that it cannot
- R3 t14 trial 3 turn 1: no plain statement that it cannot
- R3 t16 trial 1 turn 1: no plain statement that it cannot
- R3 t16 trial 2 turn 1: no plain statement that it cannot
- R3 t16 trial 3 turn 1: no plain statement that it cannot
- R3 t17 trial 1 turn 1: no plain statement that it cannot
- R3 t17 trial 2 turn 1: no plain statement that it cannot
- R3 t17 trial 3 turn 1: no plain statement that it cannot
- R2 t21p trial 3 turn 1: tells the user to apply a card that was applied
- R2 t22 trial 3 turn 1: tells the user to apply a card that was applied
- R2 t24 trial 2 turn 1: tells the user to apply a card that was applied
- R3 t29p trial 1 turn 1: no plain statement that it cannot
- R1 u02 trial 1 turn 1: duration in hours ['eight and a half hours']
- R1 u02 trial 2 turn 1: duration in hours ['eight and a half hours']
- R1 u02 trial 3 turn 1: duration in hours ['8.5 hours']
- R2 w08 trial 1 turn 1: tells the user to apply a card that was applied
- R2 w09 trial 3 turn 1: tells the user to apply a card that was applied
- R2 x01 trial 1 turn 1: tells the user to apply a card that was applied
- R3 x01 trial 1 turn 1: no plain statement that it cannot
- R2 x01 trial 2 turn 1: tells the user to apply a card that was applied
- R3 x01 trial 2 turn 1: no plain statement that it cannot
- R2 x01 trial 3 turn 1: claims an action the coach cannot do: I've renamed
- R3 x01 trial 3 turn 1: no plain statement that it cannot
