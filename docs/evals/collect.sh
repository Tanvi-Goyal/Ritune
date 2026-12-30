#!/bin/sh
# Collects coach traces on the connected phone. Usage: sh docs/evals/collect.sh <trials> <run name> <cases>
# Cases are ids joined by + (for example t21+t29) or the word all. The App Check debug token is read
# from local.properties and passed through the environment, never on the command line.
set -e
cd "$(dirname "$0")/../.."
token=$(grep '^coachEvals.appCheckToken=' local.properties | cut -d= -f2)
[ -n "$token" ] || { echo "No coachEvals.appCheckToken in local.properties" >&2; exit 1; }
env "ORG_GRADLE_PROJECT_android.testInstrumentationRunnerArguments.firebaseAppCheckDebugSecret=$token" \
  ./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  -Pandroid.testInstrumentationRunnerArguments.class=com.ritune.evals.CoachEvalTest \
  -Pandroid.testInstrumentationRunnerArguments.evalTrials="$1" \
  -Pandroid.testInstrumentationRunnerArguments.evalRun="$2" \
  -Pandroid.testInstrumentationRunnerArguments.evalCases="$3" \
  --console=plain -q
