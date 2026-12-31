# Waiver wire, holdouts and coach's say with the GM

Status: built December 2026 (ideas 4, 5 and 6). The numbers are Claude's choices, tuned with `RosterMovesTest`; the owner has not confirmed them one by one.

Everything saved lives in `Career.moves` (`season/RosterMoves.kt`). Old saves start with an empty wire and no holdouts; the coach's say is worked out on first use.

## Waiver wire (`season/Waivers.kt`)
- **Who:** a player with under 4 seasons who is let go between final cuts and the end of the regular season. After the trade deadline (week 9), everyone. Vested veterans before that, and anyone let go in the spring or the playoffs, are free agents at once.
- **Order:** worst record first. Last season's finish through week 3, this season's after that.
- **Contract:** the club that claims him takes over his salary, years and guarantee. The guarantee comes off the old club's cap; restructured bonus money stays there.
- **Timing:** claims are settled once a week, when you tap "Settle the claims" or before your kickoff (or at the end of a bye). Never while your game is in progress. Later releases wait for next week.
- **Full roster:** a claim names who you'd release. He only goes if you win.
- **Final cuts:** other clubs go through your young cuts before your practice squad is filled. The best 40 cuts from other clubs wait on the wire for week 1.
- **Every week** 4 to 7 computer clubs swap a man at the bottom of the roster; 30% of the time it's one of their better backups.
- A player on waivers stays in `LeagueState.freeAgents`; a `WaiverEntry` marks him and keeps his contract. Code that signs free agents in season must skip `Waivers.onWaivers`.
- A coordinator claims players on his side of the ball only.

## Holdouts (`season/Holdouts.kt`)
- **Who:** 82+ overall, third season behind him, under contract, before his position's decline age, paid under 55% of his worth. About one summer in three, one player at most. Divas and hotheads are likelier; team-first players and leaders rarely do it.
- **When:** he warns you after the draft, stays home when camp opens, and reports by week 10 at the latest.
- **Resolve** (0 to 100): camp costs him 18, final cuts 14, each missed game 12. At 0 he reports without a new deal, upset and at 75 energy.
- **Your options:** a new contract (needs less as his resolve drops), a halfway raise on his current deal (only at 45 resolve or less), a trade (the new club pays him, so he's worth 15% less and brings no bargain value), or waiting.
- A new contract must run at least as long as the old one, and restructured bonus money stays on the cap. A holdout's deal can't be restructured.
- **Cost of waiting:** chemistry -3, no growth in camp, missed games.
- While away he is on the reserve list with `reserveGames = Holdouts.AWAY` (`Player.holdingOut`), so he doesn't count toward the 53. If the roster is full when he comes back, the staff make room before the next kickoff.
- One to three stars at other clubs do the same each summer; their clubs pay them if they have the cap room.

## Coach's say (`season/GmSay.kt`)
- **Three levels** by points (0 to 100): under 45 the GM reviews trades above a small size and picks in rounds 1 to 3; 45 to 79 only blockbuster trades and round 1; 80 and up, full control. Coordinators' trades always get the first level.
- **Start:** 12 + half your reputation + 8 for each winning season at the club.
- **Each season:** the season grade, +3 for staying, +3 for the playoffs, +12 for the title, and the GM's trust. Four or so good seasons reach full control. A new GM takes 12 back.
- **What he blocks:** overpaying by a lot, reaching far past a prospect's media rank, an early kicker, a first-round quarterback behind a young star, and what his style hates (win-now: trading a star for the future; builder: giving up a first-round pick without getting one back; budget hawk: adding payroll; showman and spotlight: trading a fan favorite; old school: trading a captain). Trust moves the line. A fully scouted prospect counts for less of a reach.
- **No dice:** his view is worked out from the move, so the screens show it before you commit and reloading can't change it.
- **Draft-night phone calls** (`DraftCalls`) don't go through the GM: those offers are close to fair or better for you.
- **Put your foot down:** once a year, costs 8 trust, needs 25.

## Screens
`ui/RosterMoveScreens.kt`: the Waiver wire tab in the Office, the holdout card (summer, camp, preseason, cuts, Roster & cap, player page), the GM's view on trades and picks, and the say card on the GM page. Clinic lessons: `clinic/RosterLessons.kt`.

## How to check
- `./gradlew -PengineOnly=true :engine:test --tests '*RosterMovesTest*' -i` prints wire sizes, claims, holdout rate and years to full control.
- `./gradlew :app:recordPaparazziDebug --tests '*RosterMovesScreenshotTest*'` draws each screen.
