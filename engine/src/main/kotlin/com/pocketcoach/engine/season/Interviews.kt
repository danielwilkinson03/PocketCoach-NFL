package com.pocketcoach.engine.season

import com.pocketcoach.engine.model.Role
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import kotlin.random.Random

/** Where a job stands in the carousel. Offers made before interviews existed (and first jobs) are [OFFERED]. */
@Serializable
enum class OfferStatus { OFFERED, INTERVIEW, PASSED }

/** What an answer in an interview is really selling. */
@Serializable
enum class Pitch { WIN_NOW, BUILD, ROSTER, MONEY, CULTURE }

/** What the person hiring you cares about. General managers hire head coaches; head coaches hire coordinators. */
enum class BossStyle(val label: String, val blurb: String, val wants: Pitch, val likes: Pitch, val dislikes: Pitch) {
    WIN_NOW("Win-now boss", "The fans are restless and the boss wants results this season. No patience for rebuilding talk.", Pitch.WIN_NOW, Pitch.ROSTER, Pitch.BUILD),
    BUILDER("Long-term builder", "Wants a coach who'll stay and build something that lasts. Hates promises that can't be kept.", Pitch.BUILD, Pitch.CULTURE, Pitch.WIN_NOW),
    TALENT("Talent first", "Believes games are won in April. Wants to hear how you'd draft and build a roster.", Pitch.ROSTER, Pitch.WIN_NOW, Pitch.MONEY),
    BUSINESS("Business-minded", "Runs things like a company: the cap, budgets, ticket sales. Dislikes careless spending.", Pitch.MONEY, Pitch.BUILD, Pitch.ROSTER),
    OLD_SCHOOL("Old school", "Cares about discipline, character and doing things the right way. Turned off by talk of money.", Pitch.CULTURE, Pitch.BUILD, Pitch.MONEY),
}

/** One interview question with the three answers you can give (each selling one [Pitch]). */
class InterviewQuestion(val text: String, val answers: List<Pair<Pitch, String>>)

/** A finished interview, kept on the offer so it can't be retaken. */
@Serializable
class InterviewResult(
    /** The pitch behind each answer you gave, in order. */
    val answers: List<Pitch>,
    /** Your total: resume plus answers. */
    val score: Int,
    /** What the other finalist brought. Beat it and the job is yours. */
    val rival: Int,
    val hired: Boolean,
    /** What the boss said afterwards. */
    val feedback: String,
    /** Hot-seat points your promises add (bold promises) or take off (patience) if you take the job. */
    val promise: Int,
)

/**
 * Job interviews: clubs that want you bring you in before they offer. You answer four questions about your plan,
 * staff and roster; the owner and general manager (or, for coordinator jobs, the head coach) has a style that decides
 * which answers land. Your resume (reputation against the job, last season, a firing) is the starting point, and
 * you need to beat the other finalist to get the offer. One interview per club, no retakes.
 */
object Interviews {
    const val QUESTIONS = 4
    /** Points for an answer that sells what the boss wants, likes, or dislikes. */
    const val WANTS = 8
    const val LIKES = 4
    const val DISLIKES = -6

    /** Who interviews you for this job. */
    fun interviewer(offer: JobOffer): String = if (offer.role == Role.HC) "General manager" else "Head coach"

    /**
     * The style of whoever hires for this job. A general manager stays for years (it changes about every six
     * seasons); a head coach hiring coordinators is a new read each year. Strong clubs lean win-now, weaker clubs
     * lean toward builders and budgets.
     */
    fun style(c: Career, offer: JobOffer): BossStyle {
        val era = if (offer.role == Role.HC) c.season / 6 else c.season
        val rng = Random(c.worldSeed * 31 + offer.teamId.hashCode() * 7L + era * 101L + offer.role.ordinal)
        val prestige = c.ts(offer.teamId)?.prestige ?: c.info(offer.teamId).prestige
        val weights = BossStyle.entries.associateWith { s ->
            when (s) {
                BossStyle.WIN_NOW -> if (prestige >= 65) 4 else 2
                BossStyle.BUILDER -> if (prestige < 55) 3 else 2
                BossStyle.TALENT -> 2
                BossStyle.BUSINESS -> if (prestige < 55) 3 else 2
                BossStyle.OLD_SCHOOL -> 2
            }
        }
        var roll = rng.nextInt(weights.values.sum())
        for ((s, w) in weights) { if (roll < w) return s; roll -= w }
        return BossStyle.BUILDER
    }

    private val BANK: List<Pair<String, Map<Pitch, String>>> = listOf(
        "What does your first year look like?" to mapOf(
            Pitch.WIN_NOW to "We compete for the division right away. This roster is good enough to win now.",
            Pitch.BUILD to "Year one lays the foundation. Give me three years and we'll be built to last.",
            Pitch.ROSTER to "It starts with the roster. A good draft in April, better results in the fall.",
            Pitch.MONEY to "Smart money: a healthy cap, a full stadium and a team people pay to watch.",
            Pitch.CULTURE to "Discipline first. Be on time, play hard and do things the right way.",
        ),
        "Tell me about the staff you'd want around you." to mapOf(
            Pitch.WIN_NOW to "Proven winners. I want coaches who've already won big.",
            Pitch.BUILD to "Teachers who develop players, even if they're young and unknown.",
            Pitch.ROSTER to "Coaches with a scout's eye who can find starters on day three.",
            Pitch.MONEY to "A lean staff inside the budget, with a few smart hires.",
            Pitch.CULTURE to "People of character who keep players in line on and off the field.",
        ),
        "How would you build this roster?" to mapOf(
            Pitch.WIN_NOW to "Hit free agency hard. Ready-made players help us win this year.",
            Pitch.BUILD to "Draft picks we develop and keep for a second contract.",
            Pitch.ROSTER to "Outwork everyone in scouting. I'll be at every pro day that matters.",
            Pitch.MONEY to "Spend carefully. No bad contracts, no dead cap, only pay players who move the needle.",
            Pitch.CULTURE to "Character first. One bad apple can cost you a locker room.",
        ),
        "What would you call a good first season?" to mapOf(
            Pitch.WIN_NOW to "A division title. I don't believe in rebuilding years.",
            Pitch.BUILD to "Steady progress, better every month, and meaningful games in December.",
            Pitch.ROSTER to "A rookie class that plays. That's the sign the wins are coming.",
            Pitch.MONEY to "A fuller stadium and a cleaner cap sheet than when I got here.",
            Pitch.CULTURE to "A team that plays hard, stays out of trouble and never quits.",
        ),
        "Our owner wants a word. What do you say?" to mapOf(
            Pitch.WIN_NOW to "Back me and I'll bring you a winner, fast.",
            Pitch.BUILD to "This is a long project, and I need you with me for all of it.",
            Pitch.ROSTER to "Let me help pick the players and I'll turn them into starters.",
            Pitch.MONEY to "I know this is a business. I'll never waste your money.",
            Pitch.CULTURE to "I'll run this club with integrity. You'll be proud of it.",
        ),
        "Say you lose three in a row. What do you do?" to mapOf(
            Pitch.WIN_NOW to "Shake it up: new starters, new calls, whatever wins the next one.",
            Pitch.BUILD to "Stick to the plan. One bad month doesn't change the long road.",
            Pitch.ROSTER to "Work the waiver wire and the phones until the roster is fixed.",
            Pitch.MONEY to "Get in front of the media and the fans and keep them calm.",
            Pitch.CULTURE to "Look at effort and attitude first. Losing teams have a culture problem.",
        ),
        "Why do you want this job?" to mapOf(
            Pitch.WIN_NOW to "You can win big here right now, and I want to win big.",
            Pitch.BUILD to "It's a place where I can build something and stay a long time.",
            Pitch.ROSTER to "Look at the young talent on this roster and the picks you own. I want to build with that.",
            Pitch.MONEY to "The fan base and resources here make this a sleeping giant.",
            Pitch.CULTURE to "I believe in what this club stands for.",
        ),
        "A star breaks team rules the week of a big game. What happens?" to mapOf(
            Pitch.WIN_NOW to "He plays. We handle it after the game.",
            Pitch.BUILD to "He sits a half, and we use it to teach the whole team.",
            Pitch.ROSTER to "I handle it privately. Free agents watch how we treat our players.",
            Pitch.MONEY to "We handle it quietly so it never becomes a story.",
            Pitch.CULTURE to "He sits. The rules are the same for everyone.",
        ),
    )

    /**
     * The four questions for this job: your first year, your staff, the roster, and one more. Each question offers
     * three answers: one the boss wants to hear, one the boss dislikes, and one other, in shuffled order.
     */
    fun questions(c: Career, offer: JobOffer): List<InterviewQuestion> {
        val rng = Random(c.worldSeed + c.season * 977L + offer.teamId.hashCode())
        val s = style(c, offer)
        val picked = BANK.take(3) + BANK.drop(3).shuffled(rng).take(QUESTIONS - 3)
        return picked.map { (text, answers) ->
            val other = Pitch.entries.filter { it != s.wants && it != s.dislikes }.random(rng)
            InterviewQuestion(text, listOf(s.wants, s.dislikes, other).shuffled(rng).map { it to answers.getValue(it) })
        }
    }

    /** The resume points you walk in with: reputation against the job, your last season, and how you left. */
    fun resume(c: Career, offer: JobOffer): Int {
        val prestige = c.ts(offer.teamId)?.prestige ?: c.info(offer.teamId).prestige
        val lastGrade = c.history.lastOrNull()?.grade?.takeIf { it >= 0 } ?: 50
        var r = 50.0 + (c.reputation - prestige) * 0.8 + (lastGrade - 50) * 0.3
        if (c.fired) r -= 10
        // A coordinator who has never run a club has to prove it in the room.
        if (offer.role == Role.HC && c.role != Role.HC && c.history.none { it.role == Role.HC }) r -= 5
        return r.roundToInt().coerceIn(0, 100)
    }

    /** The other finalist's strength (fixed for this club and season, so there's no rerolling). */
    fun rival(c: Career, offer: JobOffer): Int {
        val rng = Random(c.worldSeed + c.season * 409L + offer.teamId.hashCode() * 3L)
        return 50 + rng.nextInt(-6, 9) + (if (offer.reach) 6 else 0)
    }

    /** How your resume stacks up before you answer anything. */
    fun outlook(c: Career, offer: JobOffer): String {
        val gap = resume(c, offer) - rival(c, offer)
        return when {
            gap >= 12 -> "Front-runner"
            gap >= 0 -> "In the mix"
            gap >= -14 -> "Underdog"
            else -> "Long shot"
        }
    }

    fun points(style: BossStyle, p: Pitch): Int = when (p) {
        style.wants -> WANTS
        style.likes -> LIKES
        style.dislikes -> DISLIKES
        else -> 0
    }

    /** Letter grade for the answers alone (-24..32 for four questions). */
    fun grade(answerPoints: Int): String = when {
        answerPoints >= 28 -> "A+"
        answerPoints >= 22 -> "A"
        answerPoints >= 16 -> "B"
        answerPoints >= 8 -> "C"
        answerPoints >= 0 -> "D"
        else -> "F"
    }

    /**
     * Sit the interview with your chosen answers (one pitch per question). Win and the club makes its offer
     * (contract talks open); lose and it hires the other finalist. Returns the result, which is also kept on the offer.
     */
    fun interview(c: Career, offer: JobOffer, answers: List<Pitch>): InterviewResult {
        offer.interview?.let { return it }
        require(offer.status == OfferStatus.INTERVIEW) { "No interview for this job" }
        require(answers.size == QUESTIONS)
        val s = style(c, offer)
        val answerPts = answers.sumOf { points(s, it) }
        val score = resume(c, offer) + answerPts
        val rival = rival(c, offer)
        val hired = score > rival
        val club = c.info(offer.teamId).club
        val who = interviewer(offer).lowercase()
        val liked = answers.count { it == s.wants }
        val disliked = answers.count { it == s.dislikes }
        val feedback = buildString {
            append(if (hired) "$club offered you the job. " else "$club hired the other finalist. ")
            append(when {
                liked >= 3 -> "The $who loved your answers."
                liked >= 2 && disliked == 0 -> "The $who liked what you said."
                disliked >= 2 -> "The $who didn't like what you were selling."
                else -> "The $who heard some good and some bad."
            })
            if (!hired && answerPts >= 16) append(" Your resume wasn't quite enough this time.")
        }
        val promise = (answers.count { it == Pitch.WIN_NOW } * 3 - answers.count { it == Pitch.BUILD } * 2).coerceIn(-6, 9)
        val r = InterviewResult(answers, score, rival, hired, feedback, promise)
        offer.interview = r
        offer.status = if (hired) OfferStatus.OFFERED else OfferStatus.PASSED
        c.news.add(0, "Interview at $club: ${if (hired) "you got the job offer" else "they went with someone else"}.")
        return r
    }

    /** Jobs you can actually take right now (interviews you haven't won don't count). */
    fun takeable(c: Career): List<JobOffer> = c.offers.filter { it.status == OfferStatus.OFFERED }

    /** Hot seat to start a new job: 15, plus whatever your interview promised. */
    fun startingHotSeat(offer: JobOffer): Int = (15 + (offer.interview?.promise ?: 0)).coerceIn(5, 30)
}
