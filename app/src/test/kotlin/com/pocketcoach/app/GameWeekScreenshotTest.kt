package com.pocketcoach.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.pocketcoach.app.ui.AppTheme
import com.pocketcoach.app.ui.Fo
import com.pocketcoach.app.ui.HubActions
import com.pocketcoach.app.ui.LocalAccent
import com.pocketcoach.app.ui.LocalStudio
import com.pocketcoach.app.ui.PocketCoachTheme
import com.pocketcoach.app.ui.RestStartersContent
import com.pocketcoach.app.ui.RestStartersPanel
import com.pocketcoach.app.ui.RestTravelNote
import com.pocketcoach.app.ui.RestTravelPanel
import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.TeamTheme
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.GameWeek
import com.pocketcoach.engine.season.RestStarters
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.TravelRest
import org.junit.Rule
import org.junit.Test
import kotlin.random.Random

/** Rest and travel on the home screen, and resting starters in the last week. */
class GameWeekScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(softButtons = false))

    private val act = HubActions(go = {}, update = {}, advanceWeek = {})

    private fun careerAt(week: Int): Career {
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "det", Role.HC, Difficulty.NORMAL, 8)
        val rng = Random(8)
        while (c.week < week) {
            for (g in c.schedule.filter { it.week == c.week }) { SeasonEngine.simOther(c, g, rng); SeasonEngine.applyResult(c, g) }
            c.week++
            GameWeek.weekStart(c)
        }
        return c
    }

    @Composable
    private fun Studio(c: Career, content: @Composable () -> Unit) {
        AppTheme.use(TeamTheme.of(c.userTeam))
        PocketCoachTheme {
            CompositionLocalProvider(LocalStudio provides true, LocalAccent provides Fo.Accent) {
                Box(Modifier.fillMaxSize().background(Fo.Navy)) { content() }
            }
        }
    }

    @Test
    fun restAndTravel() {
        val abroad = careerAt(10)
        TravelRest.setFlyEarly(abroad, true)
        val short = careerAt(12)
        paparazzi.snapshot {
            Studio(abroad) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    RestTravelPanel(abroad, act)
                    RestTravelPanel(short, act)
                    RestTravelNote(short)
                }
            }
        }
    }

    @Test
    fun restStarters() {
        val c = careerAt(18)
        c.gameWeek.locked[c.userTeamId] = 2
        c.gameWeek.resting += c.userGameThisWeek()!!.opponentOf(c.userTeamId)
        paparazzi.snapshot("panel") { Studio(c) { Column(Modifier.padding(16.dp)) { RestStartersPanel(c, act) } } }
        RestStarters.choose(c, RestStarters.Plan.STARS)
        paparazzi.snapshot("screen") { Studio(c) { RestStartersContent(c, act) } }
    }
}
