package com.pocketcoach.engine.clinic

import com.pocketcoach.engine.clinic.ClinicVisual.Table

/** Clinic lessons about the summer: the preseason games and the Hard Knocks cameras. */
object SummerLessons {
    private val preseason = ClinicLesson(
        id = "preseason_games", chapter = ClinicChapter.CLUB, title = "Preseason games",
        summary = "Three games to settle the bottom of your roster.",
        pages = listOf(
            ClinicPage(
                "Three games before the cuts",
                listOf(
                    "After training camp you play three preseason games against real clubs. The results don't count, and a tie stays a tie.",
                    "Call the plays, play only the key moments, watch, or take a quick result. The staff coach any game you skip.",
                ),
            ),
            ClinicPage(
                "How long do the starters play?",
                listOf(
                    "The head coach decides before each game. Injuries are real and carry into the season, so every snap is a risk. You can also hold out single stars.",
                    "Starters who hardly play all summer (fewer than ${com.pocketcoach.engine.season.Preseason.SHARP_SNAPS} snaps in three games) open the season rusty: they start week 1 with less energy.",
                ),
                Table(listOf(
                    "Sit them out" to "No risk today. Rust if you do it every time.",
                    "One series" to "A quick tune-up.",
                    "One quarter" to "Enough to be sharp for week 1.",
                    "One half" to "Sharp, but the most risk.",
                )),
            ),
            ClinicPage(
                "The players on the bubble",
                listOf(
                    "When the starters come out, the second string plays, and each quarter after that goes deeper down the bench. Give a player a longer look and he goes in first.",
                    "Every player gets a grade. After ${com.pocketcoach.engine.season.Preseason.REVEAL_SNAPS} snaps you learn how fast he develops, and the best young players get a little better. The cut list shows how each one did.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your starters sit out all three preseason games. What happens?",
                listOf("Nothing", "They stay healthy but open the season rusty", "You are fined by the league"), 1,
                "Sitting them removes the injury risk, but starters who hardly played begin week 1 with less energy.",
            ),
        ),
    )

    private val hardKnocks = ClinicLesson(
        id = "hard_knocks", chapter = ClinicChapter.CLUB, title = "Hard Knocks",
        summary = "A camera crew follows your camp in some summers.",
        pages = listOf(
            ClinicPage(
                "One club each summer",
                listOf(
                    "After the draft the crew picks one club to follow. Most years it's somebody else. A club is left alone for eight summers after its turn, and so is a head coach in his first camp.",
                ),
            ),
            ClinicPage(
                "Five episodes about your players",
                listOf(
                    "The show follows a star, a rookie, a long shot fighting for a job and others from your own roster: camp, each preseason game and cutdown day.",
                    "After each episode the crew asks you for something. As head coach you also choose how much they see.",
                ),
                Table(listOf(
                    "New fans" to "Lifts the fans' mood and sells season tickets.",
                    "Distraction" to "Costs team chemistry on opening day.",
                    "The long shot" to "Fans are thrilled if he makes your team.",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You give the crew all access. What do you get?",
                listOf("More fans and more distraction", "More cap room", "An extra draft pick"), 0,
                "Open doors win more fans and wear more on the locker room. Both are settled on opening day.",
            ),
        ),
    )

    val all: List<ClinicLesson> = listOf(preseason, hardKnocks)
}
