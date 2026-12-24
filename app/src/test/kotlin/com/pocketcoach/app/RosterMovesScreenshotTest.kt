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
import com.pocketcoach.app.ui.DropChoices
import com.pocketcoach.app.ui.Fo
import com.pocketcoach.app.ui.GeneralManagerContent
import com.pocketcoach.app.ui.GmViewLine
import com.pocketcoach.app.ui.HubActions
import com.pocketcoach.app.ui.HubShell
import com.pocketcoach.app.ui.LocalAccent
import com.pocketcoach.app.ui.LocalStudio
import com.pocketcoach.app.ui.OfficeBody
import com.pocketcoach.app.ui.OfficeView
import com.pocketcoach.app.ui.PocketCoachTheme
import com.pocketcoach.app.ui.ProspectPage
import com.pocketcoach.app.ui.SummerContent
import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.TeamTheme
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.Draft
import com.pocketcoach.engine.season.GmSay
import com.pocketcoach.engine.season.GmView
import com.pocketcoach.engine.season.Holdouts
import com.pocketcoach.engine.season.OffseasonStep
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.SimAhead
import com.pocketcoach.engine.season.Waivers
import org.junit.Rule
import org.junit.Test

/** The waiver wire, a holdout, and the GM's say, from a real Chicago career. */
class RosterMovesScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(softButtons = false))

    private val act = HubActions(go = {}, update = {}, advanceWeek = {})

    private fun shot(c: Career, name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) {
        AppTheme.use(TeamTheme.of(c.userTeam))
        PocketCoachTheme { CompositionLocalProvider(LocalStudio provides true, LocalAccent provides Fo.Accent) { Box(Modifier.fillMaxSize().background(Fo.Navy)) { content() } } }
    }

    @Test
    fun rosterMoves() {
        val hub = Screen.Hub(HubTab.OFFICE)
        var c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "chi", Role.HC, Difficulty.NO_FIRING, 8)
        var guard = 0
        while (c.phase != SeasonPhase.REVIEW && guard++ < 40) SimAhead.simWeek(c)
        SeasonEngine.reviewSeason(c)
        SeasonEngine.beginOffseason(c, null)
        while (c.offseasonStep != OffseasonStep.DRAFT) SeasonEngine.advanceOffseason(c)
        Draft.runToYou(c)
        GmSay.state(c).points = 25
        val wild = Draft.available(c).first { it.id > 90 }
        shot(c, "draft_overruled") { ProspectPage(c, wild, act, Screen.Offseason) }
        while (c.offseasonStep != OffseasonStep.SUMMER) SeasonEngine.advanceOffseason(c)
        c.moves.newLeagueYear()
        val i = c.roster.indexOf(c.roster.filter { it.position == Position.WR }.maxBy { it.overall })
        c.roster[i] = c.roster[i].copy(salaryK = 4_000, contractEnd = c.season + 2)
        Holdouts.begin(c, c.roster[i], 70)
        shot(c, "holdout_summer") { Column(Modifier.fillMaxSize()) { SummerContent(c, 0, {}, act) {} } }
        while (c.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(c)
        shot(c, "holdout_roster") { HubShell(c, HubTab.OFFICE, act, 0) { OfficeBody(c, act, 0, OfficeView.ROSTER, {}, hub) } }
        val wire = Waivers.wire(c)
        Waivers.claim(c, wire[1].first.id, Waivers.dropOptions(c, wire[1].first.id).first().id)
        shot(c, "waiver_wire") { HubShell(c, HubTab.OFFICE, act, 0) { OfficeBody(c, act, 0, OfficeView.WAIVERS, {}, hub) } }
        shot(c, "waiver_release_choice") { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { DropChoices(c, wire[0].first.id) {} } }
        Waivers.settle(c)
        shot(c, "waiver_settled") { HubShell(c, HubTab.OFFICE, act, 0) { OfficeBody(c, act, 0, OfficeView.WAIVERS, {}, hub) } }
        shot(c, "gm_page") { GeneralManagerContent(c, {}, {}) }
        shot(c, "gm_views") {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GmViewLine(c, GmView(true, false, "We're giving up too much.")) {}
                GmViewLine(c, GmView(false, true, "We build through the draft. I don't like giving up a first-round pick.")) {}
            }
        }
    }
}
