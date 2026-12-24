package com.pocketcoach.engine.season

import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.sim.FilmReads
import kotlinx.serialization.Serializable
import kotlin.random.Random

/** What the extra week before the Super Bowl goes to. */
@Serializable
enum class ExtraWeek(val label: String, val blurb: String) {
    HEAL("Rest and heal", "Light work all week. Your players take the field fresher, and anyone hurt gets another week closer."),
    INSTALL("Install more of the plan", "Longer meetings. Your game plan can cover 4 points instead of 3."),
    FILM("Live in the film room", "Your players spot some of their favorite calls early on both sides of the ball, even if you skip the film quiz."),
}

/** How you run the trip to the host city. */
@Serializable
enum class TripStyle(val label: String, val blurb: String) {
    BUSINESS("Business trip", "Curfew every night, phones away at dinner. A little more energy on game day, a little less fun."),
    ENJOY("Let them enjoy it", "Families on the plane, a night out on Monday. The locker room gets closer, and a few legs are heavier."),
}

@Serializable
class SuperBowlWeekState(
    /** Season the picks below are for. */
    var season: Int = 0,
    var extraWeek: ExtraWeek? = null,
    var trip: TripStyle? = null,
    /** Your answer to each media night question, in order. */
    var answers: MutableList<Int> = mutableListOf(),
    /** You said something at media night that they pinned to their wall. */
    var firedThemUp: Boolean = false,
)

class NightAnswer(val label: String, val effect: String, val quote: String, val chemistry: Int = 0, val fans: Int = 0, val firesUp: Boolean = false)
class NightQuestion(val reporter: String, val text: String, val answers: List<NightAnswer>)

/**
 * Super Bowl week, when your club is in the game: two weeks to prepare (the extra one goes where you say), how you run
 * the trip, and media night. The halftime is longer too: see [com.pocketcoach.engine.sim.GameSetup.longHalftime].
 */
object SuperBowlWeek {
    const val HEAL_ENERGY = 5
    const val TRIP_ENERGY = 2
    const val TRIP_CHEMISTRY = 5
    const val QUESTIONS = 3

    /** This season's picks (empty ones when nothing has been picked). */
    fun state(c: Career): SuperBowlWeekState {
        if (c.bigStage.week.season != c.season) c.bigStage.week = SuperBowlWeekState(season = c.season)
        return c.bigStage.week
    }

    private fun picks(c: Career) = c.bigStage.week.takeIf { it.season == c.season && BigStage.youPlay(c) }

    /** Picks are open until kickoff. */
    fun canChoose(c: Career) = BigStage.youPlay(c) && c.liveGame?.let { it.season == c.season && it.week == c.week } != true

    /** You just won your conference: the extra week off gives everyone hurt one more week to heal. */
    fun arrive(c: Career) {
        if (!BigStage.youPlay(c)) return
        heal(c)
        val g = BigStage.superBowl(c)!!
        c.news.add(0, "${c.userTeam.club} is going to ${g.label}! Two weeks to get ready for ${c.info(g.opponentOf(c.userTeamId)).club}.")
    }

    private fun heal(c: Career) {
        c.roster = c.roster.map { p ->
            if (!p.injured) p else (p.injuryWeeks - 1).let { w -> p.copy(injuryWeeks = w, injuryType = if (w == 0) null else p.injuryType) }
        }.toMutableList()
    }

    fun chooseExtraWeek(c: Career, pick: ExtraWeek): Boolean {
        val st = state(c)
        if (!canChoose(c) || st.extraWeek != null) return false
        st.extraWeek = pick
        if (pick == ExtraWeek.HEAL) heal(c)
        return true
    }

    fun chooseTrip(c: Career, pick: TripStyle): Boolean {
        val st = state(c)
        if (!canChoose(c) || st.trip != null) return false
        st.trip = pick
        c.chemistry = (c.chemistry + if (pick == TripStyle.ENJOY) TRIP_CHEMISTRY else -1).coerceIn(0, 100)
        return true
    }

    /** Extra (or lost) energy your players bring to the game from this week's picks. */
    fun energy(c: Career): Int {
        val st = picks(c) ?: return 0
        return (if (st.extraWeek == ExtraWeek.HEAL) HEAL_ENERGY else 0) +
            when (st.trip) { TripStyle.BUSINESS -> TRIP_ENERGY; TripStyle.ENJOY -> -TRIP_ENERGY; null -> 0 }
    }

    /** Called once, right after the week's practice is applied. */
    fun afterPractice(c: Career) {
        val e = energy(c)
        if (e != 0) c.roster = c.roster.map { it.copy(energy = (it.energy + e).coerceIn(40, 100)) }.toMutableList()
    }

    /** Game plan points you may pick this week. */
    fun extraPlanPoints(c: Career) = if (picks(c)?.extraWeek == ExtraWeek.INSTALL) 1 else 0

    /** The film room picks up two of their favorite calls on each side of the ball, on top of what your quiz earned. */
    fun film(c: Career, quiz: FilmReads): FilmReads {
        if (picks(c)?.extraWeek != ExtraWeek.FILM) return quiz
        val clips = OpponentFilm.clips(c)
        return FilmReads(
            quiz.theirConcepts + clips.mapNotNull { it.concept }.distinct().take(2),
            quiz.theirCalls + clips.mapNotNull { it.call }.distinct().take(2),
        )
    }

    fun opponentFiredUp(c: Career) = picks(c)?.firedThemUp == true

    // ---------- media night ----------

    /** Media night's questions: the same three all week. */
    fun questions(c: Career): List<NightQuestion> {
        val g = BigStage.superBowl(c)?.takeIf { it.involves(c.userTeamId) } ?: return emptyList()
        val opp = c.info(g.opponentOf(c.userTeamId)).club
        val me = c.userTeam
        val rng = Random(c.worldSeed + c.season * 8111L)
        val qb = c.roster.filter { it.position == Position.QB && !it.reserve }.maxByOrNull { it.overall }
        val rookie = c.roster.filter { it.exp == 0 && !it.reserve }.maxByOrNull { it.overall }
        val rings = c.history.count { it.finish == "Super Bowl champion" }
        val pool = buildList {
            if (qb != null) add(NightQuestion("National TV", "Is ${qb.name} ready for a stage this big?", listOf(
                NightAnswer("Back him all the way", "The locker room likes it", "There's nobody I'd rather have in that huddle.", chemistry = 3),
                NightAnswer("Say it's a team game", "Safe", "It takes all 53. He knows that better than anyone."),
                NightAnswer("Challenge him in public", "Fans like the honesty, the room doesn't", "He has to be better than he was two weeks ago.", chemistry = -3, fans = 2),
            )))
            add(NightQuestion("Local radio", "What would a win mean to ${me.city}?", listOf(
                NightAnswer("Talk about the fans", "The fans love it", "I think about the people who sat through the bad years. This is for them.", fans = 4),
                NightAnswer("Talk about the players", "The locker room likes it", "I just want it for the guys in that room.", chemistry = 2),
                NightAnswer("Ask me after the game", "Nothing changes", "We haven't won anything yet."),
            )))
            add(NightQuestion("A man dressed as a referee", "You're stuck on a desert island. Which of your players do you want with you?", listOf(
                NightAnswer("Play along", "The players love it, and so do the fans", "One of my linemen. They know how to find food.", chemistry = 2, fans = 1),
                NightAnswer("Pick yourself", "The fans laugh", "Nobody. It would be the first quiet week I've had since July.", fans = 2),
                NightAnswer("Next question", "Nothing changes", "Does anybody have a football question?"),
            )))
            if (rookie != null) add(NightQuestion("A newspaper writer", "What have you told ${rookie.name}, a rookie, about this week?", listOf(
                NightAnswer("Enjoy every minute", "The locker room likes it", "Look around, take it in, then go to work. You never know if you'll be back.", chemistry = 2),
                NightAnswer("Nothing special", "Nothing changes", "It's 100 yards long, same as last week."),
                NightAnswer("Tell the story of his first practice", "The fans love it, he turns red", "He lined up on the wrong side. Twice. Now look at him.", chemistry = -1, fans = 3),
            )))
            if (rings > 0) add(NightQuestion("A documentary crew", "You've won ${if (rings == 1) "one of these" else "$rings of these"} already. Is it still special?", listOf(
                NightAnswer("More than ever", "The fans love it", "It gets harder every time. That's why it matters.", fans = 3),
                NightAnswer("Make it about the new guys", "The locker room likes it", "Most of this team has never won one. That's who I'm here for.", chemistry = 3),
                NightAnswer("Keep it short", "Nothing changes", "Yes."),
            )))
        }
        // The question about the other team always comes last.
        return pool.shuffled(rng).take(QUESTIONS - 1) + NightQuestion("Their hometown paper", "Be honest: who's the better team, you or $opp?", listOf(
            NightAnswer("Respect them", "Safe, and the room nods", "They earned it, same as us. We'll need our best game.", chemistry = 1),
            NightAnswer("We are", "Your players and fans love it. So does their coach: $opp plays fired up", "We are. Come Sunday you won't have to ask.", chemistry = 4, fans = 3, firesUp = true),
            NightAnswer("Dodge it", "Nothing changes", "That's why they keep score."),
        ))
    }

    /** Answer the next question. Answers are final. */
    fun answer(c: Career, index: Int, choice: Int): Boolean {
        val st = state(c)
        if (!canChoose(c) || index != st.answers.size) return false
        val a = questions(c).getOrNull(index)?.answers?.getOrNull(choice) ?: return false
        st.answers += choice
        c.chemistry = (c.chemistry + a.chemistry).coerceIn(0, 100)
        Fans.bigStage(c, a.fans, "Media night: \"${a.quote}\"")
        if (a.firesUp) {
            st.firedThemUp = true
            News.yourTeam(c, "\"${a.quote}\"", "The line of media night, and it's already on the wall in the other locker room.", big = true)
        }
        return true
    }

    fun nightDone(c: Career) = state(c).answers.size >= QUESTIONS

    /** What is still yours to decide this week. */
    fun open(c: Career): Int = if (!canChoose(c)) 0 else state(c).let { listOf(it.extraWeek == null, it.trip == null, !nightDone(c)).count { b -> b } }
}
