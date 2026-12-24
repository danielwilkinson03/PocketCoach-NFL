package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.DataPackLoader
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random

@Serializable
class SuperBowlSite(val season: Int = 0, val venue: String, val city: String)

@Serializable
class SuperBowlSites(val sites: List<SuperBowlSite> = emptyList(), val rotation: List<SuperBowlSite> = emptyList())

/**
 * The NFL playoffs: seven clubs from each conference (four division winners, three wild cards), a bye for the No. 1
 * seed, the bracket re-seeded after every round so the best seed always hosts the worst one left, and the Super Bowl
 * at a neutral site.
 */
object Postseason {
    const val WILD_CARD = "Wild Card"
    const val DIVISIONAL = "Divisional Round"
    const val CONFERENCE = "Championship"
    const val SUPER_BOWL = "Super Bowl"
    /** Clubs per conference that make it. */
    const val FIELD = 7
    val CONFERENCES = listOf("AFC", "NFC")

    private val sites by lazy {
        DataPackLoader.text("super_bowls.json")?.let { Json { ignoreUnknownKeys = true }.decodeFromString(SuperBowlSites.serializer(), it) } ?: SuperBowlSites()
    }

    fun isSuperBowl(g: ScheduledGame) = g.label.startsWith(SUPER_BOWL)
    fun isConferenceTitleGame(g: ScheduledGame) = g.label == "AFC $CONFERENCE" || g.label == "NFC $CONFERENCE"

    /** A playoff game, any round. */
    fun isPlayoffGame(g: ScheduledGame) = g.label == WILD_CARD || g.label == DIVISIONAL || isConferenceTitleGame(g) || isSuperBowl(g)

    /** "Super Bowl LXI" for the game that ends the 2026 season. */
    fun superBowlName(season: Int) = "$SUPER_BOWL ${roman(season - 1965)}"

    private fun roman(n: Int): String {
        var left = n
        val out = StringBuilder()
        for ((v, s) in listOf(100 to "C", 90 to "XC", 50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")) while (left >= v) { out.append(s); left -= v }
        return out.toString()
    }

    fun superBowlSite(season: Int): SuperBowlSite = sites.sites.firstOrNull { it.season == season }
        ?: sites.rotation.takeIf { it.isNotEmpty() }?.let { it[Math.floorMod(season, it.size)] } ?: SuperBowlSite(season, "Neutral site", "")

    /** A club's seed in its conference, 1..7, or 0 when it isn't in. */
    fun seed(c: Career, id: String): Int = c.playoffSeeds.indexOf(id).let { if (it < 0) 0 else it % FIELD + 1 }

    /** A conference's playoff order as the standings are today: seeds 1..7, then the clubs chasing them. */
    fun picture(c: Career, conference: String): List<TeamSeason> = TieBreakers.conference(c, conference).table

    /**
     * How far a club got: 0 = missed the playoffs, 1 = lost in the wild-card round, 2 = divisional round, 3 = conference
     * championship, 4 = lost the Super Bowl, 5 = won it.
     */
    fun roundReached(c: Career, id: String): Int {
        if (seed(c, id) == 0) return 0
        if (c.champion == id) return 5
        val games = c.schedule.filter { it.involves(id) && isPlayoffGame(it) }
        return when {
            games.any(::isSuperBowl) -> 4
            games.any(::isConferenceTitleGame) -> 3
            games.any { it.label == DIVISIONAL } || seed(c, id) == 1 -> 2
            else -> 1
        }
    }

    fun roundName(reached: Int): String = when (reached) {
        0 -> "Missed the playoffs"; 1 -> "Lost in the wild-card round"; 2 -> "Lost in the divisional round"
        3 -> "Lost the conference championship"; 4 -> "Lost the Super Bowl"; else -> "Super Bowl champion"
    }

    /** The regular season is over: crown the division winners, seed both brackets and set the wild-card games. */
    fun begin(c: Career) {
        for (d in c.divisions) SeasonEngine.standings(c, d).firstOrNull()?.divChampion = true
        c.playoffSeeds.clear()
        for (conf in CONFERENCES) {
            val s = TieBreakers.conference(c, conf)
            c.playoffSeeds += s.table.take(FIELD).map { it.id }
            // In your conference, say when a tiebreaker decided the last spot or a division.
            if (conf == c.userTeam.conference) {
                val last = s.table[FIELD - 1].id
                val out = s.table[FIELD].id
                TieBreakers.explain(c, s, last, out)?.let { c.news.add(0, "Last spot in the $conf: $it") }
            }
        }
        scheduleRound(c, c.firstPostseasonWeek, WILD_CARD, CONFERENCES.associateWith { conf -> conferenceSeeds(c, conf).drop(1) })
        val us = c.userTeamId
        val seed = seed(c, us)
        c.news.add(0, when {
            seed == 1 -> "${c.userTeam.club} is the No. 1 seed in the ${c.userTeam.conference}: a first-round bye and home field until the Super Bowl!"
            c.userSeason.divChampion -> "${c.userTeam.club} won the ${c.userTeam.division} and is the No. $seed seed in the ${c.userTeam.conference}."
            seed > 0 -> "${c.userTeam.club} is in as a wild card: the No. $seed seed in the ${c.userTeam.conference}."
            else -> "${c.userTeam.club} missed the playoffs."
        })
    }

    private fun conferenceSeeds(c: Career, conf: String): List<String> = c.playoffSeeds.filter { c.info(it).conference == conf }

    /** Best seed left hosts the worst seed left, and so on in. */
    private fun scheduleRound(c: Career, week: Int, label: String, teams: Map<String, List<String>>) {
        for ((conf, ids) in teams) {
            val left = ids.sortedBy { seed(c, it) }.toMutableList()
            while (left.size >= 2) {
                val home = left.removeAt(0)
                val away = left.removeAt(left.lastIndex)
                val info = c.info(home)
                c.schedule += ScheduledGame(week, home, away, division = false, label = if (label == CONFERENCE) "$conf $CONFERENCE" else label,
                    venue = info.stadium, city = info.city, date = dateFor(c, week, label), time = if (label == CONFERENCE && conf == "AFC") "15:00" else if (label == CONFERENCE) "18:30" else listOf("16:30", "20:15", "13:00")[left.size % 3],
                    rivalry = Expansion.rivalryName(c, home, away))
            }
        }
    }

    private fun dateFor(c: Career, week: Int, label: String): String {
        val opening = Schedule.openingSunday(c.season)
        // There's an extra week off before the Super Bowl.
        return opening.plusWeeks((week - 1L) + if (label.startsWith(SUPER_BOWL)) 1 else 0).toString()
    }

    /** After each playoff week, set up the next round, or crown the champion. Called with the week already moved on. */
    fun advance(c: Career) {
        val last = c.schedule.filter { it.week == c.week - 1 && isPlayoffGame(it) }
        val title = last.firstOrNull(::isSuperBowl)
        if (title != null || last.isEmpty()) {
            BigStage.beforeKickoff(c)
            title?.winnerId()?.let {
                c.champion = it
                c.news.add(0, "${c.info(it).fullName} win ${title.label}!")
                Honors.superBowlMvp(c, title)
            }
            c.phase = SeasonPhase.REVIEW
            return
        }
        val winners = last.mapNotNull { it.winnerId() }.groupBy { c.info(it).conference }
        when (last.first().label) {
            WILD_CARD -> scheduleRound(c, c.week, DIVISIONAL, CONFERENCES.associateWith { listOf(conferenceSeeds(c, it).first()) + winners[it].orEmpty() })
            DIVISIONAL -> scheduleRound(c, c.week, CONFERENCE, CONFERENCES.associateWith { winners[it].orEmpty() })
            else -> {
                val site = superBowlSite(c.season)
                val name = superBowlName(c.season)
                // The conferences take turns as the home team: the AFC in even-numbered games.
                val home = if ((c.season - 1965) % 2 == 0) "AFC" else "NFC"
                val h = winners.getValue(home).first()
                val a = winners.getValue(if (home == "AFC") "NFC" else "AFC").first()
                c.schedule += ScheduledGame(c.week, h, a, division = false, label = name, neutral = true, venue = site.venue, city = site.city, date = dateFor(c, c.week, name), time = "18:30")
                SuperBowlWeek.arrive(c)
            }
        }
    }

    /**
     * You're out, never in, or on the bye: play the weeks without you, up to your next game or Super Bowl week, which
     * everybody gets (NFL Honors, maybe the Pro Bowl Games). [through] plays the Super Bowl too.
     */
    fun simWithoutYou(c: Career, through: Boolean = false) {
        var guard = 0
        while ((through || !BigStage.isWeek(c)) && c.phase == SeasonPhase.POSTSEASON && c.userGameThisWeek() == null && guard++ < 10) {
            val rng = Random(c.worldSeed + c.week * 7L + c.season)
            for (g in c.schedule.filter { it.week == c.week && !it.played }) {
                SeasonEngine.simOther(c, g, rng)
                SeasonEngine.applyResult(c, g)
            }
            News.weekResults(c)
            // A bye is a week off: the hurt get healthier.
            if (seed(c, c.userTeamId) == 1 && roundReached(c, c.userTeamId) == 2) WeekPlanner.recoverAndHeal(c, emptySet(), true)
            c.week++
            advance(c)
        }
        SeasonEngine.updateRankings(c)
    }
}
