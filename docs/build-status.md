# Build status

What the current build includes, what is simplified, and what could come next. Update it whenever a feature lands.

## First NFL build (December 2026)
Built from PocketCoach CFB. The game engine, play calling, playbook, at-the-line calls, replays, film room, practice week, coach career and look are the same game.

**NFL rules**: dynamic kickoff with a declared onside kick, 33-yard extra point, two feet in bounds for a catch, NFL hash marks, contact needed to be down, spot-foul pass interference, two-minute warning, 10-second runoff, 15-minute quarters, one 10-minute overtime in the regular season (it can end in a tie), full overtime periods in the playoffs, and NFL challenge rules.

**NFL seasons**: real 2026 clubs, rosters, contracts, coaches and 272-game schedule; generated schedules after that; seven-team playoffs and Super Bowl; the full front office (`design/front-office.md`); NFL awards and records; 41 Historic Moments.

**Left out because they are college only**: recruiting, transfer portal, NIL and revenue sharing, signing day, bowls, the playoff committee, conference realignment, academics, future schedules, homecoming, rivalry trophies.

## Plays decided by movement (December 2026, version 0.5.0, rules version 2)
- Brought over from PocketCoach CFB (its rules version 31). Dots used to be drawn to match a result rolled in advance. Now the 22 players' movement decides the result: coverage, blocking, the quarterback's reads, running lanes and tackles all happen on the field (`sim/SnapEngine.kt`, design in `design/play-movement.md`).
- Tuned again for the NFL against 2024 and 2025 play-by-play: surer tackling, tighter goal-line defense, quarterback scrambles about twice a game.
- Fixed on the way: cornerbacks crossed the field to the wrong zone when the offense was flipped to the left.
- Games left half-finished in an older build restart from kickoff; careers are untouched.
- Simplified: kicks, punts and returns still use the older rolled results; kneels and spikes have no dots.

## NFL-only features (December 2026)
The owner said yes to all 17 ideas on the feature list. Each group has its own note in `design/features/`.
- **Contracts** (`design/front-office.md`): restructures, compensatory picks, fifth-year options.
- **Roster**: holdouts, the waiver wire, the coach's say with the GM.
- **Draft**: pro days, visits and workouts, mock drafts, phone calls on the clock.
- **Summer**: three preseason games, and Hard Knocks in some years.
- **Season**: short weeks and travel, overseas games every season, flexed games, resting starters.
- **Big stage**: Super Bowl week, NFL Honors night, Pro Bowl Games (coached only if you are selected), Hall of Fame day.
- **Expansion**: relocation, two new clubs and an expansion draft, late in a long career.

## Simplified
- Contracts have one salary and one guarantee; see "Left out for now" in `design/front-office.md`.
- Other clubs' games are decided by a fast model, not snap by snap (except the week's top plays).
- A league can grow once, from 32 to 34 clubs. More would not fit a 17-game schedule.

## Releases
1.0.0 is the first official GitHub release, for the owner's friends (public repository, the owner's choice on 2026-12-31). How to publish the next one is under Commands in `CLAUDE.md`.

## Ideas not built
None waiting. Ask the owner before building new ones.
