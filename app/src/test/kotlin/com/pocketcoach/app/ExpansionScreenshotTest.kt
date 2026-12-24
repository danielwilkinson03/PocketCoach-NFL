package com.pocketcoach.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.pocketcoach.app.ui.AppTheme
import com.pocketcoach.app.ui.ExpansionDraftContent
import com.pocketcoach.app.ui.Fo
import com.pocketcoach.app.ui.HubActions
import com.pocketcoach.app.ui.LeagueMapContent
import com.pocketcoach.app.ui.LocalAccent
import com.pocketcoach.app.ui.LocalStudio
import com.pocketcoach.app.ui.PocketCoachTheme
import com.pocketcoach.app.ui.RankingsTab
import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.TeamTheme
import com.pocketcoach.engine.season.OffseasonStep
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.Expansion
import com.pocketcoach.engine.season.GrowthPace
import com.pocketcoach.engine.season.MoveTalk
import com.pocketcoach.engine.season.OfferStatus
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.SeasonPhase
import org.junit.Rule
import org.junit.Test

/** The league map and the expansion draft, from both sides of the table. */
class ExpansionScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(softButtons = false))

    private fun career(team: String) = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, team, Role.HC, Difficulty.NO_FIRING, 42).also { it.growth.pace = GrowthPace.SOON }

    /** The offseason of the expansion draft, without playing the two seasons before it. */
    private fun draftCareer(take: Boolean): Career {
        val c = career("jax")
        c.phase = SeasonPhase.REVIEW
        SeasonEngine.runOffseason(c, null)
        c.phase = SeasonPhase.REVIEW
        SeasonEngine.reviewSeason(c)
        val offer = c.offers.first { Expansion.isNew(c, it.teamId) }.also { it.status = OfferStatus.OFFERED }
        SeasonEngine.beginOffseason(c, if (take) offer else null)
        return c
    }

    @Composable
    private fun Studio(c: Career, content: @Composable () -> Unit) {
        AppTheme.use(TeamTheme.of(c.userTeam))
        PocketCoachTheme {
            CompositionLocalProvider(LocalStudio provides true, LocalAccent provides Fo.Accent) { Box(Modifier.fillMaxSize().background(Fo.Navy)) { content() } }
        }
    }

    @Test
    fun ownerWantsToMove() {
        val c = career("jax").also { it.phase = SeasonPhase.OFFSEASON; it.offseasonStep = OffseasonStep.RESIGN }
        c.growth.talk = MoveTalk(2027, listOf("x_stl", "x_san", "x_tor"))
        paparazzi.snapshot { Studio(c) { LeagueMapContent(c, {}, {}, {}) } }
    }

    @Test
    fun mapAfterChanges() {
        val c = draftCareer(take = false)
        Expansion.move(c, "ten", "x_por", 0)
        Expansion.move(c, "jax", "x_tor", 0)
        Expansion.finishDraft(c)
        paparazzi.snapshot { Studio(c) { LeagueMapContent(c, {}, {}, {}) } }
    }

    @Test
    fun protectYourPlayers() {
        val c = draftCareer(take = false)
        paparazzi.snapshot { Studio(c) { ExpansionDraftContent(c, 0, {}, {}) } }
    }

    @Test
    fun pickYourTeam() {
        val c = draftCareer(take = true)
        Expansion.runToYou(c)
        repeat(4) { Expansion.autoPick(c) }
        paparazzi.snapshot { Studio(c) { ExpansionDraftContent(c, 0, {}, {}) } }
    }

    @Test
    fun draftResults() {
        val c = draftCareer(take = false)
        Expansion.finishDraft(c)
        paparazzi.snapshot { Studio(c) { ExpansionDraftContent(c, 0, {}, {}) } }
    }

    @Test
    fun fiveClubDivision() {
        val c = draftCareer(take = true)
        paparazzi.snapshot { Studio(c) { RankingsTab(c, HubActions(go = {}, update = {}, advanceWeek = {})) } }
    }
}
