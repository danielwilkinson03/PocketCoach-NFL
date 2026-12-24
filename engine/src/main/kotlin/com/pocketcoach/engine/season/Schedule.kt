package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.DataPackLoader
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.random.Random

/**
 * Season schedules. The first season is the real 2026 schedule. Every season after follows the league's real formula:
 * each club plays its division twice (6 games), every club of one other division in its conference (4) and one in the
 * other conference (4), the clubs that finished in the same place in the two remaining divisions of its conference (2),
 * and a 17th game against a same-place club from the other conference. 18 weeks, one bye each between Weeks 5 and 14,
 * and nothing but division games in Week 18.
 */
object Schedule {
    const val GAMES = 17
    const val WEEKS = 18
    private val BYE_WEEKS = 5..14

    /** The week whose Thursday is Thanksgiving (the fourth Thursday of November): Week 12, or 13 when Labor Day comes early. */
    fun thanksgivingWeek(season: Int): Int {
        val day = LocalDate.of(season, 11, 1).with(TemporalAdjusters.dayOfWeekInMonth(4, DayOfWeek.THURSDAY))
        return (java.time.temporal.ChronoUnit.DAYS.between(openingSunday(season), day.plusDays(3)) / 7).toInt() + 1
    }

    /** The Sunday of Week 1: the weekend after Labor Day. */
    fun openingSunday(season: Int): LocalDate =
        LocalDate.of(season, 9, 1).with(TemporalAdjusters.firstInMonth(DayOfWeek.MONDAY)).plusDays(6)

    fun forSeason(c: Career, rng: Random): List<ScheduledGame> {
        c.regularWeeks = WEEKS
        val pack = DataPackLoader.schedule()
        if (pack != null && pack.season == c.season) return pack.games.map { g ->
            ScheduledGame(g.week, g.home, g.away, division = c.info(g.home).division == c.info(g.away).division, neutral = g.neutral,
                venue = g.venue, city = g.city.ifEmpty { if (g.neutral) "" else c.info(g.home).city }, date = g.date, time = g.time, rivalry = Expansion.rivalryName(c, g.home, g.away))
        }
        val games = matchups(c)
        return dress(c, assignWeeks(games, thanksgivingWeek(c.season), rng), rng)
    }

    private class Match(val home: String, val away: String, val division: Boolean)

    // ---------- who plays whom ----------

    /** Intra-conference division pairs, by year of the three-year rotation (season % 3), as in the real cycle. */
    private val intra = mapOf(
        "AFC" to mapOf(2 to listOf("East" to "South", "North" to "West"), 0 to listOf("East" to "North", "South" to "West"), 1 to listOf("East" to "West", "North" to "South")),
        "NFC" to mapOf(2 to listOf("East" to "South", "North" to "West"), 0 to listOf("East" to "North", "South" to "West"), 1 to listOf("East" to "West", "North" to "South")),
    )

    /** The NFC division each AFC division meets, by year of the four-year rotation (season % 4). */
    private val inter = mapOf(
        "East" to listOf("West", "South", "North", "East"), "North" to listOf("East", "North", "South", "West"),
        "South" to listOf("North", "West", "East", "South"), "West" to listOf("South", "East", "West", "North"),
    )

    /** Which NFC division an AFC division plays in a season. */
    fun interConference(season: Int, afc: String): String = inter.getValue(afc)[Math.floorMod(season, 4)]
    fun intraConference(season: Int, conference: String): List<Pair<String, String>> = intra.getValue(conference).getValue(Math.floorMod(season, 3))

    /** Last season's places, first to fourth; the preseason ladder when there was none. */
    private fun places(c: Career, division: String): List<String> {
        val ids = c.teams.map { it.id }.filter { c.info(it).division == division }
        val last = c.lastPlaces.filter { it in ids }
        return if (last.size == ids.size) last else ids.sortedByDescending { c.ts(it)?.prestige ?: 0 }
    }

    private fun matchups(c: Career): List<Match> {
        val season = c.season
        val out = mutableListOf<Match>()
        val byDiv = c.divisions.associateWith { places(c, it) }
        // With new clubs in the league some divisions have five, and the formula below no longer adds up.
        if (byDiv.values.any { it.size != 4 }) return ExpandedSchedule.pairings(byDiv, season, Random(c.worldSeed * 67 + season)).map { Match(it.home, it.away, it.division) }
        // Fixed order in each division for the home-and-away pattern, so it flips from one meeting to the next.
        val fixed = byDiv.mapValues { it.value.sorted() }
        for (ids in fixed.values) for (i in ids.indices) for (j in ids.indices) if (i != j) out += Match(ids[i], ids[j], true)
        fun fourGames(a: List<String>, b: List<String>, turn: Int) {
            for (i in a.indices) for (j in b.indices) out += if ((i + j + turn) % 2 == 0) Match(a[i], b[j], false) else Match(b[j], a[i], false)
        }
        val short = listOf("East", "North", "South", "West")
        for (conf in Postseason.CONFERENCES) {
            val pairs = intraConference(season, conf)
            for ((x, y) in pairs) fourGames(fixed.getValue("$conf $x"), fixed.getValue("$conf $y"), season / 3)
            // Same place: the four divisions left over form a ring, so every club gets one at home and one away.
            val (a, b) = pairs[0]
            val (d, e) = pairs[1]
            val ring = if (season % 2 == 0) listOf(a, d, b, e) else listOf(e, b, d, a)
            for (i in ring.indices) {
                val h = byDiv.getValue("$conf ${ring[i]}")
                val v = byDiv.getValue("$conf ${ring[(i + 1) % 4]}")
                for (p in h.indices) out += Match(h[p], v[p], false)
            }
        }
        for (d in short) {
            val nfc = interConference(season, d)
            fourGames(fixed.getValue("AFC $d"), fixed.getValue("NFC $nfc"), season / 4)
            // The 17th game: the division they met two years ago; the AFC hosts it in odd years.
            val extra = interConference(season - 2, d)
            val afc = byDiv.getValue("AFC $d")
            val other = byDiv.getValue("NFC $extra")
            for (p in afc.indices) out += if (season % 2 != 0) Match(afc[p], other[p], false) else Match(other[p], afc[p], false)
        }
        return out
    }

    // ---------- weeks and byes ----------

    /**
     * Give every game a week so nobody plays twice in one, everyone has one bye in the bye window, and Week 18 is all
     * division games. It works like coloring the edges of a graph: when two clubs share no open week, a chain of games
     * between two weeks trades places to make one.
     */
    private fun assignWeeks(games: List<Match>, turkey: Int, rng: Random): Map<Match, Int> {
        for (attempt in 0 until 60) tryAssign(games, turkey, Random(rng.nextLong()))?.let { return it }
        error("No schedule found")
    }

    private fun tryAssign(games: List<Match>, turkey: Int, rng: Random): Map<Match, Int>? {
        val teams = games.flatMap { listOf(it.home, it.away) }.distinct()
        val index = teams.withIndex().associate { it.value to it.index }
        // at[team][week] = the game he plays that week.
        val at = Array(teams.size) { arrayOfNulls<Match>(WEEKS + 1) }
        val week = HashMap<Match, Int>()
        fun ends(m: Match) = intArrayOf(index.getValue(m.home), index.getValue(m.away))
        fun put(m: Match, w: Int) { ends(m).forEach { at[it][w] = m }; week[m] = w }
        fun clear(m: Match) { val w = week.remove(m) ?: return; ends(m).forEach { if (at[it][w] === m) at[it][w] = null } }
        // Week 18: one of the three ways to pair off each division.
        val divisions = games.filter { it.division }.groupBy { setOf(it.home, it.away) }
        val seen = mutableSetOf<String>()
        // Five-club divisions have one club left over each: the two of them play each other.
        val big = teams.filter { t -> divisions.keys.count { t in it } == 4 }
        if (big.isNotEmpty()) games.filter { !it.division && it.home in big && it.away in big }.random(rng).let { put(it, WEEKS); seen += it.home; seen += it.away }
        for (t in teams.shuffled(rng)) {
            if (t in seen) continue
            val foes = divisions.keys.filter { t in it }.map { (it - t).first() }.filter { it !in seen }
            val foe = foes.shuffled(rng).first()
            val rest = foes - foe
            put(divisions.getValue(setOf(t, foe)).random(rng), WEEKS)
            put(divisions.getValue(rest.toSet()).random(rng), WEEKS)
            seen += foes + t
        }
        val weeks = 1 until WEEKS
        /** Swap weeks [a] and [b] along the chain of games starting at [start]; returns the club at the other end. */
        fun chain(start: Int, a: Int, b: Int, stopAt: Int = -1): Int {
            val path = mutableListOf<Match>()
            var node = start
            var w = b
            while (true) {
                val m = at[node][w] ?: break
                path += m
                node = ends(m).first { it != node }
                w = if (w == a) b else a
                if (path.size > teams.size) break
            }
            if (node == stopAt) return -1
            val old = path.map { it to week.getValue(it) }
            old.forEach { (m, _) -> clear(m) }
            old.forEach { (m, x) -> put(m, if (x == a) b else a) }
            return node
        }
        val todo = ArrayDeque(games.filter { it !in week }.shuffled(rng))
        var guard = 0
        while (todo.isNotEmpty()) {
            if (guard++ > 6000) return null
            val m = todo.removeFirst()
            val (u, v) = ends(m)
            val fu = weeks.filter { at[u][it] == null }
            val fv = weeks.filter { at[v][it] == null }
            val both = fu.filter { it in fv }
            if (both.isNotEmpty()) { put(m, both.random(rng)); continue }
            var placed = false
            search@ for (a in fu.shuffled(rng)) for (b in fv.shuffled(rng)) {
                // v is free in b and busy in a: turn his chain around so a opens up, unless it runs into u.
                if (chain(v, b, a, stopAt = u) >= 0 && at[u][a] == null && at[v][a] == null) { put(m, a); placed = true; break@search }
            }
            if (!placed) {
                val a = fu.random(rng)
                at[v][a]?.let { clear(it); todo.addLast(it) }
                put(m, a)
            }
        }
        // Byes: a club off in a week outside the window trades along a chain until its week off is inside it.
        guard = 0
        while (true) {
            val bad = teams.indices.filter { t -> weeks.first { at[t][it] == null } !in BYE_WEEKS }
            if (bad.isEmpty()) break
            if (guard++ > 4000) return null
            val t = bad.random(rng)
            val off = weeks.first { at[t][it] == null }
            // At most six clubs are off in a week.
            val open = BYE_WEEKS.filter { w -> teams.indices.count { at[it][w] == null } <= 4 }.ifEmpty { BYE_WEEKS.toList() }
            chain(t, off, open.random(rng))
        }
        // The order of the weeks is still free inside and outside the bye window: spread out the rematches.
        val inside = BYE_WEEKS.toList()
        val outside = weeks.filter { it !in BYE_WEEKS }
        val pairs = divisions.values.filter { it.size == 2 }
        var best: Map<Int, Int> = weeks.associateWith { it }
        var bestScore = Int.MIN_VALUE
        repeat(400) {
            val order = inside.zip(inside.shuffled(rng)).toMap() + outside.zip(outside.shuffled(rng)).toMap() + (WEEKS to WEEKS)
            var score = 0
            for (p in pairs) {
                val gap = kotlin.math.abs(order.getValue(week.getValue(p[0])) - order.getValue(week.getValue(p[1])))
                score -= when { gap <= 1 -> 12; gap == 2 -> 6; gap == 3 -> 2; else -> 0 }
            }
            // Detroit and Dallas host on Thanksgiving.
            for ((m, w) in week) if (order.getValue(w) == turkey && m.home in THANKSGIVING_HOSTS) score += 15
            if (score > bestScore) { bestScore = score; best = order }
        }
        return week.mapValues { best.getValue(it.value) }
    }

    private val THANKSGIVING_HOSTS = listOf("det", "dal")

    // ---------- dates and kickoff times ----------

    /** Dates and TV windows: the best game each week goes to Sunday night, the next to Monday and Thursday. */
    private fun dress(c: Career, weeks: Map<Match, Int>, rng: Random): List<ScheduledGame> {
        val sunday1 = openingSunday(c.season)
        val turkey = thanksgivingWeek(c.season)
        val out = mutableListOf<ScheduledGame>()
        val nights = mutableMapOf<String, Int>()
        val abroad = Overseas.assign(c, weeks, { it.home }, { it.away })
        // Thursday games need four days of rest, and a club gets one short week besides Thanksgiving.
        val lastPlayed = mutableMapOf<String, LocalDate>()
        val shortWeeks = mutableMapOf<String, Int>()
        val turkeyClubs = weeks.filter { (m, w) -> w == turkey && m.home in THANKSGIVING_HOSTS }.keys.flatMap { listOf(it.home, it.away) }
        fun thursday(m: Match, day: LocalDate) = listOf(m.home, m.away).all { id ->
            val last = lastPlayed[id]
            last == null || (!last.plusDays(4).isAfter(day) && (shortWeeks[id] ?: 0) == 0 && weeks.none { (g, w) -> g in abroad && w == weeks.getValue(m) - 1 && (g.home == id || g.away == id) })
        }
        for ((week, list) in weeks.entries.groupBy({ it.value }, { it.key }).toSortedMap()) {
            val sunday = sunday1.plusWeeks(week - 1L)
            fun draw(m: Match): Double {
                val h = c.ts(m.home); val a = c.ts(m.away)
                val star = listOf(h, a).sumOf { (it?.strength ?: 70) + (c.info(it?.id ?: "").brand) * 0.35 }
                return star + (if (m.division) 6 else 0) + (if (Expansion.rivalryName(c, m.home, m.away).isNotEmpty()) 8 else 0) + rng.nextDouble() * 10 -
                    listOf(m.home, m.away).sumOf { (nights[it] ?: 0) * 9 }
            }
            val left = list.sortedByDescending(::draw).toMutableList()
            fun add(m: Match, date: LocalDate, time: String, night: Boolean = false) {
                left.remove(m)
                if (night) listOf(m.home, m.away).forEach { nights[it] = (nights[it] ?: 0) + 1 }
                for (id in listOf(m.home, m.away)) {
                    if (lastPlayed[id]?.plusDays(5)?.isBefore(date) == false) shortWeeks[id] = (shortWeeks[id] ?: 0) + 1
                    lastPlayed[id] = date
                }
                val site = abroad[m]?.venue
                out += ScheduledGame(week, m.home, m.away, m.division, neutral = site != null, venue = site?.name ?: c.info(m.home).stadium, city = site?.city ?: c.info(m.home).city,
                    date = date.toString(), time = time, rivalry = Expansion.rivalryName(c, m.home, m.away))
            }
            left.filter { it in abroad }.forEach { m -> abroad.getValue(m).let { add(m, it.date, it.time) } }
            if (week == 1) {
                // The champion raises its banner on opening night.
                left.firstOrNull { it.home == c.lastChampion }?.let { add(it, sunday.minusDays(3), "20:20", true) }
            }
            if (week == turkey) THANKSGIVING_HOSTS.forEach { host -> left.firstOrNull { it.home == host }?.let { add(it, sunday.minusDays(3), if (host == "det") "13:00" else "16:30", true) } }
            left.firstOrNull()?.let { add(it, sunday, "20:20", true) }
            if (week < WEEKS) {
                left.firstOrNull { week + 1 != turkey || (it.home !in turkeyClubs && it.away !in turkeyClubs) }?.let { add(it, sunday.plusDays(1), "20:15", true) }
                if (out.none { it.week == week && it.date == sunday.minusDays(3).toString() } || week == turkey) left.firstOrNull { thursday(it, sunday.minusDays(3)) }?.let { add(it, sunday.minusDays(3), if (week == turkey) "20:20" else "20:15", true) }
            }
            // The late window: the West's home games first, then the biggest left.
            left.filter { c.info(it.home).division.endsWith("West") }.take(3).forEach { add(it, sunday, "16:25") }
            while (left.isNotEmpty()) add(left.first(), sunday, if (out.count { it.week == week && it.time == "16:25" } < 3) "16:25" else "13:00")
        }
        return out.sortedWith(compareBy({ it.week }, { it.date }, { it.time }, { it.homeId }))
    }

    /** Same week of the calendar in a later year, on the same weekday. */
    fun shiftDate(date: String, years: Int): String {
        if (date.length < 10) return ""
        return try {
            val d = LocalDate.parse(date.substring(0, 10))
            val moved = d.plusYears(years.toLong())
            val shift = (d.dayOfWeek.value - moved.dayOfWeek.value + 7) % 7
            moved.plusDays(if (shift > 3) (shift - 7).toLong() else shift.toLong()).toString()
        } catch (e: Exception) {
            ""
        }
    }
}
