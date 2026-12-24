# Expansion, relocation and the expansion draft

Late in a long career a club can move to a new city, and once a career two new clubs join.

## Rules
- **When**: the owners meet as each offseason begins (March). The League map screen sets how often anything happens: Never, Natural (late in a career) or Soon (`GrowthPace`).
- **New clubs**: two at once, one in each conference, at most once a career, so 32 clubs become 34. Two divisions then have five clubs. More than that would not fit a 17-game schedule. They are announced two seasons ahead. Before their first offseason the clubs are founded with street free agents, a head coach and draft picks.
- **Job offer**: one of the new clubs can call the user for an interview in the season review before it starts.
- **Expansion draft**: during the re-signing step, 25 rounds, 50 picks. Each club leaves 10 players open (two in five of those eligible if it is short), protects two more after each loss and loses at most two. Expiring deals and players coming off their first season can't be picked. The contract goes with the player; unspent signing-bonus money stays on the old club's cap. Head coaches choose their own protected list; the head coach of a new club makes its picks; coordinators watch. Moving on to free agency finishes the draft automatically.
- **Help for new clubs**: first in the draft order, an extra pick in rounds 2-4 of their first two drafts (`DraftPick.comp = Expansion.EXTRA_PICK`), and higher free-agency bids for three years (`Expansion.payFactor`). Measured over four simulated leagues (eight new clubs): 2-9 wins in year one, 5.5 on average, and 3-10 in year three, 6 on average.
- **Relocation**: the club keeps its id, history, players and division; only its `TeamInfo` in `Career.teamInfo` changes. It can keep its name or take new colors. Computer clubs move at the meeting. A user head coach is asked first, and no answer means the club stays.

## Files
- Engine: `season/Expansion.kt` (everything above; state is `GrowthState` in `Career.growth`), `season/ExpandedSchedule.kt` (34-club schedule), `clinic/ExpansionLessons.kt`.
- Data: `datapack/expansion.json`, written by `tools/datapack/build_expansion.py`: 15 real cities with made-up nicknames, colors and stadiums. Climate figures are approximate, typed by hand.
- App: `ui/ExpansionScreens.kt` (League map on the Career tab and offseason buttons; Expansion draft from the re-signing step).

## Saves
Only fields with defaults were added: `Career.growth`, `TeamInfo.rebranded`. `SeriesState.name` can now change. Old saves load with nothing planned.

## How to check
- `./gradlew -PengineOnly=true :engine:test --tests '*ExpansionTest*' --tests '*CareerFuzzTest*'`; `SCHEDULES=1` checks every season and division pairing of the 34-club schedule.
- `ExpansionScreenshotTest` draws the screens.
- On the phone: Career tab, League map, Soon, then play or simulate to the offseason.
