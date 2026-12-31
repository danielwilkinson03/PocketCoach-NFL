# Season: travel, rest and flexed games

Ideas 11, 12 and 13 from the NFL feature list (December 2026).

## Short weeks and travel (`season/TravelRest.kt`, `season/Overseas.kt`)
- Days between games come from the schedule's real dates; trips from the stadiums' time zones.
- Game-day energy: 5 days or fewer -8, 6 days -2, 10 to 12 days +3, off a bye +5 (your own team gets its bye through the bigger weekly recovery instead).
- Trips: 3 or more time zones -3, 2 zones -1, overseas -3 and another -1 for every two hours of clock change (up to -7). The week after an overseas game without a bye: -3.
- The rules are the same for every club. In games the score model decides, one energy point is worth 0.12 points.
- On trips that cost 3 or more, the head coach can fly out early: half the cost, one fewer game plan key.
- Seasons after 2026 now have overseas games: one per overseas stadium in the data pack, hosted by clubs with nine home games. No club goes twice.
- Generated schedules never put a club on Thursday with fewer than four days of rest.

## Flexed games (`season/FlexSchedule.kt`)
- Follows the league's 2026 procedures: https://www.nfl.com/news/2026-flexible-scheduling-procedures-and-scheduling-for-week-18
- Sunday night Weeks 5 to 17 (at most twice in Weeks 5 to 10; told a week ahead, or the same week from Week 14), Monday night Weeks 12 to 17 (a week ahead), Thursday night Weeks 13 to 17 (three weeks ahead, at most twice).
- A game moves only when it is clearly better (rankings, brand, division race, rivalry) than the one in the slot. The game it replaces takes its afternoon spot.
- Our own limits, not the league's published ones: nobody plays on fewer than four days of rest, nobody gets more than two short weeks, and a club has at most seven night games.
- The last week's times are set at its start: two games on Saturday, the one with the most at stake on Sunday night.

## Rest your starters (`season/RestStarters.kt`)
- `SeedLocks` tries every combination of last-week results in each conference, so "locked" means locked (ties aside).
- With a locked seed you pick who sits: at most about half of each position's starters, always leaving a full lineup.
- They skip the game's wear and injuries, and play about 1.5% below their ratings in their next game (3% after a bye).
- Sitting five or more fires up the opponent. Projections and the owner's reaction to a loss count the backups.
- Computer clubs with a locked seed rest starters too (90% of No. 1 seeds, 65% of the others).
- Sim ahead stops for the decision; if you sim that week without deciding, the staff rests the stars.

## Save
One field, `Career.gameWeek` (`GameWeekState`), with defaults. `ScheduledGame.date` and `time` can now change. `SeasonEngine.TEAM_RULES` is 2, so a game in progress from an older build starts over.

## How to check
`GameWeekTest` (engine) and `GameWeekScreenshotTest` (app).
