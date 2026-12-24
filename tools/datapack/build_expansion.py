#!/usr/bin/env python3
"""Writes datapack/expansion.json: the cities a club can move to or that can win an expansion club.

Everything here is hand-kept. Nicknames, colors and stadium names are made up; the cities are real. Climate numbers are
rounded typical values for each city (not from the weather archive the real stadiums use), so treat them as approximate.
Run it after editing: python3 tools/datapack/build_expansion.py
"""
import json
import pathlib

OUT = pathlib.Path(__file__).resolve().parents[2] / "engine/src/main/resources/datapack/expansion.json"
MONTHS = ["8", "9", "10", "11", "12", "1"]


def city(id, club, abbr, city, state, region, brand, tz, lat, elev, stadium, capacity, indoor, turf, temps, rain, snow, wind, names):
    """temps = (high, low) for August..January; rain and snow = share of days, same months; names = (nickname, primary, secondary)."""
    climate = {
        m: {"high": h, "low": l, "rain": r, "heavy": round(r / 4, 2), "snow": s, "wind": wind}
        for m, (h, l), r, s in zip(MONTHS, temps, rain, snow)
    }
    return {
        "id": id, "club": club, "abbr": abbr, "city": city, "state": state, "region": region, "brand": brand,
        "looks": [{"nickname": n, "primaryColor": p, "secondaryColor": s} for n, p, s in names],
        "stadium": {
            "name": stadium, "city": city, "state": state, "indoor": indoor, "turf": turf, "elevationFt": elev, "lat": lat,
            "timezone": tz, "capacity": capacity, "climate": climate,
        },
    }


NO = [0, 0, 0, 0, 0, 0]
MARKETS = [
    city("x_stl", "St. Louis", "STL", "St. Louis", "MO", "North", 52, "America/Chicago", 38.6, 466, "Gateway Dome", 67000, True, True,
         [(88, 70), (80, 61), (69, 49), (56, 38), (44, 28), (40, 24)], [.2, .2, .2, .22, .2, .18], [0, 0, 0, .02, .06, .08], 11,
         [("Archers", "#12355B", "#D9A441"), ("Steamboats", "#7A1F2B", "#E8DCC0")]),
    city("x_sat", "San Antonio", "SAT", "San Antonio", "TX", "South", 54, "America/Chicago", 29.4, 650, "Mission Trail Dome", 68000, True, True,
         [(97, 75), (91, 70), (83, 61), (72, 50), (64, 42), (63, 41)], [.1, .18, .16, .13, .13, .13], NO, 10,
         [("Marshals", "#1F2A44", "#C8752D"), ("Longriders", "#5A1E1E", "#E0B04C")]),
    city("x_por", "Portland", "PDX", "Portland", "OR", "West", 50, "America/Los_Angeles", 45.5, 50, "Willamette Field", 62000, False, True,
         [(82, 58), (76, 53), (64, 47), (53, 41), (46, 36), (47, 36)], [.08, .16, .38, .55, .55, .52], [0, 0, 0, 0, .02, .02], 9,
         [("Foresters", "#1E4D3A", "#D8C27A"), ("Pathfinders", "#27364D", "#E06A3B")]),
    city("x_slc", "Salt Lake", "SLC", "Salt Lake City", "UT", "West", 44, "America/Denver", 40.8, 4226, "Wasatch Stadium", 61000, False, False,
         [(91, 65), (81, 55), (65, 43), (50, 32), (38, 24), (38, 23)], [.12, .14, .17, .16, .15, .14], [0, 0, .02, .1, .2, .22], 10,
         [("Peaks", "#23395B", "#8FB8DE"), ("Prospectors", "#3A3A3C", "#E3A72F")]),
    city("x_orl", "Orlando", "ORL", "Orlando", "FL", "South", 48, "America/New_York", 28.5, 105, "Lakeside Stadium", 65000, False, False,
         [(92, 75), (90, 74), (85, 68), (79, 60), (74, 54), (72, 51)], [.5, .42, .24, .16, .16, .18], NO, 10,
         [("Sunrays", "#0B5C6B", "#F4A63A"), ("Herons", "#2B3F63", "#7FD1C7")]),
    city("x_okc", "Oklahoma City", "OKC", "Oklahoma City", "OK", "South", 44, "America/Chicago", 35.5, 1201, "Red Dirt Dome", 64000, True, True,
         [(93, 70), (85, 62), (73, 51), (61, 39), (51, 30), (50, 28)], [.18, .18, .18, .13, .13, .12], [0, 0, 0, .01, .04, .05], 15,
         [("Wranglers", "#7B2D26", "#E9C46A"), ("Derricks", "#20252B", "#D9662C")]),
    city("x_cmh", "Columbus", "CMH", "Columbus", "OH", "North", 45, "America/New_York", 40.0, 760, "Scioto Field", 66000, False, True,
         [(84, 64), (78, 57), (65, 45), (53, 35), (42, 27), (37, 22)], [.26, .24, .24, .27, .28, .27], [0, 0, 0, .06, .15, .22], 11,
         [("Aviators", "#2C4A6E", "#D7DCE2"), ("Lanterns", "#4B1D3F", "#F2B134")]),
    city("x_san", "San Diego", "SAN", "San Diego", "CA", "West", 58, "America/Los_Angeles", 32.8, 30, "Harborview Stadium", 64000, False, False,
         [(78, 67), (77, 66), (74, 61), (70, 54), (65, 49), (66, 49)], [.01, .02, .06, .1, .16, .17], NO, 9,
         [("Admirals", "#14274A", "#C9A24B"), ("Breakers", "#0E6E8C", "#F2E3BC")]),
    city("x_oak", "Oakland", "OAK", "Oakland", "CA", "West", 52, "America/Los_Angeles", 37.8, 20, "Estuary Park", 60000, False, False,
         [(73, 59), (74, 58), (71, 54), (64, 49), (58, 44), (58, 44)], [.01, .03, .1, .2, .3, .32], NO, 11,
         [("Redwoods", "#5B2A20", "#8FBF7F"), ("Longshoremen", "#1D3B34", "#E5B93C")]),
    city("x_tor", "Toronto", "TOR", "Toronto", "ON", "East", 60, "America/Toronto", 43.6, 250, "Lakeshore Dome", 65000, True, True,
         [(79, 63), (71, 56), (58, 45), (47, 36), (37, 27), (31, 21)], [.25, .27, .3, .32, .3, .28], [0, 0, .01, .08, .2, .3], 13,
         [("Monarchs", "#3C1F5C", "#C9CDD3"), ("Voyageurs", "#7E1B2E", "#F0E6D2")]),
    city("x_sdf", "Louisville", "LOU", "Louisville", "KY", "South", 42, "America/New_York", 38.3, 466, "Riverfront Stadium", 63000, False, True,
         [(88, 70), (81, 62), (70, 50), (58, 40), (47, 32), (43, 28)], [.23, .21, .22, .26, .28, .27], [0, 0, 0, .02, .06, .1], 9,
         [("Thoroughbreds", "#1F4A35", "#E6DFCC"), ("Riverboats", "#263A5E", "#C77C36")]),
    city("x_aus", "Austin", "AUS", "Austin", "TX", "South", 56, "America/Chicago", 30.3, 489, "Hill Country Stadium", 66000, False, True,
         [(98, 75), (92, 70), (83, 60), (72, 50), (64, 43), (63, 41)], [.1, .18, .18, .15, .15, .16], NO, 9,
         [("Outriders", "#2F2A4A", "#E2803A"), ("Night Hawks", "#1B1E2B", "#9BD1C4")]),
    city("x_orf", "Virginia", "VA", "Virginia Beach", "VA", "East", 43, "America/New_York", 36.8, 12, "Tidewater Stadium", 62000, False, False,
         [(86, 72), (81, 67), (71, 57), (62, 47), (54, 39), (49, 34)], [.28, .26, .21, .21, .23, .25], [0, 0, 0, 0, .03, .06], 13,
         [("Privateers", "#17324D", "#D8B45A"), ("Sea Kings", "#0F5257", "#E7ECEF")]),
    city("x_bhm", "Birmingham", "BHM", "Birmingham", "AL", "South", 41, "America/Chicago", 33.5, 644, "Iron Works Stadium", 65000, False, True,
         [(91, 72), (85, 66), (75, 54), (64, 43), (56, 36), (54, 34)], [.28, .22, .19, .24, .29, .3], [0, 0, 0, 0, .01, .02], 8,
         [("Ironmen", "#33383E", "#D4552B"), ("Forge", "#5E1B1B", "#C2C8CE")]),
    city("x_har", "Connecticut", "CON", "Hartford", "CT", "East", 43, "America/New_York", 41.8, 50, "Charter Oak Stadium", 61000, False, True,
         [(83, 62), (75, 54), (63, 42), (52, 33), (41, 25), (36, 18)], [.27, .26, .27, .28, .28, .27], [0, 0, 0, .05, .16, .24], 10,
         [("Charter Oaks", "#24492E", "#D9B24C"), ("Clippers", "#1C3357", "#D9553F")]),
]

if __name__ == "__main__":
    note = ("Cities that can win an expansion club or a club that moves. Nicknames, colors and stadiums are made up. "
            "Written by tools/datapack/build_expansion.py; edit that file.")
    OUT.write_text(json.dumps({"note": note, "markets": MARKETS}, indent=1) + "\n")
    print(f"{len(MARKETS)} markets")
