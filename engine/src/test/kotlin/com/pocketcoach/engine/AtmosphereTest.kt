package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.Atmosphere
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.GameDay
import com.pocketcoach.engine.season.News
import com.pocketcoach.engine.season.NewsCategory
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.KickoffSlot
import com.pocketcoach.engine.sim.PlayMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AtmosphereTest {
    private val pack = DataPackLoader.load()

    private fun career(team: String, role: Role = Role.HC) = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, Difficulty.NO_FIRING, 11)

    private fun playWeek(c: Career) {
        if (c.userGameThisWeek() != null) {
            SeasonEngine.prepareForGame(c)
            val sim = GameSim(SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, false))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        } else SeasonEngine.endWeek(c)
    }

    @Test
    fun colorOutsFollowClubColors() {
        val c = career("was")
        assertEquals("Green-out", Atmosphere.colorOutName(c, "nyj"))
        assertEquals("Blackout", Atmosphere.colorOutName(c, "lv"))
        assertEquals("Orange-out", Atmosphere.colorOutName(c, "den"))
        assertEquals("Gold-out", Atmosphere.colorOutName(c, "pit"))
        assertEquals("Purple-out", Atmosphere.colorOutName(c, "min"))
    }

    @Test
    fun theShowPicksABigGameAndTheNewsAnnouncesIt() {
        val c = career("phi")
        val g = Atmosphere.showGame(c)
        assertNotNull(g)
        assertEquals(1, g.week)
        assertTrue(c.desk.stories.any { it.category == NewsCategory.TOP && it.headline.startsWith("Sunday Countdown heads to") })
        // The preview show goes live from that campus.
        val show = News.previewShow(c)!!
        assertTrue(show.segments.any { it.kicker == "ON SITE" })
    }

    @Test
    fun bigGamesMakeTheCrowdLouder() {
        val c = career("buf")
        val week = Atmosphere.colorOutWeek(c, "buf")!!
        val g = c.schedule.first { it.week == week && it.homeId == "buf" }
        val wx = GameDay.conditions(c, g)
        val loud = GameDay.crowd(c, g, wx, extraBonus = 0.0)
        assertTrue(loud.reasons.any { "-out" in it || "out" in it.lowercase() })
        // Same game with the blackout moved elsewhere is quieter.
        c.atmosphere.colorOut["buf"] = 99
        val calm = GameDay.crowd(c, g, wx, extraBonus = 0.0)
        assertTrue(loud.base > calm.base || loud.base >= 95, "blackout ${loud.base} vs normal ${calm.base}")
    }

    @Test
    fun showGameBetweenRankedTeamsIsFlexedToPrimeTime() {
        val c = career("phi")
        val g = Atmosphere.showGame(c)!!
        val big = Atmosphere.forGame(c, g)
        val bothRanked = (c.ts(g.homeId)?.rank ?: 0) in 1..10 && (c.ts(g.awayId)?.rank ?: 0) in 1..10
        if (!g.neutral && (bothRanked || g.rivalry.isNotBlank())) {
            assertTrue(big.primeTime)
            assertEquals(KickoffSlot.NIGHT, GameDay.conditions(c, g).kickoff)
        }
    }

    @Test
    fun headCoachCanMoveTheColorOutOnce() {
        val c = career("tb")
        val home = c.schedule.filter { it.homeId == "tb" && !it.neutral && it.week <= c.regularWeeks && !it.played }
        val current = Atmosphere.colorOutWeek(c, "tb")
        val other = home.first { it.week != current }
        assertNull(Atmosphere.canMoveColorOut(c, other))
        Atmosphere.moveColorOut(c, other)
        assertEquals(other.week, Atmosphere.colorOutWeek(c, "tb"))
        val third = home.firstOrNull { it.week != other.week }
        if (third != null) assertNotNull(Atmosphere.canMoveColorOut(c, third))
        // A coordinator can't.
        val oc = career("tb", Role.OC)
        assertNotNull(Atmosphere.canMoveColorOut(oc, home.first { it.week != Atmosphere.colorOutWeek(oc, "tb") }))
    }

    @Test
    fun atmosphereSurvivesSaving() {
        val c = career("sf")
        val co = Atmosphere.colorOutWeek(c, "sf")
        val back = SaveCodec.decode(SaveCodec.encode(c))
        assertEquals(co, back.atmosphere.colorOut["sf"])
        assertEquals(c.atmosphere.showSites, back.atmosphere.showSites)
    }

}
