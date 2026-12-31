package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.TeamInfo
import com.pocketcoach.engine.season.League
import com.pocketcoach.engine.sim.GameTeam
import com.pocketcoach.engine.sim.TeamFactory

/** A club with its real roster, ready for one game, without needing a career. */
fun TeamFactory.aiTeam(info: TeamInfo, worldSeed: Long, season: Int, prestigeNow: Int = info.prestige, idBase: Int = 900_000): GameTeam {
    val seed = teamSeed(worldSeed, info.id, season)
    val squad = DataPackLoader.rosters()[info.id].orEmpty().filter { it.sq != "P" }
    val players = League.bestRoster(RosterGen.fromPack(squad, seed, idBase))
    return GameTeam(
        info = info, players = players, depth = bestDepth(players),
        offenseCoach = coachRating(prestigeNow, seed + 1), defenseCoach = coachRating(prestigeNow, seed + 2),
        defTendencies = defTendencies(seed), offTendencies = offTendencies(seed),
    )
}
