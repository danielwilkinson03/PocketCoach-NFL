package com.pocketcoach.engine.clinic

import com.pocketcoach.engine.clinic.ClinicVisual.Table

/** Lessons on the cap office's tools: restructures, fifth-year options and compensatory picks. They follow the salary cap lesson. */
internal object ContractLessons {
    val restructures = ClinicLesson(
        id = "restructures", chapter = ClinicChapter.CLUB, title = "Restructuring contracts",
        summary = "Room today, a bigger bill tomorrow.",
        pages = listOf(
            ClinicPage(
                "Salary becomes a bonus",
                listOf(
                    "Open a player's page and tap Restructure. Part of this year's salary turns into a bonus he gets right away. He loses nothing, so he always says yes.",
                    "The cap spreads a bonus evenly over the years left on his deal, five at most. So most of that money moves off this year's cap and onto the next ones.",
                    "Each deal can be restructured once a year, and he needs at least two years left. During the season there's less salary left to move every week.",
                    "If you're still over the cap at the final cuts, your staff cut players first. When that isn't enough, they restructure a big deal for you.",
                ),
                Table(listOf(
                    "Salary moved" to "\$12M with 3 years left",
                    "This year" to "\$8M less on the cap",
                    "Next two years" to "\$4M more each",
                )),
            ),
            ClinicPage(
                "The catch",
                listOf(
                    "Cut or trade him and every bonus dollar that hasn't been charged yet lands on your cap at once. If he retires, it hits next year.",
                    "Do it for a young star you're sure to keep, or when you're one player away. Do it every year with an older roster and the bill comes due all together.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You need cap room today. Whose deal is safest to restructure?",
                listOf("A 33-year-old in decline", "A 25-year-old star with four years left", "A backup in his last year"), 1,
                "You'll keep the young star for years, so the bonus is never charged all at once. A deal in its last year has nothing to spread the money over.",
            ),
        ),
    )

    val fifthYear = ClinicLesson(
        id = "fifth_year_option", chapter = ClinicChapter.CLUB, title = "The fifth-year option",
        summary = "First-round picks come with one extra year, if you want it.",
        pages = listOf(
            ClinicPage(
                "Decide a year early",
                listOf(
                    "Rookies sign for four years. For a first-round pick, his club may add a fifth. You have to say so after his third season, by the end of draft weekend.",
                    "The choice shows up under Your free agents and on the player's page. The price follows his position, and it goes up if he has made the Pro Bowl.",
                    "The fifth year is fully guaranteed the day you pick it up. If he gets hurt or stops improving, you still owe it.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "When do you decide on a first-rounder's fifth year?",
                listOf("On draft night", "After his third season", "When his contract runs out"), 1,
                "The answer is due a full year before his four-year deal ends. If you don't give one, your staff will.",
            ),
        ),
    )

    val compPicks = ClinicLesson(
        id = "comp_picks", chapter = ClinicChapter.CLUB, title = "Compensatory picks",
        summary = "Lose good free agents, get extra draft picks.",
        pages = listOf(
            ClinicPage(
                "How you earn one",
                listOf(
                    "When a player whose contract ran out signs with another club for real money, the league owes you something. The next spring you get an extra pick at the end of round 3, 4, 5, 6 or 7.",
                    "The bigger his new deal, the better the pick. A club gets four at most, and the league hands out about one round's worth in all.",
                    "Players you cut don't count, and neither do ones who sign for little.",
                ),
            ),
            ClinicPage(
                "How you lose one",
                listOf(
                    "Every free agent you sign from another club cancels one you lost. Sign as many as you lose and you get nothing.",
                    "Players other clubs released don't count against you, and neither does anyone you sign after free agency is over. Patient clubs shop there.",
                    "Roster & cap and Scouting show the picks you have coming.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You lost two big free agents. What protects your compensatory picks?",
                listOf("Signing two others right away", "Waiting until free agency is over to sign help", "Cutting two veterans"), 1,
                "Signings during free agency cancel your losses. Later ones don't.",
            ),
        ),
    )

    val all = listOf(restructures, fifthYear, compPicks)
}
