package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.season.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Final QA, December 2026: after six or so seasons your staff could cut to 53 and still start the year over the cap. */
class QaUserCapRegressionTest {
    @Test
    fun yourClubNeverStartsASeasonOverTheCap() {
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "chi", Role.HC, Difficulty.NO_FIRING, 9)
        c.growth.pace = GrowthPace.SOON
        repeat(7) {
            LeagueMeasure.playSeason(c)
            SeasonEngine.beginOffseason(c, null)
            while (c.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(c)
            assertTrue(FrontOffice.spaceK(c, c.userTeamId) >= 0, "${c.season}: ${FrontOffice.spaceK(c, c.userTeamId)}")
            assertEquals(53, FrontOffice.active(c).size)
        }
    }
}
