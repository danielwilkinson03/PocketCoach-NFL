package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Award
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.Honors
import com.pocketcoach.engine.season.NationalStats
import com.pocketcoach.engine.season.RecordMark
import com.pocketcoach.engine.season.RecordScope
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.Stat
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class HonorsTest {
    private val pack = DataPackLoader.load()

    private fun playSeason(c: Career) {
        var guard = 0
        while (c.phase != SeasonPhase.REVIEW && guard++ < 40) {
            if (c.userGameThisWeek() == null) { SeasonEngine.endWeek(c); continue }
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, true))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        }
        SeasonEngine.reviewSeason(c)
    }

    @Test
    fun realHistoryShipsInTheDataPack() {
        val h = Honors.history
        assertTrue(h.mvp.size >= 65, "mvp winners: ${h.mvp.size}")
        assertEquals("Matthew Stafford", h.mvp.first { it.year == 2025 }.name)
        assertEquals(5477, Honors.realRecord(RecordScope.SEASON, Stat.PASS_YDS)!!.value)
        // Every MVP club in FBS maps to a team in the pack.
        h.mvp.filter { it.teamId.isNotBlank() }.forEach { w -> assertTrue(pack.teams.any { it.id == w.teamId }, w.club) }
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "phi", Role.HC, Difficulty.NORMAL, 3)
        val ring = Honors.ringFor(c, "phi")
        assertTrue(ring.any { it.name == "Norm Van Brocklin" }, ring.joinToString { it.name })
    }

}

class HonorsSaveMigrationTest {
}
