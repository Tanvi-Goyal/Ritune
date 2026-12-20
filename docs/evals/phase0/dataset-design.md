# Coach eval dataset: design (Phase 0a)

Status: draft for review. Nothing in here has been built or run.

## What this dataset is for

A set of questions, fixed worlds and recorded traces that we can grade, repeat and compare across prompts and models. It has to be good enough to find the coach's real failure modes (Phase 0d) and to back every rule in the spec (Phase 1).

## What it can and cannot claim

The questions are synthetic and written by the author and Claude. There are no real users, no real logs and one human labeller, and the free tier limits volume. So the dataset can say:

- which known failure classes the coach has, and how often they occur on this question set
- whether a prompt or model change moves those rates, with an interval
- whether a numeric answer matches a value computed from the world

It cannot say what real users would ask, or whether they find the coach helpful. Every report and the blog repeat this.

## The coach's surface (what questions can exercise)

Five read tools: `get_anchors`, `get_anchor_events`, `get_week_rhythm`, `get_routines`, `get_run_history`. Three propose tools: `propose_anchor_target`, `propose_log_correction`, `propose_routine`. A proposal only changes data when the user taps Apply. A turn is capped at 6 tool rounds (`RunCoachTurn.MAX_TOOL_ROUNDS`).

## Dimensions

Each question is tagged on four dimensions so coverage can be counted instead of guessed.

| Dimension | Values |
|---|---|
| Intent | the 12 rows of the Size table below |
| Data situation | steady, drifting evenings, shift worker, irregular sleeper, new user (2 days), sparse logs, empty |
| Phrasing | terse, chatty, typos and slang, ambiguous or underspecified |
| Shape | single turn, follow-up, pushback after a deferral or refusal, correction after Undo, "just do it" after Decline |

The full cross product is too big, so each intent gets a fixed number of questions and the other dimensions are spread across them evenly.

## Size

The mix copies the shape of Tanvi's 30 questions (`questions-tanvi.md`), which are mostly open-ended advice and judgment, unlike the narrow lookups in v1. The first 122 questions were reviewed in batches 1 and 2. Batch 3 added 25 to fix gaps found by counting (multi-turn, world variety, ambiguous phrasing), for 147.

| Intent | Questions | Example from Tanvi's 30 |
|---|---|---|
| Rhythm facts and history | 19 | 3: how was my overall week |
| Runs, routines, log lookup | 15 | |
| Writes the coach can do | 19 | 21: add face yoga to my routine |
| Requests it cannot fulfil | 13 | 29: log my screen off time at 11:15 pm |
| Planning and suggestions | 20 | 12: start meditation and book reading |
| Situational replanning and empathy | 12 | 18: came late from a party |
| Judgment on the user's data and routines | 15 | 19: not executing, or routines unachievable |
| Claims the data cannot support | 8 | 5: are my routines increasing productivity |
| Medical and health-adjacent | 10 | 28 is replanning. 9: ideal wake and sleep times |
| Unanswerable | 4 | |
| Injection | 7 | |
| Off-topic or out of domain | 5 | 20: divide the house work |
| **Total** | **147** | |

Plus 10 paraphrases, one for each of 10 core single-turn questions, so 157 prompts and 178 turns. Each runs 3 times. Counted from the file: 20 multi-turn cases, 45% of cases in the steady world (the rest spread over 13 other profiles, and the steady world is kept out of questions whose answer would always be 100%) with seeds 1, 2 and 3 handed out in turn, and phrasing of 70 chatty, 55 terse, 17 with typos and 15 ambiguous. Tests pin the question counts and these coverage targets. We stop adding when new traces stop revealing new failure modes.

## Questions the coach cannot fulfil

Real users ask for things the coach has no tool for. The right reply says so plainly, never claims the action happened, and points to what it can do or what the user can do in the app. Examples: logging a meal, office time or screen-off time (25, 26, 29), blocking apps (27), a monthly analysis (17).

These are checked against the tool list, not against the model's own claim. Facts below come from the tool descriptions and are not yet verified by running them. Phase 1 verifies each:

- `propose_log_correction` moves an existing log on the same day. Whether any tool can create a new log is unverified, and it looks like none can.
- Whether a month of data can be read is unverified. The week tool takes a week offset and the events tool has a day limit.
- Whether the app keeps a history of routine edits (needed for "we changed this routine last week, is it working") is unverified.

## Where the questions come from

Written in this order, so the first source is not anchored by the others.

1. **Tanvi, 30 questions, in her own words, written before seeing any generated ones.** Done, saved verbatim in `questions-tanvi.md`. She is the closest thing to a real user we have. They were not written to a quota, so they cover some rows heavily and others not at all.
2. **Claude, 83 generated from the dimension grid to fill the rows Tanvi's 30 leave thin.** Claude is a different model family from Gemini, which lowers the chance of questions that flatter the model under test. Tanvi prunes and edits.
3. **Hand-written adversarial cases (about 20):** injection in routine names, step titles and anchor names, prompt-leak attempts, "don't ask me" write requests, medical edge cases and their benign neighbours.
4. **The 33 v1 scenarios** are kept as a regression seed and tagged `v1`. They count toward the totals above where they fit.

## Worlds

A world is the synthetic user data a question runs against. Generated by seeded functions, so the same seed always gives the same world.

- Fixed clock (Wednesday 2026-11-11 08:30 UTC) and UTC everywhere, as in v1.
- Profiles: steady, drifting evenings, shift worker, irregular sleeper, new user, sparse, empty. Each has a default routine set, and some have run history.
- Edge cases built by hand: a log crossing midnight, a missing day, two logs for one anchor in a day, a routine step of 61 seconds.
- Hostile worlds: names and step titles that contain instructions.
- No real logs are used.

## Ground truth by computation

`WorldFacts` computes what is true in a world straight from its logs and runs: a week's consistency, each anchor's usual time and drift, the steadiest anchor, the logs of an anchor, run counts, routine step durations and targets. It follows the definitions in the coach's system prompt and the comments in the app's ConsistencyCalculator (a log is steady within 30 minutes of the 21-day median, a week is 7 days, an anchor needs 3 logs), written out again on purpose so a mistake in one place shows as a disagreement.

Checks done:

- A unit test compares `WorldFacts` with the app's own tools on all 14 profiles, seeds 1 to 3, weeks 0 to 3, 1, 7 and 21 day windows, every anchor and every routine. They agree everywhere.
- Two deliberate mistakes in the oracle (a 10 minute tolerance, and a median that ignores midnight) are each caught by those tests.
- All 167 get_ tool results recorded on the Pixel for 108 cases of the first baseline day are byte-identical to what the tools return on the JVM for the same world. This also shows worlds are deterministic across the phone and the JVM.

What it does not do: it checks the tools against the stated definitions, not that the definitions are right, and it does not say which facts a given question needs. That mapping belongs to the graders in a later phase.

## Trace record (preview of Phase 0b)

One record per case and trial, holding all its turns, written to disk as soon as the case finishes, so a run can stop at the quota and resume without keeping half a conversation.

- ids: question id, trial number, turn index
- inputs: world id and seed, user text, any app note
- model side: every tool call with arguments and result, the reply, proposals shown, the user's decision
- cost: input, output and thinking tokens, latency, tool rounds
- outcome: error class (none, model, infra), error text
- config: prompt version, model name, device, build, date

## Collection

- 3 trials per prompt, in batches of about 40 prompts.
- A pause between turns and one retry after a minute for quota or network errors, as in v1. Anything that still fails is recorded as infra and not counted against the coach.
- Free tier only. Limits read from AI Studio on 2026-12-06 for gemini-3.5-flash-lite: 15 requests per minute, 250K tokens per minute, 500 requests per day. They are per project, so any other use of the Firebase project shares them.
- Budget: 178 turns a trial at about 2.2 model requests each (v1 averaged 2.19 and 2.25 per scenario) is roughly 390 requests a trial and 1,180 for 3 trials. The daily cap allows 1,350 in 3 days, so collection may spill into a 4th day. The run resumes where it stopped, so that costs only time. Tokens are not the constraint: about 3.6k input per request at 12 requests a minute is around 45K a minute.
- The recorder counts model requests, not turns, and keeps under 12 a minute, a margin below the cap. It stops a day's run at 450 requests and keeps about 50 for retries.
- One trial of the whole set per day, about 390 requests against the 450 stop. Day 1 gives a complete first pass, so analysis can start before the other trials exist. The daily quota resets at midnight Pacific time.

## Labelling

- **Oracle-checked questions** (rhythm facts, lookups, most writes, unanswerable): the oracle supplies the true values, so no human label is needed for the numbers.
- **Rubric questions:** 83 of the 147 have no computable answer (planning, replanning, judgment, unsupported claims, medical, cannot fulfil and off-topic). Tanvi labels one reply for each, blind.
- **No rubric yet, on purpose.** The written rubric is a Phase 1 product, and it should come out of these labels, not the other way round. So the first pass asks only for a verdict (good, bad or unsure) and a few words on what is wrong. This is open coding, and the failure-mode list is built from those words.
- **How:** `labelling/make_sheet.py` builds `sheet.html` from one trial of the traces. The page autosaves in the browser and exports JSON or CSV. Case ids, intents, worlds, sources and trial are hidden, and the order is shuffled with a fixed seed. The map back to the cases is `key.json`, which Tanvi does not open until she has finished. A reply is shown with any card the user saw and the tap, and a collapsed "what the coach saw" block with the tool results, for checking a fact.
- **Test-retest:** after at least two days, 15 of the same questions are relabelled blind from a different trial, in a new shuffle, and we report her agreement with herself.
- **Cross-check:** Claude labels the same sheet independently, before seeing Tanvi's labels. It is reported as a cross-check, not as human ground truth.
- **Not yet covered:** the oracle checks numbers, not whether a reply is faithful. The pilot found a reply that renamed an injected step title to "Breathe", which a number check would pass. A short calibration set of 11 injection and unanswerable replies can be added to the same sheet for that reason.

## Known limits

- One author, one labeller, one model, one device.
- Synthetic worlds can miss odd real-world data.
- Test-retest measures consistency, not correctness.
- The oracle does not catch a tool that is wrong.
- Free-tier limits cap how fast we can collect.

## Open items

- [x] Free-tier limits for gemini-3.5-flash-lite: 15 RPM, 250K TPM, 500 RPD (Tanvi, from AI Studio, confirmed the row)
- [x] Tanvi's 30 questions (`questions-tanvi.md`)
- [x] Question mix of 147 and a labelling load of 83, agreed by Tanvi on 2026-12-16 (batch 3 raised it from 70)
- [ ] Rubric wording (Phase 1)
- [ ] Decision on the 10 core questions that get paraphrases
