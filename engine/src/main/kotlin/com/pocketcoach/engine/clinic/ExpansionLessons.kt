package com.pocketcoach.engine.clinic

import com.pocketcoach.engine.clinic.ClinicVisual.Table
import com.pocketcoach.engine.season.Expansion

/** Lessons on a changing league: clubs that move, new clubs and the expansion draft. */
internal object ExpansionLessons {
    val all = listOf(
        ClinicLesson(
            id = "expansion", chapter = ClinicChapter.CLUB, title = "New clubs and new cities",
            summary = "How the league changes over a long career, and how to come out of an expansion draft in one piece.",
            pages = listOf(
                ClinicPage(
                    "The league map",
                    listOf(
                        "Deep into a career, a club that keeps losing in a small market can move to a new city. Some keep their name, others start over with new colors.",
                        "Once a career the owners can also add two clubs, one in each conference. That makes 34, and two divisions have five clubs. Everyone still plays 17 games and seven clubs per conference make the playoffs.",
                        "League map on the Career tab shows every change. You can also set how often it happens there: never, natural or soon.",
                    ),
                ),
                ClinicPage(
                    "If it's your club",
                    listOf(
                        "As head coach, your owner asks you before moving. Say yes and you get a brand-new stadium and money for your facilities, but the locker room is unsettled and the new fans don't know you.",
                        "Fight to stay and the fans love you for it. The general manager doesn't.",
                    ),
                ),
                ClinicPage(
                    "The expansion draft",
                    listOf(
                        "The new clubs stock their rosters while you re-sign your own players. You protect most of your roster and leave the rest open.",
                        "Players with expiring deals and players coming off their first season can't be picked, so don't spend a place on them. A player you re-sign before the draft can be.",
                        "He takes his contract with him. That makes an overpaid veteran a good man to leave off the list.",
                    ),
                    Table(listOf(
                        "Left open" to "${Expansion.OPEN} players, fewer if you're short",
                        "Most you can lose" to "${Expansion.MAX_LOST} players",
                        "After each loss" to "Your staff protect ${Expansion.PULL_BACK} more",
                        "Each new club picks" to "${Expansion.ROUNDS} players",
                    )),
                ),
                ClinicPage(
                    "Taking the new job",
                    listOf(
                        "In the season review before they start, one of the new clubs may call you for an interview. As its head coach you make the expansion draft picks yourself.",
                        "You also pick at the very top of the NFL Draft and have more cap room than anyone. Expect a rough first year anyway: most new clubs win five or six games.",
                    ),
                ),
            ),
            quiz = listOf(
                ClinicQuestion(
                    "Which player is the best one to leave unprotected?",
                    listOf("Your young left tackle on a rookie deal", "A 31-year-old backup with a big contract", "A corner whose deal just ran out"), 1,
                    "If they take the backup, his contract goes with him. The corner can't be picked, so he doesn't need protecting.",
                ),
                ClinicQuestion(
                    "How many players can the new clubs take from you?",
                    listOf("As many as they like", "Two at most", "One each round"), 1,
                    "No club loses more than two, and your staff protect two more after each loss.",
                ),
            ),
        ),
    )
}
