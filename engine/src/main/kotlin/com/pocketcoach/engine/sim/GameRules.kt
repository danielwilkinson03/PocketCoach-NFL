package com.pocketcoach.engine.sim

import kotlinx.serialization.Serializable

/**
 * The parts of the NFL rulebook a game is played under that the league's competition committee can change over a long
 * career (see [com.pocketcoach.engine.season.RulesCommittee]). The defaults are the real 2026 rules.
 *
 * Saved in the career (and in a game in progress), so new fields need defaults equal to the real 2026 rule.
 */
@Serializable
data class GameRules(
    /** Where a kickoff that reaches the end zone in the air comes out to (yards from the receiving team's goal). */
    val kickoffTouchback: Int = 35,
    /** The extra-point kick is snapped from this yard line (the 15 makes it a 33-yard kick). */
    val patSnapFrom: Int = 15,
    /** Two-point tries are snapped from this yard line. */
    val twoPointFrom: Int = 2,
    /** Length of the regular-season overtime period, in minutes. */
    val otMinutes: Int = 10,
    /** Pushing the ball carrier is legal, so the tush push is a weapon on short yardage. */
    val tushPush: Boolean = true,
    /** Defensive pass interference puts the ball at the spot of the foul (instead of 15 yards at most). */
    val dpiSpotFoul: Boolean = true,
    /** Instead of an onside kick, a team can keep the ball by converting a 4th and 20 from its own 20. */
    val onsideFourthAnd20: Boolean = false,
) {
    /** Length of the extra-point kick: the snap spot plus 10 yards of end zone and the hold. */
    val patDistance get() = patSnapFrom + 18

    /** Where a two-point try starts, in yards from the offense's own goal. */
    val twoPointBallOn get() = 100 - twoPointFrom

    /** Plain-English lines for the rulebook screen. */
    fun summary(): List<Pair<String, String>> = listOf(
        "Kickoffs" to "From the 35. Must land between the goal line and the 20, and be returned",
        "Kickoff touchback" to "Ball at the $kickoffTouchback (the $ROLLED_TOUCHBACK if it lands in play first)",
        "Getting the ball back" to if (onsideFourthAnd20) "Convert a 4th and 20 from your own 20" else "A declared onside kick",
        "Extra point" to "Snapped from the $patSnapFrom ($patDistance-yard kick)",
        "Two-point try" to "From the $twoPointFrom",
        "Overtime" to "Regular season: one $otMinutes-minute period, both teams get the ball, and it can end in a tie. Playoffs: 15-minute periods until somebody wins",
        "Pass interference" to if (dpiSpotFoul) "Ball at the spot of the foul, first down" else "15 yards at most, first down",
        "Tush push" to if (tushPush) "Legal" else "Banned: nobody may push the runner",
        "Two-minute warning" to "Clock stops at 2:00 of each half",
    )

    companion object {
        /** The real 2026 NFL rules. */
        val REAL_2026 = GameRules()

        /** A kickoff out of bounds, or one that comes down short of the landing zone. */
        const val BAD_KICKOFF_SPOT = 40
        /** A kickoff that lands in the landing zone and is downed in the end zone. */
        const val ROLLED_TOUCHBACK = 20

        fun ordinal(n: Int) = when (n) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${n}th" }
    }
}
