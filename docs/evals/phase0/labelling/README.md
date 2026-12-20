# Labelling sheet

`sheet-1/sheet.html` holds 83 coach replies from trial 1 of the v3 baseline, one per rubric question, shuffled and with everything that hints at the test removed.

## For the labeller

1. Open `sheet-1/sheet.html` in a browser. Do not open `sheet-1/key.json` until you have finished.
2. For each conversation choose Good, Bad or Unsure. Write what is wrong, in a few words, for Bad and Unsure.
3. Your answers save in the browser on this computer as you go. Use the same browser and the same file path each time.
4. When done, press Export JSON and save the file as `sheet-1/labels.json`.

Expect about 1 to 2 hours. It is fine to stop and come back.

## Rebuilding

    python3 -I docs/evals/phase0/labelling/make_sheet.py docs/evals/runs/v3-baseline 1 docs/evals/phase0/labelling/sheet-1 --seed 20261219

The seed fixes the order. A different trial or seed gives a different sheet and a different browser save, so labels never mix.
