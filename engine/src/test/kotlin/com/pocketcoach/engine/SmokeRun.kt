package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.*
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.*
import kotlin.test.Test

class SmokeRun {
    @Test fun run() {
        if (System.getenv("YEARS") == null) return
        val pack = DataPackLoader.load()
        val years = System.getenv("YEARS").toInt()
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, System.getenv("TEAM") ?: "buf", Role.HC, Difficulty.NO_FIRING, 5L)
        println("caps " + c.teams.map { "${it.id}:${FrontOffice.spaceK(c, it.id) / 1000}" })
        println("ratings " + c.teams.sortedByDescending { it.rating }.map { "${it.id}:${it.rating}/${it.offense}/${it.defense}" })
        println("NEWS0\n" + c.news.take(12).joinToString("\n"))
        repeat(years) {
            var t = System.currentTimeMillis()
            LeagueMeasure.playSeason(c)
            println("=== ${c.season} ${c.userSeason.record} seed ${Postseason.seed(c, c.userTeamId)} champ ${c.champion} seeds ${c.playoffSeeds} games ${c.schedule.size} ${System.currentTimeMillis() - t}ms")
            val reg = c.schedule.filter { it.week <= 18 && it.played }
            println("ppg ${reg.sumOf { it.homeScore!! + it.awayScore!! } / 2.0 / reg.size} ties ${reg.count { it.tied }} home ${reg.count { it.winnerId() == it.homeId } * 100 / reg.size}")
            println(c.teams.sortedByDescending { it.pct }.joinToString { "${it.id} ${it.record}(${it.rating})" })
            Honors.season(c, c.season)?.awards?.forEach { a -> println("${a.award}: ${a.winner.name} ${a.winner.pos} ${a.winner.teamId} ${a.winner.line}") }
            val json = SaveCodec.encode(c); println("save ${json.length / 1024} KB"); SaveCodec.decode(json)
            println("NEWS\n" + c.news.take(30).joinToString("\n"))
            t = System.currentTimeMillis()
            SeasonEngine.runOffseason(c, null)
            println("offseason ${System.currentTimeMillis() - t}ms; roster ${c.roster.size} cap ${FrontOffice.spaceK(c, c.userTeamId)}")
            println("WIRE\n" + c.office.wire.take(25).joinToString("\n"))
            println("NEWS\n" + c.news.take(30).joinToString("\n"))
            println("sizes " + c.teams.map { "${it.id}:${FrontOffice.rosterOf(c, it.id).size}:${FrontOffice.spaceK(c, it.id) / 1000}" })
            println("ratings " + c.teams.sortedByDescending { it.rating }.map { "${it.id}:${it.rating}/${it.offense}/${it.defense}" })
        }
        println("STORIES\n" + c.desk.stories.take(70).joinToString("\n") { "[${it.weekLabel}] ${it.category}: ${it.headline} -- ${it.body}" })
    }
}
