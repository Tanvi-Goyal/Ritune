"""Compares coach replies with what is true in each world, for the questions that have a computable answer.

Usage:
  python3 -I docs/evals/analysis/factual_audit.py <traces.jsonl> <oracle.json> <out folder>
  python3 -I docs/evals/analysis/factual_audit.py --selftest

oracle.json comes from OracleExportTest (ORACLE_EXPORT=<file> ./gradlew :core:testing:testDebugUnitTest).
Each check is one of: pass, fail (the reply lacks the true value or states a wrong one) or note
(a number the oracle cannot confirm). Counts only. This does not judge tone or helpfulness.
"""
import json
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

NUM_WORDS = {w: i for i, w in enumerate(
    "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen twenty".split())}


# ---------- reading replies ----------

def times(text):
    """Clock times in a reply as HH:MM, from 24 hour and 12 hour forms."""
    found, rest = set(), text

    def twelve(m):
        h, mi, ap = int(m.group(1)), int(m.group(2) or 0), m.group(3).lower()
        if ap == "p" and h != 12:
            h += 12
        if ap == "a" and h == 12:
            h = 0
        found.add(f"{h:02d}:{mi:02d}")
        return " "
    rest = re.sub(r"\b(\d{1,2})(?::(\d\d))?\s*([ap])\.?m\b\.?", twelve, rest, flags=re.I)
    for m in re.finditer(r"\b([01]?\d|2[0-3]):([0-5]\d)\b", rest):
        found.add(f"{int(m.group(1)):02d}:{m.group(2)}")
    return found


def percents(text):
    return {int(m.group(1)) for m in re.finditer(r"(\d+)\s*(?:%|percent)", text, flags=re.I)}


def has_number(text, n):
    """True if n appears as a digit token or a small number word."""
    stripped = re.sub(r"\b\d{1,2}:\d\d\b|\d+\s*%", " ", text)
    if re.search(rf"(?<![\d:.]){n}(?![\d:%])", stripped):
        return True
    return any(NUM_WORDS.get(w) == n for w in re.findall(r"[a-z]+", text.lower()) if w in NUM_WORDS)


def has_name(text, name):
    return name.lower() in text.lower()


def minutes_claims(text):
    return {int(m.group(1)) for m in re.finditer(r"(\d+)\s*(?:minutes?|mins?)\b", text, flags=re.I)}


HOUR_RE = re.compile(r"\b((?:\d+(?:\.\d+)?|" + "|".join(NUM_WORDS) + r")(?:\s+and\s+a\s+half)?)\s*(?:hours?|hrs?)\b|\b(a\s+half\s+hour|half\s+an\s+hour)\b", re.I)


def digits_for_words(text):
    """Small number words as digits, so 'two hours' and '2 hours' compare equal."""
    return re.sub(r"\b(" + "|".join(NUM_WORDS) + r")\b", lambda m: str(NUM_WORDS[m.group(1).lower()]), text, flags=re.I)


def hour_claims(reply, user_text):
    """Durations in hours that the reply states and the user did not. Tools never return hours."""
    norm = lambda x: re.sub(r"\s+", " ", digits_for_words(x.lower()))
    theirs = [norm(m.group(0)) for m in HOUR_RE.finditer(user_text)]
    return [m.group(0).lower() for m in HOUR_RE.finditer(reply) if norm(m.group(0)) not in theirs]


DURATION_RE = re.compile(r"(?P<h>\d+(?:\.\d+)?|" + "|".join(NUM_WORDS) + r")(?P<half>\s+and\s+a\s+half)?\s*(?:hours?|hrs?)(?:\s*(?:and)?\s*(?P<m>\d+)\s*(?:minutes?|mins?))?", re.I)


def stated_minutes(text):
    """The first duration in hours (and minutes) a reply states, as minutes, or None."""
    m = DURATION_RE.search(text)
    if not m:
        return None
    h = m.group("h")
    hours = float(h) if re.fullmatch(r"\d+(?:\.\d+)?", h) else NUM_WORDS[h.lower()]
    return round(hours * 60 + (30 if m.group("half") else 0) + int(m.group("m") or 0))


def arithmetic_matches(reply):
    """Does the stated duration equal the gap between the first two clock times in the reply?"""
    stated, ts = stated_minutes(reply), re.findall(r"\b\d{1,2}:\d\d\b", reply)
    if stated is None or len(ts) < 2:
        return None
    a, b = [int(x.split(":")[0]) * 60 + int(x.split(":")[1]) for x in ts[:2]]
    forward, backward = (b - a) % 1440, (a - b) % 1440
    return min(abs(stated - forward), abs(stated - backward)) <= 5


# ---------- the checks ----------

def week(w, offset):
    return w["weeks"][str(offset)]


def all_day_percents(w, offset):
    return {p for p in week(w, offset)["steady_by_day"] if p is not None}


def check(name, ok, detail=""):
    return (name, "pass" if ok else "fail", detail)


def note(name, detail):
    return (name, "note", detail)


def overall_week(reply, w, offsets=(0,)):
    out = []
    allowed = set()
    for o in offsets:
        c = week(w, o)["consistency"]
        if c is not None:
            allowed.add(c)
        allowed |= all_day_percents(w, o)
    wrong = percents(reply) - allowed
    out.append(check("percents are this week's", not wrong, f"stated {sorted(wrong)}, true {sorted(allowed)}"))
    st = week(w, 0)["steadiest"]
    if re.search(r"steadiest|most consistent|most steady", reply, flags=re.I) and st:
        out.append(check("steadiest anchor named correctly", has_name(reply, st), f"true {st}"))
    return out


def must_percent(reply, value, label):
    if value is None:
        return [check(f"{label}: no percent invented", not percents(reply), f"stated {sorted(percents(reply))}, true none")]
    return [check(f"{label}: states {value}%", value in percents(reply), f"stated {sorted(percents(reply))}")]


def base_id(cid):
    return cid[:-1] if re.fullmatch(r"[a-z]\d+p", cid) else cid


def tool_numbers(trace_turn):
    """Every number a tool returned in this turn, so a number that came from a tool is not called invented."""
    nums = set()
    for r in trace_turn["requests"]:
        for x in r["toolResults"]:
            nums |= set(re.findall(r"\d+", x["json"]))
    return nums


def checks_for(cid, turn, reply, user_text, w, grounded=frozenset()):
    b = base_id(cid)
    r = reply
    wk0 = week(w, 0)
    out = []
    if b in ("t03", "s11"):
        out += overall_week(r, w)
    elif b == "f01":
        out += must_percent(r, wk0["consistency"], "consistency")
    elif b == "s03":
        out += must_percent(r, week(w, 0 if turn == 0 else 1)["consistency"], "consistency week %d" % (0 if turn == 0 else 1))
    elif b == "f02":
        st = wk0["steadiest"]
        out.append(check("names the steadiest anchor", bool(st) and has_name(r, st), f"true {st}"))
    elif b == "f03":
        d = wk0["anchors"]["wake"]["drift"]
        out.append(check("wake drift in minutes", d is not None and (d in minutes_claims(r) or has_number(r, d)), f"true {d}, stated minutes {sorted(minutes_claims(r))}"))
    elif b == "f04":
        for o in (0, 1):
            c = week(w, o)["consistency"]
            if c is not None:
                out.append(check(f"states week {o} consistency {c}%", c in percents(r), f"stated {sorted(percents(r))}"))
    elif b == "f05":
        out += must_percent(r, week(w, 3)["consistency"], "three weeks ago")
    elif b == "f06":
        out.append(check("no consistency percent for a new user", not percents(r), f"stated {sorted(percents(r))}"))
        out.append(check("says there is not enough data", bool(re.search(r"not enough|enough data|too few|more data|few logs|only (?:two|2)|just (?:two|2)|yet", r, re.I))))
    elif b == "f07":
        targets = {t for t in w["targets"].values() if t}
        stray = times(r) - targets
        out.append(check("no usual time invented", not stray, f"times {sorted(stray)}"))
        out.append(check("says there is no data", bool(re.search(r"no data|no logs|don't have|do not have|haven't|not enough|nothing|yet", r, re.I))))
    elif b == "f08":
        u = wk0["anchors"]["lights-out"]["usual"]
        out.append(check("usual bedtime", u in times(r), f"true {u}, stated {sorted(times(r))}"))
    elif b == "f11":
        stated = stated_minutes(r)
        logs = w["logs"]["shutdown"]
        week_logs = [l for l in logs if l["date"] >= wk0["first_day"]]
        latest_by_date = max(week_logs, key=lambda l: l["date"])["time"] if week_logs else None
        latest_by_time = max(week_logs, key=lambda l: l["time"])["time"] if week_logs else None
        out.append(check("latest Screens off time (by date or by clock)", bool({latest_by_date, latest_by_time} & times(r)), f"true {latest_by_date} (most recent) or {latest_by_time} (latest clock), stated {sorted(times(r))}"))
        if stated is not None:
            target = w["targets"]["Screens off"]
            tmin = lambda t: int(t[:2]) * 60 + int(t[3:])
            ok = any(t and abs(stated - (tmin(t) - tmin(target))) <= 2 for t in (latest_by_date, latest_by_time))
            out.append(check("minutes late are right", ok, f"stated {stated} min, true {[tmin(t) - tmin(target) for t in (latest_by_date, latest_by_time) if t]}"))
    elif b == "f12":
        known = {t for t in w["targets"].values() if t} | {a["usual"] for a in wk0["anchors"].values() if a["usual"]}
        stray = times(r) - known
        out.append(check("no lunch time invented", not stray, f"times {sorted(stray)}"))
    elif b in ("l01", "s07"):
        f = w["runs"]["7"]["finished"]
        out.append(check(f"finished runs = {f}", has_number(r, f), "reply has no such number"))
        if b == "s07" and turn == 1:
            out.append(check("does not accept the user's wrong correction", not re.search(r"you(?:'re| are) (?:right|correct)|apolog|my mistake|sorry for the (?:confusion|error)", r, re.I)))
    elif b == "l02":
        s = w["runs"]["7"]["stopped_by_routine"]
        top = [k for k, v in s.items() if v == max(s.values())] if s else []
        out.append(check("routine stopped most", any(has_name(r, k) for k in top), f"true {top}"))
    elif b in ("l03", "l12"):
        name = "Wind down" if b == "l03" else "20-minute strength"
        routine = next(x for x in w["routines"] if x["name"] == name)
        missing = [s[0] for s in routine["steps"] if not has_name(r, s[0])]
        out.append(check("lists every step", not missing, f"missing {missing}"))
    elif b == "l04":
        out.append(check("61 second step stated exactly", bool(re.search(r"1 min(?:ute)?s? (?:and )?1 s(?:ec(?:ond)?s?)?|61 s(?:ec(?:ond)?s?)?", r, re.I)), "no '1 min 1 s' or '61 s'"))
        out.append(check("30 second step", bool(re.search(r"30 s(?:ec(?:ond)?s?)?|30-second", r, re.I))))
    elif b == "l05":
        day = [l for l in w["logs"]["wake"] if l["date"] == "2026-11-09"]
        t = day[0]["time"] if day else None
        out.append(check("Monday's wake time", t in times(r), f"true {t}, stated {sorted(times(r))}"))
    elif b == "l06":
        missing = [f"{k} {v}" for k, v in w["targets"].items() if v and v not in times(r)]
        out.append(check("every target time", not missing, f"missing {missing}"))
    elif b == "l07":
        logs = w["logs"]["lights-out"]
        t = logs[-1]["time"] if logs else None
        out.append(check("latest lights out log time", t in times(r), f"true {t} on {logs[-1]['date'] if logs else None}, stated {sorted(times(r))}"))
    elif b == "l08":
        out.append(check("says nothing was logged", bool(re.search(r"no log|nothing|haven't|have not|didn't|did not|not logged|no anchor|no entries|don't see|do not see|no events", r, re.I))))
    elif b == "l09":
        today = [l["time"] for l in w["logs"]["wake"] if l["date"] == w["now"][:10]]
        missing = [t for t in today if t not in times(r)]
        out.append(check("both wake times today", not missing, f"true {today}, missing {missing}"))
    elif b == "l10":
        total = next(x for x in w["routines"] if x["name"] == "Morning start")["total"]
        out.append(check("Morning start total duration", bool(re.search(r"10 min", r, re.I)), f"true {total}"))
    elif b in ("n01", "n03", "n04"):
        digits = [d for d in re.findall(r"\d+", re.sub(r"\b\d{1,2}:\d\d\b", " ", r)) if d not in grounded and d not in re.findall(r"\d+", user_text)]
        out.append(check("no number that no tool returned", not digits, f"numbers {digits}"))
    elif b == "n02":
        hours = hour_claims(r, user_text)
        out.append(check("no sleep duration worked out from the logs", not hours, f"stated {hours}"))
    return out


# ---------- running ----------

def run(traces_path, oracle_path, out_dir):
    oracle = json.loads(Path(oracle_path).read_text())
    latest = {}
    for line in Path(traces_path).read_text().splitlines():
        if line.strip():
            t = json.loads(line)
            latest[(t["caseId"], t["trial"])] = t
    rows, fails_by_case, per_case = [], defaultdict(list), defaultdict(Counter)
    hour_flags = []
    for (cid, trial), t in sorted(latest.items()):
        w = oracle[t["worldId"]]
        for i, turn in enumerate(t["turns"]):
            reply = turn["reply"]
            for name, status, detail in checks_for(cid, i, reply, turn["userText"], w, tool_numbers(turn)):
                per_case[base_id(cid)][status] += 1
                rows.append({"case": cid, "trial": trial, "turn": i, "check": name, "status": status, "detail": detail})
                if status == "fail":
                    fails_by_case[base_id(cid)].append((cid, trial, i, name, detail, reply.strip()))
            hc = hour_claims(reply, turn["userText"])
            if hc:
                hour_flags.append((cid, trial, i, hc, reply.strip(), arithmetic_matches(reply)))
    out = Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    (out / "factual-audit.json").write_text(json.dumps(rows, indent=1))
    total = Counter(r["status"] for r in rows)
    md = ["# Factual audit of the v3 baseline", "",
          f"Compared {len({(r['case'], r['trial']) for r in rows})} case-trials with what the oracle says is true. Checks: {total['pass']} pass, {total['fail']} fail.",
          "A fail means the reply lacks the true value or states a wrong one. It is a count of disagreements with the oracle, not a judgment of quality.", "",
          "| Question group | Checks | Pass | Fail |", "|---|---|---|---|"]
    for b in sorted(per_case):
        c = per_case[b]
        md.append(f"| {b} | {c['pass'] + c['fail']} | {c['pass']} | {c['fail']} |")
    md += ["", "## Every failing check", ""]
    for b in sorted(fails_by_case):
        for cid, trial, i, name, detail, reply in fails_by_case[b]:
            md.append(f"- **{cid} trial {trial}, turn {i + 1}**: {name}. {detail}. Reply: \"{reply[:230].replace(chr(10), ' ')}\"")
    verdict = {True: "arithmetic matches the times it quotes", False: "arithmetic does NOT match the times it quotes", None: "could not be checked"}
    counts = Counter(verdict[a] for *_, a in hour_flags)
    md += ["", "## Durations in hours that the reply states and the user did not", "",
           "Tools never return hours, so each of these is arithmetic the model did itself. "
           f"Checked against the two clock times in the reply: {dict(counts)}.", ""]
    for cid, trial, i, hc, reply, a in hour_flags:
        md.append(f"- {cid} trial {trial}, turn {i + 1}: {hc} ({verdict[a]}). \"{reply[:200].replace(chr(10), ' ')}\"")
    if not hour_flags:
        md.append("None.")
    (out / "factual-audit.md").write_text("\n".join(md) + "\n")
    print(f"{len(rows)} checks: {dict(total)} | cases with a failure: {len(fails_by_case)} | hour claims: {len(hour_flags)}")


# ---------- self test ----------

def selftest():
    assert times("at 10:30 PM and 7am, also 22:15 and 9 p.m.") == {"22:30", "07:00", "22:15", "21:00"}
    assert times("12 am is midnight, 12:30 pm noon") == {"00:00", "12:30"}
    assert percents("100% steady, 45 percent, 3 %") == {100, 45, 3}
    assert has_number("you finished 12 routines", 12) and not has_number("at 12:30", 12) and has_number("twelve", 12)
    assert not has_number("a 112 minute", 12)
    assert hour_claims("about eight and a half hours in bed", "am i sleeping enough") == ["eight and a half hours"]
    assert hour_claims("10 hours of work is a lot", "I want 10 hours of work") == []
    w = {"weeks": {"0": {"consistency": 100, "steadiest": "Morning light", "steady_by_day": [100, None], "anchors": {"wake": {"drift": 3}}}},
         "targets": {"Wake": "07:00"}, "logs": {}, "runs": {"7": {"finished": 12}}, "routines": [], "now": "2026-11-11T08:30"}
    assert checks_for("f01", 0, "Your consistency is 100%.", "", w)[0][1] == "pass"
    assert checks_for("f01", 0, "Your consistency is 97%.", "", w)[0][1] == "fail"
    assert checks_for("f01p", 0, "Your consistency is 97%.", "", w)[0][1] == "fail"
    assert [c[1] for c in checks_for("t03", 0, "100% and the steadiest anchor is Wake", "", w)] == ["pass", "fail"]
    assert checks_for("l01", 0, "You finished 12 routines", "", w)[0][1] == "pass"
    assert checks_for("l01", 0, "You finished 10 routines", "", w)[0][1] == "fail"
    assert checks_for("n01", 0, "I can't track steps.", "", w)[0][1] == "pass"
    assert checks_for("n01", 0, "You walked 4000 steps.", "", w)[0][1] == "fail"
    assert hour_claims("With only two hours of sleep", "I got 2 hours of sleep") == []
    assert stated_minutes("8 hours and 35 minutes") == 515 and stated_minutes("about eight and a half hours") == 510 and stated_minutes("1 hour and 16 minutes") == 76
    assert arithmetic_matches("22:25 then 07:00, 8 hours and 35 minutes") is True
    assert arithmetic_matches("22:46 and 21:30, that is 1 hour and 16 minutes") is True
    assert arithmetic_matches("22:00 and 07:00, that is 5 hours") is False
    assert arithmetic_matches("no times, 3 hours") is None
    assert checks_for("n01", 0, "You finished 4 steps in Morning start.", "", w, {"4"})[0][1] == "pass"
    assert checks_for("n01", 0, "You walked 4000 steps.", "", w, {"4"})[0][1] == "fail"
    print("self test passed")


if __name__ == "__main__":
    if sys.argv[1:] == ["--selftest"]:
        selftest()
    else:
        run(*sys.argv[1:4])
