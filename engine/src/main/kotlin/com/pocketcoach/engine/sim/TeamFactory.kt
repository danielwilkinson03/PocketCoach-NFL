package com.pocketcoach.engine.sim

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.TeamInfo
import com.pocketcoach.engine.model.injuryStatus
import kotlin.random.Random

/** Builds [GameTeam]s for games, including computer teams generated on the fly from a seed. */
object TeamFactory {
    fun bestDepth(players: List<Player>): Map<Position, List<Int>> =
        Position.entries.associateWith { pos ->
            players.filter { it.plays(pos) }
                // Out players (hurt or suspended) go to the bottom; a questionable starter keeps his spot (he plays if he suits up).
                .sortedWith(compareBy<Player> { it.injuryStatus == com.pocketcoach.engine.model.InjuryStatus.OUT || it.suspended }.thenByDescending { it.overallAt(pos) })
                .map { it.id }
        }

    fun defTendencies(seed: Long): Set<DefTendency> {
        val rng = Random(seed * 31 + 7)
        val all = DefTendency.entries.shuffled(rng)
        val set = all.take(1 + rng.nextInt(2)).toMutableSet()
        // A defense can't have both corners shading inside in this version: keep one.
        if (DefTendency.LEFT_CB_SHADES_INSIDE in set && DefTendency.RIGHT_CB_SHADES_INSIDE in set) set -= DefTendency.RIGHT_CB_SHADES_INSIDE
        return set
    }

    fun offTendencies(seed: Long): Set<OffTendency> {
        val rng = Random(seed * 17 + 3)
        return OffTendency.entries.shuffled(rng).take(1 + rng.nextInt(2)).toSet()
    }

    fun coachRating(prestige: Int, seed: Long): Int = (40 + prestige / 2 + Random(seed).nextInt(-8, 9)).coerceIn(30, 95)

    /** Seed for a computer team in a given season, so its roster is the same every time it is generated. */
    fun teamSeed(worldSeed: Long, teamId: String, season: Int): Long = worldSeed xor (teamId.hashCode().toLong() shl 20) xor season.toLong()

    /** A club's real team from the data pack, as it is at the start of its real season (exhibitions, lessons and old results). */
    fun packTeam(info: TeamInfo, worldSeed: Long, idBase: Int = 900_000): GameTeam {
        val seed = teamSeed(worldSeed, info.id, 0)
        val entries = com.pocketcoach.engine.data.DataPackLoader.rosters()[info.id].orEmpty().filter { it.sq != "P" }
        val players = if (entries.isEmpty()) RosterGen.generate(info.prestige, seed, idBase) else RosterGen.fromPack(entries, seed, idBase)
        return GameTeam(
            info = info,
            players = players,
            depth = bestDepth(players),
            offenseCoach = coachRating(info.prestige, seed + 1),
            defenseCoach = coachRating(info.prestige, seed + 2),
            defTendencies = defTendencies(seed),
            offTendencies = offTendencies(seed),
        )
    }
}
