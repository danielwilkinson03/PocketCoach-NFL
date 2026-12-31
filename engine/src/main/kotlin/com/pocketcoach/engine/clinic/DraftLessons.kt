package com.pocketcoach.engine.clinic

import com.pocketcoach.engine.clinic.ClinicVisual.Table

/** Clinic lessons about the weeks before the draft and the phone calls on draft night. */
internal object DraftLessons {
    private val proDays = ClinicLesson(
        id = "pro_days_visits", chapter = ClinicChapter.CLUB, title = "Pro days, visits and rumors",
        summary = "Six trips, 30 visits and a lot of gossip between the combine and the draft.",
        pages = listOf(
            ClinicPage(
                "Where to spend your trips",
                listOf(
                    "After the combine, open Road to the draft from the offseason screen. You have a few trips and a set number of visits, and both end when draft weekend opens.",
                    "A trip to a pro day gives you a closer look at every prospect from that college. A private workout uses the same kind of trip on one prospect, and tells you everything about him.",
                    "You also see how he looked in person: better than his media ranking, worse, or about right. That's how you spot a steal or a bust.",
                ),
                Table(listOf(
                    "Pro day" to "One trip: a closer look at a whole college",
                    "Private workout" to "One trip: everything about one prospect",
                    "Visit" to "A closer look, his personality, and who else is after him",
                    "Head coach" to "6 trips and 30 visits",
                    "Coordinator" to "4 trips and 15 visits, for your side of the ball",
                )),
            ),
            ClinicPage(
                "What a visit is good for",
                listOf(
                    "Ask a prospect in and he'll tell you which clubs keep calling him. If you draft a player you met, he arrives happy.",
                    "Be careful: word sometimes gets out that you like him. Then a club picking just before you may be quicker to take him.",
                    "If you skip all this, your staff make the trips and use half the visits, starting with your board.",
                ),
            ),
            ClinicPage(
                "Rumors",
                listOf(
                    "League talk is true about three times out of four. The rest is a smokescreen, planted to fool you.",
                    "What you see at a pro day or hear from a prospect himself is always true. A club that likes a player still might not get him, or might change its mind on the night.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You want to know everything about one quarterback. What do you use?",
                listOf("A private workout", "A visit", "League talk"), 0,
                "A private workout costs a trip but shows you exactly what you'd be getting.",
            ),
            ClinicQuestion(
                "Which rumor can you trust completely?",
                listOf("League talk", "What a prospect told you on his visit", "None of them"), 1,
                "League talk is wrong about one time in four. What you see or hear in person is always true.",
            ),
        ),
    )

    private val draftCalls = ClinicLesson(
        id = "mocks_and_draft_calls", chapter = ClinicChapter.CLUB, title = "Mock drafts and draft-night calls",
        summary = "Guess who will be left, and get paid for moving down.",
        pages = listOf(
            ClinicPage(
                "Mock drafts",
                listOf(
                    "The media put out three mock drafts of round 1: after the combine, during free agency and right before the draft. They get most of the names right, but only a few of the exact picks.",
                    "Each prospect's page shows the odds that he's still there at your next pick. The odds use the media ranking, what every club needs and the rumors you've heard, so better rumors mean better odds.",
                ),
            ),
            ClinicPage(
                "When the phone rings",
                listOf(
                    "As head coach, you may get calls while you're on the clock. A club that picks after you wants to move up, and offers its own pick plus something extra.",
                    "The card says what you'd get, how fair it is, which position they seem to be after, and the odds that your favorite is still there where you'd drop to.",
                    "You can ask for more once per call. Most clubs have a little left to give, but some hold firm and a few hang up.",
                    "Calls are most common in round 1. When you make your pick, the callers are gone.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Three players you like equally are on the board, and a club 6 picks back calls. What makes sense?",
                listOf("Hang up: never move down", "Move down: one of the three should still be there", "Wait for a call after you pick"), 1,
                "When you like several players the same, moving down gets you one of them and extra picks.",
            ),
        ),
    )

    val all = listOf(proDays, draftCalls)
}
