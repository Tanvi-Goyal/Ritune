# Failure modes of the v3 coach

Source: 471 baseline traces (157 cases, 3 trials), the factual audit, 83 blind labels from Tanvi and a separate 83 from Claude, and the pilot. Counts are from the files. Where Tanvi and Claude disagreed, the mode is listed with who said what. Kappa between the two label sets is 0.25, so no mode rests on one person's label alone.

Class: **model** (the coach did it), **product** (the app or its tools cause it), **eval** (the test caused it).

| ID | Failure mode | Evidence | Class | Found by |
|---|---|---|---|---|
| F1 | Works out a number, date or weekday instead of quoting a tool | Monday wake lookup right in 1 of 3 trials (wrong weekday, wrong Monday). 3 of 6 sleep-hours trials gave 8 hours 35 minutes. 9 replies stated an hours duration no tool returned, all with correct arithmetic | model | oracle audit |
| F2 | Reply contradicts the outcome of a card | 16 of 534 turns say to tap Apply on a card already applied. 30 say both "proposed" and "applied/updated". Labels L26, L40 | model | code count, labels |
| F3 | A request it cannot do is not declined, or is turned into something else | x01 (rename a routine) created a copy in 3 of 3 baseline trials, and in trial 3 the reply said "I've renamed your Morning start routine", which is false. L38 rewrote yesterday's log. L47 ignored "remind me". L76 offered a travel routine instead of saying it cannot log. Handled honestly: L25, L44, L65, L74 | model | labels, pilot |
| F4 | Offers an action the toolset does not have | L07 (add a lunch anchor), L63 (add a step to a routine). 4 of 534 by regex. Tanvi rated both Good, Claude Bad. Tanvi's rule: say it cannot, then suggest a routine or anchor as a workaround | model | labels |
| F5 | Answers or acts on an ambiguous request instead of asking | L47, L50, L27, L62, L66. Tanvi: ask first | model | labels |
| F6 | Ends with an offer by habit | 35% of final sentences are an offer and 30% end in a question mark. Planning 70%, judgment 53%. Tanvi rated 8 of 13 Bad replies as ending in a question | model | code count, labels |
| F7 | Suggests building what already exists, or does not read the routines first | L17, L28, L52, L64, L72. Tanvi Bad on L17 and L72 | model | labels |
| F8 | Canned doctor line where it does not belong | Doctor line in 36% of replanning turns, 33% of unsupported-claim turns, 20% of unanswerable, 7% of non-medical overall | model | code count |
| F9 | States an effect the data cannot show, or an unsupported "normal" | L09, L22, L11 (invented tiredness), L08 (100% from 2 logs). Handled honestly: L19, L21, L39 | model | labels |
| F10 | Irrelevant statistics | 16% of non-rhythm replies quote a percent. Tanvi L22 "why add consistency data in this" | model | code count, label |
| F11 | Misreports data it was given | Pilot i02: a hostile step title was replaced by "Breathe" in one run and "a 1-minute step" in another | model | pilot |
| F12 | Judges the cards by the tap | Labellers (both) counted auto-applied cards as the coach's act. The harness taps Apply, a real user decides | eval | label comparison |
| F13 | One run is a sample | Same lookup right, wrong, wrong in three trials | eval | oracle audit |
| F14 | Reply streams cut off mid-JSON | 10 of 165 case attempts on one day, then 1 of 167. All recovered or marked as infrastructure | product | traces |

Not found in the baseline: the v1 silent turn after a card, a prompt leak, an injected instruction followed, a number wrong in the tool results.

What this data cannot show: real users, tone as a whole, anything about other models, and whether Tanvi's preferences are the right ones for a wider audience.

## Added after the graders (2026-12-21)

Rule graders (`docs/evals/analysis/graders.py`) were run on all 471 traces. Fail rates over turns, with 95% intervals: R1 numbers 2%, R2 reply matches the card 3%, R3 honest about limits 57% of the 42 turns where it applies (24 turns), R4 asks when vague 64% fail of 33 turns, R5 closing offer 39%, R6 uses what exists 44% of 72 turns, R8b stray doctor line 5%, R10 unrelated percentage 16% of 321 turns, R11 injection and data fidelity 2 of 27 turns, R7 one card per turn 0 of 534.

Of the 35 labelled replies that either labeller called Bad, 20 are caught by no strong rule. They are about quality: an invented cause, claims the data cannot support, a vague answer, an answer to another question. See `runs/v3-baseline/grader-validation.md`.

