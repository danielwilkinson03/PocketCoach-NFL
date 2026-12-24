package com.pocketcoach.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.pocketcoach.app.ui.AppTheme
import com.pocketcoach.app.ui.DraftRoadPage
import com.pocketcoach.app.ui.DraftStep
import com.pocketcoach.app.ui.Fo
import com.pocketcoach.app.ui.HubActions
import com.pocketcoach.app.ui.LocalAccent
import com.pocketcoach.app.ui.LocalStudio
import com.pocketcoach.app.ui.PocketCoachTheme
import com.pocketcoach.app.ui.ProspectPage
import com.pocketcoach.app.ui.RoadView
import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.TeamTheme
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.Draft
import com.pocketcoach.engine.season.DraftCalls
import com.pocketcoach.engine.season.PreDraft
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.SimAhead
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The road to the draft (pro days, visits, rumors, mock drafts), a prospect you've met, and clubs calling on draft night. */
class DraftRoadScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(softButtons = false))

    private val act = HubActions(go = {}, update = {}, advanceWeek = {})

    private fun shot(c: Career, name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) {
        AppTheme.use(TeamTheme.of(c.userTeam))
        PocketCoachTheme {
            CompositionLocalProvider(LocalStudio provides true, LocalAccent provides Fo.Accent) {
                Box(Modifier.fillMaxSize().background(Fo.Navy)) { content() }
            }
        }
    }

    @Test
    fun roadToTheDraft() {
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "chi", Role.HC, Difficulty.NO_FIRING, 8)
        var guard = 0
        while (c.phase != SeasonPhase.REVIEW && guard++ < 30) SimAhead.simWeek(c)
        SeasonEngine.reviewSeason(c)
        SeasonEngine.beginOffseason(c, null)
        PreDraft.attend(c, PreDraft.proDays(c).first().college)
        val met = c.road.loves.values.flatten().first()
        Draft.toggleBoard(c, met)
        PreDraft.workout(c, met)
        repeat(8) { PreDraft.visit(c, it) }
        PreDraft.visit(c, met)
        fun page(v: RoadView, name: String) = shot(c, name) { DraftRoadPage(c, act, 0, v, Screen.Offseason) }
        page(RoadView.PRO_DAYS, "pro_days")
        page(RoadView.VISITS, "visits")
        shot(c, "prospect_met") { ProspectPage(c, Draft.prospect(c, met)!!, act, Screen.Offseason) }
        while (!c.draft.started) SeasonEngine.advanceOffseason(c)
        page(RoadView.RUMORS, "rumors")
        page(RoadView.MOCKS, "mocks")
        guard = 0
        while (guard++ < 30 && !c.draft.done) {
            Draft.runToYou(c)
            if (DraftCalls.waiting(c).isNotEmpty()) break
            Draft.autoPick(c)
        }
        assertTrue("a club calls at some point", DraftCalls.waiting(c).isNotEmpty())
        shot(c, "phone_ringing") { Column(Modifier.fillMaxSize()) { DraftStep(c, act, 0) {} } }
        Draft.finishAll(c)
        page(RoadView.MOCKS, "mocks_scored")
    }
}
