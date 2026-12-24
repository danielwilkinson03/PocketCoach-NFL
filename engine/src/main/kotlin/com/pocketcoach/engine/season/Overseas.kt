package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.VenueInfo
import java.time.LocalDate
import kotlin.random.Random

/**
 * International games in the seasons after the real 2026 schedule. Every overseas stadium in the data pack hosts one.
 * A club that has nine home games that season gives one up, nobody goes twice, and clubs with a bye the next
 * week are picked first, as the league tries to do.
 */
object Overseas {
    class Game(val venue: VenueInfo, val date: LocalDate, val time: String)

    private class Region(val weeks: IntRange, val daysFromSunday: Long, val time: String)

    private fun region(v: VenueInfo): Region = when (v.timezone.substringBefore('/')) {
        // Morning kickoffs back home from Europe; a Friday night opener from the other side of the world.
        "Europe" -> Region(4..11, 0, "09:30")
        "America" -> Region(2..11, 0, "16:25")
        else -> Region(1..1, -2, "20:00")
    }

    /** Which games go overseas: [weeks] is every game's week, [home] and [away] its clubs. */
    fun <T> assign(c: Career, weeks: Map<T, Int>, home: (T) -> String, away: (T) -> String): Map<T, Game> {
        // Its own dice, so the rest of the schedule stays as it was.
        val rng = Random(c.worldSeed * 67 + c.season * 733L)
        val sunday = Schedule.openingSunday(c.season)
        val turkey = Schedule.thanksgivingWeek(c.season)
        val homeGames = weeks.keys.groupingBy(home).eachCount()
        val most = homeGames.values.maxOrNull() ?: return emptyMap()
        val busy = HashMap<String, MutableSet<Int>>()
        for ((g, w) in weeks) for (id in listOf(home(g), away(g))) busy.getOrPut(id) { mutableSetOf() } += w
        val gone = mutableSetOf<String>()
        val mornings = mutableSetOf<Int>()
        val out = LinkedHashMap<T, Game>()
        for (v in DataPackLoader.venues().filter(TravelRest::isOverseas).shuffled(rng)) {
            val r = region(v)
            val pick = weeks.entries.filter { (g, w) ->
                w in r.weeks && w != turkey && g !in out && home(g) !in gone && away(g) !in gone && homeGames[home(g)] == most &&
                    (r.time != "09:30" || w !in mornings) && !(w == 1 && home(g) == c.lastChampion)
            }.sortedBy { (g, w) -> "${home(g)}$w" }.maxByOrNull { (g, w) ->
                listOf(home(g), away(g)).count { w + 1 !in busy.getValue(it) } * 0.6 + rng.nextDouble()
            } ?: continue
            val (g, w) = pick
            gone += home(g); gone += away(g)
            if (r.time == "09:30") mornings += w
            out[g] = Game(v, sunday.plusWeeks(w - 1L).plusDays(r.daysFromSunday), r.time)
        }
        return out
    }
}
