package com.pocketcoach.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.pocketcoach.app.ui.*
import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.Stage
import com.pocketcoach.engine.model.TeamTheme
import com.pocketcoach.engine.season.*
import org.junit.Rule
import org.junit.Test

/** Super Bowl week, NFL Honors, the Pro Bowl Games and Hall of Fame day. */
class BigStageScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(softButtons = false))

    private val act = HubActions(go = {}, update = {}, advanceWeek = {})

    private fun week(): Career {
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "cle", Role.HC, Difficulty.NORMAL, 8)
        var guard = 0
        while (!BigStage.isWeek(c) && guard++ < 40) SimAhead.simWeek(c)
        return c
    }

    private fun inIt(c: Career) = c.also {
        val g = BigStage.superBowl(c)!!
        c.schedule.remove(g)
        c.schedule += ScheduledGame(g.week, "cle", if (g.involves("cle")) g.opponentOf("cle") else listOf(g.homeId, g.awayId).first { c.info(it).conference == "NFC" }, false, g.label, neutral = true, venue = g.venue, city = g.city, date = g.date)
    }

    private fun picked(c: Career) = c.also {
        c.schedule.removeAll { it.label == Postseason.DIVISIONAL && c.info(it.homeId).conference == "AFC" }
        c.schedule += ScheduledGame(c.week - 2, "kc", "cle", false, Postseason.DIVISIONAL, homeScore = 24, awayScore = 20)
    }

    private fun shot(name: String, c: Career, content: @Composable () -> Unit) = paparazzi.snapshot(name) {
        AppTheme.use(TeamTheme.of(c.userTeam))
        PocketCoachTheme {
            CompositionLocalProvider(LocalStudio provides true, LocalAccent provides Fo.Accent) { Box(Modifier.fillMaxSize().background(Fo.Navy)) { content() } }
        }
    }

    @Test
    fun honorsNightAndTheHub() {
        val c = week()
        shot("hub", c) { HubShell(c, HubTab.WEEK, act, 0) { WeekTab(c, act, 0) } }
        repeat(4) { HonorsNight.openNext(c) }
        shot("honors", c) { HonorsNightContent(c, act) {} }
        HonorsNight.finish(c)
        shot("honors_done", c) { HonorsNightContent(c, act) {} }
        shot("probowl_watch", c) { ProBowlContent(c, act) {} }
        ProBowl.finishWithoutYou(c)
        shot("probowl_final", c) { ProBowlContent(c, act) {} }
    }

    @Test
    fun superBowlWeek() {
        val c = inIt(week())
        shot("hub_in_it", c) { HubShell(c, HubTab.WEEK, act, 0) { WeekTab(c, act, 0) } }
        SuperBowlWeek.chooseExtraWeek(c, ExtraWeek.INSTALL)
        SuperBowlWeek.answer(c, 0, 0)
        shot("prep", c) { SuperBowlWeekContent(c, act) {} }
    }

    @Test
    fun proBowl() {
        val c = picked(week())
        shot("skills", c) { ProBowlContent(c, act) {} }
        while (ProBowl.nextEvent(c) != null) ProBowl.playSkill(c, ProBowl.candidates(c, "AFC", ProBowl.nextEvent(c)!!).first().name)
        shot("feature", c) { ProBowlContent(c, act) {} }
        ProBowl.feature(c, ProBowl.targets(c, "AFC").first().name)
        ProBowl.kickOff(c)
        ProBowl.callOffense(c, FlagOffense.QUICK)
        ProBowl.callOffense(c, FlagOffense.QUICK)
        shot("calls", c) { ProBowlContent(c, act) {} }
        shot("large_text", c) {
            val d = androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 1.5f)) { ProBowlContent(c, act) {} }
        }
    }

    @Test
    fun hallOfFame() {
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "cle", Role.HC, Difficulty.NORMAL, 8)
        repeat(10) { i -> c.history += SeasonRecord(c.season - 10 + i, "cle", Role.HC, 12, 5, if (i in 3..4) "Super Bowl champion" else "Missed the playoffs", 1, 2) }
        fun legend(name: String, team: String) = c.honors.legacies.add(Legacy("$team|$name|QB", Position.QB, c.season - 15, c.season - 6, Stage.VETERAN, honors = mutableListOf("${c.season - 8} MVP"), mvps = 2, allProFirst = 3, allPro = 4,
            majorAwards = 2, proBowls = 7, done = true, finalSeason = c.season - 6, clubs = mutableMapOf(team to 9), hallOfFame = true))
        legend("Sam Carter", "cle"); legend("Will Boone", "kc")
        c.honors.hall += HallEntry(c.season + 1, "Sam Carter", "cle", "QB", "2011-20", "2x MVP, 3x first-team All-Pro, 7 Pro Bowls")
        c.honors.hall += HallEntry(c.season + 1, "Will Boone", "kc", "QB", "2011-20", "2x MVP, 3x first-team All-Pro, 7 Pro Bowls")
        c.phase = SeasonPhase.OFFSEASON
        c.offseasonStep = OffseasonStep.SUMMER
        shot("hall", c) { HallDayContent(c, act) {} }
        val y = Retirement.retire(c, 5)!!
        shot("induction", c) { InductionContent(y, {}) { _, _ -> } }
        HallDay.give(y, "Sam Carter", listOf(Thanks.PLAYERS, Thanks.FANS, Thanks.DOUBTERS))
        shot("induction_speech", c) { InductionContent(y, {}) { _, _ -> } }
    }
}
