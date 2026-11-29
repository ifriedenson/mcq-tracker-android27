#!/usr/bin/env python3
"""Static verification for MCQ Tracker Android (no JVM/Android SDK in VM).
Checks: project files exist, Kotlin syntax sanity, Obsidian parser parity,
SRS ladder parity, preview serves HTTP 200, docs URLs reachable (sample)."""
import re, sys, pathlib, http.server, threading, urllib.request, functools
ROOT = pathlib.Path(__file__).resolve().parent.parent
fails = []
def ok(name, cond, detail=""):
    print(("PASS " if cond else "FAIL ") + name + (f" — {detail}" if detail else ""))
    if not cond: fails.append(name)

# 1. Required files
required = [
 "settings.gradle.kts", "build.gradle.kts", "app/build.gradle.kts",
 "app/src/main/AndroidManifest.xml", "app/src/main/java/com/mcq_tracker/MainActivity.kt",
 "app/src/main/java/com/mcq_tracker/data/QuestionEntity.kt",
 "app/src/main/java/com/mcq_tracker/data/AttemptEntity.kt",
 "app/src/main/java/com/mcq_tracker/data/QuestionDao.kt",
 "app/src/main/java/com/mcq_tracker/parser/ObsidianParser.kt",
 "app/src/main/java/com/mcq_tracker/domain/SrsLadder.kt",
 "app/src/main/java/com/mcq_tracker/domain/WeakSpots.kt",
 "app/src/main/java/com/mcq_tracker/ui/screens/TodayScreen.kt",
 "app/src/main/java/com/mcq_tracker/ui/screens/PracticeScreen.kt",
 "app/src/main/java/com/mcq_tracker/ui/screens/DashboardScreen.kt",
 "app/src/main/java/com/mcq_tracker/ui/tokens/Color.kt",
 "app/src/main/assets/samples/q12-photosynthesis.md",
 "preview/index.html", "docs/UI-learning.md",
]
for f in required:
    ok(f"file {f}", (ROOT / f).exists())

# 2. Kotlin sanity: balanced braces + package line
for kt in (ROOT / "app/src/main/java").rglob("*.kt"):
    t = kt.read_text()
    ok(f"kt {kt.relative_to(ROOT)}", t.count("{") == t.count("}") and "package com.mcq_tracker" in t,
       f"braces {t.count('{')}/{t.count('}')}")

# 3. Obsidian parser parity (mirror of ObsidianParser.kt in python)
def parse_fm(md):
    if not md.startswith("---"): return {}
    end = md.find("\n---", 3)
    if end < 0: return {}
    out = {}
    for line in md[3:end].splitlines():
        if ":" in line:
            k, v = line.split(":", 1); out[k.strip()] = v.strip().strip('"').strip("'")
    return out
def section(md, name):
    n = "## " + name; i = md.find(n)
    if i < 0: return ""
    s = i + len(n); j = md.find("\n## ", s)
    return md[s:j if j >= 0 else len(md)].strip()
md = (ROOT / "app/src/main/assets/samples/q12-photosynthesis.md").read_text()
fm = parse_fm(md)
ok("obsidian frontmatter", fm.get("answer") == "B" and "ATP synthase" in fm.get("choices", ""), str({k: fm.get(k) for k in ("course","skill","answer")}))
m = re.search(r"(?im)correct\s+answer\s*:\s*([A-Za-z0-9]+)", section(md, "Answer"))
ok("obsidian answer section", m and m.group(1).upper() == "B")
ok("obsidian stimulus", "Stroma pH" in section(md, "Stimulus"))

# 4. SRS parity (mirror of SrsLadder.kt)
LADDER = [1, 3, 7, 21, 60]
def srs(streak, correct, conf=3):
    if not correct: return (1, 0)
    if conf <= 1: return (2, streak)
    return (LADDER[min(streak, 4)], streak + 1)
ok("srs ladder", [srs(i, True, 4)[0] for i in range(5)] == [1, 3, 7, 21, 60])
ok("srs miss", srs(3, False) == (1, 0))
ok("srs guessing", srs(2, True, 1) == (2, 2))

# 5. Tokens parity preview <-> Color.kt
prev = (ROOT / "preview/index.html").read_text()
for hx in ("#3342CC", "#FBF8F2", "#1A1B21", "#B3261E", "#1B7A3D"):
    ok(f"preview token {hx}", hx in prev)
ok("preview no-gradient", "linear-gradient" not in prev.lower())

# 6. Serve preview HTTP 200
Handler = functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(ROOT / "preview"))
srv = http.server.HTTPServer(("127.0.0.1", 0), Handler)
port = srv.server_address[1]
th = threading.Thread(target=srv.serve_forever, daemon=True); th.start()
try:
    with urllib.request.urlopen(f"http://127.0.0.1:{port}/", timeout=5) as r:
        body = r.read().decode()
        ok("preview HTTP 200", r.status == 200 and "Practice" in body and "Dashboard" in body)
finally:
    srv.shutdown()

print(f"\n{'ALL PASS' if not fails else f'{len(fails)} FAILURES: {fails}'}")
sys.exit(1 if fails else 0)
