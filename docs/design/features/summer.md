# Summer: preseason games and Hard Knocks

## Preseason games
Three games between training camp and the cut to 53 (offseason step `PRESEASON`). The first ones come in a career's first offseason, because a career starts in week 1.

- Opponents: two from the other conference and one from yours, never your division. A club with nine home games in the season hosts one, the others host two. Saturdays four, three and two weeks before opening Sunday.
- The head coach picks how long the starters play: not at all, one series, one quarter or one half. A coordinator sees the head coach's plan (series, quarter, none). Computer clubs use that plan too. After the starters, each quarter goes deeper down the bench.
- You can hold out single stars and give players on the bubble a longer look (they go in first after the starters).
- No overtime: a tie stays a tie. Results never touch the standings or the hot seat.
- Injuries are real. A week of healing passes after each game and one more before week 1. The staff put a good player who is out six weeks or more on injured reserve before the cuts.
- A starter with fewer than 10 snaps in three games opens the season with 78 energy instead of 100 (rust).
- 40 snaps reveal a player's development trait. Up to three players in their first three seasons with a 70+ grade gain a point.
- The cut list shows each player's grade, snaps and stock.
- Skipped games are coached by the staff.

## Hard Knocks
One club each summer. Daniel: "Not every season, only some years just like real life".

- The real clubs up to 2027 are in `datapack/hard_knocks.json` (2026 Seattle, 2027 New England). After that the game picks.
- A club is left alone for eight summers after its turn, and so is a head coach in his first camp (the league's real rules).
- In a summer your club is allowed, the chance is 22%. Over 20 seasons that is about once in eleven summers.
- When it is you: five episodes (camp, three games, cutdown day) made from your own players and what they did, five followed players, and a request from the crew after each episode. The head coach also sets the access level.
- New fans and distraction add up all summer and are settled on opening day: up to +12 fan mood and 4% more season tickets, up to -9 chemistry. The long shot making the team adds to it.
- An open request goes to the staff, who take the middle choice.

## Files
- Engine: `season/Preseason.kt` (also `SummerCampState`, the one save field `Career.summerCamp`), `season/HardKnocks.kt`, `clinic/SummerLessons.kt`.
- Small hooks: `GameSetup.preseason` and `GameTeam.starterPlan`/`preseasonSubs` (only used in preseason games, so other games replay the same), `SeasonEngine.advanceOffseason`, `FrontOffice.campOver`, `Fans.cameras`.
- App: `ui/PreseasonScreens.kt` (step, calendar strip, grades card), `ui/HardKnocksScreens.kt`, `Screen.HardKnocks`. A preseason game uses the camp scrimmage's `campGame` path; `preseasonGame` tells them apart.

## How to check
- `./gradlew -PengineOnly=true :engine:test --tests '*SummerTest*'` (fairness, starters' snaps, rust, injuries, how often the show comes, both extremes of a summer on it, an old save).
- `./gradlew :app:recordPaparazziDebug --tests '*SummerScreenshotTest*'` for the screens.
- On the phone: pick New England, play or sim 2026, and the 2027 summer has both.

## Save format
Version stays 1. One new field with a default, `Career.summerCamp`, and a new `OffseasonStep` value `PRESEASON` between `CAMP` and `CUTS`. A save sitting at `CUTS` goes on as before.
