package com.pocketcoach.engine.season

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** How you introduce a former player in Canton. */
@Serializable
enum class IntroTone(val label: String, val effect: String) {
    WORK("The work nobody saw", "Your current players hear it: the locker room gets closer"),
    MOMENT("The play everyone remembers", "The fans love it"),
    MAN("Who he is off the field", "People around the league notice: your reputation grows"),
}

@Serializable
class HallDayState(
    /** Class you gave an introduction for. */
    var classOf: Int = 0,
    var tone: IntroTone? = null,
)

/** Who you can thank in your own speech. */
@Serializable
enum class Thanks(val label: String) {
    PLAYERS("Your players"), STAFF("Your assistants"), FAMILY("Your family"), FANS("The fans"), RIVALS("Your rivals"), DOUBTERS("The people who doubted you"),
}

/** Your own induction, kept in the yearbook. */
@Serializable
class HallCeremony(
    val classOf: Int,
    val firstBallot: Boolean,
    val resume: String,
    /** Who introduces you: a former player, or "Your family". */
    var presenter: String = "",
    var thanks: List<Thanks> = emptyList(),
    /** The speech was given: the picks are final. */
    var given: Boolean = false,
)

/** One new member on the stage: a bust, a gold jacket and a few words. */
class Inductee(val entry: HallEntry, val years: Int, val speech: List<String>) {
    /** He played for you. */
    val yours get() = years > 0
}

/**
 * Hall of Fame day: early August in Canton, during summer work and training camp. Players you coached thank you, one
 * of them asks you to introduce him, and after you retire the voters may call you too.
 */
object HallDay {
    const val MAX_THANKS = 3
    const val FAMILY = "Your family"

    /** The class going in this summer. */
    fun classNow(c: Career): Int = c.season + 1

    fun isDay(c: Career) = c.phase == SeasonPhase.OFFSEASON && c.offseasonStep.ordinal >= OffseasonStep.SUMMER.ordinal && c.honors.hall.any { it.classOf == classNow(c) && !it.you }

    private fun legacyOf(c: Career, h: HallEntry): Legacy? = c.honors.legacies.firstOrNull { it.hallOfFame && it.name == h.name && it.pos.label == h.pos && it.homeClub == h.teamId }

    /** Seasons a player spent on your team. */
    fun yearsWithYou(c: Career, l: Legacy): Int = c.history.count { it.teamId == l.teamId && it.season in l.firstSeason..l.lastSeason }

    /** This summer's class: your players first, the one you coached longest at the top. */
    fun inductees(c: Career): List<Inductee> = c.honors.hall.filter { it.classOf == classNow(c) && !it.you }.map { h ->
        val l = legacyOf(c, h)
        val years = l?.let { yearsWithYou(c, it) } ?: 0
        Inductee(h, years, speech(c, h, l, years))
    }.sortedByDescending { it.years }

    /** The former player who asks you to introduce him, if any. */
    fun askedBy(c: Career): Inductee? = if (!isDay(c)) null else inductees(c).firstOrNull { it.yours }

    fun toneGiven(c: Career): IntroTone? = c.bigStage.hallDay.takeIf { it.classOf == classNow(c) }?.tone

    private fun speech(c: Career, h: HallEntry, l: Legacy?, years: Int): List<String> {
        val rng = Random(c.worldSeed xor h.name.hashCode().toLong() * 131 + h.classOf)
        val club = c.info(h.teamId)
        val open = listOf(
            "They told me to keep it under eight minutes. I never could run the clock.",
            "When I was a kid I had one poster on my wall. He's sitting right behind me tonight.",
            "I promised my wife I wouldn't cry, so if you see something, it's the August heat.",
        )[rng.nextInt(3)]
        val middle = when {
            years >= 4 -> "To my coach: ${plural(years, "year")} you were on me about the little things. I hated it. Then one day I heard myself saying them to a rookie."
            years > 0 -> "To my coach: we only had ${plural(years, "season")} together, and I still use what you taught me."
            else -> "To every coach who put up with me, I know it wasn't easy."
        }
        val best = l?.honors?.lastOrNull()?.let { " I think about ${it.take(4)} all the time." } ?: ""
        return listOf(open, "To ${club.city}: you took me in and you never let go.$best", middle)
    }

    /** What you said when you introduced him. */
    fun introduction(who: Inductee, tone: IntroTone): String {
        val n = who.entry.name.substringAfter(' ')
        return when (tone) {
            IntroTone.WORK -> "\"You saw Sundays. I saw Wednesdays. $n was the first one in the building and he turned the lights off when he left.\""
            IntroTone.MOMENT -> "\"You all know the play. What you don't know is that $n called it before the snap. I just nodded.\""
            IntroTone.MAN -> "\"Ask the people who worked in our building who $n was. He knew every one of their names, and their kids' names.\""
        }
    }

    fun introduce(c: Career, tone: IntroTone): Boolean {
        val who = askedBy(c) ?: return false
        if (toneGiven(c) != null) return false
        c.bigStage.hallDay = HallDayState(classNow(c), tone)
        when (tone) {
            IntroTone.WORK -> c.chemistry = (c.chemistry + 3).coerceAtMost(100)
            IntroTone.MOMENT -> Fans.bigStage(c, 3, "You introduced ${who.entry.name} at the Hall of Fame")
            IntroTone.MAN -> Reputation.nudge(c, 2)
        }
        c.news.add(0, "Hall of Fame day: ${who.entry.name} is enshrined in Canton, and you gave the introduction.")
        News.trimFeed(c)
        return true
    }

    // ---------- you ----------

    /**
     * Do the voters elect you after your last season? It takes what coaches in the Hall usually have ([Honors.CoachResume.meets]).
     * Coaches wait one full season out of the game. Two titles, or one and 120 wins, get in right away; others wait 1 to 5 more years.
     */
    fun electCoach(c: Career, lastSeason: Int): HallCeremony? {
        val r = Honors.coachResume(c)
        if (!r.meets) return null
        val first = lastSeason + 3
        val wait = if (r.titles >= 2 || (r.titles == 1 && r.wins >= 120)) 0 else 1 + Random(c.worldSeed + lastSeason * 17L).nextInt(5)
        return HallCeremony(first + wait, wait == 0, "${plural(r.wins, "win")} as head coach" + if (r.titles > 0) ", ${plural(r.titles, "Super Bowl")}" else "")
    }

    /** Who could introduce you: your best former players, or your family. */
    fun presenters(y: Yearbook): List<String> = y.players.sortedByDescending { it.score }.map { it.name }.distinct().take(3) + FAMILY

    /** Your speech for these picks. */
    fun coachSpeech(y: Yearbook, presenter: String, thanks: List<Thanks>): List<String> {
        val t = y.totals
        val first = y.stops.firstOrNull()
        return buildList {
            add(if (presenter.isEmpty() || presenter == FAMILY) "You just heard from the people who know me best. They left out the bad parts. Thank you for that."
            else "Thank you, $presenter. I spent years telling you what to do. It's nice to finally hear you talk back.")
            if (first != null) add("I started in ${y.info(first.teamId).city} in ${first.first} with a headset and a lot of opinions. ${plural(t.games, "game")} later, I still have the opinions.")
            thanks.forEach { k -> add(when (k) {
                Thanks.PLAYERS -> if (t.superBowls > 0) "To my players: you won ${if (t.superBowls == 1) "a Super Bowl" else "${t.superBowls} Super Bowls"}. I held the clipboard." else "To my players: every one of my ${t.wins} wins has your fingerprints on it."
                Thanks.STAFF -> "To my assistants: you did the work at two in the morning, and I got the microphone. That was never fair."
                Thanks.FAMILY -> "To my family: ${plural(t.seasons, "season")} of dinners without me. I'm home now."
                Thanks.FANS -> "To the fans in ${y.stops.map { y.info(it.teamId).city }.distinct().takeLast(2).joinToString(" and ")}: you were louder than I deserved."
                Thanks.RIVALS -> y.rivals.firstOrNull()?.let { "To ${y.info(it.teamId).club}: ${plural(it.wins + it.losses + it.ties, "game")} against you took years off my life. I'd play you again tomorrow." } ?: "To everyone who tried to beat me: thank you for making me better."
                Thanks.DOUBTERS -> "To the people who said I wasn't ready: you were right. I did it anyway."
            }) }
            add("They tell me the bust lasts forty thousand years. That should be enough time to figure out what went wrong on that one 4th down.")
        }
    }

    /** Give the speech: the picks are final and stay in the yearbook. */
    fun give(y: Yearbook, presenter: String, thanks: List<Thanks>): Boolean {
        val h = y.hall ?: return false
        if (h.given || presenter !in presenters(y)) return false
        h.presenter = presenter
        h.thanks = thanks.distinct().take(MAX_THANKS)
        h.given = true
        return true
    }
}
