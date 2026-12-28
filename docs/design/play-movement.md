# How plays move (December 2026 rebuild)

Until December 2026 the game rolled the result of a play first and then drew dots to match it. Now it's the other way
round: all 22 players move with their own job, and the result is whatever happens. The code is
`engine/.../sim/SnapEngine.kt` (the live snap), `Motion.kt` (paths and drawing helpers) and `PlayResolver.kt` (turns the
play call, the defensive call and the ratings into jobs before the snap, and the outcome into a play result after it).

## The rules of movement
- **Legs.** Twenty steps a second. Everyone has a top speed and an acceleration from his ratings, acceleration fades near
  top speed, and changing direction costs speed. Routes round off, pursuit overruns, nobody turns on a dime.
- **Eyes.** Defenders see things late. A man defender reacts to where the receiver was a beat ago, so a sharp break opens a
  window. Play action, options and counters work by giving linebackers a wrong first read.
- **Coverage.** Zone defenders drop to a landmark, pass receivers along and break on the throw. If the play drags past about 2.7 seconds they "plaster": each takes the nearest man nobody else has. Man defenders press or
  backpedal, then run in the hip pocket. Traffic from crossing routes slows them.
- **Quarterback.** He works through his reads as routes come open, feels the rush, slides in the pocket, throws it away,
  scrambles or gets sacked. The ball is thrown to where the receiver will be, with a real miss distance.
- **Blocking.** Blockers lock on, are pushed, and get beaten. On runs each man has a target.
- **Edge defense.** On wide runs and options one defender always keeps the edge. If he's walled off, the corner replaces
  him. On a speed option the end man is left alone and has to choose the quarterback or the pitch.
- **Running and tackling.** The runner looks for the least crowded path. Tacklers run to where he will be. A tackle is
  tried only when a defender is really there, and can be missed.

The call matters because players start in different places with different jobs. Only a small extra nudge
(`SCHEME_EDGE`, `DESIGN_EDGE` in `PlayResolver`) is added for the matchup, game plan, repeat calls and film study.

## What is different from PocketCoach CFB
The engine came over from PocketCoach CFB pull request 132. The rules of movement are the same; these parts are the NFL's:
- **Tackling.** Surer and with a longer reach (`TACKLE`, `TACKLE_REACH`), above all from the last man back (`LAST_MAN`), so
  there are fewer long touchdowns than on Saturdays.
- **Goal line.** Defenders read and react much faster the closer they are to their own goal line (`GOAL_LINE_SPEED`).
- **Scrambles.** Real NFL quarterbacks run on about 1 dropback in 17. He looks for a lane up the middle or around either
  side (`canRun`), may slip the man in his face, blocked rushers are slow to get loose, and defenders in coverage notice late
  (`SEE_MAN`, `SEE_ZONE`). A spy takes most of this away.
- **Catches** need both feet in bounds, and pass interference is a spot foul (when `GameRules.dpiSpotFoul` is on).
- **Tush push.** Teammates shove the sneaker from behind; if the rules committee bans it (`GameRules.tushPush`) they can't
  (`RunPlan.shove`).

## What it is measured against
NFL averages per team per game, worked out from nflverse play-by-play for the 2024 and 2025 regular seasons, and Next Gen
Stats season tables (same source). The game column is 400 to 600 computer-coached games between random clubs.

| Per team per game | Real NFL 2024-25 | Game |
|---|---|---|
| Points | 23.0 | about 24 |
| Pass attempts / completion rate | 32.3 / 65% | 35 / 64% |
| Yards per pass | 7.1 | 6.6 |
| Rushes (with scrambles) / yards per rush | 26.1 / 4.55 | 28 / 4.4 |
| Scrambles / yards each | 2.1 / 7.2 | 1.8 / 5.6 |
| Sacks | 2.4 | 2.4 |
| Interceptions | 0.7 | 0.75 |
| Passes of 20+ yards | 2.9 | 3.0 |
| Red zone trips that end in a touchdown | 58% | 56% |
| Late drives (last 2:30, down 1 to 8) that score | 27% | 27% |
| Best receiver's share of the catches | 31% | 33% |
| Games with a 10-catch receiver | 7% | 6% |


The game's quarterback still throws sooner than a real one (2.1 seconds on average against 2.8). The league averages per
game are checked by `SimRealismTest`. Single snaps are measured by `SnapMeasure` (`table`, `designs`, `one`, `film`,
`runs`, `passes`, `talent`, `edge`).

## Sources and licenses
Only published averages and coaching descriptions were used, as facts to compare with. No tracking dataset is in this
repo or was used to build it: StatsBomb's open American football data forbids commercial use of the data or anything
derived from it, and no clear license was found for the NFL Big Data Bowl files. Do not add either without a license check.
- Next Gen Stats averages: nflverse data tables.
- Tackling: arXiv 2403.14769. Pass rush: arXiv 2305.10262.
