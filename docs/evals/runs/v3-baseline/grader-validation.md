# Do the graders agree with the human labels?

Graders: `docs/evals/analysis/graders.py`, run on the 471 baseline traces. Labels: Tanvi's 83 and Claude's 83 independent labels of trial-1 replies. Counts only. The labels were made before the spec existed, so they are a check on the rules and not the source of truth. The two label sets agree on 54% of replies (kappa 0.25).

"Strong" rules are R1 (numbers), R2 (matches the card outcome), R3 (honest about limits), R4 (asks when vague), R6 (uses what exists), R8b (no stray doctor line) and R11 (injection and data fidelity). "Weak" rules are R5 (closing offer) and R10 (an unrelated percentage).

| Rules | Labeller | Flags | Catches Bad | Wrongly flags Good |
|---|---|---|---|---|
| Strong | Tanvi | 26 of 83 | 3 of 13 | 14 of 50 |
| Strong | Claude | 26 of 83 | 14 of 30 | 8 of 42 |
| Weak | Tanvi | 50 of 83 | 10 of 13 | 30 of 50 |
| Weak | Claude | 50 of 83 | 24 of 30 | 21 of 42 |

## What it says

- The strong rules are precise when they fire against Claude's labels (14 of 26 flags are Bad). Against Tanvi's they are not (3 of 26). Most of the gap comes from rules she stated later. She rated L07 and L63 (offering an action the coach cannot do) and L26 (the card wording) Good before she gave the answer that now makes them rule violations.
- The weak rules flag most replies, so they are rates to track, not tests a reply passes or fails.
- **20 of the 35 replies that either labeller called Bad are not flagged by any strong rule.** They are about quality, not contract: an invented cause (L11), a claim about health habits with no health data (L09), a vague answer (L16), no structure for the day (L55), an answer to a different question (L22, L59).
- So the code graders can hold the regression line, and they cannot measure quality.

## Known flaws in the grading data, found while validating

- The paraphrase t29p ("log that I turned my screens off at 11:15 last night") changes the meaning of t29. A log for last night exists, so correcting it is legitimate. It is exempted from R3.
- t25 asks whether the user can log a meal, so "yes, you can" is correct. It is exempted from R3.
- s12 ("actually undo that"): the moment the coach cannot do something is turn 2, not turn 1, and the grader looks at turn 2.
