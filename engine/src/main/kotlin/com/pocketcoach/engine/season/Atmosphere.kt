package com.pocketcoach.engine.season

import com.pocketcoach.engine.model.Role
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/**
 * What the season has already announced about big games (save version 13+). Each pick is written down the first
 * time it is needed and never moves after that, so the week hub, the game and the news always agree.
 */
@Serializable
class AtmosphereState(
    /** Season these picks belong to; a new season starts over. */
    var season: Int = 0,
    /** Each club's color-out game this season: team id to week. */
    val colorOut: MutableMap<String, Int> = mutableMapOf(),
    /** Each club's legendsDay game this season: team id to week. */
    val legendsDay: MutableMap<String, Int> = mutableMapOf(),
    /** Where the Sunday Countdown show goes live each week: week to "homeId@awayId". */
    val showSites: MutableMap<Int, String> = mutableMapOf(),
    /** True once the head coach moved this season's color-out (it can only be moved once). */
    var userMovedColorOut: Boolean = false,
)

/** Everything that makes one game a big occasion. */
data class BigGame(
    /** Sunday Countdown broadcasts live from this stadium before the game. */
    val showOnSite: Boolean = false,
    /** A night game with the whole league watching. */
    val primeTime: Boolean = false,
    val legendsDay: Boolean = false,
    /** "Blackout", "Whiteout", "Orange-out"... blank when the home crowd isn't wearing one color. */
    val colorOut: String = "",
) {
    val any get() = showOnSite || primeTime || legendsDay || colorOut.isNotBlank()

    /** Short labels for chips: "Countdown on site", "Blackout", "Legends day". */
    fun labels(): List<String> = buildList {
        if (showOnSite) add("Countdown on site")
        if (primeTime) add("Prime time")
        if (colorOut.isNotBlank()) add(colorOut)
        if (legendsDay) add("Legends day")
    }
}

/**
 * Big-game atmosphere: the national pregame show visiting the week's biggest game, prime-time kickoffs, blackouts and
 * other color-outs, and legends day. They make the home crowd louder (see [GameDay.crowd]), and a few results carry
 * small rewards (a legends day donation, a win with the whole league watching).
 */
object Atmosphere {
    /** Crowd points (0..100 scale) each event adds to the home crowd's starting energy. */
    const val SHOW_CROWD = 6
    const val COLOR_OUT_CROWD = 6
    const val LEGENDS_CROWD = 4

    private fun state(c: Career): AtmosphereState {
        val s = c.atmosphere
        if (s.season != c.season) {
            s.season = c.season
            s.colorOut.clear(); s.legendsDay.clear(); s.showSites.clear()
            s.userMovedColorOut = false
        }
        return s
    }

    private fun key(g: ScheduledGame) = "${g.homeId}@${g.awayId}"

    private fun regularHomeGames(c: Career, teamId: String) =
        c.schedule.filter { it.homeId == teamId && !it.neutral && it.week <= c.regularWeeks && it.awayId != teamId }.sortedBy { it.week }

    // ---------- the pregame show ----------

    /** How big a game looks to a national TV show (no bonus for being the user's game). */
    private fun showInterest(c: Career, g: ScheduledGame): Int {
        fun rs(id: String) = c.ts(id)?.rank?.let { if (it > 0) 33 - it else 0 } ?: 0
        val hr = c.ts(g.homeId)?.rank ?: 0
        val ar = c.ts(g.awayId)?.rank ?: 0
        val both = if (hr in 1..10 && ar in 1..10) 20 else 0
        val brand = (c.info(g.homeId).brand + c.info(g.awayId).brand) / 20
        return rs(g.homeId) + rs(g.awayId) + both + brand + (if (g.rivalry.isNotBlank()) 12 else 0) + (if (g.label.isNotBlank()) 15 else 0)
    }

    /**
     * The game Sunday Countdown broadcasts from this week, picked once (from the power rankings when the week
     * begins) and then fixed. Null when there are no games left this week.
     */
    fun showGame(c: Career, week: Int = c.week): ScheduledGame? {
        val s = state(c)
        s.showSites[week]?.let { k -> c.schedule.firstOrNull { it.week == week && key(it) == k }?.let { return it } }
        if (week != c.week) return null // only the current week can be picked; future weeks aren't announced yet
        val pick = c.schedule.filter { it.week == week && !it.played }
            .maxWithOrNull(compareBy<ScheduledGame> { showInterest(c, it) }.thenBy { key(it) }) ?: return null
        s.showSites[week] = key(pick)
        return pick
    }

    // ---------- color-outs ----------

    /** What the home crowd wears for its color-out, from the club's two colors. */
    fun colorOutName(c: Career, teamId: String): String {
        val info = c.info(teamId)
        val p = rgb(info.primaryColor); val s = rgb(info.secondaryColor)
        if (p == null) return "Blackout"
        val sec = s?.let { luma(it) } ?: 0.5
        return when {
            s != null && sec < 0.2 -> "Blackout"
            luma(p) < 0.16 -> when {
                s == null -> "Blackout"
                sec > 0.85 -> "Whiteout"
                colorWord(s) !in setOf("White", "Black", "Gray") -> "${colorWord(s)}-out"
                else -> "Blackout"
            }
            else -> "${colorWord(p)}-out"
        }
    }

    /** The home game a club's fans black out (or white out) this season. */
    fun colorOutWeek(c: Career, teamId: String): Int? {
        val s = state(c)
        s.colorOut[teamId]?.let { return it }
        val games = regularHomeGames(c, teamId).filter { !it.played }
        // Before the season (or early on) the club circles its biggest home game: a rival, a big-name visitor.
        val pick = games.maxWithOrNull(compareBy<ScheduledGame> {
            (if (it.rivalry.isNotBlank()) 30 else 0) + c.info(it.awayId).brand / 3 + (c.ts(it.awayId)?.rank?.let { r -> if (r > 0) 33 - r else 0 } ?: 0) +
                (if (it.division) 5 else 0)
        }.thenBy { -it.week }) ?: return null
        s.colorOut[teamId] = pick.week
        return pick.week
    }

    /** Why the head coach can't move the color-out to [g] right now, or null if he can. */
    fun canMoveColorOut(c: Career, g: ScheduledGame): String? = when {
        c.role != Role.HC -> "Only the head coach can ask for it"
        g.homeId != c.userTeamId || g.neutral || g.week > c.regularWeeks -> "Only for a home game"
        g.played -> "Already played"
        colorOutWeek(c, c.userTeamId) == g.week -> "Already this game"
        colorOutWeek(c, c.userTeamId)?.let { w -> c.schedule.any { it.week == w && it.homeId == c.userTeamId && it.played } } == true -> "This season's ${colorOutName(c, c.userTeamId).lowercase()} already happened"
        state(c).userMovedColorOut -> "Already moved once this season"
        else -> null
    }

    /** Move your club's color-out to this home game (head coach, once a season). */
    fun moveColorOut(c: Career, g: ScheduledGame): String {
        canMoveColorOut(c, g)?.let { return it }
        val s = state(c)
        s.colorOut[c.userTeamId] = g.week
        s.userMovedColorOut = true
        val name = colorOutName(c, c.userTeamId)
        News.yourTeam(c, "${c.userTeam.club} calls for a $name against ${News.teamName(c, g.awayId, g)}",
            "The club asked every fan to wear one color for the Week ${g.week} game. Expect a louder crowd.")
        return "$name set for Week ${g.week}."
    }

    // ---------- legendsDay ----------

    /** A club's legends day, when its greats come back for a mid-season home game. */
    fun legendsWeek(c: Career, teamId: String): Int? {
        val s = state(c)
        s.legendsDay[teamId]?.let { return it }
        val home = regularHomeGames(c, teamId)
        val mid = home.filter { it.week in 5..(c.regularWeeks - 2) && it.rivalry.isBlank() }
        val pool = mid.filter { it.division }.ifEmpty { mid }.ifEmpty { home.filter { it.week >= 4 } }.ifEmpty { home }
        val pick = pool.minWithOrNull(compareBy<ScheduledGame> { c.info(it.awayId).prestige }.thenBy { it.week }) ?: return null
        s.legendsDay[teamId] = pick.week
        return pick.week
    }

    /**
     * Start of a week (and of the season): every club announces its legendsDay and color-out once, and the show
     * picks this week's stadium. Writing them down now keeps them from drifting as the power rankings changes.
     */
    fun announce(c: Career) {
        if (c.phase == SeasonPhase.REVIEW || c.phase == SeasonPhase.OFFSEASON) return
        val s = state(c)
        if (s.legendsDay.isEmpty()) for (t in c.teams) { legendsWeek(c, t.id); colorOutWeek(c, t.id) }
        val had = s.showSites.containsKey(c.week)
        val g = showGame(c) ?: return
        if (!had) News.showSite(c, g, primeTime = forGame(c, g).primeTime)
    }

    // ---------- one game ----------

    fun forGame(c: Career, g: ScheduledGame): BigGame {
        // Neutral sites have no home crowd, stadium of its own (see [showAtNeutralSite] for the show).
        if (g.neutral) return BigGame()
        val show = showGame(c, g.week)?.let { key(it) == key(g) } ?: false
        val regular = g.week <= c.regularWeeks
        return BigGame(
            showOnSite = show,
            primeTime = g.time >= "19:00" || Postseason.isPlayoffGame(g),
            legendsDay = regular && legendsWeek(c, g.homeId) == g.week,
            colorOut = if (regular && colorOutWeek(c, g.homeId) == g.week) colorOutName(c, g.homeId) else "",
        )
    }

    /** True when the show is at this neutral-site game (the Super Bowl): no crowd edge, but it's still the big one. */
    fun showAtNeutralSite(c: Career, g: ScheduledGame): Boolean =
        g.neutral && showGame(c, g.week)?.let { key(it) == key(g) } == true

    /** Crowd points and the reasons to show for them. */
    fun crowdBoost(b: BigGame, homeClub: String): Pair<Int, List<String>> {
        var pts = 0
        val why = mutableListOf<String>()
        if (b.showOnSite) { pts += SHOW_CROWD; why += "Sunday Countdown live from the parking lot" }
        if (b.colorOut.isNotBlank()) { pts += COLOR_OUT_CROWD; why += "$homeClub ${b.colorOut.lowercase()}" }
        if (b.legendsDay) { pts += LEGENDS_CROWD; why += "Legends day" }
        if (b.primeTime) why += "Prime time"
        return pts to why
    }

    /** Small rewards after your game. Returns lines for the week summary. */
    fun afterUserGame(c: Career, g: ScheduledGame, won: Boolean): List<String> {
        val b = forGame(c, g)
        val out = mutableListOf<String>()
        val userHome = g.homeId == c.userTeamId && !g.neutral
        if (b.showOnSite || showAtNeutralSite(c, g)) {
            if (won) {
                c.hotSeat = (c.hotSeat - 2).coerceIn(0, 100)
                c.chemistry = (c.chemistry + 2).coerceIn(0, 100)
                out += "You won in front of a national TV audience. The owner loved every minute."
            }
        }
        if (userHome && b.legendsDay) {
            if (won) {
                val st = c.facilities
                if (st != null) {
                    val gift = (Facilities.yearlyIncomeK(c) * 0.03).roundToInt().coerceAtLeast(25)
                    st.fundK += gift
                    out += "Legends day win: the old-timers opened their wallets, \$${gift}K for the facilities fund."
                } else out += "Legends day win: the old-timers went home happy."
            } else {
                c.hotSeat = (c.hotSeat + 1).coerceIn(0, 100)
                out += "Losing in front of the club's greats stung."
            }
        }
        if (userHome && b.colorOut.isNotBlank() && won) {
            c.chemistry = (c.chemistry + 1).coerceIn(0, 100)
            out += "The ${b.colorOut.lowercase()} delivered: the locker room fed off that crowd."
        }
        return out
    }

    // ---------- colors ----------

    private fun rgb(hex: String): Triple<Double, Double, Double>? {
        val h = hex.removePrefix("#").takeIf { it.length >= 6 } ?: return null
        val v = h.substring(0, 6).toIntOrNull(16) ?: return null
        return Triple(((v shr 16) and 0xFF) / 255.0, ((v shr 8) and 0xFF) / 255.0, (v and 0xFF) / 255.0)
    }

    private fun luma(c: Triple<Double, Double, Double>) = 0.2126 * c.first + 0.7152 * c.second + 0.0722 * c.third

    /** A plain color word for a club color: Red, Crimson, Orange, Gold, Green, Blue, Purple, Maroon, Gray, White. */
    internal fun colorWord(c: Triple<Double, Double, Double>): String {
        val (r, g, b) = c
        val max = maxOf(r, g, b); val min = minOf(r, g, b)
        val sat = if (max == 0.0) 0.0 else (max - min) / max
        if (sat < 0.18) return if (max > 0.85) "White" else if (max < 0.2) "Black" else "Gray"
        val hue = when (max) {
            r -> 60 * (((g - b) / (max - min)) % 6)
            g -> 60 * (((b - r) / (max - min)) + 2)
            else -> 60 * (((r - g) / (max - min)) + 4)
        }.let { if (it < 0) it + 360 else it }
        return when {
            hue < 15 || hue >= 330 -> if (max < 0.5) "Maroon" else if (max < 0.68) "Crimson" else "Red"
            hue < 40 -> if (max < 0.55) "Maroon" else "Orange"
            hue < 70 -> "Gold"
            hue < 170 -> "Green"
            hue < 255 -> "Blue"
            else -> if (max < 0.45 && hue >= 300) "Maroon" else "Purple"
        }
    }
}
