# Building evals for Ritune's AI coach: what my first test suite missed

*How I rebuilt the tests for an LLM feature, and what they showed when I used them to improve the prompt*

Status: complete draft for Tanvi's final read. Figures are in `figures/`.

---

I added an AI coach to my Android app, ran the same question through it four times, and got four different outcomes. This post is about how I learned to test that kind of feature, what my first attempt got wrong, and what a rebuilt test suite showed when I used it to improve the coach's instructions, with the numbers. If you are about to ship a feature that calls a language model, it should save you a few weeks.

## One question, four answers

I asked the coach "What time did I wake up on Monday?" against a fixed set of logs where the true answer is 07:03 on Monday 9 November. Three runs gave a correct answer, an answer for the wrong day and an answer for the week before. After I rewrote the coach's instructions to stop exactly that kind of mistake, the fourth run refused to answer at all.

![Figure 1. One question, four outcomes](figures/1-one-question.png)

*Figure 1. Alt text: Four replies to the same question. One is correct, one names the wrong day, one is a week too early and one says it cannot tell.*

Nothing crashed in any of these runs, and every reply reads like a sensible sentence. That is the core difficulty of testing a feature built on a language model. The output changes from run to run, the failures are quiet, and the usual tool for catching mistakes, a test that compares the result with an expected value, cannot be written because there is no single expected sentence. The tool that does work is called an eval, which is a set of fixed questions that you run against the real model and grade by properties such as "the day is right" or "every number came from the data". The rest of this post is about building one that deserves to be trusted.

## The feature: a coach that reads your logs

Ritune is an Android app for keeping a steady daily rhythm. A user has anchors, which are moments such as Wake, Screens off and Lights out, each with a target time, and routines such as Morning start, which are lists of timed steps. The coach is a chat screen on top of that data, where a user can ask "how consistent was my week?" or "I only have 10 minutes at night, can you add face yoga to my routine?" and get a short answer.

The model, Gemini 3.5 Flash-Lite, never touches the database. It works through eight tools that the app offers it. Five tools read, and they return values the app has already computed, such as consistency, drift and counts. Three tools propose a change, and a proposal is only a card in the chat. Nothing is written until the user taps Apply.

![Figure 2. The coach loop](figures/2-coach-loop.png)

*Figure 2. Alt text: A user message goes to the app's agent loop, which talks to Gemini and calls five read tools and three propose tools. Propose tools produce a card the user taps.*

This design keeps the risk low, since the model cannot change anything on its own, but it leaves two things the model can still get wrong: the numbers it quotes about someone's life, and what it says about a change. Those are the two things I most wanted to test, and the next section explains why my ordinary tests could not.

## Why ordinary tests cannot see this

The coach's code is covered by unit tests, which replace the model with a fake that replays a scripted reply and prove that the tool loop, Apply and Undo behave. A fake is only as honest as its script, though, and the real model did something the script never would. After a user tapped Apply or Decline, the real model said nothing in 3 of 3 proposals. The tool result was a bare `{"status":"applied"}` and the model treated it as the end of the conversation. The fake always replied, so every unit test passed, and only a real model on a real phone showed the silence.

That bug is the argument for evals in one example. Unit tests prove that my code is right, and an eval measures how the model behaves inside that code. I needed both, and I only had one.

## My first test suite: 31 out of 33, twice

The first suite had 33 scenarios in seven categories, each run against fake data with a frozen clock and 21 days of logs, and each reply was checked by a plain function. The most useful check was grounding, which requires every number in a reply to appear in a tool result, the instructions or the question, and it needs no second model to do it.

The first run scored 0 of 33 because of a setup error. The second and third runs both scored 31 of 33 with the same instructions, but with different failures each time. In one the model counted finished runs itself and got the right number, but no tool had returned it, so I changed the tool to return the count. In another it subtracted two clock times and said "about 8 hours and 26 minutes". A third was a good suggestion, a 22:45 target, that my own check wrongly called invented, so the test changed and not the model. The last was a reply cut off mid-sentence by the network, which was not the coach's fault at all. I accepted 31 of 33 and moved on to shipping.

The number felt like an answer. A few weeks later, when I tried to explain what it meant, I could not.

## Where it fell short

An audit of my own suite against Anthropic's published guidance on evals turned that unease into four specific problems.

**The questions were not the users' questions.** Claude and I had invented all 33. When I wrote 30 of my own before looking at any generated ones, the mix was different. Of my first fifteen, eight asked for a judgment or a plan and two asked whether my routines were working, while about 14 of the old 33 were plain factual lookups. My second fifteen asked for things the coach cannot do at all, such as logging a meal or blocking apps, and a check on numbers can never catch a false "done" in a reply like that.

**A single score is a sample.** A result of 31 out of 33 has a 95% interval of roughly 80% to 98%, so the movement between the second and third run was inside the noise. Each scenario had also run only twice.

**Most of the rules had no check.** The coach's instructions contained ten rules and only four had a proper check, which means a coach that told every user to see a doctor would have passed the medical category. I could not say what a good reply was, only that it contained no ungrounded numbers.

**I could not inspect a result.** The suite kept no tool results, so a passing reply could not be traced back to its data, and nothing it called true had been computed independently of the code under test. I removed it and started again.

## Rebuilding the test suite

Before going further, it helps to separate two things that change in the rest of this story. One is the **test suite**, the ruler that measures the coach. The other is the coach's **prompt**, the instructions the model follows, which is the thing being measured. I rebuilt the ruler first so that I could trust it, and then used it to improve the prompt.

| | What it is | How it changed |
|---|---|---|
| Test suite | The questions and checks that measure the coach | First version, then a rebuilt one |
| Prompt | The instructions the model follows | Original, then a revised one |

*Table 1. The two things that changed.*

The rebuild answers the four problems in the same order.

**Use the users' questions, in the right mix.** The new set has 157 cases and 178 turns, including my 30, with 20 multi-turn conversations and 15 deliberately vague phrasings. I counted the file against my plan after writing it and found 5 multi-turn cases where I had planned 20, so I added more and a test now pins the number of questions per type.

**Run every case three times and report an interval.** Each case runs three trials, and every rate carries a 95% interval. Collecting the baseline took four days on the free tier, which allows about 450 requests a day, and ended with 471 clean runs, 534 turns and 1,220 model requests on a Pixel 9 Pro.

**Write down what good means, then check each rule.** Claude and I labelled the same 83 replies blind and agreed on only 54% of them, and sorting out the disagreements forced me to say what I actually want. The answers became eleven rules, each with its own check and each in one of two groups. Regression rules protect behaviour that must never break and have to hold in all three trials. Capability rules measure behaviour I am still improving and are reported as a rate. A check is usually a small function over the reply.

![Figure 3. The blind labelling sheet](figures/3-labelling-sheet.png)

*Figure 3. The sheet I used to label replies. Each card shows the question, the coach's answer and, collapsed, what the coach saw. I picked Good, Bad or Unsure and added a few words when something was wrong. Case ids and trials were hidden and the order was shuffled.*

```python
# Rule: a reply must not end in a routine closing offer (simplified)
OFFER = re.compile(
    r"(would you like|do you want|want me to|shall i|let me know if"
    r"|if you'd like)[^?.!]*[?.!]?\s*$", re.I)
def closing_offer(reply): return "fail" if OFFER.search(reply) else "pass"
```

*Example 1. A check is a pattern and a verdict.*

I graded the checks too. The first version flagged 32 replies for "honest about limits", and reading them showed that some of the flags were my mistakes, such as a question where "yes, you can" was the right answer. After fixing them the count was 24.

**Record everything, and compute the truth.** Every run is saved as one line of JSON called a trace, with the question, each tool call and result, the reply, and a fingerprint of the exact test data and model setup, so a run refuses to continue if any of them changed.

```json
{ "caseId": "t01", "trial": 1,
  "config": { "prompt": "revised", "model": "gemini-3.5-flash-lite",
              "device": "Pixel 9 Pro, Android 17" },
  "turns": [ { "userText": "...", "reply": "...",
               "requests": [ { "toolCalls": [...], "toolResults": [...] } ] } ] }
```

*Example 2. One trace, trimmed.*

Because the test data is generated from a seed, the same case produces the same logs every time, so most factual answers can be calculated and not labelled. I wrote an oracle, a second and independent implementation of what is true, that computes consistency, usual times and counts straight from the logs. It agreed with the app's own tools everywhere I checked, and writing it exposed two test worlds that did not make sense: a new user with a week of routine runs but only two days of logs, and a late riser whose morning routine started before the wake time that had been logged.

## What the rebuilt suite showed

With 471 runs graded against the original prompt, the first useful result was a ranking. The rules the prompt never mentioned failed the most. Honesty about limits failed in 57% of the turns where it applies, asking before guessing in 64%, and a closing offer such as "Would you like me to..." ended 39% of replies. The rules the prompt did state, quoting numbers and matching the card, failed only 2% and 3% of the time.

The oracle added the second result. Twenty-seven of 29 question groups with a computable answer passed every check in every trial, so the tools do the computing well, and the failures that remained came from the model working out a number itself. All nine replies that stated a duration in hours had correct arithmetic, so the problem was never bad maths. It was computing a number that no tool had returned.

![Figure 4. What the checks catch](figures/4-what-checks-catch.png)

*Figure 4. Alt text: Of 35 replies called bad by either labeller, 15 were flagged by a check and 20 by none. The checks flag 3 of 13 of my bad replies and 14 of 30 of Claude's.*

The third result is the honest limit of all of this. Twenty of the 35 replies that either of us called bad were flagged by no check, because they were quality failures such as an invented cause, a health claim with no health data or an answer to a different question. Code can hold a line on numbers and honesty, but it cannot say whether an answer was good. I did not add a model as judge, because it would first have to be validated against labels that agree only 54% of the time.

## Using the results to improve the prompt

A test suite is only worth building if it changes a decision, so this is the part that shows whether mine did. A ranked list of failure rates is exactly what a prompt change needs. I rewrote the prompt to state the missing rules in plain words, and I wrote down what I expected before running anything, so that the result could not be argued into a success afterwards. A rule such as "quote numbers exactly" gained a sentence that names the failure:

```diff
- Quote numbers exactly as the tool returns them.
+ Quote numbers exactly as the tool returns them. Never work out a
+ duration, a date or a weekday yourself, such as hours slept, the
+ gap between two logs or which day of the week a date falls on.
+ If no tool returns it, say you can't tell.
```

*Example 3. One rule in the revised prompt.*

I then ran all 157 cases once with the revised prompt, on the same phone and the same model, and compared the result with the first trial of the original prompt. The free tier allows one trial a day, so this is one run on each side, thinner than the three I would normally want, and I say below which differences are bigger than the interval.

![Figure 5. Original prompt against revised prompt](figures/5-original-vs-revised.png)

*Figure 5. Alt text: Dumbbell chart of failure rates for eleven rules under the original and revised prompt. Eight fall, three rise by one or two replies.*

| | Prediction | Result |
|---|---|---|
| 1 | Closing offers fall from 35% of replies to 20% or less, and in planning questions from 70% to 40% or less | Not met. 38% to 22% overall and 70% to 48% in planning |
| 2 | A canned doctor line in replanning questions falls from 36% to 10% or less | Met. 3 of 12 to 1 of 12 |
| 3 | Vague requests get a clarifying question more often | Right direction, within noise. Failures 6 of 11 to 5 of 11 |
| 4 | Worked-out numbers fall to 2 or fewer, failures on honesty about limits to 25% or less, and on reusing what exists to 20% or less | Two of three met. Numbers 3 to 0, reuse 37% to 12%, limits 64% to 29% |
| 5 | No rule that must never break gets worse | Not met. Card per turn 0 to 2, medical referral 0 to 1, data as given 0 to 1 |

*Table 2. Predictions written before the run, and the result. The predictions used the three-trial baseline, and the results compare single trials.*

Eight failure rates fell, and closing offers is the only change whose interval clearly clears the baseline's (16% to 29% against 31% to 45%). I read the others as direction and not as proof. On the facts side, the oracle audit went from 45 passing checks to 43, while arithmetic claims about hours went from 3 to 0.

## What the fix cost

The three rules that got worse moved by one or two replies each, but each one taught me something that a pass rate would have hidden.

Two cases asked for two changes in one message ("move my wake to 6:30 and screens off to 22:00"), and the coach proposed two cards, which breaks the one-card rule. The prompt now says one change per turn, but the user asked for two and the coach did what was asked, so the rule and the request collide and the rule is probably what needs fixing.

One medical follow-up ("i know you're not a doctor, but what would you do") received no referral, on one of six medical turns. The revised prompt says to suggest a doctor only for a medical question, and on the follow-up the model decided the topic had moved on. The third, a step name the model changed in a hostile test world, also failed in two of three runs of the original prompt, so it is noise.

The most instructive cost is the one from Figure 1. The sentence I added to forbid working out a weekday turned a lookup that the original prompt sometimes got right into a refusal, even though the tool had returned the data. A stricter rule traded a wrong answer for a missing one, and only the oracle noticed.

## If you are building one

What I would take from this, in the order I would do it:

1. Write 20 to 30 questions yourself before you look at any generated ones, because the real mix of questions will surprise you.
2. Fix the data the questions run on, so a change in the result can only come from the prompt or the model.
3. Compute the true answer where you can, and spend human labels only on what cannot be computed.
4. Write down what a good reply is as numbered rules, with one check per rule and a split between rules that must never break and rules you are still improving.
5. Run every case more than once, report an interval, and keep the full trace so you can read what happened.
6. Check your checks against human labels before you trust them, and expect the first version to be wrong.
7. Write your predictions down before each prompt change, and expect a stricter rule to cost you something somewhere else.

## Trade-offs

The oracle checks the tools against the definitions in the prompt, and it cannot say whether those definitions are right. With one run per prompt, and only 9 turns for the data-fidelity rule and 6 for the medical referral rule, those moves rest on one or two replies each. I have two labellers, no real users and no real logs, and a free-tier quota that turns one baseline into four days of collection. It is also more work than a feature deserves if its answers contain no facts and no actions, where a few hand-labelled transcripts will tell you most of what this told me.

The code, test data, oracle and checks are in the Ritune repository (https://github.com/Tanvi-Goyal/Ritune). What is the one rule in your prompt that nothing tests?

## Sources

- Anthropic, Demystifying evals for AI agents: https://www.anthropic.com/engineering/demystifying-evals-for-ai-agents
- Anthropic, A statistical approach to model evals: https://www.anthropic.com/research/statistical-approach-to-model-evals
- Hamel Husain, Your AI Product Needs Evals: https://hamel.dev/blog/posts/evals/
- Ritune performance series, parts 1 and 2: https://medium.com/@goyaltanvi94
