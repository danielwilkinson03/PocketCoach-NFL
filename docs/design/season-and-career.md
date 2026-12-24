# Season loop and coaching career

Carried over from PocketCoach CFB, whose design the owner (Daniel) agreed in December 2026, and changed to the NFL. Details that are only true of the NFL are Claude's choices.

## Modes and roles
- **Career**: start as a coordinator at a weak club and earn better jobs. **Pick any job**: any club, any role.
- OC and DC run their side of the ball and answer to the head coach. The head coach runs everything and answers to the general manager.

## The year
1. **Regular season**: 18 weeks, 17 games, one bye. 2026 is the real schedule. Later seasons follow the league's formula (6 division games, 4 against a division in the conference, 4 against one in the other, 2 same-place games and a 17th game; only division games in Week 18). See `season/Schedule.kt`.
2. **Playoffs**: seven clubs a conference, one bye, reseeding each round, neutral-site Super Bowl. See `season/Postseason.kt`.
3. **Season review**: grades, goals, awards, job offers.
4. **Offseason**: see `front-office.md`, and `features/` for pro days, preseason games, Hard Knocks and expansion.

## Standings
- `season/TieBreakers.kt` uses the NFL's order for division and wild card ties (head-to-head, division or conference record, common games, strength of victory, strength of schedule and so on). Ties count as half a win.
- A weekly power ranking of every club is for talk only and never decides a playoff place.

## Job security
- 2 or 3 goals a season, sized to the roster and the club, and a hot seat meter that moves by how surprising each result was. Difficulty: Relaxed, Normal, Ruthless, Firing off.
- **General manager** (`season/GeneralManager.kt`): a personality, patience, spending, trust, one demand a year and meetings. The head coach can take a fight to the owner.
- Reputation, contracts and buyouts, interviews, the coaching tree, rival coaches and feuds, position coaches, and retirement with a yearbook work as in the college game, with NFL pay and jobs.

## Honors
- AP awards, All-Pro teams, Pro Bowl, league, conference and club record books, Ring of Honor and Hall of Fame.

## Around the game
- Sunday Countdown preview show, prime-time games, fan mood, color-out days and a legends day, tickets and facilities (paid by the owner and sponsors), press conferences.
- Discipline: fines, club suspensions of up to 4 games, and league suspensions for drugs, conduct, fighting and betting.
- The competition committee changes a rule every few seasons and the head coach gets a vote (`season/RulesCommittee.kt`, `sim/GameRules.kt`).
