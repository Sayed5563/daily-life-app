#!/usr/bin/env python3
"""Generate LeedsTable data from the scraped najaf.org page.

Usage: python3 tools/gen_leeds_table.py tools/data/najaf-leeds-2026.md <out LeedsTableData.kt>

The scraped page has twelve tables in calendar order (January first). The month
heading lines sit AFTER each table, so tables are taken by position and checked
by length (days in month) and by the date column, never by the heading.
Rows are local clock time for 2026 (BST 29 Mar - 24 Oct). They are stored as
GMT minutes. Any row that looks wrong stops the script; no time is ever guessed.
"""
import re
import sys

DAYS = [31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31]
SRC_URL = "https://najaf.org/english/prayer/united-kingdom?ct=leeds"
ACCESS_DATE = "2026-12-18"
COLS = ["midnight", "maghrib", "sunset", "noon", "sunrise", "dawn", "imsaak", "date"]


def fail(msg):
    sys.exit("ERROR: " + msg)


def parse(path):
    tables, cur = [], None
    for n, line in enumerate(open(path, encoding="utf-8"), 1):
        line = line.rstrip("\n")
        if line.startswith("| Midnight"):
            cur = []
            tables.append(cur)
        elif line.startswith("|") and not line.startswith("| ---"):
            if cur is None:
                fail(f"line {n}: row before any table header")
            cells = [c.strip() for c in line.strip("|").split("|")]
            if len(cells) != 8:
                fail(f"line {n}: expected 8 cells, got {len(cells)}")
            m = []
            for c in cells[:7]:
                if not re.fullmatch(r"\d\d:\d\d", c):
                    fail(f"line {n}: bad time {c!r}")
                h, mi = int(c[:2]), int(c[3:])
                if h > 23 or mi > 59:
                    fail(f"line {n}: bad time {c!r}")
                m.append(h * 60 + mi)
            if not cells[7].isdigit():
                fail(f"line {n}: bad date {cells[7]!r}")
            cur.append((n, dict(zip(COLS[:7], m)), int(cells[7])))
    return tables


def main():
    src, out = sys.argv[1], sys.argv[2]
    tables = parse(src)
    if len(tables) != 12:
        fail(f"expected 12 tables, found {len(tables)}")
    rows = []  # (month, day, dict)
    for mi, t in enumerate(tables):
        if len(t) != DAYS[mi]:
            fail(f"table {mi + 1} has {len(t)} rows, expected {DAYS[mi]}")
        for i, (n, r, d) in enumerate(t):
            if d != i + 1:
                fail(f"line {n}: date {d} out of order, expected {i + 1}")
            rows.append((mi + 1, d, n, r))
    # Midnight after 00:00 belongs to the next day: lift to 24h+.
    for _, _, n, r in rows:
        if r["midnight"] < 12 * 60:
            r["midnight"] += 1440
    # Clock-change rows: Noon jumps by about 60 minutes between consecutive days.
    jumps = []
    for i in range(1, len(rows)):
        dn = rows[i][3]["noon"] - rows[i - 1][3]["noon"]
        if abs(dn) > 5:
            jumps.append((rows[i][0], rows[i][1], dn))
    if len(jumps) != 2 or not (55 <= jumps[0][2] <= 65) or not (-65 <= jumps[1][2] <= -55):
        fail(f"unexpected Noon jumps: {jumps}")
    start, end = jumps[0][:2], jumps[1][:2]
    if start != (3, 29) or end != (10, 25):
        fail(f"clock changes {start}, {end} do not match 2026 BST (29 Mar - 24 Oct)")
    print(f"BST rows: {start} to day before {end}; jumps {jumps}", file=sys.stderr)

    def is_bst(m, d):
        return (3, 29) <= (m, d) < (10, 25)

    gmt = []
    for m, d, n, r in rows:
        off = 60 if is_bst(m, d) else 0
        v = [r[k] - off for k in ("dawn", "sunrise", "noon", "sunset", "maghrib", "midnight")]
        if not (v[0] < v[1] < v[2] < v[3] < v[4] < v[5]):
            fail(f"line {n}: times out of order {v}")
        if not all(0 <= x < 1440 for x in v):
            fail(f"line {n}: a GMT minute is outside 0..1439 {v}")
        gmt.append((m, d, n, v))
    # Day-to-day continuity in GMT (no unexplained jumps).
    worst = 0
    for i in range(1, len(gmt)):
        for c in range(6):
            diff = abs(gmt[i][3][c] - gmt[i - 1][3][c])
            worst = max(worst, diff)
            if diff > 12:
                fail(f"line {gmt[i][2]}: column {c} moves {diff} min in one day")
    print(f"max day-to-day change {worst} min", file=sys.stderr)

    lines = []
    for m, d, _, v in gmt:
        lines.append(f'    "{m:02d}-{d:02d} ' + " ".join(map(str, v)) + '",')
    with open(out, "w", encoding="utf-8") as f:
        f.write(f"""package app.dailylife.core.prayer

// GENERATED FILE: do not edit, regenerate with tools/gen_leeds_table.py
// Source: {SRC_URL}
// (Imam Ali Foundation, London: Sistani's office timetable for Leeds), accessed {ACCESS_DATE}.
// The page is a 2026 table in local clock time (GMT, or BST from 29 Mar to 24 Oct 2026).
// Each row is "MM-DD dawn sunrise noon sunset maghrib midnight" in minutes after 00:00 GMT
// of that date (BST rows already have 60 subtracted). Every value is a GMT minute of that same
// date (0..1439): Midnight never crosses 00:00 GMT in this table, and the generator checks it.
internal val LEEDS_TABLE_ROWS: List<String> = listOf(
""" + "\n".join(lines) + "\n)\n")


main()
