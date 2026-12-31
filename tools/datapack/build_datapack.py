"""
Build the game's data pack from the free nflverse snapshot (see fetch_nflverse.py).

    python3 tools/datapack/build_datapack.py <raw folder>

Writes into engine/src/main/resources/datapack/:
  teams.json     the 32 clubs, divisions, colors and team ratings (from real scoring margins and point spreads)
  schedule.json  the real 272-game regular season (weeks, dates, neutral international sites)
  rosters.json   real opening-week rosters and practice squads: position, age, seasons, draft pick, contract, and an
                 overall/potential worked out from real production, playing time, pay and draft position
  venues.json    stadiums from venues_curated.json, with local climate
  coaches.json   each club's real head coach
  rivalries.json every division rivalry (plus the hand-picked ones), with results since 1999
  colleges.json  where NFL players really come from, for generated draft classes
  logos/         club logos

Needs pandas. Everything real lives in that one folder so it can be swapped for a fictional pack.
"""
import json
import os
import shutil
import sys

import numpy as np
import pandas as pd

RAW = sys.argv[1] if len(sys.argv) > 1 else "tools/datapack/raw"
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
OUT = os.path.join(ROOT, "engine", "src", "main", "resources", "datapack")
SEASON = 2026
CURATED = json.load(open(os.path.join(HERE, "clubs_curated.json")))
CLUBS = CURATED["clubs"]
OLD_ABBR = {"OAK": "LV", "SD": "LAC", "STL": "LA", "LAR": "LA"}


def path(name):
    return os.path.join(RAW, name)


def tid(ab):
    return CLUBS[OLD_ABBR.get(ab, ab)]["id"]


def write(name, data, compact=True):
    with open(os.path.join(OUT, name), "w") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":") if compact else None, indent=None if compact else 1)
        f.write("\n")


# ---------- team strength ----------

def least_squares(rows, teams, ridge=2.0):
    """Offense and defense (points above average) from (offense team, defense team, points, home edge) rows."""
    n = len(teams)
    ix = {t: i for i, t in enumerate(teams)}
    A, b = [], []
    for off, de, pts, home in rows:
        r = np.zeros(2 * n + 2)
        r[ix[off]] = 1
        r[n + ix[de]] = -1
        r[2 * n] = 1
        r[2 * n + 1] = home
        A.append(r)
        b.append(pts)
    A, b = np.array(A), np.array(b, float)
    P = np.eye(2 * n + 2) * ridge
    P[2 * n, 2 * n] = P[2 * n + 1, 2 * n + 1] = 0
    x = np.linalg.solve(A.T @ A + P, A.T @ b)
    return {t: (x[ix[t]], x[n + ix[t]]) for t in teams}


def strengths(games):
    teams = sorted(CLUBS)
    g = games[games.season == SEASON]
    played = g[g.home_score.notna()]
    rows = []
    for r in played.itertuples():
        h = 0.0 if r.location == "Neutral" else 1.0
        rows += [(r.home_team, r.away_team, min(r.home_score, 45), h), (r.away_team, r.home_team, min(r.away_score, 45), -h)]
        # The betting line knows about injuries and talent: count it as a second, steadier result.
        if not np.isnan(r.spread_line) and not np.isnan(r.total_line):
            hp, ap = (r.total_line + r.spread_line) / 2, (r.total_line - r.spread_line) / 2
            rows += [(r.home_team, r.away_team, hp, h), (r.away_team, r.home_team, ap, -h)] * 2
    return least_squares(rows, teams)


# ---------- players ----------

BASIC = {"QB": "QB", "RB": "RB", "FB": "RB", "HB": "RB", "WR": "WR", "TE": "TE", "T": "OL", "G": "OL", "C": "OL", "OT": "OL",
         "OG": "OL", "OL": "OL", "DE": "DL", "DT": "DL", "NT": "DL", "DL": "DL", "OLB": "LB", "ILB": "LB", "MLB": "LB", "LB": "LB",
         "CB": "CB", "FS": "S", "SS": "S", "S": "S", "DB": "CB", "K": "K", "PK": "K", "P": "P"}
FROM_OTC = {"ED": "DL", "IDL": "DL", "LB": "LB", "CB": "CB", "S": "S", "LT": "OL", "RT": "OL", "LG": "OL", "RG": "OL", "C": "OL",
            "QB": "QB", "RB": "RB", "FB": "RB", "WR": "WR", "TE": "TE", "K": "K", "P": "P"}
SPOT = {"LT": "OT", "RT": "OT", "LG": "OG", "RG": "OG", "C": "C", "ED": "EDGE", "IDL": "DT"}
# Share of each position's regulars in the league: how many a club really plays.
REGULARS = {"QB": 1, "RB": 2, "WR": 3, "TE": 2, "OL": 5, "DL": 6, "LB": 3, "CB": 3, "S": 2, "K": 1, "P": 1}


def pct(s):
    return s.rank(pct=True, method="average")


def production(df, pos):
    """One number per player for how much he did (position by position), from the league's public box scores."""
    g = df.games.clip(lower=1)
    c = lambda k: df[k].fillna(0) if k in df else 0
    if pos == "QB":
        att = c("attempts") + c("sacks_suffered")
        eff = (c("passing_epa") + c("rushing_epa")) / att.clip(lower=60)
        # A quarter point a snap below average is a backup's level, so a struggling starter still outranks a man who never played.
        return (eff + 0.25) * np.minimum(att, 350) / 350
    if pos == "RB":
        return (c("rushing_yards") + 1.1 * c("receiving_yards") + 12 * (c("rushing_tds") + c("receiving_tds"))
                + 1.5 * (c("rushing_epa") + c("receiving_epa"))) / g.pow(0.6)
    if pos in ("WR", "TE"):
        return (c("receiving_yards") + 10 * c("receiving_tds") + 1.2 * c("receiving_epa")) / g.pow(0.6)
    if pos == "DL":
        return (9 * c("def_sacks") + 3 * c("def_qb_hits") + 4 * c("def_tackles_for_loss") + 0.8 * c("def_tackles_solo")
                + 5 * c("def_fumbles_forced") + 3 * c("def_pass_defended")) / g.pow(0.6)
    if pos == "LB":
        return (1.0 * c("def_tackles_solo") + 0.5 * c("def_tackle_assists") + 4 * c("def_tackles_for_loss") + 6 * c("def_sacks")
                + 5 * c("def_pass_defended") + 9 * c("def_interceptions")) / g.pow(0.6)
    if pos in ("CB", "S"):
        return (6 * c("def_pass_defended") + 12 * c("def_interceptions") + 0.6 * c("def_tackles_solo") + 3 * c("def_tackles_for_loss")
                + 5 * c("def_fumbles_forced")) / g.pow(0.6)
    if pos == "K":
        made = c("fg_made") + 0.8 * c("fg_made_50_59") + 1.5 * c("fg_made_60_") - 2.0 * c("fg_missed")
        return made / g.pow(0.6)
    return pd.Series(0.0, index=df.index)


def contracts():
    c = pd.read_csv(path("historical_contracts.csv.gz"))
    c = c[c.is_active & c.gsis_id.notna()].sort_values("year_signed")
    out = {}
    for r in c.itertuples():
        years = max(1, int(r.years)) if r.years == r.years else 1
        prev = out.get(r.gsis_id)
        end = int(r.year_signed) + years - 1
        # An extension signed before the old deal ran out starts when the old one ends.
        if prev and prev["end"] >= r.year_signed and years >= 2:
            end = min(prev["end"] + years, int(r.year_signed) + 6)
        out[r.gsis_id] = {"apy": r.apy, "gtd": r.guaranteed if r.guaranteed == r.guaranteed else 0.0, "years": years,
                          "signed": int(r.year_signed), "end": end, "pos": r.position}
    return out


def snaps():
    out = {}
    for year, w in ((SEASON, 1.0), (SEASON - 1, 0.8)):
        d = pd.read_csv(path("snap_counts_%d.csv" % year))
        d = d[d.game_type == "REG"]
        g = d.groupby("pfr_player_id").agg(o=("offense_pct", "sum"), de=("defense_pct", "sum"), st=("st_pct", "sum"), n=("week", "nunique"))
        share = np.maximum(g.o, g.de) / (15 if year == SEASON else 17)
        for pid, v in share.items():
            out.setdefault(pid, {})[year] = v
    return out


def players():
    w = pd.read_csv(path("roster_weekly_%d.csv" % SEASON), low_memory=False)
    w = w[(w.week == 1) & w.status.isin(["ACT", "INA", "RES", "DEV"])].drop_duplicates("gsis_id")
    w = w[~w.depth_chart_position.isin(["LS"]) & (w.position != "LS")].copy()
    deals, share = contracts(), snaps()
    stats = {y: pd.read_csv(path("stats_player_reg_%d.csv" % y)).set_index("player_id") for y in (SEASON, SEASON - 1)}

    def position(r):
        d = deals.get(r.gsis_id)
        if d and d["pos"] in FROM_OTC:
            return FROM_OTC[d["pos"]]
        return BASIC.get(r.depth_chart_position) or BASIC.get(r.position)
    w["pos"] = [position(r) for r in w.itertuples()]
    w = w[w.pos.notna()].copy()
    w["spot"] = [SPOT.get((deals.get(g) or {}).get("pos", ""), "") for g in w.gsis_id]
    w["age"] = ((pd.Timestamp(SEASON, 9, 1) - pd.to_datetime(w.birth_date)).dt.days // 365).fillna(23).astype(int)
    w["exp"] = w.years_exp.fillna(0).astype(int)
    w["pick"] = w.draft_number.fillna(0).astype(int)
    w["apy"] = [(deals.get(g) or {}).get("apy", np.nan) for g in w.gsis_id]
    w["share"] = [max(share.get(p, {}).get(SEASON, 0.0), 0.9 * share.get(p, {}).get(SEASON - 1, 0.0)) for p in w.pfr_id]
    parts = []
    for pos, g in w.groupby("pos"):
        g = g.copy()
        prod = pd.Series(0.0, index=g.index)
        for y, wt in ((SEASON, 0.6), (SEASON - 1, 0.4)):
            s = stats[y].reindex(g.gsis_id)
            s.index = g.index
            prod = prod + wt * pct(production(s, pos).where(s.games.notna(), -99))
        pay = pct(g.apy.fillna(0.8))
        # A rookie deal says nothing about how good he is now: his draft slot does.
        slot = 1 - (g.pick.where(g.pick > 0, 262).clip(upper=262) / 262.0) ** 0.6
        rookie_deal = (g.exp <= 3) & (g.pick > 0)
        market = pay.where(~rookie_deal, 0.35 + 0.6 * slot)
        play = pct(g.share)
        if pos in ("K",):
            score = 0.6 * prod + 0.4 * pay
        elif pos == "P":
            score = pay
        elif pos == "OL":
            score = 0.5 * play + 0.5 * market
        elif pos == "QB":
            score = 0.42 * prod + 0.4 * market + 0.18 * play
        else:
            score = 0.42 * prod + 0.26 * market + 0.32 * play
        # First-year players haven't had a chance to show it: lean on the draft slot.
        young = g.exp == 0
        score = score.where(~young, 0.5 * score + 0.5 * (0.35 + 0.6 * slot))
        rank = score.rank(ascending=False, method="first")
        # Rank within the league to an overall: stars 99-90, regulars 90-74, backups down to the 50s.
        reg = REGULARS[pos] * 32
        x = rank / reg
        ovr = np.where(x <= 1, 97.5 - 23.5 * x ** 0.62, 74 - 13 * np.minimum(x - 1, 1.6) ** 0.8)
        g["ovr"] = np.clip(np.round(ovr), 48, 99).astype(int)
        room = np.interp(g.age, [21, 22, 23, 24, 25, 26, 27, 28], [12, 10, 8, 6, 4, 2.5, 1, 0]) + 4 * slot * (g.exp <= 2)
        g["pot"] = np.minimum(99, g.ovr + np.round(room)).astype(int)
        parts.append(g)
    w = pd.concat(parts)
    rosters = {CLUBS[t]["id"]: [] for t in CLUBS}
    for r in w.sort_values(["team", "ovr"], ascending=[True, False]).itertuples():
        d = deals.get(r.gsis_id)
        apy = int(round((d["apy"] if d and d["apy"] == d["apy"] else 0.9) * 1000))
        apy = max(apy, 885)
        end = max(SEASON, d["end"] if d else SEASON)
        left = 0
        if d and d["gtd"] > 0:
            # Guarantees are paid down evenly over the front of the deal; what is left is the dead money of a cut.
            done = (SEASON - d["signed"]) / max(1.0, d["years"])
            left = int(round(max(0.0, d["gtd"] * (1 - done * 1.2)) * 1000))
        p = {"f": r.football_name if isinstance(r.football_name, str) else r.first_name, "l": r.last_name, "pos": r.pos,
             "ht": int(r.height) if r.height == r.height else 0, "wt": int(r.weight) if r.weight == r.weight else 0,
             "no": int(r.jersey_number) if r.jersey_number == r.jersey_number else 0,
             "col": r.college.split(";")[0].strip() if isinstance(r.college, str) else "",
             "age": int(r.age), "exp": int(r.exp), "pick": int(r.pick), "ovr": int(r.ovr), "pot": int(r.pot),
             "apy": apy, "end": end, "gtd": left}
        if r.spot:
            p["spot"] = r.spot
        two = CURATED.get("twoWay", {}).get(p["f"] + " " + p["l"])
        if two:
            p["two"] = two
        if r.status == "DEV":
            p["sq"] = "P"
        elif r.status == "RES":
            p["sq"] = "R"
        rosters[tid(r.team)].append(p)
    return rosters


GROUPS_OFF = (("QB", 1, 3), ("RB", 1, 1), ("WR", 3, 1), ("TE", 1, 1), ("OL", 5, 1))
GROUPS_DEF = (("DL", 4, 1), ("LB", 3, 1), ("CB", 2, 1), ("S", 2, 1))


def side(roster, groups):
    tot = wt = 0
    for pos, n, k in groups:
        best = sorted((p["ovr"] for p in roster if p["pos"] == pos and p.get("sq") != "P"), reverse=True)[:n]
        tot += k * sum(best)
        wt += k * n
    return tot / wt


def fit_rosters(rosters, power):
    """
    Nudge each club's players (at most 5 points) so its offense and defense rank where the real ones do: player
    ratings from box scores miss coaching and chemistry.
    """
    for i, groups in ((0, GROUPS_OFF), (1, GROUPS_DEF)):
        raw = {t: side(rosters[CLUBS[t]["id"]], groups) for t in CLUBS}
        mean = np.mean(list(raw.values()))
        spread = np.std([power[t][i] for t in CLUBS])
        for t in CLUBS:
            want = mean + 4.2 * power[t][i] / spread
            d = int(np.clip(round(want - raw[t]), -5, 5))
            names = [g[0] for g in groups]
            for p in rosters[CLUBS[t]["id"]]:
                if p["pos"] in names:
                    move = int(np.clip(d, -2, 2)) if p["pos"] == "QB" else d
                    p["pot"] = int(np.clip(p["pot"] + move, 45, 99))
                    p["ovr"] = int(np.clip(p["ovr"] + move, 45, 99))


SALARY_CAP_K = 301_200


def fit_cap(rosters):
    """
    The free data has each deal's yearly average, not its cap hit. Real clubs push money into later years, so where the
    averages add up to more than the cap, the bigger deals are scaled down until the club sits a little under it.
    """
    for r in rosters.values():
        men = [p for p in r if p.get("sq") != "P"]
        big = sum(p["apy"] for p in men if p["apy"] > 2500)
        small = sum(p["apy"] for p in men if p["apy"] <= 2500)
        room = SALARY_CAP_K * 0.97 - small
        if big > room:
            for p in men:
                if p["apy"] > 2500:
                    p["apy"] = max(2500, int(p["apy"] * room / big))


# ---------- everything else ----------

def rivalries(games):
    out = []
    picked = {tuple(sorted(r["teams"])): r for r in CURATED["rivalries"]}
    abbrs = sorted(CLUBS)
    pairs = {tuple(sorted((a, b))) for a in abbrs for b in abbrs if a != b and CLUBS[a]["division"] == CLUBS[b]["division"]}
    for a, b in sorted(pairs | set(picked)):
        info = picked.get((a, b), {})
        g = games[games.home_score.notna() & (games.season < SEASON) &
                  (((games.home_team == a) & (games.away_team == b)) | ((games.home_team == b) & (games.away_team == a)))]
        wins = {a: 0, b: 0}
        ties, meetings, streak, holder, longest = 0, [], 0, "", (0, "", "")
        big = (0, "", "")
        run_start = 0
        for r in g.sort_values("gameday").itertuples():
            sa, sb = (r.home_score, r.away_score) if r.home_team == a else (r.away_score, r.home_score)
            meetings.append({"season": int(r.season), "scoreA": int(sa), "scoreB": int(sb), "home": "" if r.location == "Neutral" else tid(r.home_team)})
            if sa == sb:
                ties += 1
                streak, holder = 0, ""
                continue
            win = a if sa > sb else b
            wins[win] += 1
            if win != holder:
                holder, streak, run_start = win, 0, int(r.season)
            streak += 1
            if streak > longest[0]:
                longest = (streak, win, "%d-%d" % (run_start, r.season) if run_start != r.season else str(run_start))
            m = int(abs(sa - sb))
            if m > big[0]:
                big = (m, win, "%s, %d-%d (%d)" % (CLUBS[win]["club"], max(sa, sb), min(sa, sb), r.season))
        out.append({"teams": [tid(a), tid(b)], "name": info.get("name", ""), "known": True, "firstYear": 1999,
                    "winsA": wins[a], "winsB": wins[b], "ties": ties,
                    "streakTeam": tid(holder) if holder else "", "streak": streak,
                    "longestTeam": tid(longest[1]) if longest[1] else "", "longest": longest[0], "longestYears": longest[2],
                    "lastYear": meetings[-1]["season"] if meetings else 0,
                    "lastWinner": "" if not meetings or meetings[-1]["scoreA"] == meetings[-1]["scoreB"] else tid(a if meetings[-1]["scoreA"] > meetings[-1]["scoreB"] else b),
                    "lastScore": "%d-%d" % (max(meetings[-1]["scoreA"], meetings[-1]["scoreB"]), min(meetings[-1]["scoreA"], meetings[-1]["scoreB"])) if meetings else "",
                    "bigWinTeam": tid(big[1]) if big[1] else "", "bigWinMargin": big[0], "bigWinText": big[2], "recent": meetings[-10:]})
    return out


def main():
    games = pd.read_csv(path("games.csv"), low_memory=False)
    for k in ("home_team", "away_team"):
        games[k] = games[k].replace(OLD_ABBR)
    logos = pd.read_csv(path("logos.csv")).set_index("team_abbr")
    power = strengths(games)
    rosters = players()
    fit_rosters(rosters, power)
    fit_cap(rosters)

    os.makedirs(os.path.join(OUT, "logos"), exist_ok=True)
    net = {t: sum(power[t]) for t in CLUBS}
    order = sorted(CLUBS, key=lambda t: -net[t])
    past = games[(games.season.between(SEASON - 4, SEASON - 1)) & games.home_score.notna()]
    teams = []
    for t, c in CLUBS.items():
        r = rosters[c["id"]]
        off, de = side(r, GROUPS_OFF), side(r, GROUPS_DEF)
        w = sum(((past.home_team == t) & (past.home_score > past.away_score)) | ((past.away_team == t) & (past.away_score > past.home_score)))
        n = sum((past.home_team == t) | (past.away_team == t))
        # Standing: mostly how good the club is now, then the last four years.
        now = 1 - order.index(t) / 31.0
        prestige = int(round(np.clip(18 + 74 * (0.6 * now + 0.4 * np.clip((w / n - 0.25) / 0.45, 0, 1)), 12, 95)))
        g = games[(games.season == SEASON) & (games.home_team == t) & (games.location == "Home")]
        shutil.copy(os.path.join(RAW, "logos", t + ".png"), os.path.join(OUT, "logos", c["id"] + ".png"))
        teams.append({"id": c["id"], "club": c["club"], "nickname": logos.loc[t, "team_nick"], "abbr": "LAR" if t == "LA" else t,
                      "division": logos.loc[t, "team_division"], "primaryColor": c.get("primary") or logos.loc[t, "team_color"].upper(),
                      "secondaryColor": c.get("secondary") or logos.loc[t, "team_color2"].upper(), "state": c["state"], "prestige": prestige,
                      "city": c["city"], "stadium": g.stadium.mode()[0], "brand": c["brand"],
                      "rating": int(round((off + de) / 2)), "offenseRating": int(round(off)), "defenseRating": int(round(de)),
                      "facilities": c["facilities"], "titles": c["titles"], "logo": "logos/%s.png" % c["id"]})
    write("teams.json", {"season": SEASON, "note": "Real clubs, colors and ratings (nflverse, December 2026). Swap this whole folder for a fictional pack if licensing requires.", "teams": teams}, compact=False)

    sched = []
    for r in games[(games.season == SEASON) & (games.game_type == "REG")].itertuples():
        sched.append({"week": int(r.week), "home": tid(r.home_team), "away": tid(r.away_team), "neutral": r.location == "Neutral",
                      "venue": r.stadium, "city": CURATED["venueCities"].get(r.stadium, ""), "date": r.gameday, "time": r.gametime})
    write("schedule.json", {"season": SEASON, "regularWeeks": 18, "games": sched})
    write("rosters.json", rosters)
    write("rivalries.json", {"lastSeason": SEASON - 1, "rivalries": rivalries(games)})
    last = games[games.season == SEASON].dropna(subset=["home_coach"]).drop_duplicates("home_team", keep="last").set_index("home_team").home_coach
    since = {}
    for t in CLUBS:
        y = SEASON
        while True:
            g = games[(games.season == y - 1) & ((games.home_team == t) | (games.away_team == t))].sort_values("gameday")
            if g.empty:
                break
            e = g.iloc[-1]
            if (e.home_coach if e.home_team == t else e.away_coach) != last[t]:
                break
            y -= 1
        since[t] = y
    write("coaches.json", {"note": "Each club's real head coach (nflverse) and the season he took over.",
                           "coaches": [{"team": CLUBS[t]["id"], "name": last[t], "since": since[t]} for t in CLUBS]}, compact=False)
    cb = pd.read_csv(path("draft_picks.csv"))
    cb = cb[cb.season >= 2016]
    norm = CURATED["collegeNames"]
    vc = cb.college.dropna().replace(norm).value_counts()
    write("colleges.json", {"note": "Colleges of real draft picks, 2016-2026, with how many each sent.", "colleges": [[k, int(v)] for k, v in vc.items() if v >= 2]})
    venues = json.load(open(os.path.join(HERE, "venues_curated.json")))
    write("venues.json", {"venues": venues["venues"]})

    pay = {t: sum(sorted((p["apy"] for p in rosters[CLUBS[t]["id"]] if p.get("sq") != "P"), reverse=True)) for t in CLUBS}
    for t in order:
        r = rosters[CLUBS[t]["id"]]
        tm = next(x for x in teams if x["id"] == CLUBS[t]["id"])
        qb = max((p for p in r if p["pos"] == "QB"), key=lambda p: p["ovr"])
        print("%-4s net %5.1f  off %d def %d  prestige %d  roster %d+%d  pay $%.0fM  QB %s %s %d" % (
            t, net[t], tm["offenseRating"], tm["defenseRating"], tm["prestige"], sum(p.get("sq") != "P" for p in r),
            sum(p.get("sq") == "P" for p in r), pay[t] / 1000, qb["f"], qb["l"], qb["ovr"]))


if __name__ == "__main__":
    main()
