package com.pocketcoach.engine.season

import kotlin.random.Random

/**
 * Who plays whom once the league has 34 clubs, with one five-club division in each conference. The league's formula only
 * adds up for divisions of four, so this keeps its shape (division twice, one whole division in the conference, one whole
 * division across it) and fills what's left so that every club plays exactly 17: clubs that finished in the same place
 * first, never the same club twice outside the division. One conference hosts nine games, the other eight, and they swap.
 */
object ExpandedSchedule {
    class Pairing(val home: String, val away: String, val division: Boolean)

    /** [places] = every division's clubs by last season's finish. */
    fun pairings(places: Map<String, List<String>>, season: Int, rng: Random): List<Pairing> {
        val teams = places.values.flatten()
        val division = places.flatMap { (d, ids) -> ids.map { it to d } }.toMap()
        val place = places.values.flatMap { ids -> ids.withIndex().map { it.value to it.index } }.toMap()
        fun conference(id: String) = division.getValue(id).substringBefore(' ')
        val core = mutableSetOf<Set<String>>()
        fun all(a: List<String>, b: List<String>) { for (x in a) for (y in b) core += setOf(x, y) }
        for (conf in Postseason.CONFERENCES) for ((x, y) in Schedule.intraConference(season, conf)) all(places.getValue("$conf $x"), places.getValue("$conf $y"))
        for (d in listOf("East", "North", "South", "West")) all(places.getValue("AFC $d"), places.getValue("NFC ${Schedule.interConference(season, d)}"))
        // The two big divisions always meet at least place against place: their fifth clubs need each other in Week 18.
        val big = places.values.filter { it.size == 5 }
        if (big.size == 2) for (i in 0 until 5) core += setOf(big[0][i], big[1][i])

        val short = teams.associateWith { id -> Schedule.GAMES - 2 * (places.getValue(division.getValue(id)).size - 1) - core.count { id in it } }
        check(short.values.all { it >= 0 }) { "Too many games: $short" }
        var best: List<Set<String>>? = null
        var bestScore = -1
        var found = 0
        for (attempt in 0 until 3000) {
            val extra = topUp(teams, short, core, rng) { a, b ->
                if (division[a] == division[b]) null
                else (if (conference(a) == conference(b)) 4.0 else 0.0) + (if (place[a] == place[b]) 3.0 else if (kotlin.math.abs(place.getValue(a) - place.getValue(b)) == 1) 1.0 else 0.0)
            } ?: continue
            val score = extra.sumOf { p -> val (a, b) = p.toList(); (if (conference(a) == conference(b)) 1 else 0) + (if (place[a] == place[b]) 1 else 0) }
            if (score > bestScore) { bestScore = score; best = extra }
            if (++found >= 40) break
        }
        val others = core + (best ?: error("No 34-club schedule for $season"))

        val out = mutableListOf<Pairing>()
        for (ids in places.values) for (a in ids) for (b in ids) if (a != b) out += Pairing(a, b, true)
        val homeGames = teams.associateWith { id ->
            val total = if ((conference(id) == "AFC") == (season % 2 != 0)) 9 else 8
            total - (places.getValue(division.getValue(id)).size - 1)
        }
        for ((h, a) in hosts(teams, others.toList(), homeGames, rng)) out += Pairing(h, a, false)
        return out
    }

    /** Extra games that give each club exactly what it is [short] of, or null when this try ran into a dead end. */
    private fun topUp(teams: List<String>, short: Map<String, Int>, taken: Set<Set<String>>, rng: Random, fit: (String, String) -> Double?): List<Set<String>>? {
        val left = short.toMutableMap()
        val out = LinkedHashSet<Set<String>>()
        while (true) {
            val a = teams.filter { left.getValue(it) > 0 }.shuffled(rng).maxByOrNull { left.getValue(it) } ?: return out.toList()
            val b = teams.filter { it != a && left.getValue(it) > 0 && setOf(a, it) !in taken && setOf(a, it) !in out }
                .mapNotNull { t -> fit(a, t)?.let { t to it + left.getValue(t) * 1.5 + rng.nextDouble() * 3 } }.maxByOrNull { it.second }?.first ?: return null
            out += setOf(a, b)
            left[a] = left.getValue(a) - 1
            left[b] = left.getValue(b) - 1
        }
    }

    /** Pick a host for every game so each club gets its number of home games: hand one along a chain of games until it fits. */
    private fun hosts(teams: List<String>, games: List<Set<String>>, want: Map<String, Int>, rng: Random): List<Pair<String, String>> {
        val home = arrayOfNulls<String>(games.size)
        games.forEachIndexed { i, g -> home[i] = g.random(rng) }
        fun count(t: String) = home.count { it == t }
        var guard = 0
        while (guard++ < 2000) {
            val over = teams.firstOrNull { count(it) > want.getValue(it) } ?: break
            // Search from a club with too many home games to one with too few.
            val via = HashMap<String, Int>()
            val seen = mutableSetOf(over)
            val queue = ArrayDeque(listOf(over))
            var end: String? = null
            while (queue.isNotEmpty() && end == null) {
                val t = queue.removeFirst()
                for (i in games.indices.shuffled(rng)) if (home[i] == t) {
                    val o = games[i].first { it != t }
                    if (!seen.add(o)) continue
                    via[o] = i
                    if (count(o) < want.getValue(o)) { end = o; break }
                    queue += o
                }
            }
            var t = end ?: break
            while (t != over) { val i = via.getValue(t); val from = home[i]!!; home[i] = t; t = from }
        }
        return games.mapIndexed { i, g -> home[i]!! to g.first { it != home[i] } }
    }
}
