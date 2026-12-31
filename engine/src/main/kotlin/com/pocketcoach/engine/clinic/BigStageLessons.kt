package com.pocketcoach.engine.clinic

import com.pocketcoach.engine.clinic.ClinicVisual.Table
import com.pocketcoach.engine.season.ExtraWeek
import com.pocketcoach.engine.season.FlagDefense
import com.pocketcoach.engine.season.FlagOffense
import com.pocketcoach.engine.season.TripStyle

/** Lessons about the league's biggest stages: Super Bowl week, NFL Honors, the Pro Bowl Games and the Hall of Fame. */
object BigStageLessons {
    private val superBowlWeek = ClinicLesson(
        id = "super_bowl_week", chapter = ClinicChapter.WEEK, title = "Super Bowl week",
        summary = "Two weeks to prepare, media night and a long halftime.",
        pages = listOf(
            ClinicPage(
                "Two weeks, one game",
                listOf(
                    "Win your conference and you get an extra week. Everybody who is hurt heals one week more than usual, and you choose what else the time is for.",
                    "You also set the tone for the trip. Both picks are on the Super Bowl week page, and both are final.",
                ),
                Table((ExtraWeek.entries.map { it.label to it.blurb } + TripStyle.entries.map { it.label to it.blurb })),
            ),
            ClinicPage(
                "Media night",
                listOf(
                    "Three questions, and each answer shows what it will do before you tap it. Praise helps your locker room, and talking about the fans lifts their mood.",
                    "Say you're the better team and your players will love it. So will the other coach: his team plays with extra fire.",
                ),
            ),
            ClinicPage(
                "The long halftime",
                listOf(
                    "The halftime show makes the break about twice as long. You can change 4 parts of the game plan instead of 3, and you can give a speech and still fix one thing.",
                    "Tired players get more of their energy back. The other staff gets the same extra time, and uses it.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion("What can you do at the Super Bowl's halftime that you can't do in other games?", listOf("Change your quarterback", "Give a speech and also fix one thing", "Skip the second half"), 1,
                "At a normal halftime fixing one thing takes the whole break. The long one leaves time for both."),
        ),
    )

    private val honorsNight = ClinicLesson(
        id = "honors_night", chapter = ClinicChapter.CLUB, title = "NFL Honors and the Pro Bowl Games",
        summary = "Open the envelopes, and coach the stars if you're picked.",
        pages = listOf(
            ClinicPage(
                "The envelopes",
                listOf(
                    "The votes are in when the regular season ends, but only the finalists are named. The winners stay secret until NFL Honors, the night before the Super Bowl.",
                    "Every season stops at Super Bowl week, even if you missed the playoffs, so you can watch. Open the awards one at a time, or skip to the end.",
                    "Win a coaching award yourself and you give a short speech.",
                ),
            ),
            ClinicPage(
                "Who coaches the Pro Bowl",
                listOf(
                    "Each conference is coached by the staff of the club with the best record among those that lost in the divisional round. If that's your club, you coach. If not, the game is played without you.",
                    "Players from the two Super Bowl clubs stay with their teams, and the others play.",
                ),
            ),
            ClinicPage(
                "Skills, then flag football",
                listOf(
                    "Send a player to each of three contests. Every win puts 3 points on the scoreboard before the game starts.",
                    "The flag game is seven against seven on a 50-yard field, with no linemen. You get four downs to reach midfield, then four more to score. A coordinator calls his own side of the ball.",
                ),
                Table(FlagOffense.entries.map { it.label to it.blurb } + FlagDefense.entries.map { it.label to it.blurb }),
            ),
        ),
        quiz = listOf(
            ClinicQuestion("Your club lost in the wild-card round. Do you coach in the Pro Bowl Games?", listOf("Yes, every playoff coach does", "No", "Only as a head coach"), 1,
                "The staffs come from clubs that lost one round later, in the divisional round."),
            ClinicQuestion("Their defense keeps playing man to man. Which call hurts it most?", listOf("Crossing routes", "Quick game", "Deep shot"), 0,
                "Crossing receivers rub defenders off each other, and man coverage gets caught in the traffic."),
        ),
    )

    private val hallDay = ClinicLesson(
        id = "hall_of_fame_day", chapter = ClinicChapter.CLUB, title = "Hall of Fame day",
        summary = "The bust, the gold jacket and a speech, for your players and one day for you.",
        pages = listOf(
            ClinicPage(
                "Your players",
                listOf(
                    "A great player can be voted in once he has been retired for five full seasons. The class is named at NFL Honors and goes in that summer, and a card on the offseason screen takes you there.",
                    "The one you coached the longest asks you to introduce him. What you say about him gives a small lift to your locker room, your fans or your reputation.",
                ),
            ),
            ClinicPage(
                "You",
                listOf(
                    "Coaches get in for what they did as head coach: 100 wins and a Super Bowl, or 150 wins. You can go in after one full season out of the game.",
                    "Your ceremony is in your yearbook, in the Retired section of the title screen. Pick who introduces you and up to three people to thank, and the speech is kept there.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion("You retire with 110 wins as head coach. What else do you need for the Hall of Fame?", listOf("A Super Bowl win", "A Coach of the Year award", "Nothing"), 0,
                "Below 150 wins, it takes at least one Super Bowl."),
        ),
    )

    val all = listOf(superBowlWeek, honorsNight, hallDay)
}
