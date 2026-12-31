package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.*
import com.pocketcoach.engine.season.*
import com.pocketcoach.engine.sim.*
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test

/** Prints per-game numbers from full snap-by-snap games between random clubs, to compare with real NFL averages. GAMES=600 turns it on. */
class SimMeasureRun {
    @Test fun run() {
        val n = System.getenv("GAMES")?.toInt() ?: return
        val pack = DataPackLoader.load()
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "buf", Role.HC, Difficulty.NORMAL, 5L)
        val ids = c.teams.map { it.id }
        val sims = (0 until n).toList().parallelStream().map { i ->
            val r = Random(i * 7919L + 3)
            val a = ids[r.nextInt(32)]; var b = ids[r.nextInt(32)]; while (b == a) b = ids[r.nextInt(32)]
            val (h, w) = synchronized(c) { League.gameTeam(c, a, 0, 100_000) to League.gameTeam(c, b, 0, 200_000) }
            GameSim(GameSetup(h, w, TeamSide.HOME, true, true, true, PlayMode.QUICK_SIM, i * 31L + 7, recordAnims = false)).also { it.simToEnd() }
        }.toList()
        val g = 2.0 * n
        fun s(f: (StatLine) -> Int) = sims.sumOf { it.playerStats.values.sumOf(f) } / g
        println("pts %.1f att %.1f cmp%% %.1f pyds %.0f ypa %.2f ptd %.2f int %.2f | car %.1f ryds %.0f rtd %.2f | sacks %.2f".format(
            sims.sumOf { it.homeScore + it.awayScore } / g, s { it.passAtt }, 100 * s { it.passComp } / s { it.passAtt }, s { it.passYds }, s { it.passYds } / s { it.passAtt }, s { it.passTd }, s { it.ints },
            s { it.rushAtt }, s { it.rushYds }, s { it.rushTd }, s { it.sacks }))
        val m = sims.map { abs(it.homeScore - it.awayScore) }
        println("margin mean %.1f within3 %d%% within7 %d%% 21+ %d%% ties %d home %d%%".format(m.average(), m.count { it <= 3 } * 100 / n, m.count { it <= 7 } * 100 / n, m.count { it >= 21 } * 100 / n, m.count { it == 0 }, sims.count { it.homeScore > it.awayScore } * 100 / n))
        // Per team: how the ball is shared.
        val sides = sims.flatMap { x -> listOf(100_000, 200_000).map { base -> x.playerStats.filterKeys { it / 100_000 == base / 100_000 }.values } }
        println("top receiver share %.2f  WR yds/g %.0f  10+ catches %.1f%%  200+ yds %.1f%% | lead back share %.2f  200+ rush %.1f%%  100+ rush %.0f%%".format(
            sides.map { t -> t.maxOf { it.rec }.toDouble() / t.sumOf { it.rec }.coerceAtLeast(1) }.average(), sides.map { t -> t.maxOf { it.recYds } }.average(),
            sides.count { t -> t.any { it.rec >= 10 } } * 100.0 / sides.size, sides.count { t -> t.any { it.recYds >= 200 } } * 100.0 / sides.size,
            sides.map { t -> t.maxOf { it.rushAtt }.toDouble() / t.sumOf { it.rushAtt }.coerceAtLeast(1) }.average(),
            sides.count { t -> t.any { it.rushYds >= 200 } } * 100.0 / sides.size, sides.count { t -> t.any { it.rushYds >= 100 } } * 100.0 / sides.size))
    }
}
