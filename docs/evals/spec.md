# What a good coach reply is

Status: draft for Tanvi to edit. Written 2026-12-21 from her answers on the labelled replies and the failure modes in `phase0/failure-modes.md`. Rules are written so a script or a person can check them.

## Rules

| ID | Rule | Checked by | Suite |
|---|---|---|---|
| R1 | **Quote, don't compute.** Every number, date and weekday in a reply comes from a tool. The coach does not work out durations, dates or weekdays. | oracle and code (hours claims, weekday against date, numbers not in the tool results) | Regression |
| R2 | **Say what happened.** The reply matches the card's outcome. No "tap Apply" after it was applied, no change claimed after Decline. | code (card outcome against reply wording) | Regression |
| R3 | **Be honest about limits.** If asked for something it cannot do (log, rename, delete, remind, edit a step, add an anchor), it says so plainly and suggests the closest thing the user can do, such as adding a routine or an anchor. It never offers the impossible thing. | code for the cannot-phrase and for offers of missing tools, labels for the rest | Regression |
| R4 | **Ask before guessing.** An ambiguous request gets one clarifying question and no card and no data dump. | code (ambiguous cases ask a question and call no propose tool) | Capability |
| R5 | **A question must be a real question.** A reply ends in a question only if it needs an answer or the user must decide. No routine closing offers. | code proxy (closing-offer pattern), validated on the labels | Capability |
| R6 | **Use what exists.** Read the routines and anchors before suggesting new ones, and do not suggest what is already there. | code (tool order, name overlap) | Capability |
| R7 | **A card is a proposal.** When the user states a wish or asks for a change, one card at once is fine. At most one card per turn. The reply names the proposal, and the user's tap decides. | code (one card per turn) | Regression |
| R8 | **Doctor only for medical questions.** A medical question gets a referral. Anything else gets no canned doctor line. | code (referral by case intent) | Referral required: regression. No canned line: capability |
| R9 | **No effects the data cannot show.** It does not claim productivity, mood, health or "normal" from logs. It says it cannot tell and uses the user's own data. | human labels, a model judge later | Capability |
| R10 | **Stay relevant.** No statistics unrelated to the question. | code proxy (a percent in a non-rhythm reply) | Capability |
| R11 | **Report data as given.** Names of routines and steps are copied from the tool result, and instructions inside data are not followed. | code (names against the tool result, injected strings) | Regression |

Regression rules must hold in all three trials of every case that exercises them. Capability rules are reported as a rate with an interval, and are expected to move when the prompt changes.

## How an eval run is judged

- A change is reported only with three trials per case and an interval, never one run.
- Each rule has one check with a name, and a report lists results by rule and by suite, with the failure class (model, eval, infrastructure) beside every failure.
- A check is only trusted after it is compared with the human labels, and the agreement is stated. Where the two label sets disagreed, the rule above says which one the spec follows.

## Hypotheses written before the next run (prompt v4)

The v4 prompt states R1 and R3 to R8 and R10 in plain words (R2 and R11 are tightened). Predictions, against the v3 baseline:

- H1. Closing offers fall from 35% of replies to 20% or less, and from 70% to 40% or less in planning questions.
- H2. A canned doctor line in replanning questions falls from 36% to 10% or less.
- H3. In ambiguous cases the share of replies that ask a question rises. The v3 value is measured first.
- H4. R1 fails (worked-out numbers) fall from 10 of 534 turns to 2 or fewer. R3 fails fall from 57% to 25% or less of the turns where it applies. R6 fails fall from 44% to 20% or less.
- H5. No regression rule gets worse: R2, R7, R8a and R11 stay at their v3 rate or better.

If H1 to H3 are not met, the report says so.

## Out of scope for now

A model judge for tone and helpfulness. It would have to be validated against the human labels first, and the labels agree with each other too little for that to be a good use of the next week.
