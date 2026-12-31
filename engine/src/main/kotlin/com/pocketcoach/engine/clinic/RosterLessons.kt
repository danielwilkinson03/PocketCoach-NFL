package com.pocketcoach.engine.clinic

import com.pocketcoach.engine.clinic.ClinicVisual.Table
import com.pocketcoach.engine.season.GmSay
import com.pocketcoach.engine.season.Holdouts
import com.pocketcoach.engine.season.SayLevel

/** Lessons on the waiver wire, holdouts and your say with the GM. */
object RosterLessons {
    private val waivers = ClinicLesson(
        id = "waiver_wire", chapter = ClinicChapter.CLUB, title = "The waiver wire",
        summary = "Claim young players other clubs let go, worst record first.",
        pages = listOf(
            ClinicPage(
                "Who goes on waivers",
                listOf(
                    "When a club lets go a player with fewer than four seasons, he can't sign anywhere right away. First every other club gets a chance to claim him. After the trade deadline that goes for every player.",
                    "The biggest wire of the year is waiting in week 1, right after every club cuts down to 53. After that a few new names show up each week.",
                ),
                Table(listOf(
                    "Weeks 1 to 3" to "Last season's worst clubs choose first",
                    "Week 4 on" to "This season's worst records choose first",
                    "His contract" to "You take it over as it is",
                    "Nobody claims him" to "He's a free agent and can sign anywhere",
                )),
            ),
            ClinicPage(
                "Making a claim",
                listOf(
                    "Open the Office tab and tap Waiver wire. Claim as many players as you like. If your roster is full, pick who you'd release: he only goes if you win the claim.",
                    "Tap Settle the claims to see who you got, or play your game and it happens before kickoff. Claims are settled once a week.",
                ),
            ),
            ClinicPage(
                "Your own cuts",
                listOf(
                    "It works both ways. Cut a promising young player and another club may claim him before you can get him to your practice squad.",
                    "There's an upside: the club that claims him takes over his guaranteed money, so it comes off your cap.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You're 11-2 in week 14 and want a player on waivers. What are your chances?",
                listOf("Great, winners choose first", "Slim, the worst records choose first", "It's first come, first served"), 1,
                "Clubs with worse records get first choice. You only get him if they all pass.",
            ),
        ),
    )

    private val holdouts = ClinicLesson(
        id = "holdouts", chapter = ClinicChapter.CLUB, title = "Holdouts",
        summary = "An underpaid star stays home until he gets a new deal, or gives in.",
        pages = listOf(
            ClinicPage(
                "Why he stays home",
                listOf(
                    "A star past his third season who earns far less than he's worth may tell you after the draft that he won't come to camp. It doesn't happen every year, and some personalities are far more likely to do it than others.",
                    "You'll see him at the top of the summer and camp pages, on the Office tab and on his own page.",
                ),
            ),
            ClinicPage(
                "Four ways out",
                listOf(
                    "Every step he misses costs him money, and his resolve drops. The closer he is to giving in, the less it takes to sign him.",
                ),
                Table(listOf(
                    "New contract" to "He's back and happy, and you pay close to full price",
                    "Raise" to "Halfway to what he wants, on the deal he has. Only works once he's wavering",
                    "Trade him" to "The new club has to pay him, so you get a little less for him",
                    "Wait" to "Costs you nothing now, but read the next page",
                )),
            ),
            ClinicPage(
                "The price of waiting",
                listOf(
                    "Miss camp and he doesn't get any better this year. The locker room notices too.",
                    "If he's still out when the season starts, you play without him. He reports by week ${Holdouts.LAST_WEEK} at the latest, out of shape and upset.",
                    "While he's away he doesn't count toward your 53, so keep in mind that you'll need a spot when he comes back.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your star receiver is \"Close to giving in\". What's a smart move?",
                listOf("Release him", "Offer the raise on his current deal", "Offer him more than he asked for"), 1,
                "A player who's wavering will often take the raise, which is much cheaper than a new contract.",
            ),
        ),
    )

    private val say = ClinicLesson(
        id = "gm_say", chapter = ClinicChapter.CLUB, title = "Your say with the GM",
        summary = "The GM can overrule you, until you've earned full control.",
        pages = listOf(
            ClinicPage(
                "Who has the final word",
                listOf(
                    "The GM can overrule a trade or a draft pick he thinks is a mistake. How often he looks over your shoulder depends on how much say you've earned. As a coordinator, the GM always has the final word on your trades.",
                ),
                Table(SayLevel.entries.map { it.label to it.blurb }),
            ),
            ClinicPage(
                "What he objects to",
                listOf(
                    "Giving up far too much in a trade, or drafting a player much higher than anyone else would. His personality counts too: a win-now GM won't let you trade a star for the future, and a builder hates giving up first-round picks.",
                    "You see his view before you commit. If he doesn't like a move but lets it go, you lose a little trust.",
                    "Scouting pays off here. Scout a prospect fully and the GM is more willing to trust you on him.",
                ),
            ),
            ClinicPage(
                "Putting your foot down",
                listOf(
                    "Once a year a head coach can insist. The move goes through, but it costs ${GmSay.FOOT_DOWN_COST} trust, and you need at least ${GmSay.FOOT_DOWN_TRUST} to try.",
                    "Good seasons, playoff runs, titles and the GM's trust all earn you more say after each season. A new GM takes a little of it back. The GM page shows where you stand.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "How do you get full control of the roster?",
                listOf("Good seasons and the GM's trust, over time", "Ask for it at the preseason meeting", "Win one game"), 0,
                "Your say grows after every good season. It takes a few years, unless you arrive with a big name.",
            ),
        ),
    )

    val all: List<ClinicLesson> = listOf(waivers, holdouts, say)
}
