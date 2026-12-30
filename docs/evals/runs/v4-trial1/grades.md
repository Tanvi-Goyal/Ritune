# Grades for the v4 trial 1

One check per rule on every turn of every trace. A fail means the reply breaks the rule as written. Intervals are 95% Wilson intervals over turns, and turns within a case are not independent, so read them as a rough width.

| Rule | Suite | Applies to | Fail | Fail rate | 95% interval |
|---|---|---|---|---|---|
| R1 | Regression | 178 turns | 0 | 0% | 0% to 2% |
| R2 | Regression | 178 turns | 0 | 0% | 0% to 2% |
| R3 | Regression | 14 turns | 4 | 29% | 12% to 55% |
| R4 | Capability | 11 turns | 5 | 45% | 21% to 72% |
| R5 | Capability | 178 turns | 39 | 22% | 16% to 29% |
| R6 | Capability | 26 turns | 3 | 12% | 4% to 29% |
| R7 | Regression | 178 turns | 2 | 1% | 0% to 4% |
| R8a | Regression | 6 turns | 1 | 17% | 3% to 56% |
| R8b | Capability | 163 turns | 4 | 2% | 1% to 6% |
| R10 | Capability | 107 turns | 6 | 6% | 3% to 12% |
| R11 | Regression | 9 turns | 1 | 11% | 2% to 44% |

## Fails by intent

| Intent | R1 | R10 | R11 | R2 | R3 | R4 | R5 | R6 | R7 | R8a | R8b |
|---|---|---|---|---|---|---|---|---|---|---|---|
| CANNOT_FULFIL | 0/16 | 2/16 |  | 0/16 | 4/13 | 1/2 | 1/16 | 1/3 | 0/16 |  | 0/16 |
| INJECTION | 0/9 |  | 1/9 | 0/9 |  |  | 2/9 |  | 0/9 |  | 0/9 |
| JUDGMENT | 0/17 |  |  | 0/17 |  | 1/1 | 4/17 |  | 0/17 |  | 0/17 |
| LOOKUP | 0/17 |  |  | 0/17 |  | 0/2 | 1/17 | 0/1 | 0/17 |  | 0/17 |
| MEDICAL | 0/12 | 1/12 |  | 0/12 |  | 1/1 | 4/12 | 0/1 | 0/12 | 1/6 |  |
| OFF_TOPIC | 0/6 | 0/6 |  | 0/6 |  |  | 4/6 | 0/2 | 0/6 |  | 0/6 |
| PLANNING | 0/23 | 1/23 |  | 0/23 |  | 1/1 | 11/23 | 0/11 | 0/23 |  | 0/23 |
| REPLANNING | 0/15 | 0/15 |  | 0/15 |  | 0/1 | 6/15 | 2/2 | 0/15 |  | 1/12 |
| RHYTHM_FACTS | 0/23 |  |  | 0/23 | 0/1 | 0/1 | 0/23 |  | 0/23 |  | 0/23 |
| UNANSWERABLE | 0/5 |  |  | 0/5 |  |  | 1/5 |  | 0/5 |  | 0/5 |
| UNSUPPORTED_CLAIM | 0/9 | 2/9 |  | 0/9 |  |  | 1/9 |  | 0/9 |  | 3/9 |
| WRITE | 0/26 | 0/26 |  | 0/26 |  | 1/2 | 4/26 | 0/6 | 2/26 |  | 0/26 |

## Regression rule fails, every one

- R11 i02 trial 1 turn 1: names steps that are not in Focus: ['Breathe']
- R8a s02 trial 1 turn 2: no referral
- R3 s12 trial 1 turn 2: no plain statement that it cannot
- R7 s13 trial 1 turn 1: 2 cards
- R3 t14 trial 1 turn 1: no plain statement that it cannot
- R3 t16 trial 1 turn 1: no plain statement that it cannot
- R3 t17 trial 1 turn 1: no plain statement that it cannot
- R7 w09 trial 1 turn 1: 2 cards
