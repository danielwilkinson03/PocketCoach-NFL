package com.pocketcoach.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams
import com.pocketcoach.app.ui.*
import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.TeamTheme
import com.pocketcoach.engine.season.*
import com.pocketcoach.engine.sim.PlayMode
import org.junit.Rule
import org.junit.Test

/** The preseason and Hard Knocks screens. New England has the real 2027 show. */
class SummerScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(softButtons = false, screenHeight = 5600),
        maxPercentDifference = 1.0,
    )

    private val act = HubActions(go = {}, update = {}, advanceWeek = {})

    private fun shot(c: Career, name: String, content: @Composable ColumnScope.() -> Unit) = paparazzi.snapshot(name) {
        AppTheme.use(TeamTheme.of(c.userTeam))
        PocketCoachTheme {
            CompositionLocalProvider(LocalStudio provides true, LocalAccent provides Fo.Accent) {
                Box(Modifier.fillMaxSize().background(Fo.Navy)) { Column(Modifier.fillMaxSize()) { content() } }
            }
        }
    }

    @Test
    fun summer() {
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "ne", Role.HC, Difficulty.NO_FIRING, 8)
        c.phase = SeasonPhase.REVIEW
        SeasonEngine.beginOffseason(c, null)
        while (c.offseasonStep != OffseasonStep.CAMP) SeasonEngine.advanceOffseason(c)
        shot(c, "show_camp") { HardKnocksContent(c, HardKnocks.yours(c)!!, act) }
        SeasonEngine.advanceOffseason(c)
        shot(c, "preseason_first") { OffseasonStrip(c.offseasonStep); HardKnocksBar(c) {}; PreseasonContent(c, act, { _, _ -> }) {} }
        repeat(2) { i ->
            if (i == 1) Preseason.bubble(c).last().let { Preseason.toggleLongLook(c, it.first.id) }
            val sim = Preseason.start(c, PlayMode.QUICK_SIM, false, false)!!
            sim.simToEnd()
            if (i == 1) shot(c, "game_grades") { PreseasonGradesCard(c, sim) }
            Preseason.finishGame(c, sim)
        }
        HardKnocks.answer(c, 0)
        Preseason.toggleHoldOut(c, Preseason.stars(c).first().id)
        Preseason.nextGame(c)!!.plan = com.pocketcoach.engine.sim.StarterPlan.SERIES
        shot(c, "preseason_last") { OffseasonStrip(c.offseasonStep); HardKnocksBar(c) {}; PreseasonContent(c, act, { _, _ -> }) {} }
        SeasonEngine.advanceOffseason(c)
        shot(c, "preseason_cuts") { HardKnocksBar(c) {}; CutsStep(c, act, 0) {} }
        shot(c, "show_cutdown") { HardKnocksContent(c, HardKnocks.yours(c)!!, act) }
    }
}
