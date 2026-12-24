"""
Builds the award names, real history and career-to-date totals in the data pack.

    python3 -I tools/datapack/build_history.py <raw folder>

<raw folder> holds the nflverse snapshot (fetch_nflverse.py): stats_player_reg_<year>.csv for 1999 on and
roster_weekly_2026.csv. Writes into engine/src/main/resources/datapack/:
  awards.json   the award names (hand-kept below)
  history.json  AP MVP winners and official NFL records (hand-kept below; the ones set since 1999 are checked against the stats)
  careers.json  what today's players had already done before 2026: "team|name|POS" to first season and totals
"""
import json
import os
import sys

import pandas as pd

RAW = sys.argv[1]
HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(os.path.dirname(os.path.dirname(HERE)), "engine", "src", "main", "resources", "datapack")
FIRST, LAST = 1999, 2025

AWARDS = [
    ("MVP", "AP Most Valuable Player", "MVP", "The league's most valuable player"),
    ("OPOY", "AP Offensive Player of the Year", "OPOY", "Best season by an offensive player"),
    ("DPOY", "AP Defensive Player of the Year", "DPOY", "Best season by a defensive player"),
    ("OROY", "AP Offensive Rookie of the Year", "OROY", "Best offensive rookie"),
    ("DROY", "AP Defensive Rookie of the Year", "DROY", "Best defensive rookie"),
    ("COMEBACK", "AP Comeback Player of the Year", "CPOY", "Best return from injury or a lost season"),
    ("PROTECTOR", "Protector of the Year", "Protector", "Best offensive lineman"),
    ("COACH", "AP Coach of the Year", "COTY", "Best head coach"),
    ("ASSISTANT", "AP Assistant Coach of the Year", "ACOTY", "Best coordinator or assistant"),
    ("SB_MVP", "Super Bowl MVP", "SB MVP", "Best player in the Super Bowl"),
]

# year, name, club shown, position, today's team id
MVPS = """1957|Jim Brown|Cleveland|RB|cle
1958|Jim Brown|Cleveland|RB|cle
1959|Johnny Unitas|Baltimore Colts|QB|ind
1960|Norm Van Brocklin|Philadelphia|QB|phi
1961|Paul Hornung|Green Bay|RB|gb
1962|Jim Taylor|Green Bay|RB|gb
1963|Y.A. Tittle|NY Giants|QB|nyg
1964|Johnny Unitas|Baltimore Colts|QB|ind
1965|Jim Brown|Cleveland|RB|cle
1966|Bart Starr|Green Bay|QB|gb
1967|Johnny Unitas|Baltimore Colts|QB|ind
1968|Earl Morrall|Baltimore Colts|QB|ind
1969|Roman Gabriel|LA Rams|QB|lar
1970|John Brodie|San Francisco|QB|sf
1971|Alan Page|Minnesota|DL|min
1972|Larry Brown|Washington|RB|was
1973|O.J. Simpson|Buffalo|RB|buf
1974|Ken Stabler|Oakland|QB|lv
1975|Fran Tarkenton|Minnesota|QB|min
1976|Bert Jones|Baltimore Colts|QB|ind
1977|Walter Payton|Chicago|RB|chi
1978|Terry Bradshaw|Pittsburgh|QB|pit
1979|Earl Campbell|Houston Oilers|RB|ten
1980|Brian Sipe|Cleveland|QB|cle
1981|Ken Anderson|Cincinnati|QB|cin
1982|Mark Moseley|Washington|K|was
1983|Joe Theismann|Washington|QB|was
1984|Dan Marino|Miami|QB|mia
1985|Marcus Allen|LA Raiders|RB|lv
1986|Lawrence Taylor|NY Giants|LB|nyg
1987|John Elway|Denver|QB|den
1988|Boomer Esiason|Cincinnati|QB|cin
1989|Joe Montana|San Francisco|QB|sf
1990|Joe Montana|San Francisco|QB|sf
1991|Thurman Thomas|Buffalo|RB|buf
1992|Steve Young|San Francisco|QB|sf
1993|Emmitt Smith|Dallas|RB|dal
1994|Steve Young|San Francisco|QB|sf
1995|Brett Favre|Green Bay|QB|gb
1996|Brett Favre|Green Bay|QB|gb
1997|Brett Favre|Green Bay|QB|gb
1997|Barry Sanders|Detroit|RB|det
1998|Terrell Davis|Denver|RB|den
1999|Kurt Warner|St. Louis Rams|QB|lar
2000|Marshall Faulk|St. Louis Rams|RB|lar
2001|Kurt Warner|St. Louis Rams|QB|lar
2002|Rich Gannon|Oakland|QB|lv
2003|Peyton Manning|Indianapolis|QB|ind
2003|Steve McNair|Tennessee|QB|ten
2004|Peyton Manning|Indianapolis|QB|ind
2005|Shaun Alexander|Seattle|RB|sea
2006|LaDainian Tomlinson|San Diego|RB|lac
2007|Tom Brady|New England|QB|ne
2008|Peyton Manning|Indianapolis|QB|ind
2009|Peyton Manning|Indianapolis|QB|ind
2010|Tom Brady|New England|QB|ne
2011|Aaron Rodgers|Green Bay|QB|gb
2012|Adrian Peterson|Minnesota|RB|min
2013|Peyton Manning|Denver|QB|den
2014|Aaron Rodgers|Green Bay|QB|gb
2015|Cam Newton|Carolina|QB|car
2016|Matt Ryan|Atlanta|QB|atl
2017|Tom Brady|New England|QB|ne
2018|Patrick Mahomes|Kansas City|QB|kc
2019|Lamar Jackson|Baltimore|QB|bal
2020|Aaron Rodgers|Green Bay|QB|gb
2021|Aaron Rodgers|Green Bay|QB|gb
2022|Patrick Mahomes|Kansas City|QB|kc
2023|Lamar Jackson|Baltimore|QB|bal
2024|Josh Allen|Buffalo|QB|buf
2025|Matthew Stafford|LA Rams|QB|lar"""

# scope, stat, value, holder, club, years, team ids (regular season)
RECORDS = [
    ("GAME", "PASS_YDS", 554, "Norm Van Brocklin", "LA Rams", "1951", ["lar"]),
    ("GAME", "PASS_TD", 7, "Peyton Manning and 7 others", "Denver", "2013", ["den"]),
    ("GAME", "RUSH_YDS", 296, "Adrian Peterson", "Minnesota", "2007", ["min"]),
    ("GAME", "RUSH_TD", 6, "Ernie Nevers and 2 others", "Chicago Cardinals", "1929", ["ari"]),
    ("GAME", "REC", 21, "Brandon Marshall", "Denver", "2009", ["den"]),
    ("GAME", "REC_YDS", 336, "Flipper Anderson", "LA Rams", "1989", ["lar"]),
    ("GAME", "REC_TD", 5, "Jerry Rice and 2 others", "San Francisco", "1990", ["sf"]),
    ("GAME", "SACKS", 7, "Derrick Thomas", "Kansas City", "1990", ["kc"]),
    ("GAME", "DEF_INT", 4, "Several players", "", "", []),
    ("SEASON", "PASS_YDS", 5477, "Peyton Manning", "Denver", "2013", ["den"]),
    ("SEASON", "PASS_TD", 55, "Peyton Manning", "Denver", "2013", ["den"]),
    ("SEASON", "RUSH_YDS", 2105, "Eric Dickerson", "LA Rams", "1984", ["lar"]),
    ("SEASON", "RUSH_TD", 28, "LaDainian Tomlinson", "San Diego", "2006", ["lac"]),
    ("SEASON", "REC", 149, "Michael Thomas", "New Orleans", "2019", ["no"]),
    ("SEASON", "REC_YDS", 1964, "Calvin Johnson", "Detroit", "2012", ["det"]),
    ("SEASON", "REC_TD", 23, "Randy Moss", "New England", "2007", ["ne"]),
    ("SEASON", "SACKS", 23, "Myles Garrett", "Cleveland", "2025", ["cle"]),
    ("SEASON", "DEF_INT", 14, "Dick \"Night Train\" Lane", "LA Rams", "1952", ["lar"]),
    ("CAREER", "PASS_YDS", 89214, "Tom Brady", "New England, Tampa Bay", "2000-2022", []),
    ("CAREER", "PASS_TD", 649, "Tom Brady", "New England, Tampa Bay", "2000-2022", []),
    ("CAREER", "RUSH_YDS", 18355, "Emmitt Smith", "Dallas, Arizona", "1990-2004", []),
    ("CAREER", "RUSH_TD", 164, "Emmitt Smith", "Dallas, Arizona", "1990-2004", []),
    ("CAREER", "REC", 1549, "Jerry Rice", "San Francisco, Oakland, Seattle", "1985-2004", []),
    ("CAREER", "REC_YDS", 22895, "Jerry Rice", "San Francisco, Oakland, Seattle", "1985-2004", []),
    ("CAREER", "REC_TD", 197, "Jerry Rice", "San Francisco, Oakland, Seattle", "1985-2004", []),
    ("CAREER", "SACKS", 200, "Bruce Smith", "Buffalo, Washington", "1985-2003", []),
    ("CAREER", "DEF_INT", 81, "Paul Krause", "Washington, Minnesota", "1964-1979", []),
]
# Tackles are not an official league statistic, so there is no record to cite: marks a career must beat to enter the book.
FLOORS = [("GAME", "TACKLES", 22), ("SEASON", "TACKLES", 190), ("CAREER", "TACKLES", 2000)]

COLUMNS = {
    "PASS_ATT": ["attempts"], "PASS_CMP": ["completions"], "PASS_YDS": ["passing_yards"], "PASS_TD": ["passing_tds"],
    "INT_THROWN": ["passing_interceptions"], "RUSH_ATT": ["carries"], "RUSH_YDS": ["rushing_yards"], "RUSH_TD": ["rushing_tds"],
    "REC": ["receptions"], "REC_YDS": ["receiving_yards"], "REC_TD": ["receiving_tds"],
    "TACKLES": ["def_tackles_solo", "def_tackles_with_assist", "def_tackle_assists"], "SACKS": ["def_sacks"], "DEF_INT": ["def_interceptions"],
}
# Enough of a career to be worth carrying into the game (about a third of a Ring of Honor career in one category).
WORTH = {"PASS_YDS": 6000, "RUSH_YDS": 2000, "REC_YDS": 2000, "TACKLES": 250, "SACKS": 20, "DEF_INT": 8}


def write(name, data):
    with open(os.path.join(OUT, name), "w") as f:
        json.dump(data, f, ensure_ascii=False, indent=1 if name != "careers.json" else None, separators=None if name != "careers.json" else (",", ":"))
        f.write("\n")


def main():
    df = pd.concat([pd.read_csv(os.path.join(RAW, f"stats_player_reg_{y}.csv"), low_memory=False) for y in range(FIRST, LAST + 1)])
    df = pd.concat([df, pd.DataFrame({s: df[cols].fillna(0).sum(axis=1) for s, cols in COLUMNS.items()})], axis=1)

    for scope, stat, value, holder, _, years, _ in RECORDS:
        if scope == "SEASON":
            best = df[stat].max()
            assert best <= value, f"{stat}: {best} beats the listed record {value} ({holder}, {years})"

    write("awards.json", {
        "_note": "Real names of the NFL's awards, by the game's award id (hand-kept in build_history.py). Swap these for fictional names if licensing requires it; the game falls back to generic names for any award missing here.",
        "awards": [{"id": i, "name": n, "short": s, "blurb": b} for i, n, s, b in AWARDS],
    })
    write("history.json", {
        "note": "AP NFL MVP winners (Associated Press) and official NFL regular-season records (NFL Record & Fact Book) through 2025. Floors are not records: tackles are not an official league statistic, so a career only enters the NFL book with a genuinely big number.",
        "mvp": [dict(zip(("year", "name", "club", "pos", "teamId"), (int(p[0]), *p[1:]))) for p in (l.split("|") for l in MVPS.splitlines())],
        "leagueRecords": [dict(zip(("scope", "stat", "value", "holder", "club", "years", "teamIds"), r)) for r in RECORDS],
        "recordFloors": [dict(zip(("scope", "stat", "value"), f)) for f in FLOORS],
    })

    # Career totals so far, for players on 2026 rosters.
    rosters = json.load(open(os.path.join(OUT, "rosters.json")))
    week = pd.read_csv(os.path.join(RAW, "roster_weekly_2026.csv"), low_memory=False).drop_duplicates("gsis_id")
    clubs = json.load(open(os.path.join(HERE, "clubs_curated.json")))["clubs"]
    ids = {}
    for r in week.itertuples():
        if r.team in clubs:
            ids[(clubs[r.team]["id"], f"{r.first_name} {r.last_name}")] = r.gsis_id
            ids[(clubs[r.team]["id"], str(r.full_name))] = r.gsis_id
            if r.jersey_number == r.jersey_number:
                ids[(clubs[r.team]["id"], str(r.last_name).split()[0], int(r.jersey_number))] = r.gsis_id
    totals = df.groupby("player_id")[list(COLUMNS)].sum()
    first = df.groupby("player_id").season.min()
    out, missed = {}, 0
    for team, players in rosters.items():
        for p in players:
            gid = ids.get((team, f"{p['f']} {p['l']}")) or ids.get((team, p["l"].split()[0], p.get("no", 0)))
            if gid is None:
                missed += p["exp"] > 0
                continue
            if gid not in totals.index:
                continue
            t = totals.loc[gid]
            if not any(t[k] >= v for k, v in WORTH.items()):
                continue
            out[f"{team}|{p['f']} {p['l']}|{p['pos']}"] = [int(first[gid])] + [int(t[s]) for s in COLUMNS]
    write("careers.json", out)
    print(f"careers.json: {len(out)} players ({missed} veterans not matched)")


if __name__ == "__main__":
    main()
