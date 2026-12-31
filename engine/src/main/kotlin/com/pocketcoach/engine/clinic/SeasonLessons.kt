package com.pocketcoach.engine.clinic

import com.pocketcoach.engine.clinic.ClinicVisual.Table
import com.pocketcoach.engine.season.RestStarters
import com.pocketcoach.engine.season.TravelRest

/** Lessons about the season's calendar: rest and travel, flexed games, and resting starters. */
object SeasonLessons {
    private fun signed(n: Int) = if (n > 0) "+$n" else "$n"

    private val restAndTravel = ClinicLesson(
        id = "rest_and_travel", chapter = ClinicChapter.WEEK, title = "Short weeks, byes and travel",
        summary = "Thursday games, London trips and what they do to tired legs.",
        pages = listOf(
            ClinicPage(
                "Days of rest",
                listOf(
                    "Players need about a week to get over a game. The Rest and travel panel on Home shows how long both teams have had, and what it does to their energy.",
                    "The same rules hit every team. A Thursday game usually hurts both sides about the same.",
                ),
                Table(listOf(
                    "5 days or fewer" to "${signed(TravelRest.SHORT_WEEK)} energy",
                    "6 days" to "${signed(TravelRest.SIX_DAYS)} energy",
                    "10 to 12 days" to "${signed(TravelRest.EXTRA_DAYS)} energy",
                    "Off a bye" to "Extra recovery",
                )),
            ),
            ClinicPage(
                "Long flights",
                listOf(
                    "A trip across the country costs a little energy. A game overseas costs more, and the more hours the clock changes, the worse it gets. If there's no bye after it, you still feel it the next week.",
                    "Before a long trip the head coach can fly out two days early. That halves what the flight costs, but you prepare one fewer game plan key.",
                ),
            ),
            ClinicPage(
                "What you can do",
                listOf(
                    "In a short week, lighten practice or rest your most tired starters. You give up a little growth and get fresher legs on game day.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You play Thursday after a Sunday game. What helps most?",
                listOf("A hard week of practice", "A lighter week of practice", "One more game plan key"), 1,
                "Four days isn't enough to recover, so practice less and save their legs.",
            ),
        ),
    )

    private val flexedGames = ClinicLesson(
        id = "flexed_games", chapter = ClinicChapter.WEEK, title = "Flexed games",
        summary = "Why your Sunday afternoon game just moved to prime time.",
        pages = listOf(
            ClinicPage(
                "The best game gets the best spot",
                listOf(
                    "Late in the season the league can move a big Sunday afternoon game into prime time. The game it replaces goes back to Sunday afternoon.",
                    "You hear about it in the news, and the game is tagged on your schedule.",
                ),
                Table(listOf(
                    "Sunday night" to "Weeks 5 to 17",
                    "Monday night" to "Weeks 12 to 17",
                    "Thursday night" to "Weeks 13 to 17",
                )),
            ),
            ClinicPage(
                "It can change your rest",
                listOf(
                    "A move to Monday leaves you a day short for the next game. A move to Thursday makes it a short week.",
                    "The last week has no times until the week before it is played. Then two games go to Saturday, and the one with the most at stake goes to Sunday night.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your Week 15 game is flexed from Sunday to Monday night. What should you watch?",
                listOf("One day less rest before Week 16", "You lose home field", "Nothing changes"), 0,
                "Monday to Sunday is six days instead of seven.",
            ),
        ),
    )

    private val restingStarters = ClinicLesson(
        id = "resting_starters", chapter = ClinicChapter.WEEK, title = "Resting your starters",
        summary = "Your seed is locked in the last week. Who plays?",
        pages = listOf(
            ClinicPage(
                "When you get the choice",
                listOf(
                    "Going into the last week, your playoff seed is sometimes locked: no result can change it. Then you can rest your starters.",
                    "Rest the stars, rest everyone who has a backup ready, or tap players one by one. As a coordinator you decide for your side of the ball.",
                ),
            ),
            ClinicPage(
                "What it gives and what it costs",
                listOf(
                    "Players who sit can't get hurt in the game and get their energy back.",
                    "They also get rusty: a step slow in their next game, and a little more after a first-round bye.",
                    "Your backups may lose, and the loss counts. Sit ${RestStarters.INSULT} or more and the other team comes out fired up.",
                    "Other teams do it too. When your opponent's seed is locked, Home tells you to expect their backups.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You're locked in as the No. 1 seed. What's the risk of resting everyone?",
                listOf("You lose the bye", "Rust: three weeks without a game", "The league takes a draft pick"), 1,
                "The bye comes right after, so rested starters go a long time without playing.",
            ),
        ),
    )

    val all = listOf(restAndTravel, flexedGames, restingStarters)
}
