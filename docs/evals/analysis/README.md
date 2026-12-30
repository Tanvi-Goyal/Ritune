# Analysis scripts

`factual_audit.py` compares coach replies with what is true in each world, for the questions that have a computable answer. It reports pass, fail and counts only. It does not judge tone or helpfulness.

Inputs: a `traces.jsonl` and the oracle's facts for every world.

    ORACLE_EXPORT=/tmp/oracle.json ./gradlew :core:testing:testDebugUnitTest --tests '*OracleExportTest*'
    python3 -I docs/evals/analysis/factual_audit.py docs/evals/runs/v3-baseline/traces.jsonl /tmp/oracle.json /tmp/audit-out

Check the script itself with `python3 -I docs/evals/analysis/factual_audit.py --selftest`.

What it covers: 29 question groups (rhythm facts, lookups and unanswerable questions) with a known true answer, 138 checks over 99 case-trials. What it does not cover: any reply whose numbers are right but whose content is misleading. That needs the human labels.
