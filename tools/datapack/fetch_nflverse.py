"""
Download the free public snapshot the data pack is built from (nflverse, CC BY 4.0, https://github.com/nflverse).

    python3 tools/datapack/fetch_nflverse.py <raw folder>

Needs only the internet and Python's standard library. Play-by-play files (about 20 MB a season) are only fetched
for the seasons listed in historic_games.json.
"""
import json
import os
import sys
import urllib.request

RAW = sys.argv[1] if len(sys.argv) > 1 else "tools/datapack/raw"
HERE = os.path.dirname(os.path.abspath(__file__))
SEASON = 2026
REL = "https://github.com/nflverse/nflverse-data/releases/download"
FILES = {
    "roster_weekly_%d.csv" % SEASON: REL + "/weekly_rosters/roster_weekly_%d.csv" % SEASON,
    "stats_player_reg_%d.csv" % SEASON: REL + "/stats_player/stats_player_reg_%d.csv" % SEASON,
    "stats_player_reg_%d.csv" % (SEASON - 1): REL + "/stats_player/stats_player_reg_%d.csv" % (SEASON - 1),
    "snap_counts_%d.csv" % SEASON: REL + "/snap_counts/snap_counts_%d.csv" % SEASON,
    "snap_counts_%d.csv" % (SEASON - 1): REL + "/snap_counts/snap_counts_%d.csv" % (SEASON - 1),
    "historical_contracts.csv.gz": REL + "/contracts/historical_contracts.csv.gz",
    "draft_picks.csv": REL + "/draft_picks/draft_picks.csv",
    "combine.csv": REL + "/combine/combine.csv",
    "players.csv": REL + "/players/players.csv",
    "games.csv": "https://raw.githubusercontent.com/nflverse/nfldata/master/data/games.csv",
    "logos.csv": "https://raw.githubusercontent.com/nflverse/nflverse-pbp/master/teams_colors_logos.csv",
}


# Career totals for the record books and active veterans.
FILES.update({"hist/stats_player_reg_%d.csv" % y: REL + "/stats_player/stats_player_reg_%d.csv" % y for y in range(1999, SEASON)})


def get(url, path):
    if os.path.exists(path):
        return
    with urllib.request.urlopen(url) as r, open(path, "wb") as f:
        f.write(r.read())
    print(os.path.basename(path), os.path.getsize(path))


def main():
    os.makedirs(os.path.join(RAW, "logos"), exist_ok=True)
    os.makedirs(os.path.join(RAW, "hist"), exist_ok=True)
    for name, url in FILES.items():
        get(url, os.path.join(RAW, name))
    import csv
    for r in csv.DictReader(open(os.path.join(RAW, "logos.csv"))):
        ab = r["team_abbr"]
        if ab in ("LAR", "OAK", "SD", "STL"):
            continue
        get(r["team_logo_squared"].replace("github.com", "raw.githubusercontent.com").replace("/raw/", "/"),
            os.path.join(RAW, "logos", ab + ".png"))
    listing = os.path.join(HERE, "historic_games.json")
    if os.path.exists(listing):
        for year in sorted({g["season"] for g in json.load(open(listing))["games"]}):
            name = "play_by_play_%d.csv.gz" % year
            get(REL + "/pbp/" + name, os.path.join(RAW, name))


if __name__ == "__main__":
    main()
