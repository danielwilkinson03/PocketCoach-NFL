# Road to the draft: pro days, visits, rumors, mock drafts and draft-night calls

Status: built December 2026 (ideas 7 and 8 of the NFL feature list). The numbers are Claude's choices, not confirmed one by one by the owner.

## Rules
- **Window**: from the combine (start of the offseason) until draft weekend opens. Whatever you leave, the staff use: every trip and half the visits, your board first.
- **Budget**: head coach 6 trips and 30 visits; coordinators 4 and 15, for their side of the ball.
- **Pro day** (one trip): every prospect at that college on your side is scouted one level deeper, and you see whether he looked better or worse than his media ranking.
- **Private workout** (one trip): one prospect, fully scouted. 40% chance word gets out.
- **Visit**: one level deeper, his personality, up to two clubs that really like him, and he joins happy if you draft him. 25% chance word gets out.
- **Word gets out**: clubs picking in the 8 picks before your next one grade him a little higher.
- **Favorites**: every computer club falls for one prospect per pick it has in rounds 1-3 (hidden, `DraftRoad.loves`) and grades him higher on draft night.
- **Rumors**: 8 pieces of league talk after the combine, at free agency and before the draft, about 75% true. What you see at a pro day or hear on a visit is always true.
- **Mock drafts**: three media mocks of round 1. They know only public things (media ranking, needs, some of the favorites). After the draft each is scored.
- **Odds he lasts**: 40 quick mock drafts from public information and the rumors you've heard.
- **Calls on the clock** (head coach only): about 65% of round 1 turns, 40% in rounds 2-3, 18% later. A club that picks later offers its next pick plus up to three more, worth 97-109% of yours or a bit more on the pick value chart. Ask for more once: it adds a pick, holds firm or hangs up. If you accept, it drafts the player it called about.

## Files
- Engine `season/`: `PreDraft.kt` (trips, visits, rumors, `DraftRoad` state), `MockDrafts.kt` (mocks and odds), `DraftCalls.kt` (phone calls). Hooks: `SeasonEngine.beginOffseason` and `advanceOffseason`, `Draft.choose`, `Draft.take` and after every pick (`DraftCalls.ring`).
- App `ui/DraftRoadScreens.kt`: the Road to the draft screen, the panel and buttons on a prospect's page, the phone panel on draft night.
- Clinic `clinic/DraftLessons.kt`: `pro_days_visits`, `mocks_and_draft_calls`.

## Save
One new field, `Career.road` (`DraftRoad`, all defaults). Older saves start with an empty one; an offseason already under way fills it in on first use.

## Check
`./gradlew -PengineOnly=true :engine:test --tests '*PreDraftTest*'` and the pictures from `DraftRoadScreenshotTest`.
