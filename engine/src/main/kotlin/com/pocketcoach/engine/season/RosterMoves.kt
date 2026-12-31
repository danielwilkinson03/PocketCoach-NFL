package com.pocketcoach.engine.season

import kotlinx.serialization.Serializable

/** Everything saved by the waiver wire ([Waivers]), holdouts ([Holdouts]) and your say with the GM ([GmSay]). */
@Serializable
class RosterMoves(
    var waivers: WaiverState = WaiverState(),
    var holdouts: HoldoutState = HoldoutState(),
    /** Created on first use. */
    var say: SayState? = null,
) {
    /** A new league year (and maybe a new club): last season's wire and holdouts are history. */
    fun newLeagueYear() {
        waivers = WaiverState()
        holdouts = HoldoutState()
    }
}
