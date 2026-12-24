# Build status

What the current build includes, what is simplified, and what could come next. Update it whenever a feature lands.

## First NFL build (December 2026)
Built from PocketCoach CFB. The game engine, play calling, playbook, at-the-line calls, replays, film room, practice week, coach career and look are the same game.

**NFL rules**: dynamic kickoff with a declared onside kick, 33-yard extra point, two feet in bounds for a catch, NFL hash marks, contact needed to be down, spot-foul pass interference, two-minute warning, 10-second runoff, 15-minute quarters, one 10-minute overtime in the regular season (it can end in a tie), full overtime periods in the playoffs, and NFL challenge rules.

**NFL seasons**: real 2026 clubs, rosters, contracts, coaches and 272-game schedule; generated schedules after that; seven-team playoffs and Super Bowl; the full front office (`design/front-office.md`); NFL awards and records; 41 Historic Moments.

**Left out because they are college only**: recruiting, transfer portal, NIL and revenue sharing, signing day, bowls, the playoff committee, conference realignment, academics, future schedules, homecoming, rivalry trophies.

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

## Ideas not built
None waiting. Ask the owner before building new ones.
