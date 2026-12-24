package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.RulesCommittee
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.sim.FourthDownChoice
import com.pocketcoach.engine.sim.GameRules
import com.pocketcoach.engine.sim.GameSetup
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.GameStart
import com.pocketcoach.engine.sim.PlayKind
import com.pocketcoach.engine.sim.PlayMode
import com.pocketcoach.engine.sim.Pending
import com.pocketcoach.engine.sim.TeamFactory
import com.pocketcoach.engine.sim.TeamSide
import com.pocketcoach.engine.sim.Tempo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RulesCommitteeTest {
    private val pack = DataPackLoader.load()
    private val texas = pack.teams.first { it.id == "kc" }
    private val oregon = pack.teams.first { it.id == "det" }

    private fun setup(seed: Long, rules: GameRules, start: GameStart? = null, user: Boolean = true, mode: PlayMode = PlayMode.FULL) = GameSetup(
        TeamFactory.aiTeam(texas, 1L, 2026, idBase = 100_000), TeamFactory.aiTeam(oregon, 1L, 2026, idBase = 200_000),
        TeamSide.AWAY, user, user, user, mode, seed, start = start, rules = rules,
    )

    /** Play a game: the user calls simple plays and always goes for it on 4th down. */
    private fun play(g: GameSim, onStep: (GameSim, Pending) -> Unit = { _, _ -> }) {
        var steps = 0
        while (!g.isOver && steps++ < 3000) {
            val p = g.pending()
            onStep(g, p)
            when (p) {
                is Pending.OffenseCall -> g.submitOffense("slants", false, Tempo.NORMAL, 3)
                is Pending.DefenseCall -> g.submitDefense("gl_62", 3)
                is Pending.FourthDown -> g.decideFourth(FourthDownChoice.GO)
                is Pending.Pat -> g.decidePat(com.pocketcoach.engine.sim.PatChoice.KICK)
                is Pending.Kickoff -> g.decideKickoff(com.pocketcoach.engine.sim.KickoffChoice.DEEP)
                else -> g.simNext(false)
            }
        }
        assertTrue(g.isOver)
    }

    @Test
    fun longerExtraPointIsMissedMoreOften() {
        fun missRate(rules: GameRules): Double {
            var kicks = 0; var misses = 0
            for (seed in 0 until 120L) {
                val g = GameSim(setup(seed, rules, user = false, mode = PlayMode.QUICK_SIM))
                g.simToEnd()
                g.plays.filter { it.text.startsWith("Extra point") }.forEach { kicks++; if (it.text.contains("NO GOOD")) misses++ }
            }
            return misses.toDouble() / kicks
        }
        val short = missRate(GameRules())
        val long = missRate(GameRules(patSnapFrom = 25))
        assertTrue(short in 0.02..0.09, "33-yard extra points are good about 95% of the time ($short)")
        assertTrue(long > short * 1.4 && long > short + 0.015 && long < 0.25, "43-yard extra points miss more ($short vs $long)")
    }

    @Test
    fun vetoKeepsTheOldRule() {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "kc", Role.HC, Difficulty.NORMAL, 7)
        var season = 2026
        while (RulesCommittee.meet(c) == null) { c.season = ++season }
        val (proposal, st) = assertNotNull(RulesCommittee.pending(c))
        RulesCommittee.setVeto(c, true)
        assertTrue(st.vetoed)
        val before = c.rulebook.rules
        RulesCommittee.enact(c)
        assertEquals(before, c.rulebook.rules)
        assertEquals(proposal.id, c.rulebook.history.last().id)
        assertFalse(c.rulebook.history.last().adopted)
        assertEquals(null, c.rulebook.proposal)
    }

    @Test
    fun aFullOffseasonEnactsTheProposal() {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "kc", Role.HC, Difficulty.NORMAL, 5)
        // Skip to an offseason with a proposal by moving the calendar (no need to play the games).
        c.rulebook.proposal = com.pocketcoach.engine.season.RuleProposalState("touchback_30", c.season + 1)
        SeasonEngine.startNextSeason(c)
        assertEquals(30, c.rulebook.rules.kickoffTouchback)
        assertTrue(c.news.any { it.contains("New rule for ${c.season}") })
        // This week's game is played under the new rule.
        while (c.userGameThisWeek() == null) c.week++
        assertEquals(30, SeasonEngine.gameSetup(c, PlayMode.QUICK_SIM, true, false).rules.kickoffTouchback)
    }

    @Test
    fun gameInProgressKeepsItsRules() {
        val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, "kc", Role.HC, Difficulty.NORMAL, 9)
        while (c.userGameThisWeek() == null) c.week++
        SeasonEngine.prepareForGame(c)
        SeasonEngine.startLiveGame(c, PlayMode.FULL, true, false)
        val text = SaveCodec.encode(c)
        val back = SaveCodec.decode(text)
        back.rulebook.rules = GameRules(kickoffTouchback = 35)
        val g = assertNotNull(SeasonEngine.resumeLiveGame(back))
        assertEquals(GameRules(), g.rules)
    }

}
