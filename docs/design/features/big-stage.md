# Big stage: Super Bowl week, Pro Bowl Games, NFL Honors, Hall of Fame day

## What it does
- **Super Bowl week for everybody.** When your season ends, the league is played up to Super Bowl week and stops there. "Next week" plays the Super Bowl and goes to the season review.
- **In the Super Bowl**: one extra week of healing for everyone hurt, a pick for the extra week (rest: +5 energy and one more week healed; install: a 4th game plan point; film: two of their concepts and two of their calls are recognized), a pick for the trip (business: +2 energy, -1 chemistry; enjoy: +5 chemistry, -2 energy), and three media night questions. "We're the better team" gives the opponent +1 game-day chemistry.
- **Long halftime** (`GameSetup.longHalftime`): 4 plan points, a speech plus one fix, 90% of missing energy back (75% normally). Both staffs get it.
- **NFL Honors**: award winners are computed when the regular season ends, as before, but stay sealed until the envelopes are opened. Anything that shows award winners must go through `HonorsNight.public`. A coaching award gives you a speech. The Hall of Fame class is voted in here (`Honors.electHallClass`).
- **Pro Bowl Games**: each conference is coached by the staff of the club with the best record among the divisional-round losers. You coach only if that's your club; a coordinator calls his side. Three skills contests worth 3 points each, then 7-on-7 flag: 50 yards, 4 downs to midfield and 4 to score, one point from the 5 or two from the 10, 4 drives each. Super Bowl clubs' players stay home.
- **Hall of Fame day**: a button on the offseason screen from summer work to the final cuts, only in years with a class. The former player you coached longest asks for an introduction. Players need five full seasons out, so the first classes come several seasons into a career.
- **You**: 100 head coaching wins and a title, or 150 wins, elects you at retirement: class of last season + 3 with two titles (or one and 120 wins), else 1 to 5 years later. The ceremony is on the yearbook's Story tab and in its web page.

Anything left alone is settled by `BigStage.beforeKickoff` when the Super Bowl has been played.

## Files
Engine `season/`: `BigStage` (state, the one save field `Career.bigStage`), `SuperBowlWeek`, `HonorsNight`, `ProBowl`, `HallDay`; `clinic/BigStageLessons`. App `ui/`: `BigStageScreens`, `HallScreens`.

## Saves
New fields, all with defaults: `Career.bigStage`, `Yearbook.hall`. A Super Bowl game in progress from before this change would replay differently (long halftime); a `TEAM_RULES` bump covers it.

## How to check
`./gradlew -PengineOnly=true :engine:test --tests '*BigStageTest*'` (the flag game's balance is measured there) and `./gradlew :app:recordPaparazziDebug --tests '*BigStageScreenshotTest*'`.
