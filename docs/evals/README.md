# Coach evals

Collects traces of the real coach on fixed synthetic worlds. Grading comes later and reads only the traces.

| Piece (`:core:testing`, package `evals`) | Does |
|---|---|
| `EvalCase` | One prompt, its tags and the world it runs against |
| `EvalRun` | Runs cases through the app's own coach loop, trial by trial |
| `RecordingGateway` | Records every model request, tool call and tool result |
| `RequestLimiter` | Keeps to 12 requests a minute and 450 a day |
| `WorldFacts` | The true value of what a question asks, computed from a world and not through the app's tools (week consistency, usual times, drift, logs, runs, routines, targets) |
| `TraceStore` | One JSON line per case and trial, so a run can resume. Each world and model setup is kept once under `snapshots/` |

`CoachEvalTest` in `:app` is the on-device entry point. It currently runs three smoke cases.

## Run

Needs a registered App Check debug token in `local.properties` as `coachEvals.appCheckToken`, and a connected device. The token goes through the environment so it does not show in the process list.

```bash
env "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.firebaseAppCheckDebugSecret=$(grep '^coachEvals.appCheckToken=' local.properties | cut -d= -f2)" \
  ./gradlew :app:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  -Pandroid.testInstrumentationRunnerArguments.class=com.ritune.evals.CoachEvalTest \
  -Pandroid.testInstrumentationRunnerArguments.evalTrials=1
```

Add `-Pandroid.testInstrumentationRunnerArguments.evalRun=<name>` to start a separate set of traces.

Choose cases with `-Pandroid.testInstrumentationRunnerArguments.evalCases=t21+t29` (ids joined by `+`) or `evalCases=all`. Without it only three smoke cases run, so a stray command cannot spend a day's quota. Use `+` and not a comma, because Gradle splits arguments on commas. Run the same command again to resume. It stops with `CHANGED_SINCE_RECORDED` if the prompt, tools, model or a case's world differ from what the run already holds, so start a new run name then. A trial that fails three times for an unknown reason is no longer retried.

Pull the traces and snapshots with:

```bash
mkdir -p docs/evals/runs/smoke
adb exec-out run-as com.ritune tar -C files/evals/smoke -c . | tar -x -C docs/evals/runs/smoke
```

Do not open a traces file in an editor that reformats JSON. The store reads one trace per line and silently skips anything else, so a pretty-printed file looks empty to a resumed run.

Keep `leaveApksInstalledAfterRun`. Without it Gradle uninstalls the app after the run, which deletes the traces and the day's request count.
