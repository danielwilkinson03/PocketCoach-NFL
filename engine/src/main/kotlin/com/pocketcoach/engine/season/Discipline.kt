package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Role
import kotlinx.serialization.Serializable
import kotlin.math.sqrt
import kotlin.random.Random

/** What kind of trouble a [DisciplineCase] is. */
@Serializable
enum class CaseKind(val label: String) {
    TEAM_RULE("Team rules"),
    ARREST("Legal trouble"),
}

/** One answer to a discipline case. */
@Serializable
class DisciplineChoice(
    val label: String,
    val effect: String,
    /** Games he sits; [Discipline.INDEFINITE] = until the legal case is settled. */
    val games: Int = 0,
    val dismiss: Boolean = false,
    /** Team chemistry change. */
    val chemistry: Int = 0,
    /** -1 upsets him, +1 makes him happy, 0 no change. */
    val morale: Int = 0,
    /** Hot seat change (fans, the GM and the media watching how you handle it). */
    val heat: Int = 0,
)

/** A decision waiting on the head coach (you, or the computer head coach when you're a coordinator). */
@Serializable
class DisciplineCase(
    val kind: CaseKind,
    val playerId: Int,
    val title: String,
    val body: String,
    val choices: List<DisciplineChoice>,
    /** Felony charge (legal cases): slower to settle, less likely dropped. */
    val serious: Boolean = false,
)

/** A line in the season's discipline log. */
@Serializable
class DisciplineEntry(val season: Int, val week: Int, val text: String, val playerId: Int = 0)

/** A legal case waiting to be settled. */
@Serializable
class LegalCase(val playerId: Int, var weeksLeft: Int, val serious: Boolean)

/** Discipline for your team. */
@Serializable
class DisciplineState(
    var case: DisciplineCase? = null,
    val log: MutableList<DisciplineEntry> = mutableListOf(),
    /** Team-rule strikes this season, by player id (repeat offenders get harsher choices). */
    val strikes: MutableMap<Int, Int> = mutableMapOf(),
    val legal: MutableList<LegalCase> = mutableListOf(),
)

/**
 * Discipline and suspensions. Realistic frequencies for one club: a couple of team-rule problems a season, an arrest
 * every few seasons, a performance-enhancing drug suspension every few seasons, a fine or a one-game ban for a fight
 * or a dirty hit now and then, and a gambling case very rarely.
 *
 * Real rules used: the league (not the club) hands out bans under its personal conduct policy (six games is the
 * starting point for violent conduct) and its drug policy (two games for a masking agent, six for a first positive
 * test, eight games for a stimulant or steroid offense with an aggravating factor); betting on other sports at work
 * costs two games, and betting on league games costs at least a year. A club can suspend a player for conduct
 * detrimental to the team, for four games at most. Suspended players are not paid and don't dress on game day.
 */
object Discipline {
    const val INDEFINITE = 99

    /** The longest ban a club itself can hand out for conduct detrimental to the team. */
    const val CLUB_MAX_GAMES = 4

    fun state(c: Career): DisciplineState = c.discipline

    // ---------- hidden traits (stable for a player, from the world seed) ----------

    private fun hash(c: Career, p: Player, salt: Long): Random = Random(c.worldSeed * 31 + p.id * 7_919L + salt)

    /** 1..99: how reliably he follows team rules (higher = fewer problems). Hidden. */
    fun character(c: Career, p: Player): Int {
        val r = hash(c, p, 17)
        return (62 + gauss(r) * 18).toInt().coerceIn(5, 99)
    }

    fun unavailable(c: Career): List<Player> = c.roster.filter { it.suspended }

    private fun log(c: Career, text: String, playerId: Int = 0) {
        val st = state(c)
        st.log.add(0, DisciplineEntry(c.season, c.week, text, playerId))
        // This season and last only, at most 30 lines: the log stays small in the save file.
        st.log.removeAll { it.season < c.season - 1 }
        while (st.log.size > 30) st.log.removeAt(st.log.lastIndex)
    }

    private fun setPlayer(c: Career, id: Int, f: (Player) -> Player) {
        c.roster = c.roster.map { if (it.id == id) f(it) else it }.toMutableList()
    }

    // ---------- weekly ----------

    /** Between weeks of the season: team rules, legal trouble, drug tests and rare gambling cases. */
    fun weekly(c: Career) {
        val st = state(c)
        val rng = Random(c.worldSeed + c.season * 4_441L + c.week * 37L)
        settleLegal(c)
        // One new case at a time; the staff (or the head coach) answers any you leave before kickoff.
        if (st.case == null) {
            val roll = rng.nextDouble()
            st.case = when {
                roll < ARREST_CHANCE -> arrestCase(c, rng)
                roll < ARREST_CHANCE + TEAM_RULE_CHANCE -> teamRuleCase(c, rng)
                else -> null
            }
            if (st.case != null && c.role != Role.HC) headCoachDecides(c)
        }
        if (rng.nextDouble() < DRUG_CHANCE) drugCase(c, rng)
        if (rng.nextDouble() < BETTING_CHANCE) bettingCase(c, rng)
    }

    /** After your game: a fight or a dirty hit can cost a player a league suspension. */
    fun afterGame(c: Career, starters: Set<Int>) {
        val rng = Random(c.worldSeed + c.season * 6_007L + c.week * 53L)
        if (rng.nextDouble() >= FIGHT_CHANCE) return
        val p = c.roster.filter { it.id in starters }.minByOrNull { character(c, it) + rng.nextInt(40) } ?: return
        setPlayer(c, p.id) { it.copy(suspendedGames = it.suspendedGames + 1) }
        val what = if (rng.nextBoolean()) "throwing punches after the whistle" else "repeated illegal hits to the head"
        val text = "The league suspended ${p.name} (${p.position.label}) one game without pay for $what."
        log(c, text, p.id)
        c.news.add(0, text)
        News.yourTeam(c, "${p.lastName} suspended one game", text)
    }

    /** At the end of each week your team played: suspended players have served one more game. */
    fun gamePlayed(c: Career) {
        val back = mutableListOf<Player>()
        c.roster = c.roster.map { p ->
            if (p.suspendedGames in 1 until INDEFINITE) {
                val left = p.suspendedGames - 1
                if (left == 0) back += p
                p.copy(suspendedGames = left)
            } else p
        }.toMutableList()
        for (p in back) log(c, "${p.name} has served his suspension and is back with the team.", p.id)
    }

    // ---------- cases ----------

    private fun pickRisky(c: Career, rng: Random): Player? {
        val pool = c.roster.filter { it.available }
        if (pool.isEmpty()) return null
        // Weighted toward players with poor habits; young ones a little more.
        val weights = pool.map { p ->
            val risk = (100 - character(c, p)).toDouble()
            risk * risk * (if (p.age <= 25) 1.3 else 1.0)
        }
        var x = rng.nextDouble() * weights.sum()
        for ((i, w) in weights.withIndex()) { x -= w; if (x <= 0) return pool[i] }
        return pool.last()
    }

    private fun teamRuleCase(c: Career, rng: Random): DisciplineCase? {
        val p = pickRisky(c, rng) ?: return null
        val strikes = state(c).strikes[p.id] ?: 0
        val what = listOf(
            "missed curfew on the road trip", "skipped a team meeting", "was late to practice twice this week",
            "missed a morning workout", "skipped his rehab appointments", "got into a shoving match with a teammate in practice",
            "missed the team flight", "broke the team's social media rule",
        ).random(rng)
        val star = isStarter(c, p)
        val prior = if (strikes == 0) "It's his first problem." else "It's his ${ordinal(strikes + 1)} problem this season."
        val choices = mutableListOf(
            DisciplineChoice(
                "Handle it in-house", "A fine and a talk. He plays Sunday." + if (strikes > 0) " Teammates notice he got another pass." else "",
                chemistry = if (strikes > 0) -3 else 0,
            ),
            DisciplineChoice("Suspend him one game", "He sits the next game. The team sees the rules apply to everyone.", games = 1, chemistry = if (star) 3 else 2, morale = -1),
        )
        if (strikes >= 1) choices += DisciplineChoice("Suspend him two games", "A stronger message for a repeat offender.", games = 2, chemistry = 3, morale = -1)
        if (strikes >= 2) choices += DisciplineChoice("Release him", "He's gone, and his guaranteed money is void. The locker room knows where the line is.", dismiss = true, chemistry = 2, heat = -1)
        return DisciplineCase(
            CaseKind.TEAM_RULE, p.id,
            "${p.name} broke team rules",
            "The ${p.age}-year-old ${p.position.label} (${p.overall} overall${if (star) ", a starter" else ""}) $what. $prior",
            choices,
        )
    }

    private fun arrestCase(c: Career, rng: Random): DisciplineCase? {
        val p = pickRisky(c, rng) ?: return null
        val serious = rng.nextDouble() < 0.3
        val charge = if (serious) listOf("a felony assault charge", "a felony theft charge", "a felony charge after a fight downtown").random(rng)
        else listOf("a misdemeanor after a bar fight", "a misdemeanor for disorderly conduct", "reckless driving", "driving under the influence", "driving with a suspended license").random(rng)
        val choices = mutableListOf(
            DisciplineChoice(
                "Make him inactive", "He sits out while the league and the courts look into it (a few weeks). The usual move.",
                games = INDEFINITE, chemistry = 1, morale = -1,
            ),
        )
        if (!serious) choices += DisciplineChoice("Suspend him one game", "A quick, firm answer. Most fans accept it.", games = 1, chemistry = 1, morale = -1)
        choices += DisciplineChoice("Release him", "He's gone, and his guaranteed money is void. The owner appreciates it.", dismiss = true, chemistry = if (serious) 2 else -1, heat = -2)
        choices += DisciplineChoice(
            "Let him play while it plays out", "He plays Sunday. Expect criticism from the media and the general manager.",
            chemistry = -1, morale = 1, heat = if (serious) 10 else 4,
        )
        return DisciplineCase(
            CaseKind.ARREST, p.id,
            "${p.name} arrested",
            "The ${p.age}-year-old ${p.position.label} (${p.overall} overall) was arrested and faces $charge.",
            choices, serious = serious,
        )
    }

    /** A failed drug test: the league suspends him under its performance-enhancing substances policy. */
    private fun drugCase(c: Career, rng: Random) {
        val p = c.roster.filter { it.available }.randomOrNull(rng) ?: return
        val (games, why) = listOf(6 to "a first positive test", 6 to "a first positive test", 2 to "a banned masking agent", 8 to "trying to beat a drug test").random(rng)
        ban(c, p, games, "The league suspended ${p.name} (${p.position.label}) ${plural(games, "game")} without pay for $why under its performance-enhancing drug policy.", "${p.lastName} suspended ${plural(games, "game")}")
    }

    private fun bettingCase(c: Career, rng: Random) {
        val p = c.roster.filter { it.available }.randomOrNull(rng) ?: return
        // Betting on other sports inside the building: two games. Betting on league games: at least a full year.
        val leagueGames = rng.nextInt(100) < 25
        val games = if (leagueGames) 17 else 2
        val text = if (leagueGames) "The league suspended ${p.name} (${p.position.label}) for a full season (17 games) for betting on league games."
        else "The league suspended ${p.name} (${p.position.label}) two games for betting on another sport from the team facility."
        ban(c, p, games, text, "${p.lastName} suspended for gambling")
    }

    private fun ban(c: Career, p: Player, games: Int, text: String, headline: String) {
        setPlayer(c, p.id) { it.copy(suspendedGames = it.suspendedGames + games) }
        log(c, text, p.id)
        c.news.add(0, text)
        News.yourTeam(c, headline, text, big = p.overall >= 78)
        WeekPlanner.bestLineupIfStarterHurt(c)
    }

    private fun isStarter(c: Career, p: Player): Boolean =
        WeekPlanner.ordered(c, p.position).filter { it.available }.take(RosterGen.startersAt(p.position)).any { it.id == p.id }

    /** As OC or DC, the computer head coach handles discipline the way most real coaches do. */
    private fun headCoachDecides(c: Career) {
        val case = state(c).case ?: return
        val idx = when (case.kind) {
            CaseKind.TEAM_RULE -> when (state(c).strikes[case.playerId] ?: 0) { 0 -> 0; 1 -> 1; else -> case.choices.indexOfFirst { it.dismiss } }
            CaseKind.ARREST -> if (case.serious) 0 else 1
        }
        answer(c, idx.coerceAtLeast(0), byHeadCoach = true)
    }

    /** What your staff do with a case you didn't answer by kickoff. */
    fun staffDecides(c: Career) {
        val case = state(c).case ?: return
        val idx = when (case.kind) {
            CaseKind.TEAM_RULE -> if ((state(c).strikes[case.playerId] ?: 0) == 0) 0 else 1
            CaseKind.ARREST -> 0
        }
        answer(c, idx, byHeadCoach = c.role != Role.HC)
    }

    /** Answer the current case. */
    fun answer(c: Career, choiceIndex: Int, byHeadCoach: Boolean = false) {
        val st = state(c)
        val case = st.case ?: return
        val ch = case.choices.getOrNull(choiceIndex) ?: return
        st.case = null
        val p = c.roster.firstOrNull { it.id == case.playerId } ?: return
        val who = if (byHeadCoach) "Head coach" else "You"
        if (case.kind == CaseKind.TEAM_RULE) st.strikes[p.id] = (st.strikes[p.id] ?: 0) + 1
        c.chemistry = (c.chemistry + ch.chemistry).coerceIn(0, 100)
        c.hotSeat = (c.hotSeat + ch.heat).coerceIn(0, 100)
        when {
            ch.dismiss -> {
                FrontOffice.releaseForConduct(c, p.id)
                val text = "$who released ${p.name} (${p.position.label}) for his conduct."
                log(c, text, p.id)
                c.news.add(0, text)
                News.yourTeam(c, "${p.lastName} released", text, big = p.overall >= 75)
            }
            else -> {
                setPlayer(c, p.id) {
                    it.copy(
                        suspendedGames = if (ch.games >= INDEFINITE) INDEFINITE else it.suspendedGames + ch.games,
                        morale = when { ch.morale < 0 -> Morale.UPSET; ch.morale > 0 -> Morale.HAPPY; else -> it.morale },
                    )
                }
                if (case.kind == CaseKind.ARREST) st.legal += LegalCase(p.id, if (case.serious) 4 else 2, case.serious)
                val text = "${case.title}. $who: ${ch.label.replaceFirstChar { it.lowercase() }}."
                log(c, text, p.id)
                c.news.add(0, text)
                if (case.kind == CaseKind.ARREST || ch.games > 0) News.yourTeam(c, case.title, "${case.body} $who chose to ${ch.label.replaceFirstChar { it.lowercase() }}.", big = case.kind == CaseKind.ARREST && p.overall >= 75)
            }
        }
        c.prep.lockerSet = true
        WeekPlanner.bestLineupIfStarterHurt(c)
        SeasonEngine.refreshUserRatings(c)
    }

    /** Legal cases settle after a few weeks: charges dropped (he's reinstated) or not (a league suspension, or his release for a felony). */
    private fun settleLegal(c: Career) {
        val st = state(c)
        val rng = Random(c.worldSeed + c.season * 811L + c.week * 3L)
        for (lc in st.legal.toList()) {
            lc.weeksLeft--
            if (lc.weeksLeft > 0) continue
            st.legal.remove(lc)
            val p = c.roster.firstOrNull { it.id == lc.playerId } ?: continue
            val dropped = rng.nextDouble() < if (lc.serious) 0.45 else 0.65
            val indefinite = p.suspendedGames >= INDEFINITE
            when {
                dropped -> {
                    if (indefinite) setPlayer(c, p.id) { it.copy(suspendedGames = 0) }
                    log(c, "Charges against ${p.name} were dropped.${if (indefinite) " He's reinstated." else ""}", p.id)
                }
                lc.serious -> {
                    FrontOffice.releaseForConduct(c, p.id)
                    val text = "${p.name} pleaded guilty to a felony and was released."
                    log(c, text, p.id)
                    c.news.add(0, text)
                }
                else -> {
                    val games = if (indefinite) 2 else 3
                    setPlayer(c, p.id) { it.copy(suspendedGames = games) }
                    val text = "${p.name} took a plea deal, and the league suspended him ${plural(games, "game")} under its personal conduct policy."
                    log(c, text, p.id)
                    c.news.add(0, text)
                    WeekPlanner.bestLineupIfStarterHurt(c)
                }
            }
        }
    }

    /** A new season: clean slate for team rules, and open-ended suspensions from last season's cases become a set number of games. */
    fun seasonStart(c: Career) {
        val st = state(c)
        st.strikes.clear()
        st.legal.clear()
        st.case = null
        c.roster = c.roster.map { if (it.suspendedGames >= INDEFINITE) it.copy(suspendedGames = 2) else it }.toMutableList()
        if (c.history.isEmpty()) return
        c.depth = com.pocketcoach.engine.sim.TeamFactory.bestDepth(c.roster).mapValues { it.value.toMutableList() }.toMutableMap()
        // Preseason scrimmage battle winners keep the job they won.
        CampGame.honorBattles(c, c.depth)
    }

    // ---------- tuning (per week, team-wide) ----------

    /** About 2 team-rule problems a season. */
    const val TEAM_RULE_CHANCE = 0.12
    /** About one arrest every three seasons. */
    const val ARREST_CHANCE = 0.02
    /** About one failed drug test every three seasons. */
    const val DRUG_CHANCE = 0.02
    /** Very rare: about once in 15 seasons. */
    const val BETTING_CHANCE = 0.004
    /** A suspension for a fight or a dirty hit after about 1 game in 80. */
    const val FIGHT_CHANCE = 0.012

    private fun ordinal(n: Int) = when (n) { 2 -> "second"; 3 -> "third"; 4 -> "fourth"; else -> "${n}th" }

    private fun gauss(rng: Random): Double {
        var u = 0.0
        while (u == 0.0) u = rng.nextDouble()
        val v = rng.nextDouble()
        return sqrt(-2.0 * kotlin.math.ln(u)) * kotlin.math.cos(2 * Math.PI * v)
    }
}
