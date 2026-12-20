# v3 baseline collection

Conditions: commit ad725b9 for day 1 and commit 1c76bcb from day 2 (two world corrections, see below), prompt v3 (`CoachInstructions.VERSION = 3`), `gemini-3.5-flash-lite` through Firebase AI Logic, Pixel 9 Pro (Android 17), debug build, free tier. Cases are `evals/cases.jsonl` as committed: 157 cases, 178 turns, 3 trials, run name `v3-baseline`.

Started 2026-12-16. One command resumes it each day until all 3 trials are done. The dataset, the worlds and the prompt are frozen for the whole collection. If any of them change, the run refuses to continue (`CHANGED_SINCE_RECORDED`) and a new run name is needed.

Pulled with:

    mkdir -p docs/evals/runs/v3-baseline
    adb exec-out run-as com.ritune tar -C files/evals/v3-baseline -c . | tar -x -C docs/evals/runs/v3-baseline

## Log

| Day | Traces pulled | Stop reason | Notes |
|---|---|---|---|
| 2026-12-16 | 145 traces, all trial 1 | Daily budget (440 of 450 used, inferred) | 0 errors, 0 retried cases. 2.32 requests per turn. 12 cases of trial 1 left |
| 2026-12-18 | 310 lines, 300 current case-trials (trial 1: 157, trial 2: 143) | Daily budget (437 of 450 used, from the run's own log) | 10 old-world lines superseded. 10 of 165 case attempts had a first attempt cut off mid-JSON and were retried. 9 recovered, t27 trial 2 failed twice and is marked INFRA for re-run. 172 case-trials left (t27 trial 2, 14 of trial 2, all 157 of trial 3) |
| 2026-12-19 | 477 lines, 466 current case-trials (trial 1: 157, trial 2: 157, trial 3: 152) | Daily budget (447 of 450 used, from the run's own log) | Trial 2 completed and t27 recovered. 1 of 167 case attempts had a cut-off stream and was retried (day 2: 10 of 165). The last 5 case-trials, all in trial 3, wait for the next quota day: a06, a07, a08, a09, a10 |
| 2026-12-20 | 487 lines, 471 current case-trials (all three trials complete) | Run complete | First attempt at the last 5 cases (a06 to a10, trial 3) failed because the phone had no internet (`UnknownHostException`). They were marked INFRA, and run again once Wi-Fi was back. All clean. 16 superseded lines in total: 10 old-world, t27 trial 2, and these 5 |

## Corrections during collection

2026-12-18: two worlds were wrong and were fixed.

- `NEW_USER` had a week of routine runs although the user has only 2 days of logs.
- `LATE_WAKE_TODAY` had a 07:05 Morning start run today although the wake was logged at 10:40.

10 trial-1 traces were recorded on the old worlds (the new user and late wake cases). The runner now runs a case again when its world has changed, keeps the old line in the file and counts the newest one. The old lines are kept as a record and must not be graded. Prompt, tools and model are unchanged. Not corrected, because the effect is small: run start times in the shift worker, irregular and drifting worlds are not shifted with the logs.


## Final state

471 of 471 case-trials are clean (157 cases times 3 trials). Counted from the current line of each case-trial:

| | |
|---|---|
| Turns | 534 |
| Model requests in the stored turns | 1,220, which is 2.28 per turn |
| Request latency | median 1.3 s, p95 5.8 s, max 22.4 s |
| Tokens | 2,128,207 in, 40,986 out |
| Cases with a failed first attempt that was retried | 10 (all on 2026-12-18) |
| Prompt, model, tool setup | one value across all 471: prompt v3, gemini-3.5-flash-lite, setup hash c92104e9aff4, trace schema 3 |
| World hash | one per case across its 3 trials |

The failed attempts, the superseded lines and the cases retried after errors are in the file and must be skipped when grading: use the newest line for each case id and trial.

Code: day 1 ran from commit ad725b9, days 2 and 3 from 1c76bcb, and day 4 from 2755f48 plus a change that stops a run after 3 infrastructure failures in a row, committed afterwards as fdcd873. The cases, worlds, prompt and tools are identical in all of them.
