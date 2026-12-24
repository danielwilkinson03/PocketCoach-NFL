# Third-party credits and licenses

Where the credit for each outside thing in PocketCoach NFL lives.

## Fonts
The four fonts in `app/src/main/res/font/` are free under the SIL Open Font License 1.1. Their license texts are in this folder:
- Inter: `Inter-OFL.txt`
- IBM Plex Sans: `IBMPlexSans-OFL.txt`
- JetBrains Mono: `JetBrainsMono-OFL.txt`
- Oswald: `Oswald-OFL.txt`

## Weather (Open-Meteo)
Stadium climate averages in `engine/src/main/resources/datapack/venues.json` are built from Open-Meteo's weather archive, licensed CC BY 4.0. Credit and the list of changes: `Open-Meteo-weather-data.txt`. Stadium locations come from Open-Meteo's free geocoding.

## Teams, rosters, contracts, schedules and play-by-play (nflverse)
Rosters, player stats, snap counts, contracts, draft picks, schedules, club colors and the Historic Moments play-by-play come from [nflverse](https://github.com/nflverse), licensed [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Changes made: combined, trimmed to the 2026 season and to career totals, and turned into the game's own 1-to-99 ratings (`tools/datapack/build_*.py`).

## NFL names and logos
Club names, logos and player names belong to the NFL, its clubs and the players. They are used while the build stays on the owner's phone; licensing must be settled before any public release, or the data pack swapped for a fictional one (see `CLAUDE.md`).
