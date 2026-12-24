"""
Build engine/src/main/resources/datapack/historic.json (Historic Moments) from nflverse play-by-play
(CC BY 4.0) that fetch_nflverse.py saved in the raw folder.

    python3 tools/datapack/build_historic.py <raw folder>

For each game in historic_games.json it takes, straight from the play-by-play:
- the moment: the first snap of the chosen drive (score, quarter, clock, ball, down, distance, timeouts),
- the players who made a play that day (passers, runners, receivers, defenders, kickers) with their real
  positions from players.csv,
- what really happened from there, play by play, and the final score.
"""
import csv
import gzip
import io
import json
import os
import re
import sys
from collections import Counter

HERE = os.path.dirname(os.path.abspath(__file__))
PACK = os.path.join(HERE, "..", "..", "engine", "src", "main", "resources", "datapack")
PACK_ID = {"LA": "lar", "STL": "lar", "OAK": "lv", "SD": "lac"}
POS = {"HB": "RB", "FB": "RB", "RB": "RB", "QB": "QB", "WR": "WR", "TE": "TE", "K": "PK", "PK": "PK", "P": "P",
       "T": "OT", "OT": "OT", "G": "OG", "OG": "OG", "C": "C", "OL": "OT",
       "DE": "DE", "DT": "DT", "NT": "DT", "DL": "DT", "LB": "LB", "ILB": "LB", "MLB": "LB", "OLB": "LB",
       "CB": "CB", "DB": "CB", "S": "S", "SS": "S", "FS": "S", "SAF": "S"}
DEFENDER = re.compile(r"(tackle|sack|interception|pass_defense|qb_hit|forced_fumble)\w*player_id$")
MAX_REAL = 24


def pack_id(ab):
    return PACK_ID.get(ab, ab.lower())


def secs(clock):
    m, s = clock.split(":")
    return int(m) * 60 + int(s)


def num(v):
    return int(float(v)) if v not in ("", "NA") else 0


def tidy(text):
    """The league's play description without jersey numbers, tacklers and scorer's notes."""
    t = re.sub(r"^\(\d*:\d\d\)\s*", "", text)
    t = re.sub(r"\((No Huddle, )?(Shotgun|No Huddle|Punt formation|Run formation|Kick formation|Field Goal formation|Pass formation)\)\s*", "", t)
    t = re.sub(r"\b\d{1,2}-(?=[A-Z])", "", t)
    t = re.sub(r"\s*\((?:[^()]*[A-Z][a-z]?\.\s?[A-Z][^()]*)\)", "", t)
    t = re.sub(r"\s*\[[^\]]*\]", "", t)
    return re.sub(r"\s+", " ", t).strip()


def season(raw, year, wanted):
    """The rows of the wanted games of one season, by (week, away, home)."""
    out = {k: [] for k in wanted}
    with gzip.open(os.path.join(raw, "play_by_play_%d.csv.gz" % year), "rb") as f:
        for r in csv.DictReader(io.TextIOWrapper(f, "utf-8")):
            k = (num(r["week"]), pack_id(r["away_team"]), pack_id(r["home_team"]))
            if k in out:
                out[k].append(r)
            elif (k[0], k[2], k[1]) in out:  # a neutral site listed the other way round
                out[(k[0], k[2], k[1])].append(r)
    return out


def lineup(rows, team, people, stars):
    used = Counter()
    for r in rows:
        for col, v in r.items():
            if not col.endswith("player_id") or v in ("", "NA") or v not in people:
                continue
            off, dfn = pack_id(r["posteam"] or "x") == team, pack_id(r["defteam"] or "x") == team
            if col in ("passer_player_id", "rusher_player_id", "receiver_player_id", "kicker_player_id", "punter_player_id"):
                if off and r["play_type"] != "kickoff" or dfn and r["play_type"] == "kickoff":
                    used[v] += 2 if col == "passer_player_id" else 1
            elif dfn and DEFENDER.search(col) and r["play_type"] in ("pass", "run"):
                used[v] += 1
    most = {"QB": 1, "RB": 3, "WR": 5, "TE": 2, "PK": 1, "P": 1, "DE": 3, "DT": 3, "LB": 5, "CB": 4, "S": 3}
    out, have = [], Counter()
    for pid, n in used.most_common():
        p = people[pid]
        pos = POS.get(p["position"])
        if pos is None or have[pos] >= most.get(pos, 0):
            continue
        have[pos] += 1
        name = re.sub(r" (Sr\.|Jr\.|II|III|IV)$", "", p["display_name"])
        first, _, last = name.partition(" ")
        out.append({"f": first, "l": last or first, "pos": pos, "no": "", "star": stars.get(name, 0)})
    return out


def main(raw):
    ids = {t["id"] for t in json.load(open(os.path.join(PACK, "teams.json")))["teams"]}
    games = json.load(open(os.path.join(HERE, "historic_games.json")))["games"]
    people = {r["gsis_id"]: r for r in csv.DictReader(open(os.path.join(raw, "players.csv"), encoding="utf-8"))}
    want = {}
    for g in games:
        assert g["away"] in ids and g["home"] in ids, g["id"]
        want.setdefault(g["season"], []).append((g["week"], g["away"], g["home"]))
    plays = {(y, *k): v for y, ks in want.items() for k, v in season(raw, y, ks).items()}
    out = []
    for g in games:
        rows = plays[(g["season"], g["week"], g["away"], g["home"])]
        if not rows:
            print(g["id"], "NOT FOUND", file=sys.stderr)
            continue
        rows.sort(key=lambda r: float(r["order_sequence"]) if r.get("order_sequence") not in (None, "", "NA") else float(r["play_id"]))
        home, away = pack_id(rows[0]["home_team"]), pack_id(rows[0]["away_team"])
        d = g["drive"]
        at = next((i for i, r in enumerate(rows) if num(r["qtr"]) == d["period"] and pack_id(r["posteam"]) == d["team"] and r["down"] not in ("", "NA")
                   and r["play_type"] in ("pass", "run", "field_goal", "punt", "qb_spike") and num(r["quarter_seconds_remaining"]) <= secs(d["clock"])), None)
        if at is None:
            print(g["id"], "moment not found", file=sys.stderr)
            continue
        r = rows[at]
        mine, theirs = num(r["posteam_score"]), num(r["defteam_score"])
        at_home = pack_id(r["posteam"]) == home
        ot = d["period"] >= 5
        real = [{"clock": x["time"], "period": num(x["qtr"]), "text": tidy(x["desc"])} for x in rows[at:] if x["desc"] and x["play_type"] not in ("", "NA") and not x["desc"].startswith("END ")]
        last = rows[-1]
        drive = [x for x in rows[at:] if x["fixed_drive"] == r["fixed_drive"]]
        stars = g["stars"]
        rosters = {t: lineup(rows, t, people, stars) for t in (home, away)}
        named = {p["f"] + " " + p["l"] for v in rosters.values() for p in v}
        final = (num(last["total_home_score"]), num(last["total_away_score"]))
        out.append({
            "id": g["id"], "title": g["title"], "blurb": g["blurb"], "season": g["season"], "date": r["game_date"], "venue": r["stadium"],
            "neutral": g["week"] == (21 if g["season"] <= 2020 else 22), "playoff": g["week"] > (17 if g["season"] <= 2020 else 18),
            "homeId": home, "awayId": away, "userId": g["user"], "ratings": g["rating"],
            "start": {"quarter": min(d["period"], 4), "clock": num(r["quarter_seconds_remaining"]), "homeScore": mine if at_home else theirs, "awayScore": theirs if at_home else mine,
                      "possession": d["team"], "ballOn": 100 - num(r["yardline_100"]), "down": num(r["down"]), "distance": num(r["ydstogo"]),
                      "homeTimeouts": num(r["home_timeouts_remaining"]), "awayTimeouts": num(r["away_timeouts_remaining"]), "overtime": ot,
                      "otSecond": ot and any(num(x["qtr"]) == 5 and x["fixed_drive"] != r["fixed_drive"] and x["play_type"] in ("pass", "run") for x in rows[:at])},
            "players": rosters,
            "real": {"plays": real[:MAX_REAL], "finalHome": final[0], "finalAway": final[1],
                     "drive": "%d plays" % sum(x["play_type"] in ("pass", "run", "field_goal", "punt") for x in drive), "result": drive[-1]["fixed_drive_result"]},
        })
        s = out[-1]["start"]
        print(f"{g['id']:22} {r['game_date']} {away} {s['awayScore']} at {home} {s['homeScore']} Q{d['period']} {r['time']} {d['team']} on {s['ballOn']} {s['down']}&{s['distance']} "
              f"TO {s['homeTimeouts']}/{s['awayTimeouts']} final {final[1]}-{final[0]} {out[-1]['real']['result']} players {[len(v) for v in rosters.values()]} missing stars {[n for n in stars if n not in named]}")
    out.sort(key=lambda x: x["date"])
    with open(os.path.join(PACK, "historic.json"), "w") as f:
        json.dump({"note": "Historic Moments: famous games from nflverse play-by-play, CC BY 4.0 (see tools/datapack/build_historic.py).", "games": out}, f, indent=1)
    print(f"wrote {len(out)} games")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, "raw"))
