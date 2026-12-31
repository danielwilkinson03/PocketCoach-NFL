# World data: clubs, players, ratings and where they come from

## Real vs fictional
- Clubs, stadiums, head coaches, colors, logos, rosters, contracts and the 2026 schedule are real. Draft classes, general managers and assistant coaches are generated.
- Everything real lives in `engine/src/main/resources/datapack/`, so a fictional pack can replace it without touching game logic. NFL names, logos and player names all need licences before any public release. The build is for the owner's own phone until then.

## Source
- [nflverse](https://github.com/nflverse) data, CC BY 4.0: rosters, player stats, snap counts, contracts, draft picks, combine, schedules and play-by-play. Climate is from Open-Meteo (CC BY 4.0). Both are free and need no key. Credits: `licenses/README.md`.
- The app never needs the internet. `CLAUDE.md` has the refresh commands.

## Ratings
- About 15 ratings a player plus overall and potential (1 to 99). For real players they are worked out in `build_datapack.py` from production, playing time, pay, draft position and age. Nothing is copied from another game's ratings.
- Club ratings come from real scoring margins and point spreads.
- Every player ages: positions peak and decline at different ages (`Aging`), and veterans retire.

## Rivalries and history
- Every division rivalry, with results since 1999 (the first season in the source), so records say "since 1999". Career totals before 1999 are not in the source; the official all-time marks are hand-kept in `build_history.py`.
- Historic Moments: 41 real games from play-by-play, from 1999 on.
