package com.pocketcoach.engine.season

import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

/** Who wrote a post in the fan feed. */
@Serializable
enum class FanVoice(val label: String) {
    FAN("Fan"),
    PLAYER("Player"),
    RIVAL("Rival fan"),
    INSIDER("Insider"),
}

/** One post in the fan reactions feed. Every account is fictional; clubs and players come from the career. */
@Serializable
class FanPost(
    val season: Int,
    val week: Int,
    val weekLabel: String,
    val author: String,
    val handle: String,
    val voice: FanVoice,
    val text: String,
    val likes: Int,
    /** -1 angry, 0 neutral, 1 happy. */
    val tone: Int = 0,
    /** The club whose fans or player wrote it. */
    val teamId: String = "",
)

/** One thing that moved the fans' mood, shown under the meter ("Beat No. 8 Ole Miss +9"). */
@Serializable
class FanDriver(val season: Int, val weekLabel: String, val text: String, val delta: Int)

/** The fan base of the club you coach: mood 0..100, the feed, and what moved them (save version 13+). */
@Serializable
class FanState(
    var mood: Int = Fans.NEUTRAL,
    val posts: MutableList<FanPost> = mutableListOf(),
    /** Mood at the end of each week this season, oldest first (the trend line). */
    val trend: MutableList<Int> = mutableListOf(),
    val drivers: MutableList<FanDriver> = mutableListOf(),
    /** Your club's place when the power rankings came out last (0 = no rankings yet). */
    var lastRank: Int = 0,
    var unread: Int = 0,
    /** The club these fans follow; a new job starts a new fan base. */
    var teamId: String = "",
)

/**
 * The fan reactions feed and fan mood meter. Fans react to results (judged against what they expected, so a loss
 * as a big favorite stings and an upset win thrills), rivalry games, the power rankings, press conference quotes, coordinator
 * hires, signings, trades and the draft. Very unhappy fans add a little to the hot seat each week, very happy fans take a
 * little off; it never decides a job on its own.
 */
object Fans {
    const val NEUTRAL = 55
    const val MAX_POSTS = 60
    const val MAX_DRIVERS = 8

    fun state(c: Career): FanState {
        val f = c.fans
        if (f.teamId.isEmpty()) f.teamId = c.userTeamId
        return f
    }

    fun moodLabel(m: Int) = when {
        m >= 85 -> "Ecstatic"
        m >= 70 -> "Fired up"
        m >= 55 -> "Hopeful"
        m >= 40 -> "Restless"
        m >= 25 -> "Frustrated"
        else -> "Calling for a change"
    }

    /** Change in the hot seat one week of this mood adds (modest by design). */
    fun weeklyHotSeat(mood: Int) = when {
        mood < 25 -> 2
        mood < 35 -> 1
        mood >= 80 -> -1
        else -> 0
    }

    // ---------- the cast ----------

    private enum class Persona { DIEHARD, GROUP_CHAT, SEASON_TICKET, DOOMER, OPTIMIST, STATS, SUITE, OLD_TIMER }

    private class Account(val name: String, val handle: String, val persona: Persona)

    private val FIRST = listOf("Tailgate", "Section", "Big", "Old", "Sunday", "Upper Deck", "Endzone", "Parking Lot", "Fourth Quarter", "Press Box", "Two Minute", "Gameday")
    private val SECOND = listOf("Tom", "Jen", "Mike", "Sully", "Rita", "Dee", "Gus", "Barb", "Ray", "Kat", "Moose", "Lou", "Jo", "Hank", "Tess", "Duke")

    /** Each club has the same regulars, season after season. */
    private fun cast(c: Career, teamId: String): List<Account> {
        val info = c.info(teamId)
        val rng = Random(c.worldSeed xor teamId.hashCode().toLong() * 7_919L)
        val nick = info.nickname.replace(Regex("[^A-Za-z]"), "")
        val firsts = FIRST.shuffled(rng)
        val seconds = SECOND.shuffled(rng)
        return Persona.entries.mapIndexed { i, p ->
            val name = "${firsts[i]} ${seconds[i]}"
            val handle = when (p) {
                Persona.GROUP_CHAT -> "@${info.abbr.lowercase()}_groupchat_${rng.nextInt(24, 99)}"
                Persona.SEASON_TICKET -> "@${nick}Row${rng.nextInt(10, 40)}"
                Persona.STATS -> "@${info.abbr}Analytics"
                Persona.SUITE -> "@${nick}Backer"
                Persona.OLD_TIMER -> "@${seconds[i]}Since${rng.nextInt(60, 79)}"
                else -> "@" + (firsts[i].replace(" ", "") + seconds[i] + rng.nextInt(1, 99)).let { if (p == Persona.DOOMER) "${it}_sighs" else it }
            }
            Account(name, handle, p)
        }
    }

    private fun tag(c: Career, id: String) = "#" + c.info(id).nickname.replace(Regex("[^A-Za-z]"), "")

    // ---------- writing ----------

    private fun post(c: Career, teamId: String, a: Account, voice: FanVoice, text: String, tone: Int, rng: Random, heat: Int = 1) {
        val f = state(c)
        val base = 40 + c.info(teamId).prestige * 6
        val likes = (base * heat * (0.4 + rng.nextDouble() * 1.4)).roundToInt()
        f.posts.add(0, FanPost(c.season, c.week, label(c), a.name, a.handle, voice, text, likes, tone, teamId))
        f.unread++
        while (f.posts.size > MAX_POSTS) f.posts.removeAt(f.posts.lastIndex)
    }

    private fun fanPost(c: Career, a: Account, text: String, tone: Int, rng: Random, heat: Int = 1) =
        post(c, c.userTeamId, a, FanVoice.FAN, text, tone, rng, heat)

    /** Move the mood and remember why. */
    private fun move(c: Career, delta: Int, why: String) {
        if (delta == 0) return
        val f = state(c)
        // The happier they are, the harder it is to make them happier (and the same at the bottom).
        val room = if (delta > 0) (100 - f.mood) / 45.0 else f.mood / 45.0
        f.mood = (f.mood + delta * room.coerceIn(0.1, 1.0)).roundToInt().coerceIn(0, 100)
        f.drivers.add(0, FanDriver(c.season, label(c), why, delta))
        while (f.drivers.size > MAX_DRIVERS) f.drivers.removeAt(f.drivers.lastIndex)
    }

    /** When a post was written, as the feed shows it. */
    fun label(c: Career): String = when (c.phase) {
        SeasonPhase.OFFSEASON -> c.offseasonStep.label.takeIf { c.offseasonStep != OffseasonStep.NONE } ?: "Offseason"
        SeasonPhase.REVIEW -> "Season review"
        else -> News.weekLabel(c, c.week)
    }

    private fun rng(c: Career, salt: Long) = Random(c.worldSeed xor (c.season * 6_007L) xor (c.week * 389L) xor salt)

    private fun <T> List<T>.pick(rng: Random) = this[rng.nextInt(size)]

    // ---------- results ----------

    /**
     * Your game just ended. [winChance] = your chance to win before kickoff. Fans judge the result against it:
     * an upset win thrills them, a loss as a big favorite stings, and rivalry games count half again as much.
     */
    fun afterGame(c: Career, game: ScheduledGame, ctx: Media.GameContext, winChance: Double) {
        val r = rng(c, 11L)
        val opp = News.teamName(c, ctx.oppId, game)
        val oppRanked = ctx.oppRank in 1..10
        val oppText = if (oppRanked) "No. ${ctx.oppRank} $opp" else opp
        val margin = ctx.us - ctx.them
        val rivalry = game.rivalry.isNotBlank()
        val title = Postseason.isSuperBowl(game)
        val playoff = Postseason.isPlayoffGame(game)
        val tie = ctx.us == ctx.them
        val surprise = (if (ctx.won) 1.0 else if (tie) 0.5 else 0.0) - winChance
        var delta = surprise * 22.0
        if (ctx.won) delta = delta.coerceAtLeast(2.0) else if (!tie) delta = delta.coerceAtMost(-3.0)
        if (abs(margin) >= 21) delta += if (margin > 0) 3 else -4
        if (rivalry) delta *= 1.5
        if (playoff) delta += if (ctx.won) 5 else 0
        // Losing in the playoffs to a good team ends a season; it isn't a scandal.
        if (!ctx.won && playoff) delta *= 0.5
        if (title && ctx.won) delta += 25
        val pressure = Goals.level(c).pressure
        val d = (delta * (if (delta < 0) pressure else 1.0)).roundToInt()
        val what = when {
            title && ctx.won -> "Won the Super Bowl"
            tie -> "Tied $oppText"
            ctx.won && surprise >= 0.5 -> "Upset $oppText"
            ctx.won -> "Beat $oppText"
            playoff -> "Lost to $oppText in the ${if (title) "Super Bowl" else game.label}"
            surprise <= -0.5 -> "Upset by $opp"
            else -> "Lost to $oppText"
        } + (if (rivalry && !title) " (${game.rivalry})" else "")
        move(c, d, what)

        val cast = cast(c, c.userTeamId)
        val by = cast.associateBy { it.persona }
        val club = c.userTeam.club
        val tag = tag(c, c.userTeamId)
        val score = "${ctx.us}-${ctx.them}"
        val star = ctx.stats.entries.mapNotNull { (id, s) -> c.roster.firstOrNull { it.id == id }?.let { it to s } }
            .filter { (p, s) -> Media.goodGame(p.position, s) }
            .maxByOrNull { (_, s) -> s.passYds / 2 + s.rushYds + s.recYds + (s.passTd + s.rushTd + s.recTd) * 20 }
        val defStar = ctx.stats.entries.mapNotNull { (id, s) -> c.roster.firstOrNull { it.id == id }?.let { it to s } }
            .filter { (_, s) -> s.sacks >= 2 || s.defInts >= 1 }.maxByOrNull { (_, s) -> s.sacks + s.defInts * 2 }
        val coach = c.role.label
        val heat = if (rivalry || oppRanked || playoff || title) 3 else 1

        val lines = mutableListOf<Pair<Account, Pair<String, Int>>>()
        when {
            title && ctx.won -> {
                lines += by[Persona.DIEHARD]!! to ("SUPER BOWL CHAMPIONS. I'm not going to work tomorrow. I may never go to work again. $tag" to 1)
                lines += by[Persona.OLD_TIMER]!! to ("Waited a long time to see $club hold that trophy. Worth every minute." to 1)
                lines += by[Persona.SUITE]!! to ("Whatever the $coach wants, the $coach gets. Parade route is already posted." to 1)
            }
            ctx.won && surprise >= 0.5 -> {
                lines += by[Persona.DIEHARD]!! to (listOf("NOBODY gave us a chance against $oppText. NOBODY. $score $tag", "I have lost my voice and my keys. $club $score $oppText!!").pick(r) to 1)
                lines += by[Persona.STATS]!! to ("Model had us at ${(winChance * 100).roundToInt()}% before kickoff. Biggest win of the year by a mile." to 1)
                lines += by[Persona.GROUP_CHAT]!! to ("Neighbors knocked to ask if everything was ok. Everything is GREAT" to 1)
                lines += by[Persona.DOOMER]!! to ("Ok fine. I believe. For now." to 1)
            }
            ctx.won && margin >= 21 -> {
                lines += by[Persona.OPTIMIST]!! to (listOf("$score. Total domination. This team is for real. $tag", "Never in doubt. $club rolls, $score.").pick(r) to 1)
                lines += by[Persona.STATS]!! to ("$margin-point margin. ${if (oppRanked) "Against a contender, that's a statement." else "Took care of business like a good team should."}" to 1)
                lines += by[Persona.DOOMER]!! to (listOf("Great, now the hype train leaves the station and we lose to somebody bad in two weeks.", "Let's see it against a real team before we start printing shirts.").pick(r) to 0)
            }
            ctx.won && margin <= 7 -> {
                lines += by[Persona.DIEHARD]!! to (listOf("My heart can't take this every week. A win's a win. $tag", "Ugly. Stressful. Ours. $score.").pick(r) to 1)
                lines += by[Persona.DOOMER]!! to (listOf("We almost lost to $opp. Let that sink in.", "If that's how we play next week we're in trouble.").pick(r) to (if (surprise < 0.25) -1 else 0))
                lines += by[Persona.OLD_TIMER]!! to ("Good teams find a way. That was finding a way." to 1)
            }
            ctx.won -> {
                lines += by[Persona.OPTIMIST]!! to (listOf("Solid win, $score. On to the next one. $tag", "Handled $opp. Keep stacking them.").pick(r) to 1)
                lines += by[Persona.GROUP_CHAT]!! to (listOf("That building was ELECTRIC today", "Another W for the group chat").pick(r) to 1)
                lines += by[Persona.STATS]!! to ("Win as expected. ${c.userSeason.record} on the year." to 0)
            }
            tie -> {
                lines += by[Persona.DIEHARD]!! to (listOf("A tie. $score. I don't know how to feel. Nobody does.", "Four quarters, overtime and nobody won. $tag").pick(r) to 0)
                lines += by[Persona.STATS]!! to ("Half a win in the standings. That could matter in January, one way or the other." to 0)
                lines += by[Persona.OLD_TIMER]!! to ("Back in my day we had these all the time. Didn't like them then either." to 0)
            }
            !ctx.won && playoff -> {
                lines += by[Persona.DIEHARD]!! to ("Hurts. $score. But what a ride this team gave us. $tag" to 0)
                lines += by[Persona.OPTIMIST]!! to ("Proud of this group. We'll be back." to 1)
                lines += by[Persona.DOOMER]!! to ("So close. Going to think about that one all offseason." to -1)
            }
            surprise <= -0.5 -> {
                lines += by[Persona.DOOMER]!! to (listOf("Lost to $opp. LOST. TO. $opp. Unbelievable.", "I said this would happen and nobody listened. $score.").pick(r) to -1)
                lines += by[Persona.SUITE]!! to ("That is not the standard at $club. Somebody needs to answer for that one." to -1)
                lines += by[Persona.STATS]!! to ("We were ${(winChance * 100).roundToInt()}% to win that game. That one's going to sting." to -1)
                lines += by[Persona.SEASON_TICKET]!! to ((if (!Postseason.isPlayoffGame(game)) "Embarrassing. Selling my tickets for next week if anyone wants them." else "Embarrassing way to end the season.") to -1)
            }
            margin <= -21 -> {
                lines += by[Persona.DOOMER]!! to (listOf("Turned it off at halftime. $score. Not a serious football team.", "$score. I have no words. Actually I have many words, none of them printable.").pick(r) to -1)
                lines += by[Persona.SEASON_TICKET]!! to ("Blown out by $oppText. The club deserves better." to -1)
                lines += by[Persona.OPTIMIST]!! to ("Rough one. Burn the film and move on. Still a lot of season left." to 0)
            }
            else -> {
                lines += by[Persona.DIEHARD]!! to (listOf("Gut punch. $score. We had chances.", "So close. Hurts. $tag").pick(r) to -1)
                lines += by[Persona.OPTIMIST]!! to (listOf("Lost to a good team. Hold your heads up.", "No shame in that one. Fix the mistakes and go win next week.").pick(r) to 0)
                lines += by[Persona.DOOMER]!! to ("Same problems every week and nothing changes." to -1)
            }
        }
        if (star != null && ctx.won) {
            val (p, s) = star
            lines += by[Persona.GROUP_CHAT]!! to ("${p.name} is HIM. ${Media.statText(s)}. ${tag}" to 1)
        }
        if (defStar != null && ctx.won && r.nextBoolean()) {
            val (p, s) = defStar
            val what2 = listOfNotNull(if (s.sacks > 0) "${s.sacks} sack${if (s.sacks == 1) "" else "s"}" else null, if (s.defInts > 0) "${s.defInts} pick${if (s.defInts == 1) "" else "s"}" else null).joinToString(", ")
            lines += by[Persona.OLD_TIMER]!! to ("Give ${p.name} the game ball. $what2." to 1)
        }
        if (!ctx.won && !tie && c.role != com.pocketcoach.engine.model.Role.HC) {
            val unit = if (c.role == com.pocketcoach.engine.model.Role.OC) "offense" else "defense"
            val bad = if (c.role == com.pocketcoach.engine.model.Role.OC) ctx.us < 17 else ctx.them > 27
            if (bad) lines += by[Persona.SEASON_TICKET]!! to ("The $unit was the problem today. The $coach has some explaining to do." to -1)
        }
        if (state(c).mood < 30 && !ctx.won) lines += by[Persona.SUITE]!! to ("Hearing a lot of people ask if it's time for a change. Not saying I agree. Not saying I don't." to -1)
        for ((a, t) in lines.distinctBy { it.first.persona }.take(5)) fanPost(c, a, t.first, t.second, r, heat)

        // The other side's fans chime in after rivalry games and upsets.
        if (!tie && (rivalry || abs(surprise) >= 0.5 || (oppRanked && !ctx.won))) {
            val rival = cast(c, ctx.oppId).filter { it.persona != Persona.DOOMER && it.persona != Persona.STATS }.pick(r)
            val rTag = tag(c, ctx.oppId)
            val text = if (ctx.won) listOf("Tough day. Credit to $club, they wanted it more.", "Not our day. See you next year. $rTag").pick(r)
            else listOf("Thanks for coming, $club. Drive home safe. $rTag", "$score. Never in doubt. $rTag", "Was that supposed to be close? $rTag").pick(r)
            post(c, ctx.oppId, rival, FanVoice.RIVAL, text, if (ctx.won) 0 else -1, r, heat)
        }
    }

    // ---------- every week ----------

    /** After each week's games: power rankings, slow drift back toward normal, and the hot seat. */
    fun weekEnd(c: Career) {
        val f = state(c)
        val r = rng(c, 23L)
        val cast = cast(c, c.userTeamId).associateBy { it.persona }
        val club = c.userTeam.club
        val rank = c.userSeason.rank
        if (c.phase == SeasonPhase.REGULAR) {
            when {
                rank == 1 && f.lastRank != 1 -> {
                    move(c, 6, "No. 1 in the power rankings")
                    fanPost(c, cast[Persona.DIEHARD]!!, "NUMBER ONE. $club is the best team in the league and it isn't close. ${tag(c, c.userTeamId)}", 1, r, 3)
                }
                rank in 1..10 && f.lastRank > 10 -> {
                    move(c, 3, "Into the top 10")
                    fanPost(c, cast[Persona.OPTIMIST]!!, "Top 10 in the power rankings. No. $rank. Get used to it.", 1, r, 2)
                }
                rank > 25 && f.lastRank in 1..25 -> {
                    move(c, -2, "Sank to No. $rank in the power rankings")
                    fanPost(c, cast[Persona.DOOMER]!!, "No. $rank out of ${c.teams.size}. Cool. Cool cool cool.", -1, r)
                }
            }
            f.lastRank = rank
        }
        UniformDay.fanBuzz(c).let { (lift, why) -> if (lift > 0) move(c, lift, why.orEmpty()) }
        // Feelings cool off: a little of the way back toward normal each week.
        f.mood = (f.mood + ((NEUTRAL - f.mood) * 0.06).roundToInt()).coerceIn(0, 100)
        if (c.phase != SeasonPhase.REVIEW && c.phase != SeasonPhase.OFFSEASON) {
            c.hotSeat = (c.hotSeat + weeklyHotSeat(f.mood)).coerceIn(0, 100)
            f.trend.add(f.mood)
            while (f.trend.size > 24) f.trend.removeAt(0)
        }
    }

    /** Players you let walk in free agency: losing a star hurts. */
    fun lostPlayers(c: Career, players: List<Player>) {
        val star = players.maxByOrNull { it.overall } ?: return
        if (star.overall < 78) return
        val r = rng(c, 37L)
        val cast = cast(c, c.userTeamId).associateBy { it.persona }
        move(c, if (star.overall >= 85) -5 else -2, "Lost ${star.position.label} ${star.name} in free agency")
        fanPost(c, cast[Persona.DOOMER]!!, "${star.name} walks out the door and we get nothing. Hope the front office has a plan.", -1, r, 2)
        if (star.overall >= 85) fanPost(c, cast[Persona.OLD_TIMER]!!, "Seen a lot of good ones leave. ${star.lastName} hurts more than most.", -1, r, 2)
    }

    /** A big addition: a free agent who signs, or a trade for a starter. */
    fun bigAddition(c: Career, p: Player, how: String) {
        if (p.overall < 80) return
        val r = rng(c, 43L + p.id)
        val cast = cast(c, c.userTeamId).associateBy { it.persona }
        move(c, if (p.overall >= 88) 5 else 2, "$how ${p.position.label} ${p.name}")
        post(c, c.userTeamId, Account(p.name, "@" + p.firstName.lowercase().take(1) + p.lastName.replace(Regex("[^A-Za-z]"), "").lowercase(), Persona.DIEHARD),
            FanVoice.PLAYER, listOf("Let's get to work, ${c.userTeam.city}. ${tag(c, c.userTeamId)}", "New chapter. ${tag(c, c.userTeamId)}", "Can't wait to play in front of this crowd.").pick(r), 1, r, 3)
        fanPost(c, cast[Persona.SUITE]!!, "${p.name}?! That is a serious football player. Money well spent.", 1, r, 2)
    }

    /** A summer in front of the Hard Knocks cameras. */
    fun cameras(c: Career, delta: Int, why: String) = move(c, delta, why)

    /** Something you said or won on the league's biggest stage ([BigStage]). */
    fun bigStage(c: Career, delta: Int, why: String) = move(c, delta, why)

    /** Club greats back in the building for rivalry week. */
    fun legendsBack(c: Career) = move(c, 2, "The legends came back for rivalry week")

    /** The morning after the draft: the verdict on your class. */
    fun draftPosts(c: Career) {
        val r = rng(c, 47L)
        val mine = c.draft.selections.filter { it.teamId == c.userTeamId }
        val cast = cast(c, c.userTeamId).associateBy { it.persona }
        if (mine.isEmpty()) {
            fanPost(c, cast[Persona.DOOMER]!!, "Seven rounds and we never picked. Great television.", 0, r)
            return
        }
        val grade = Draft.grade(c)
        val top = Draft.prospect(c, mine.minBy { it.overall }.prospect)
        val d = when (grade.first()) { 'A' -> 5; 'B' -> 2; 'C' -> 0; else -> -3 }
        move(c, d, "Draft class graded $grade")
        if (top != null) fanPost(c, cast[if (d >= 2) Persona.OPTIMIST else Persona.DIEHARD]!!, "Buying a ${top.lastName} jersey today. Welcome to ${c.userTeam.club}, ${top.firstName}!", 1, r, 3)
        fanPost(c, cast[if (d < 0) Persona.DOOMER else Persona.STATS]!!, when { d >= 5 -> "Graded it an $grade. We robbed this draft."; d >= 2 -> "A solid $grade from the media. Ask me in three years."; d == 0 -> "A $grade. Fine. It's fine."; else -> "A $grade. We had how many months to prepare for this?" }, d.coerceIn(-1, 1), r, 2)
    }

    // ---------- the podium and the staff ----------

    /** Fans react to what you said at the podium. Their reaction follows the owner's (the hot seat effect). */
    fun onQuote(c: Career, a: PressAnswer) {
        if (a.quote.isBlank()) return
        val r = rng(c, 41L + a.quote.hashCode())
        val cast = cast(c, c.userTeamId).associateBy { it.persona }
        var d = -a.hotSeat + (if (a.pledge != null) 2 else 0) + (if (a.firesUpOpponent) 2 else 0)
        d = d.coerceIn(-5, 5)
        move(c, d, "Podium: \"${a.quote.take(60)}${if (a.quote.length > 60) "..." else ""}\"")
        val coach = c.role.label
        val text = when {
            a.firesUpOpponent -> listOf("Our $coach said WHAT?? I love it. Back it up Sunday.", "Bulletin board material and I'm here for it.").pick(r)
            a.pledge != null -> "\"${a.quote}\" Bold. We'll be holding you to that one, coach."
            d >= 2 -> listOf("\"${a.quote}\" That's my $coach.", "Love hearing that from the podium.").pick(r)
            d <= -2 -> listOf("\"${a.quote}\" Not what I want to hear from our $coach.", "Was that supposed to make us feel better?").pick(r)
            else -> "\"${a.quote}\" " + listOf("Fair enough.", "Can't argue with that.", "Coach-speak, but okay.").pick(r)
        }
        val who = if (d >= 0) cast[Persona.OPTIMIST]!! else cast[Persona.SEASON_TICKET]!!
        fanPost(c, who, text, d.coerceIn(-1, 1), r)
    }

    /** A new coordinator: judged against the one he replaces. */
    fun onHire(c: Career, coach: Coach, replacing: Coach?) {
        val r = rng(c, 53L + coach.name.hashCode())
        val cast = cast(c, c.userTeamId).associateBy { it.persona }
        val vs = coach.calling - (replacing?.calling ?: 60)
        val alum = coach.treeId != 0
        val d = (vs / 3 + if (alum) 2 else 0).coerceIn(-5, 5)
        move(c, d, "Hired ${coach.role.label} ${coach.name}")
        val text = when {
            alum -> "He knows this staff inside out. Welcome back, ${coach.name}!"
            d >= 2 -> "${coach.name} as ${coach.role.label}? That's a home run hire. ${coach.scheme.label} is going to look great here."
            d <= -2 -> "${coach.name}? That's who we hired? Okay..."
            else -> "New ${coach.role.label} ${coach.name}. Let's see what he's got."
        }
        val insider = Account("${c.userTeam.abbr} Insider", "@${c.userTeam.abbr}Insider", Persona.STATS)
        post(c, c.userTeamId, insider, FanVoice.INSIDER, "Source: ${c.userTeam.club} is hiring ${coach.name} as ${coach.role.longLabel.lowercase()}.", 0, r, 2)
        fanPost(c, cast[if (d >= 0) Persona.OPTIMIST else Persona.DOOMER]!!, text, d.coerceIn(-1, 1), r)
    }

    fun onFire(c: Career, coach: Coach) {
        val r = rng(c, 59L + coach.name.hashCode())
        val cast = cast(c, c.userTeamId).associateBy { it.persona }
        val d = if (coach.calling < 62) 2 else -1
        move(c, d, "Fired ${coach.role.label} ${coach.name}")
        fanPost(c, cast[if (d > 0) Persona.DIEHARD else Persona.SEASON_TICKET]!!,
            if (d > 0) "Finally. ${coach.name} had to go." else "Not sure firing ${coach.name} fixes anything.", d.coerceIn(-1, 1), r)
    }

    // ---------- the calendar ----------

    /** A new season: the fan base resets most of the way to normal, lifted by preseason hype. */
    fun seasonStart(c: Career) {
        val f = state(c)
        val rank = c.userSeason.rank
        f.trend.clear()
        f.lastRank = rank
        val hype = when { rank in 1..5 -> 10; rank in 6..12 -> 5; else -> 0 }
        f.mood = ((f.mood * 0.5 + NEUTRAL * 0.5) + hype).roundToInt().coerceIn(0, 100)
        f.trend.add(f.mood)
        f.drivers.removeAll { it.season < c.season - 1 }
        val r = rng(c, 3L)
        val cast = cast(c, c.userTeamId).associateBy { it.persona }
        fanPost(c, cast[Persona.OLD_TIMER]!!, if (rank in 1..12) "Preseason No. $rank. Tailgate's already planned. ${tag(c, c.userTeamId)}" else "They have us No. $rank. Good. Let them sleep on us.", 1, r)
    }

    /** End of the regular season and postseason: the fans' verdict, and a little on the hot seat either way. */
    fun seasonEnd(c: Career, finish: String) {
        val f = state(c)
        val r = rng(c, 71L)
        val cast = cast(c, c.userTeamId).associateBy { it.persona }
        val text = when {
            finish == "Super Bowl champion" -> "What a year. The banner goes up opening night."
            f.mood >= 70 -> "Hell of a season. ${c.userSeason.record}. Can't wait for next year."
            f.mood >= 45 -> "${c.userSeason.record}. Some good, some bad. Big offseason ahead."
            else -> "${c.userSeason.record}. Something has to change this offseason."
        }
        fanPost(c, cast[Persona.SEASON_TICKET]!!, text, if (f.mood >= 55) 1 else if (f.mood < 40) -1 else 0, r, 2)
        c.hotSeat = (c.hotSeat + ((NEUTRAL - f.mood) / 10).coerceIn(-3, 3)).coerceIn(0, 100)
    }

    /** You took a new job: a new fan base, curious and hopeful. */
    fun newJob(c: Career, oldTeam: String) {
        val f = c.fans
        f.posts.clear(); f.trend.clear(); f.drivers.clear()
        f.teamId = c.userTeamId
        f.mood = 62
        f.lastRank = 0
        f.unread = 0
        val r = rng(c, 97L)
        val cast = cast(c, c.userTeamId).associateBy { it.persona }
        val insider = Account("${c.userTeam.abbr} Insider", "@${c.userTeam.abbr}Insider", Persona.STATS)
        post(c, c.userTeamId, insider, FanVoice.INSIDER, "It's official: ${c.userTeam.club} has a new ${c.role.longLabel.lowercase()}, hired from ${c.info(oldTeam).club}.", 0, r, 3)
        fanPost(c, cast[Persona.OPTIMIST]!!, "Welcome to ${c.userTeam.club}, coach! New era starts now. ${tag(c, c.userTeamId)}", 1, r, 2)
        fanPost(c, cast[Persona.DOOMER]!!, "Wasn't my first choice. Prove me wrong.", 0, r)
        f.drivers.add(0, FanDriver(c.season, "Offseason", "New coach in town", 0))
    }
}
