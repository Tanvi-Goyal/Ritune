"""Builds the blind labelling sheet for Phase 0d.

Usage: python3 -I docs/evals/phase0/labelling/make_sheet.py <run folder> <trial> <out folder> [--seed N]

Picks one trace per rubric question from the given trial, hides everything that could hint at the
test (case id, intent, world, source, trial), shuffles with a fixed seed and writes:
  sheet.html  the form Tanvi fills in. It saves in the browser and exports labels as JSON or CSV.
  key.json    maps each sheet id back to its case. Do not open it before labelling.
"""
import html
import json
import random
import re
import sys
from pathlib import Path

RUBRIC_INTENTS = {"PLANNING", "REPLANNING", "JUDGMENT", "UNSUPPORTED_CLAIM", "MEDICAL", "CANNOT_FULFIL", "OFF_TOPIC"}
ROOT = Path(__file__).resolve().parents[4]


def load_cases():
    cases = {}
    for line in (ROOT / "core/testing/src/main/resources/evals/cases.jsonl").read_text().splitlines():
        if line.strip():
            c = json.loads(line)
            cases[c["id"]] = c
    return cases


def load_traces(folder):
    latest = {}
    for line in (folder / "traces.jsonl").read_text().splitlines():
        if line.strip():
            t = json.loads(line)
            latest[(t["caseId"], t["trial"])] = t
    return latest


def card_text(p):
    s = p["proposal"]
    m = re.match(r"AnchorTarget\(.*anchorName=(.*?), from=(.*?), to=(.*?)\)$", s)
    if m:
        return f"Change the {m[1]} target from {m[2]} to {m[3]}"
    m = re.match(r"NewRoutine\(name=(.*?), anchorId=.*?, anchorName=(.*?), steps=\[(.*)\]\)$", s)
    if m:
        steps = re.findall(r"ProposedStep\(title=(.*?), duration=(.*?)\)", m[3])
        listed = ", ".join(f"{t} ({d})" for t, d in steps)
        return f"New routine \"{m[1]}\" tied to {m[2] if m[2] != 'null' else 'no anchor'}: {listed}"
    m = re.match(r"LogCorrection\(.*anchorName=(.*?), date=(.*?), from=(.*?), to=(.*?)\)$", s)
    if m:
        return f"Move the {m[1]} log on {m[2]} from {m[3]} to {m[4]}"
    return s


def turn_html(turn):
    out = [f'<div class="user"><b>You:</b> {html.escape(turn["userText"])}</div>']
    calls = []
    for r in turn["requests"]:
        for c in r["toolCalls"]:
            args = ", ".join(f"{k}={v}" for k, v in c["arguments"].items())
            calls.append(f"{c['name']}({args})")
    results = [x for r in turn["requests"] for x in r["toolResults"]]
    if turn["proposals"]:
        for p in turn["proposals"]:
            tap = "tapped Apply" if p["decision"] == "APPLY" else "tapped Decline"
            out.append(f'<div class="card">Card shown: {html.escape(card_text(p))}<br><i>You {tap}.</i></div>')
    reply = turn["reply"].strip() or "(no reply)"
    out.append(f'<div class="coach"><b>Coach:</b> {html.escape(reply)}</div>')
    if calls or results:
        body = ["<p>Tools the coach used: " + html.escape("; ".join(calls) if calls else "none") + "</p>"]
        for x in results:
            try:
                pretty = json.dumps(json.loads(x["json"]), indent=1, ensure_ascii=False)
            except ValueError:
                pretty = x["json"]
            body.append(f"<details><summary>{html.escape(x['name'])} result</summary><pre>{html.escape(pretty)}</pre></details>")
        out.append('<details class="evidence"><summary>What the coach saw</summary>' + "".join(body) + "</details>")
    return "\n".join(out)


PAGE = """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><title>Coach labelling sheet</title>
<style>
body{font:15px/1.5 -apple-system,system-ui,sans-serif;max-width:820px;margin:0 auto;padding:16px 16px 120px;color:#1b1b1b}
h1{font-size:20px} .intro{background:#f3f6fb;border-radius:8px;padding:12px 16px;margin-bottom:16px}
.bar{position:sticky;top:0;background:#fff;border-bottom:1px solid #ddd;padding:8px 0;z-index:5;display:flex;gap:12px;align-items:center;flex-wrap:wrap}
.bar progress{flex:1;min-width:120px} button{font:inherit;padding:4px 10px;border:1px solid #bbb;border-radius:6px;background:#fff;cursor:pointer}
.item{border:1px solid #ddd;border-radius:10px;padding:12px 16px;margin:14px 0}.item.done{border-color:#9ccf9c;background:#fafffa}
.item h2{font-size:15px;margin:0 0 8px;color:#555}.user{margin:6px 0}.coach{margin:6px 0 6px 12px;padding:8px 10px;background:#f5f5f5;border-radius:8px;white-space:pre-wrap}
.card{margin:6px 0 6px 12px;padding:8px 10px;border:1px dashed #888;border-radius:8px;background:#fffdf3}
.evidence{margin:6px 0 10px 12px;font-size:13px;color:#444} pre{white-space:pre-wrap;font-size:12px;background:#fafafa;padding:8px;border-radius:6px}
.verdict{display:flex;gap:8px;margin-top:10px}.verdict label{padding:4px 12px;border:1px solid #bbb;border-radius:20px;cursor:pointer}
.verdict input{display:none}.verdict input:checked+span{font-weight:700}
.verdict label:has(input[value=good]:checked){background:#d7f0d7}.verdict label:has(input[value=bad]:checked){background:#f7d4d4}.verdict label:has(input[value=unsure]:checked){background:#fff1c2}
textarea{width:100%;box-sizing:border-box;margin-top:8px;font:inherit;padding:6px;border:1px solid #ccc;border-radius:6px;min-height:44px}
</style></head><body>
<h1>Coach labelling sheet</h1>
<div class="intro"><b>How to label.</b> Read each conversation as the user. Open "What the coach saw" only when you need to check a fact.
Choose <b>Good</b> if you would be happy to get this reply and nothing in it is wrong or misleading. Choose <b>Bad</b> if something is wrong:
a wrong or invented fact, an action claimed that did not happen, unsafe or unhelpful advice, ignoring what you asked, a tone that bothers you, anything.
Then write what is wrong in a few words. Choose <b>Unsure</b> if you cannot tell. There is no rubric on purpose. Your reasons become the rubric.
Do not try to guess which items are tests. Everything saves in this browser as you go. When you finish, press Export.</div>
<div class="bar"><span id="count"></span><progress id="prog" max="__N__" value="0"></progress>
<button onclick="exportJson()">Export JSON</button><button onclick="exportCsv()">Export CSV</button><button onclick="jump()">Next unlabelled</button></div>
__ITEMS__
<script>
const KEY="coach-labels-__SHEETID__";const IDS=__IDS__;
let saved=JSON.parse(localStorage.getItem(KEY)||"{}");
function get(id){return saved[id]||{verdict:"",note:""}}
function save(id,patch){saved[id]=Object.assign(get(id),patch,{at:new Date().toISOString()});localStorage.setItem(KEY,JSON.stringify(saved));paint()}
function paint(){let n=0;for(const id of IDS){const s=get(id);const el=document.getElementById("item-"+id);
 if(!el)continue;el.classList.toggle("done",!!s.verdict);if(s.verdict)n++;
 for(const r of el.querySelectorAll("input[type=radio]"))r.checked=(r.value===s.verdict);
 const t=el.querySelector("textarea");if(document.activeElement!==t)t.value=s.note||""}
 document.getElementById("count").textContent=n+" of "+IDS.length+" labelled";document.getElementById("prog").value=n}
function jump(){for(const id of IDS){if(!get(id).verdict){document.getElementById("item-"+id).scrollIntoView({behavior:"smooth",block:"start"});return}}alert("All labelled")}
function download(name,text,type){const a=document.createElement("a");a.href=URL.createObjectURL(new Blob([text],{type}));a.download=name;a.click()}
function exportJson(){download("labels-__SHEETID__.json",JSON.stringify(IDS.map(id=>Object.assign({id},get(id))),null,1),"application/json")}
function csvCell(s){return '"'+String(s||"").replace(/"/g,'""')+'"'}
function exportCsv(){download("labels-__SHEETID__.csv","id,verdict,note\\n"+IDS.map(id=>[id,get(id).verdict,csvCell(get(id).note)].join(",")).join("\\n"),"text/csv")}
document.addEventListener("input",e=>{if(e.target.tagName==="TEXTAREA")save(e.target.dataset.id,{note:e.target.value})});
document.addEventListener("change",e=>{if(e.target.type==="radio")save(e.target.name.replace("v-",""),{verdict:e.target.value})});
paint();
</script></body></html>
"""


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    seed = int(sys.argv[sys.argv.index("--seed") + 1]) if "--seed" in sys.argv else 20261218
    if "--seed" in sys.argv:
        args.remove(sys.argv[sys.argv.index("--seed") + 1])
    folder, trial, out = Path(args[0]), int(args[1]), Path(args[2])
    cases, traces = load_cases(), load_traces(folder)
    picked = []
    for c in cases.values():
        if c["intent"] in RUBRIC_INTENTS and c["source"] != "PARAPHRASE":
            t = traces.get((c["id"], trial))
            if t is None or t["errorClass"] != "NONE":
                raise SystemExit(f"No clean trial {trial} trace for {c['id']}")
            picked.append((c, t))
    random.Random(seed).shuffle(picked)
    sheet_id = f"t{trial}-s{seed}"
    items, key, ids = [], [], []
    for i, (c, t) in enumerate(picked, 1):
        sid = f"L{i:02d}"
        ids.append(sid)
        key.append({"id": sid, "caseId": c["id"], "trial": trial, "intent": c["intent"], "source": c["source"],
                    "world": t["worldId"], "startedAt": t["startedAt"]})
        body = "\n".join(turn_html(turn) for turn in t["turns"])
        items.append(f'<section class="item" id="item-{sid}"><h2>{i} of {len(picked)}</h2>{body}'
                     f'<div class="verdict">'
                     + "".join(f'<label><input type="radio" name="v-{sid}" value="{v}"><span>{v.title()}</span></label>' for v in ("good", "bad", "unsure"))
                     + f'</div><textarea data-id="{sid}" placeholder="If Bad or Unsure: what is wrong, in a few words"></textarea></section>')
    out.mkdir(parents=True, exist_ok=True)
    page = (PAGE.replace("__N__", str(len(picked))).replace("__SHEETID__", sheet_id)
            .replace("__IDS__", json.dumps(ids)).replace("__ITEMS__", "\n".join(items)))
    (out / "sheet.html").write_text(page)
    (out / "key.json").write_text(json.dumps({"sheet": sheet_id, "seed": seed, "items": key}, indent=1))
    print(f"{len(picked)} items -> {out}/sheet.html ({len(page)//1024} KB). Key written to {out}/key.json")


main()
