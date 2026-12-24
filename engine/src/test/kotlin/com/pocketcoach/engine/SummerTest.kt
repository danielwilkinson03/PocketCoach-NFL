package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.*
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import com.pocketcoach.engine.sim.StarterPlan
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SummerTest {
    private val pack = DataPackLoader.load()

    /** A career at the start of the preseason, after a real offseason (no season played). */
    private fun atStep(step: OffseasonStep, team: String = "chi", role: Role = Role.HC, seed: Long = 5): Career {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, Difficulty.NO_FIRING, seed)
        c.phase = SeasonPhase.REVIEW
        SeasonEngine.beginOffseason(c, null)
        while (c.offseasonStep != step) SeasonEngine.advanceOffseason(c)
        return c
    }

    private fun starters(c: Career) = Position.entries.filter { it != Position.K && it != Position.P }.flatMap { pos ->
        c.roster.filter { it.position == pos && it.available }.sortedByDescending { it.overall }.take(com.pocketcoach.engine.data.RosterGen.startersAt(pos))
    }

    private fun play(c: Career): GameSim = Preseason.start(c, PlayMode.QUICK_SIM, false, false)!!.also { it.simToEnd(); Preseason.finishGame(c, it) }

    @Test
    fun threeGamesOutsideTheDivisionBeforeTheCuts() {
        for ((team, homes) in listOf("chi" to 2, "buf" to 1)) {
            val c = atStep(OffseasonStep.PRESEASON, team)
            val s = Preseason.state(c)!!
            assertEquals(3, s.games.map { it.opponentId }.distinct().size)
            assertTrue(s.games.none { c.info(it.opponentId).division == c.userTeam.division })
            assertEquals(homes, s.games.count { it.home }, "$team: nine season home games in 2027 means one here")
            assertEquals(listOf("2027-08-14", "2027-08-21", "2027-08-28"), s.games.map { it.date })
        }
    }

    @Test
    fun startersFollowThePlanAndHeldOutPlayersNeverPlay() {
        val c = atStep(OffseasonStep.PRESEASON)
        val first = starters(c).map { it.id }
        val star = Preseason.stars(c).first().id
        Preseason.setPlan(c, StarterPlan.SIT)
        val g1 = Preseason.nextGame(c)!!
        play(c)
        // Thin spots pad the third string from the top, so a starter may still see a few late snaps.
        val sat = first.sumOf { g1.snaps[it] ?: 0 }
        Preseason.setPlan(c, StarterPlan.HALF)
        Preseason.toggleHoldOut(c, star)
        val look = Preseason.bubble(c).last().first
        Preseason.toggleLongLook(c, look.id)
        val g2 = Preseason.nextGame(c)!!
        play(c)
        val half = first.sumOf { g2.snaps[it] ?: 0 }
        println("starter snaps: sat $sat, half $half; look ${g2.snaps[look.id]}; ${Preseason.result(g1)} ${Preseason.result(g2)}")
        assertTrue(half > sat * 4, "a half of work is far more than sitting: $half vs $sat")
        assertNull(g2.snaps[star])
        assertTrue((g2.snaps[look.id] ?: 0) >= 8, "the longer look gets him on the field")
    }

    @Test
    fun theCoordinatorDoesNotSetThePlan() {
        val c = atStep(OffseasonStep.PRESEASON, role = Role.OC)
        Preseason.setPlan(c, StarterPlan.HALF)
        assertEquals(StarterPlan.SERIES, Preseason.nextGame(c)!!.plan)
        assertTrue(Preseason.stars(c).all { it.position.side == com.pocketcoach.engine.model.Side.OFFENSE })
    }

    @Test
    fun aGameInProgressResumesAfterSaving() {
        val c = atStep(OffseasonStep.PRESEASON)
        val sim = Preseason.start(c, PlayMode.FULL, false, false)!!
        repeat(60) { sim.simNext(false) }
        Preseason.record(c, sim)
        val again = assertNotNull(Preseason.resume(SaveCodec.decode(SaveCodec.encode(c))))
        assertEquals(sim.plays.size, again.plays.size)
        assertEquals(sim.log.takeLast(5), again.log.takeLast(5))
    }

    /** Your deep camp roster against theirs: over many games neither side has a built-in edge. */
    @Test
    fun preseasonGamesAreFair() {
        var margin = 0; var points = 0; var n = 0; var hurt = 0
        for (team in listOf("chi", "buf", "ten", "ari", "kc", "nyg", "gb", "lv", "atl", "sf")) {
            val c = atStep(OffseasonStep.PRESEASON, team)
            for (g in Preseason.state(c)!!.games) {
                val base = Preseason.setup(c, g, PlayMode.QUICK_SIM, false, false)
                repeat(6) { i ->
                    val sim = GameSim(base.copy(home = base.home.copyForSim(), away = base.away.copyForSim(), seed = g.seed + i)).also { it.simToEnd() }
                    margin += sim.score(sim.userSide) - sim.score(sim.userSide.other()); points += sim.homeScore + sim.awayScore; n++
                    hurt += sim.injuries.count { it.side == sim.userSide && it.weeks > 0 }
                }
            }
        }
        println("margin %.1f, points %.1f, hurt %.2f a game".format(margin.toDouble() / n, points.toDouble() / n, hurt.toDouble() / n))
        assertTrue(kotlin.math.abs(margin.toDouble() / n) < 5.0)
        assertTrue(points.toDouble() / n in 30.0..52.0)
    }

    @Test
    fun tiesStandInThePreseason() {
        val c = atStep(OffseasonStep.PRESEASON)
        val g = Preseason.nextGame(c)!!
        val base = Preseason.setup(c, g, PlayMode.QUICK_SIM, false, false)
        var ties = 0
        for (i in 1..80) {
            val sim = GameSim(base.copy(home = base.home.copyForSim(), away = base.away.copyForSim(), seed = i.toLong()))
            sim.simToEnd()
            assertEquals(0, sim.overtime)
            if (sim.homeScore == sim.awayScore) ties++
        }
        println("ties $ties of 80")
        assertTrue(ties > 0, "with no overtime some of 80 games end level")
    }

    @Test
    fun rustInjuriesAndTraitsCarryIntoTheSeason() {
        val rested = atStep(OffseasonStep.PRESEASON)
        repeat(3) { Preseason.setPlan(rested, StarterPlan.SIT); play(rested) }
        val sharp = atStep(OffseasonStep.PRESEASON)
        repeat(3) { Preseason.setPlan(sharp, StarterPlan.HALF); play(sharp) }
        val rustyA = Preseason.rustyStarters(rested).size
        val rustyB = Preseason.rustyStarters(sharp).size
        println("rusty: rested $rustyA, sharp $rustyB")
        assertTrue(rustyA >= 12 && rustyB <= 4)
        val hidden = sharp.roster.filter { !it.devTraitRevealed }.map { it.id }.toSet()
        SeasonEngine.advanceOffseason(sharp)
        assertEquals(OffseasonStep.CUTS, sharp.offseasonStep)
        assertTrue(sharp.roster.any { it.id in hidden && it.devTraitRevealed }, "someone showed what kind of developer he is")
        // A long injury from August is still there in September.
        val hurt = starters(sharp).first()
        sharp.roster.replaceAll { if (it.id == hurt.id) it.copy(injuryWeeks = 4, injuryType = com.pocketcoach.engine.model.InjuryType.entries.first { t -> !t.seasonEnding }) else it }
        while (sharp.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(sharp)
        assertEquals(3, sharp.roster.first { it.id == hurt.id }.injuryWeeks)
        while (rested.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(rested)
        assertTrue(rested.roster.count { it.energy == Preseason.RUSTY_ENERGY } >= 10)
        assertTrue(rested.summerCamp.preseason!!.games.all { it.grades.isEmpty() }, "the save stays small")
        assertEquals(53, FrontOffice.active(rested).size)
    }

    // ---------- Hard Knocks ----------

    /** Run only the show's yearly pick for [years] summers. */
    private fun summers(seed: Long, team: String, years: Int): List<Pair<Int, String>> {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, Role.HC, Difficulty.NO_FIRING, seed)
        c.phase = SeasonPhase.OFFSEASON
        return (1..years).map {
            c.history += SeasonRecord(c.season, team, Role.HC, 9, 8, "", 1, 1)
            HardKnocks.choose(c)
            (c.season + 1 to c.summerCamp.show!!.clubId).also { c.season++ }
        }
    }

    @Test
    fun theShowComesOnlyInSomeYears() {
        var mine = 0; var total = 0; var never = 0
        for (seed in 1L..60L) {
            val picks = summers(seed, "gb", 20)
            assertEquals("ne", picks.first { it.first == 2027 }.second, "the real club for 2027")
            val years = picks.filter { it.second == "gb" }.map { it.first }
            years.zipWithNext { a, b -> assertTrue(b - a > HardKnocks.REST_YEARS, "eight summers off: $years") }
            for ((y, id) in picks) assertTrue(picks.none { it.second == id && it.first in y - 8 until y }, "$id twice within eight summers")
            mine += years.size; total += picks.size; if (years.isEmpty()) never++
        }
        println("yours in $mine of $total summers; $never of 60 careers never")
        assertTrue(mine * 100 / total in 4..12, "some summers, not every one")
    }

    @Test
    fun aNewHeadCoachIsLeftAlone() {
        val c = atStep(OffseasonStep.SUMMER, "gb")
        assertFalse(HardKnocks.eligible(c, "gb"), "no season as head coach there yet")
        c.history += SeasonRecord(c.season, "gb", Role.HC, 9, 8, "", 1, 1)
        assertTrue(HardKnocks.eligible(c, "gb"))
        assertFalse(HardKnocks.eligible(c, "buf"), "Buffalo was on in 2025")
    }

    @Test
    fun aSummerOnTheShow() {
        // New England has the 2027 show.
        fun run(access: CameraAccess, choice: Int): Career {
            val c = atStep(OffseasonStep.SUMMER, "ne")
            assertNotNull(HardKnocks.yours(c))
            HardKnocks.setAccess(c, access)
            SeasonEngine.advanceOffseason(c)
            assertEquals(1, HardKnocks.yours(c)!!.episodes.size)
            HardKnocks.answer(c, choice)
            SeasonEngine.advanceOffseason(c)
            repeat(3) { play(c); assertNotNull(HardKnocks.pending(c)); HardKnocks.answer(c, choice) }
            SeasonEngine.advanceOffseason(c)
            HardKnocks.answer(c, choice)
            val s = SaveCodec.decode(SaveCodec.encode(c)).let { HardKnocks.yours(it)!! }
            assertEquals(5, s.episodes.size)
            assertEquals(5, s.episodes.map { it.key }.distinct().size, "five different requests")
            if (choice == 0) s.episodes.forEach { e -> println("${e.number} ${e.title}\n  " + e.scenes.joinToString("\n  ") + "\n  > ${e.ask}") }
            SeasonEngine.advanceOffseason(c)
            assertEquals(SeasonPhase.REGULAR, c.phase)
            println("$access: buzz ${c.summerCamp.show!!.buzz} strain ${c.summerCamp.show!!.strain} fans ${c.fans.mood} chem ${c.chemistry} ${c.summerCamp.show!!.finale}")
            return c
        }
        val open = run(CameraAccess.ALL, 0)
        val closed = run(CameraAccess.TIGHT, 2)
        assertTrue(open.fans.mood > closed.fans.mood, "more fans with open doors")
        assertTrue(open.chemistry < closed.chemistry, "and more distraction")
        assertTrue(open.tickets.seasonTickets >= closed.tickets.seasonTickets)
    }

    @Test
    fun skippingEverythingStillReachesTheSeason() {
        val c = atStep(OffseasonStep.SUMMER, "ne", Role.DC)
        while (c.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(c)
        assertTrue(c.summerCamp.show!!.finale.isNotEmpty())
        assertTrue(c.summerCamp.show!!.episodes.all { it.staffAnswered })
    }

    @Test
    fun theOldSaveStillLoads() {
        val f = File("src/test/resources/saves/nfl-v1.json.gz")
        val c = SaveCodec.decode(java.util.zip.GZIPInputStream(f.inputStream()).use { it.readBytes().decodeToString() })
        assertNull(c.summerCamp.preseason)
        assertNull(c.summerCamp.show)
    }
}
