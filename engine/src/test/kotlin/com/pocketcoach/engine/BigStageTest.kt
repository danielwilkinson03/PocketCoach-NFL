package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.Side
import com.pocketcoach.engine.model.Stage
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.*
import com.pocketcoach.engine.sim.*
import kotlin.test.*

/** Super Bowl week, the Pro Bowl Games, NFL Honors night and Hall of Fame day. */
class BigStageTest {
    private fun career(id: String = "det", seed: Long = 8, role: Role = Role.HC) = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, id, role, Difficulty.NORMAL, seed)

    /** Plays until the Super Bowl is the only game left. */
    private fun toSuperBowlWeek(c: Career): Career {
        var guard = 0
        while (!BigStage.isWeek(c) && guard++ < 40) LeagueMeasure.playWeek(c)
        assertTrue(BigStage.isWeek(c), "every club gets Super Bowl week")
        return c
    }

    /** Puts your club in the Super Bowl. */
    private fun inIt(c: Career): Career {
        val g = BigStage.superBowl(c)!!
        if (!g.involves(c.userTeamId)) {
            c.schedule.remove(g)
            val foe = if (c.info(g.homeId).conference == c.userTeam.conference) g.awayId else g.homeId
            c.schedule += ScheduledGame(g.week, c.userTeamId, foe, false, g.label, neutral = true, venue = g.venue, city = g.city, date = g.date, time = g.time)
        }
        return c
    }

    /** Makes your club the best one that lost in the divisional round. */
    private fun picked(c: Career): Career {
        c.schedule.filter { it.label == Postseason.DIVISIONAL && it.involves(c.userTeamId) }.forEach { c.schedule.remove(it) }
        val mine = c.userTeam.conference
        c.schedule.removeAll { it.label == Postseason.DIVISIONAL && c.info(it.homeId).conference == mine }
        val foe = c.teams.first { it.id != c.userTeamId && c.info(it.id).conference == mine }.id
        c.schedule += ScheduledGame(c.week - 2, foe, c.userTeamId, false, Postseason.DIVISIONAL, homeScore = 24, awayScore = 20)
        return c
    }

    private fun copy(c: Career) = SaveCodec.decode(SaveCodec.encode(c))

    @Test
    fun everyoneGetsSuperBowlWeekAndTheSeasonStillEnds() {
        for (id in listOf("det", "cle", "kc")) {
            val c = toSuperBowlWeek(career(id))
            assertNull(c.champion)
            if (c.userGameThisWeek() != null) continue
            assertTrue(SeasonEngine.endWeek(c))
            assertEquals(SeasonPhase.REVIEW, c.phase)
            assertNotNull(c.champion)
            assertEquals(1, c.bigStage.proBowls.size, "the Pro Bowl Games are played without you")
            SeasonEngine.reviewSeason(c)
            assertEquals(1, c.history.size)
        }
    }

    @Test
    fun winnersStaySealedUntilHonorsNight() {
        val c = toSuperBowlWeek(career("cle"))
        val s = Honors.season(c, c.season)!!
        val mvp = s.awards.first { it.award == Award.MVP }.winner
        assertTrue(HonorsNight.canWatch(c))
        assertTrue(HonorsNight.public(c, s).isEmpty())
        assertTrue(c.news.none { "wins the league's top award" in it })
        assertTrue(s.allPro.isNotEmpty())
        val order = mutableListOf<Award>()
        repeat(4) { order += HonorsNight.openNext(c)!!.award }
        // Leaving in the middle of the show keeps your place.
        val back = copy(c)
        assertEquals(4, HonorsNight.opened(back))
        assertEquals(4, HonorsNight.public(back, Honors.season(back, back.season)!!).size)
        while (HonorsNight.canWatch(back)) HonorsNight.openNext(back)?.let { order += it.award }
        assertEquals(Award.MVP, order.last(), "the big one comes last")
        assertEquals(order.toSet().size, order.size)
        assertTrue(back.news.any { mvp.name in it && "wins the league's top award" in it })
        // Never watched: the winners come out anyway, once.
        if (c.userGameThisWeek() == null) SeasonEngine.endWeek(c)
        assertFalse(HonorsNight.sealed(c))
        assertEquals(1, c.news.count { "wins the league's top award" in it })
    }

    @Test
    fun aWinningCoachGivesOneSpeech() {
        val c = toSuperBowlWeek(career("cle"))
        val s = Honors.season(c, c.season)!!
        val i = s.awards.indexOfFirst { it.award == Award.COACH }
        val you = Honoree("coach|cle|HC", "You", "cle", "HC", you = true)
        s.awards[i] = AwardResult(Award.COACH, you, listOf(you))
        assertFalse(HonorsNight.canSpeak(c), "not before the envelope is open")
        assertTrue(CoachProfile.coachAwards(c).none { Award.COACH.label in it })
        HonorsNight.finish(c)
        assertTrue(HonorsNight.canSpeak(c))
        val chem = c.chemistry
        assertTrue(HonorsNight.speak(c, AcceptanceSpeech.PLAYERS))
        assertTrue(c.chemistry >= chem)
        assertFalse(HonorsNight.speak(c, AcceptanceSpeech.FANS))
        assertTrue(CoachProfile.coachAwards(c).any { Award.COACH.label in it })
    }

    @Test
    fun superBowlWeekPicksCount() {
        val base = inIt(toSuperBowlWeek(career("cle")))
        assertEquals(3, SuperBowlWeek.open(base))

        val install = copy(base)
        assertTrue(SuperBowlWeek.chooseExtraWeek(install, ExtraWeek.INSTALL))
        assertFalse(SuperBowlWeek.chooseExtraWeek(install, ExtraWeek.HEAL), "one pick")
        assertEquals(4, WeekPlanner.maxPlanPoints(install))
        assertEquals(3, WeekPlanner.maxPlanPoints(base))

        fun energy(c: Career): Double { SeasonEngine.prepareForGame(c); return c.roster.filter { !it.injured }.map { it.energy }.average() }
        val heal = copy(base)
        heal.roster[0] = heal.roster[0].copy(injuryWeeks = 1)
        SuperBowlWeek.chooseExtraWeek(heal, ExtraWeek.HEAL)
        assertEquals(0, heal.roster[0].injuryWeeks)
        SuperBowlWeek.chooseTrip(heal, TripStyle.BUSINESS)
        val plain = energy(copy(base))
        assertTrue(energy(heal) > plain + 4, "rested legs")

        val film = copy(base)
        assertTrue(SeasonEngine.gameSetup(base, PlayMode.FULL, true, true).let { base.userTeamId == it.home.info.id && it.home.film.isEmpty })
        SuperBowlWeek.chooseExtraWeek(film, ExtraWeek.FILM)
        assertFalse(SeasonEngine.gameSetup(film, PlayMode.FULL, true, true).home.film.isEmpty)
    }

    @Test
    fun mediaNightAsksThreeQuestionsOnce() {
        val c = inIt(toSuperBowlWeek(career("cle")))
        val q = SuperBowlWeek.questions(c)
        assertEquals(SuperBowlWeek.QUESTIONS, q.size)
        assertEquals(q.map { it.text }, SuperBowlWeek.questions(copy(c)).map { it.text })
        assertFalse(SuperBowlWeek.answer(c, 1, 0), "in order")
        assertTrue(SuperBowlWeek.answer(c, 0, 0))
        assertTrue(SuperBowlWeek.answer(c, 1, 0))
        val calm = SeasonEngine.gameSetup(c, PlayMode.FULL, true, true).away.chemistry
        assertTrue(SuperBowlWeek.answer(c, 2, 1), "We are the better team")
        assertTrue(SuperBowlWeek.opponentFiredUp(c))
        assertEquals((calm + 1).coerceAtMost(1), SeasonEngine.gameSetup(c, PlayMode.FULL, true, true).away.chemistry)
        assertFalse(SuperBowlWeek.answer(c, 3, 0))
        assertTrue(SuperBowlWeek.nightDone(c))
    }

    @Test
    fun theLongHalftimeLeavesTimeForMoreAndReplaysTheSame() {
        val c = inIt(toSuperBowlWeek(career("cle")))
        SeasonEngine.prepareForGame(c)
        val sim = SeasonEngine.startLiveGame(c, PlayMode.QUICK_SIM, true, true)
        assertTrue(sim.setup.longHalftime)
        assertFalse(SeasonEngine.gameSetup(career().also { while (it.userGameThisWeek() == null) SeasonEngine.endWeek(it) }, PlayMode.FULL, true, true).longHalftime)
        var guard = 0
        while (!sim.atHalftime && guard++ < 400) when (sim.pending()) {
            is Pending.OffenseCall -> sim.submitOffense("inside_zone", false, Tempo.NORMAL, 10)
            is Pending.DefenseCall -> sim.submitDefense("c3_sky", 8)
            is Pending.FourthDown -> sim.decideFourth(FourthDownChoice.PUNT)
            is Pending.Pat -> sim.decidePat(PatChoice.KICK)
            else -> sim.simNext(false)
        }
        assertTrue(sim.atHalftime)
        assertNotNull(sim.team(sim.userSide.other()).fix, "their staff uses the time too")
        sim.halftimeChanges(true, true, GamePlanPoint.entries.take(5).toSet(), null, HalftimeChoices(HalftimeSpeech.CALM, FixTarget.PASS_DEFENSE))
        val me = sim.team(sim.userSide)
        assertEquals(4, me.gamePlan.size)
        assertEquals(FixTarget.PASS_DEFENSE, me.fix)
        assertTrue(me.liftOff > 0, "a speech and a fix")
        SeasonEngine.recordLiveGame(c, sim)
        val again = SeasonEngine.resumeLiveGame(copy(c))!!
        assertEquals(4, again.team(again.userSide).gamePlan.size)
        assertEquals(FixTarget.PASS_DEFENSE, again.team(again.userSide).fix)
        sim.simToEnd(); again.simToEnd()
        assertEquals(sim.homeScore to sim.awayScore, again.homeScore to again.awayScore)
        SeasonEngine.finishUserGame(c, sim)
        assertEquals(SeasonPhase.REVIEW, c.phase)
        assertEquals(1, c.bigStage.proBowls.size)
    }

    @Test
    fun youCoachTheProBowlOnlyWhenPicked() {
        val c = toSuperBowlWeek(career("cle"))
        for (conf in Postseason.CONFERENCES) {
            val staff = ProBowl.staffClub(c, conf)
            assertEquals(2, Postseason.roundReached(c, staff), "the staff of a divisional-round loser")
            assertEquals(conf, c.info(staff).conference)
        }
        if (ProBowl.staffClub(c, c.userTeam.conference) != "cle") {
            assertFalse(ProBowl.canCoach(c))
            ProBowl.simRest(c); ProBowl.kickOff(c)
            assertNull(ProBowl.state(c), "not picked: nothing to coach")
        }
        picked(c)
        assertTrue(ProBowl.canCoach(c))
        val sb = BigStage.superBowl(c)!!
        assertTrue(Postseason.CONFERENCES.flatMap { ProBowl.roster(c, it) }.none { sb.involves(it.teamId) }, "Super Bowl players stay home")

        while (ProBowl.nextEvent(c) != null) assertNotNull(ProBowl.playSkill(c, ProBowl.candidates(c, c.userTeam.conference, ProBowl.nextEvent(c)!!).first().name))
        assertTrue(ProBowl.feature(c, ProBowl.targets(c, c.userTeam.conference).first().name))
        ProBowl.kickOff(c)
        var calls = 0
        while (ProBowl.canCoach(c) && calls++ < 500) {
            // Closing the app between plays changes nothing.
            if (calls == 5) { val b = copy(c); ProBowl.simRest(b); assertTrue(ProBowl.played(b)) }
            when (ProBowl.yourCall(c)) {
                Side.OFFENSE -> if (ProBowl.state(c)!!.tryNext) ProBowl.callTry(c, true) else ProBowl.callOffense(c, FlagOffense.CROSSERS)
                Side.DEFENSE -> ProBowl.callDefense(c, FlagDefense.ZONE)
                else -> fail("a head coach always has the next call")
            }
        }
        assertTrue(ProBowl.played(c))
        assertTrue(c.bigStage.proBowls.single().youCoached)
        ProBowl.finishWithoutYou(c)
        assertEquals(1, c.bigStage.proBowls.size)
    }

    @Test
    fun aCoordinatorCallsHisOwnSide() {
        for (role in listOf(Role.OC, Role.DC)) {
            val c = picked(toSuperBowlWeek(career("cle", role = role)))
            while (ProBowl.nextEvent(c) != null) ProBowl.playSkill(c, ProBowl.candidates(c, c.userTeam.conference, ProBowl.nextEvent(c)!!).first().name)
            ProBowl.kickOff(c)
            var n = 0
            while (ProBowl.canCoach(c) && n++ < 300) {
                val side = ProBowl.yourCall(c)
                assertEquals(if (role == Role.OC) Side.OFFENSE else Side.DEFENSE, side)
                if (side == Side.DEFENSE) ProBowl.callDefense(c, FlagDefense.MAN)
                else if (ProBowl.state(c)!!.tryNext) ProBowl.callTry(c, false) else ProBowl.callOffense(c, FlagOffense.QUICK)
            }
            assertTrue(ProBowl.played(c))
        }
    }

    /** The flag game is high scoring and fair, and no single call is the answer to everything. */
    @Test
    fun theFlagGameIsBalanced() {
        val base = picked(toSuperBowlWeek(career("cle")))
        fun play(seasonSalt: Long, off: (ProBowlState) -> FlagOffense?): ProBowlState {
            val c = SaveCodec.decode(SaveCodec.encode(base).replace("\"worldSeed\":${base.worldSeed}", "\"worldSeed\":${base.worldSeed + seasonSalt}")).also { assertEquals(base.worldSeed + seasonSalt, it.worldSeed) }
            while (ProBowl.nextEvent(c) != null) ProBowl.playSkill(c, ProBowl.candidates(c, c.userTeam.conference, ProBowl.nextEvent(c)!!).first().name)
            ProBowl.kickOff(c)
            while (ProBowl.canCoach(c)) {
                val st = ProBowl.state(c)!!
                if (ProBowl.yourCall(c) == Side.DEFENSE) ProBowl.callDefense(c, FlagDefense.entries[st.plays % 4])
                else if (st.tryNext) ProBowl.callTry(c, false) else off(st)?.let { ProBowl.callOffense(c, it) } ?: ProBowl.callOffense(c, FlagOffense.entries[st.plays % 4])
            }
            return ProBowl.state(c)!!
        }
        val report = StringBuilder()
        for (o in listOf(null) + FlagOffense.entries) {
            val r = (1L..60L).map { play(it) { _ -> o } }
            val us = r.map { it.us }.average(); val them = r.map { it.them }.average(); val won = r.count { it.us > it.them } / 60.0
            report.appendLine("${o ?: "MIX"}: %.1f-%.1f, won %.0f%%, plays %.0f".format(us, them, won * 100, r.map { it.plays }.average()))
            if (o != null) assertTrue(won < 0.8, "$o wins too often\n$report")
            assertTrue(them in 14.0..36.0, "$report")
        }
        println(report)
    }

    private fun legend(c: Career, name: String, finalSeason: Int, team: String = c.userTeamId) = Legacy("$team|$name|QB", Position.QB, finalSeason - 9, finalSeason, Stage.VETERAN,
        honors = mutableListOf("$finalSeason MVP"), mvps = 3, allProFirst = 3, allPro = 4, majorAwards = 3, proBowls = 8, done = true, finalSeason = finalSeason, clubs = mutableMapOf(team to 9)).also { c.honors.legacies += it }

    @Test
    fun hallOfFameDayHonorsYourFormerPlayers() {
        val c = career("cle")
        c.history += SeasonRecord(c.season - 6, "cle", Role.HC, 10, 7, "Missed the playoffs", 1, 2)
        legend(c, "Old Friend", c.season - 6)
        legend(c, "Old Stranger", c.season - 6, "kc")
        toSuperBowlWeek(c)
        HonorsNight.finish(c)
        assertEquals(2, c.honors.hall.count { it.classOf == c.season + 1 }, "the class is introduced at NFL Honors")
        if (c.userGameThisWeek() != null) LeagueMeasure.playWeek(c) else SeasonEngine.endWeek(c)
        SeasonEngine.reviewSeason(c)
        assertEquals(2, c.honors.hall.size, "and not voted in twice")
        assertFalse(HallDay.isDay(c))
        SeasonEngine.beginOffseason(c, null)
        while (c.offseasonStep != OffseasonStep.SUMMER) SeasonEngine.advanceOffseason(c)
        assertTrue(HallDay.isDay(c))
        assertEquals("Old Friend", HallDay.inductees(c).first().entry.name)
        assertEquals("Old Friend", HallDay.askedBy(c)?.entry?.name)
        assertTrue(HallDay.introduce(c, IntroTone.WORK))
        assertFalse(HallDay.introduce(c, IntroTone.MAN))
        assertEquals(IntroTone.WORK, HallDay.toneGiven(copy(c)))
        SeasonEngine.advanceOffseason(c)
        while (c.phase == SeasonPhase.OFFSEASON) SeasonEngine.advanceOffseason(c)
        assertFalse(HallDay.isDay(c))
        assertNull(HallDay.toneGiven(c))
    }

    @Test
    fun aGreatCoachIsElectedAfterHeRetires() {
        val c = career("cle")
        c.history.clear()
        repeat(10) { i -> c.history += SeasonRecord(c.season - 10 + i, "cle", Role.HC, 12, 5, if (i in 3..4) "Super Bowl champion" else "Missed the playoffs", 1, 2) }
        c.phase = SeasonPhase.OFFSEASON
        val y = Retirement.retire(c, 5)!!
        val h = assertNotNull(y.hall)
        assertTrue(h.firstBallot)
        assertEquals(c.season - 1 + 3, h.classOf, "one full season out, then the next class")
        val who = HallDay.presenters(y).last()
        assertFalse(HallDay.give(y, "Nobody", emptyList()))
        assertTrue(HallDay.give(y, who, listOf(Thanks.PLAYERS, Thanks.FANS, Thanks.FAMILY, Thanks.STAFF)))
        assertEquals(HallDay.MAX_THANKS, h.thanks.size)
        assertFalse(HallDay.give(y, who, emptyList()))
        val back = Retirement.decode(Retirement.encode(y))
        assertTrue(back.hall!!.given)
        assertTrue("Hall of Fame day" in Retirement.html(back))

        val short = career("cle")
        short.phase = SeasonPhase.OFFSEASON
        assertNull(Retirement.retire(short, 5)!!.hall)
    }

    @Test
    fun simAheadStopsWhenYouArePickedForTheProBowl() {
        val c = toSuperBowlWeek(career("cle"))
        assertTrue(SimAhead.canSim(c))
        val r = SimAhead.run(c, SimTarget.NEXT_DECISION)
        assertTrue(r.weeks >= 1 && c.phase == SeasonPhase.REVIEW)
    }

    private companion object { val pack = DataPackLoader.load() }
}
