package com.pocketcoach.engine.season

import com.pocketcoach.engine.model.Role
import kotlinx.serialization.Serializable

@Serializable
class HonorsNightState(
    /** Season [opened] counts for. */
    var season: Int = 0,
    /** Envelopes opened so far, in [HonorsNight.ORDER]. */
    var opened: Int = 0,
    /** Last season whose winners are public. */
    var done: Int = 0,
    /** Your acceptance speech has been given. */
    var speech: AcceptanceSpeech? = null,
)

/** What you say when you win a coaching award. */
@Serializable
enum class AcceptanceSpeech(val label: String, val effect: String, val quote: String) {
    PLAYERS("Thank the players", "The locker room gets closer", "I've never made a tackle in my life as a coach. This belongs to them."),
    FANS("Thank the fans", "The fans love it", "To everyone who stayed till the end when it was cold and we were down: this is yours."),
    STAFF("Thank the staff", "People around the league notice: your reputation grows", "The best thing I ever did was hire people smarter than me."),
}

/**
 * NFL Honors, the night before the Super Bowl. The votes are in when the regular season ends ([Honors.announceAwards]),
 * but the winners stay sealed until the envelopes are opened here, one at a time.
 */
object HonorsNight {
    /** The running order: the big one last. */
    val ORDER = listOf(Award.ASSISTANT, Award.COMEBACK, Award.PROTECTOR, Award.DROY, Award.OROY, Award.DPOY, Award.OPOY, Award.COACH, Award.MVP)

    /** The vote is in, but nobody outside knows who won. */
    fun sealed(c: Career, season: Int = c.season) =
        season == c.season && c.phase == SeasonPhase.POSTSEASON && c.honors.announced >= season && c.bigStage.honors.done < season

    /** This season's awards in running order. */
    fun show(c: Career): List<AwardResult> {
        val all = Honors.season(c, c.season)?.awards.orEmpty()
        return ORDER.mapNotNull { a -> all.firstOrNull { it.award == a } }
    }

    fun opened(c: Career): Int = if (!sealed(c)) show(c).size else if (c.bigStage.honors.season == c.season) c.bigStage.honors.opened.coerceIn(0, show(c).size) else 0

    /** Awards anybody may see: all of them, except the ones still in an envelope. */
    fun public(c: Career, s: SeasonHonors): List<AwardResult> {
        if (!sealed(c, s.season)) return s.awards
        val out = show(c).take(opened(c)).map { it.award }
        return s.awards.filter { it.award in out }
    }

    /** The show is on: Super Bowl week, with envelopes left. */
    fun canWatch(c: Career) = BigStage.isWeek(c) && sealed(c)

    /** Finalists in an order that gives nothing away. */
    fun finalists(a: AwardResult): List<Honoree> = a.finalists.sortedBy { it.name.substringAfter(' ') }

    /** Open the next envelope. The last one ends the show. */
    fun openNext(c: Career): AwardResult? {
        if (!canWatch(c)) return null
        val st = c.bigStage.honors
        if (st.season != c.season) { st.season = c.season; st.opened = 0; st.speech = null }
        val a = show(c).getOrNull(st.opened) ?: run { finish(c); return null }
        st.opened++
        if (st.opened >= show(c).size) finish(c)
        return a
    }

    /** The award you won yourself this season, once it has been read out. */
    fun yours(c: Career): AwardResult? = show(c).take(opened(c)).lastOrNull { it.winner.you }

    fun canSpeak(c: Career) = BigStage.isWeek(c) && yours(c) != null && c.bigStage.honors.let { it.season != c.season || it.speech == null }

    fun speak(c: Career, s: AcceptanceSpeech): Boolean {
        if (!canSpeak(c)) return false
        val won = yours(c)!!
        val st = c.bigStage.honors
        if (st.season != c.season) { st.season = c.season; st.opened = show(c).size }
        st.speech = s
        when (s) {
            AcceptanceSpeech.PLAYERS -> c.chemistry = (c.chemistry + 4).coerceAtMost(100)
            AcceptanceSpeech.FANS -> Fans.bigStage(c, 4, "Your speech at NFL Honors")
            AcceptanceSpeech.STAFF -> Reputation.nudge(c, 2)
        }
        News.yourTeam(c, "\"${s.quote}\"", "${c.userTeam.club} ${c.role.longLabel.lowercase()}, accepting the ${won.award.label}.")
        return true
    }

    /** Make every winner public (the show ended, or the Super Bowl is about to kick off). */
    fun finish(c: Career) {
        if (!sealed(c)) return
        val awards = show(c)
        c.bigStage.honors.done = c.season
        c.bigStage.honors.opened = awards.size
        c.bigStage.honors.season.let { if (it != c.season) { c.bigStage.honors.season = c.season; c.bigStage.honors.speech = null } }
        // The new Hall of Fame class is introduced on the same night.
        Honors.electHallClass(c)
        val ours = awards.filter { it.winner.teamId == c.userTeamId && it.award != Award.MVP }
        if (ours.isNotEmpty()) c.news.add(0, "NFL Honors: " + ours.joinToString("; ") { "${it.winner.name} ${if (it.winner.you) "win" else "wins"} the ${it.award.label}" } + ".")
        awards.firstOrNull { it.award == Award.MVP }?.winner?.let { m ->
            c.news.add(0, "${Award.MVP.label}: ${m.name} (${m.pos}, ${c.info(m.teamId).club}) wins the league's top award.")
        }
        News.trimFeed(c)
    }

    /** What the league says when the votes are in: who is invited, not who won. */
    fun announceFinalists(c: Career) {
        val mvp = show(c).firstOrNull { it.award == Award.MVP } ?: return
        c.news.add(0, "${Award.MVP.short} finalists: ${finalists(mvp).joinToString(", ") { "${it.name} (${c.info(it.teamId).abbr})" }}. The winner is named at NFL Honors, the night before the Super Bowl.")
        val mine = show(c).filter { a -> a.award != Award.MVP && a.finalists.any { it.teamId == c.userTeamId } }
        if (mine.isNotEmpty()) c.news.add(0, "${plural(mine.size, "award")} at NFL Honors ${if (mine.size == 1) "has" else "have"} a finalist from your club: ${mine.joinToString(", ") { it.award.short }}.")
    }

    /** You're up for something yourself. */
    fun youAreFinalist(c: Career) = show(c).any { a -> a.finalists.any { it.you } }

    fun roleName(h: Honoree): String = Role.entries.firstOrNull { it.label == h.pos }?.longLabel ?: h.pos
}
