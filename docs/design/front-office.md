# Front office: cap, contracts, free agency, trades and the draft

Status: built December 2026 for the NFL version. It replaces the college game's recruiting, portal, NIL and revenue sharing. The numbers are Claude's choices from public NFL figures and have not been confirmed one by one by the owner (Daniel).

## Who decides
| | OC | DC | HC |
|---|---|---|---|
| Contracts, free agents, cuts, trades | Offense only | Defense only | Whole roster |
| Draft picks | Staff picks | Staff picks | You pick (or let the staff) |
| Scouting trips a week | 3 + staff | 3 + staff | 5 + staff |

Everything can be handed to the staff, and every screen works one-handed.

## Salary cap (`season/FrontOffice.kt`)
- 2026 cap: $301.2 million, growing 7% a year. Unused room carries over (up to $25M).
- In season every contract counts, plus the practice squad ($240K each) and dead money. In the offseason only the 51 biggest deals count.
- A contract is simple on purpose: yearly salary, last season, and guaranteed money left. Cutting a player saves his salary minus what is still guaranteed; that guarantee is this year's dead money.
- Minimum salaries follow the real scale by experience.

## Roster rules
- 90 in camp, 53 in season, 16 on the practice squad. A practice squad player can be promoted.
- Injured reserve: out at least 4 games, does not count against the 53.
- Every club must be at 53 and under the cap for week 1; the staff finish the job if you don't.

## The offseason, in order (`OffseasonStep`)
1. **Your free agents**: three tries per player, one franchise tag a year (average of the five biggest deals at his position, or 120% of his salary).
2. **Free agency**: three waves of bidding against 31 clubs with real needs and cap room. Price, guarantee, your facilities and winning all count.
3. **NFL Draft**: seven rounds in reverse order of finish, trades on the clock, then undrafted rookies. Rookies get four-year slotted deals.
4. **Summer conditioning**, 5. **Training camp** (camp scrimmage and position battles), 6. **Cut to 53**.

## Trades
- Open in the offseason and through Week 9. Clubs value talent, age, position, contract and their own needs, and want to win the deal by a little. A silly offer ends the call for a week. Clubs also call you.
- Picks up to a year ahead can move. The pick value curve starts at 1000 for the first pick.

## Scouting and the draft class (`season/Draft.kt`)
- 300 generated prospects a year from the colleges NFL players really come from.
- An unscouted player shows wide ranges; each trip narrows them and the third is exact. The combine gives everyone invited one free look.

## Cap tricks (`season/CapMoves.kt`, `ui/CapMovesScreens.kt`)
- **Restructure**: once a year per deal with at least two years left, salary above the minimum becomes a bonus spread over the years left (five at most). During the season only the unpaid part can move. `Player.prorateK` is the yearly charge, `bonusLeftK` what is still to be charged, `reliefK` what came off this year. A cut or trade charges the rest at once; a retirement charges it the next year.
- **Fifth-year options**: first-round picks after their third season, answered by the end of draft weekend, fully guaranteed (`Player.optionK` holds the option year's pay until it starts). Price tiers follow the league's: franchise-tag level with two Pro Bowls, the ten biggest deals with one, else the middle of the position's market.
- **Compensatory picks**: only players whose contract ran out and who sign in the three waves count. Signings cancel losses. The new salary as a share of the cap sets the round (3 to 7), four per club, one round's worth league-wide. Awarded when the next league year opens and tradeable from then. The first draft of a career has none, because the 2026 signings happened before it starts.

## Left out for now
Void years and offset language.
