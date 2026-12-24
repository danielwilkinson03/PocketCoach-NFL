package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.Uniforms
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.*
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Clubs that move, clubs that join, the expansion draft, and a league of 34. */
class ExpansionTest {
    private val pack = DataPackLoader.load()
    private fun career(id: String = "det", seed: Long = 8, role: Role = Role.HC, pace: GrowthPace = GrowthPace.SOON) =
        SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, id, role, Difficulty.NO_FIRING, seed).also { it.growth.pace = pace }

    private fun toReview(c: Career) { LeagueMeasure.playSeason(c); SeasonEngine.reviewSeason(c) }

    /** Plays until the offseason of the expansion draft (its re-signing step). [take] = accept the new club's job. */
    private fun toDraft(c: Career, take: Boolean = false) {
        toReview(c)
        SeasonEngine.runOffseason(c, null)
        assertNotNull(c.growth.plan, "the owners voted")
        toReview(c)
        val offer = c.offers.firstOrNull { Expansion.isNew(c, it.teamId) }
        assertNotNull(offer, "a new club calls")
        if (take) offer.status = OfferStatus.OFFERED
        SeasonEngine.beginOffseason(c, if (take) offer else null)
        assertTrue(Expansion.draftOpen(c))
    }

    private fun checkSchedule(c: Career, where: String) {
        val games = c.schedule.filter { it.label.isEmpty() }
        assertEquals(c.teams.size * 17 / 2, games.size, where)
        for (t in c.teams) {
            val mine = games.filter { it.involves(t.id) }
            assertEquals(17, mine.size, "$where ${t.id}")
            assertEquals(17, mine.map { it.week }.toSet().size, "$where ${t.id} plays twice in a week")
            assertTrue(mine.count { it.homeId == t.id } in 8..9, "$where ${t.id} home games")
            val bye = (1..18).first { w -> mine.none { it.week == w } }
            assertTrue(bye in 5..14, "$where ${t.id} bye in week $bye")
            val foes = mine.groupBy { it.opponentOf(t.id) }
            val division = c.teams.map { it.id }.filter { it != t.id && c.info(it).division == c.info(t.id).division }
            assertEquals(division.toSet(), foes.filter { it.value.size == 2 }.keys, "$where ${t.id} meets its division twice and nobody else")
            assertTrue(division.all { d -> foes.getValue(d).count { it.homeId == t.id } == 1 }, "$where one home, one away")
        }
    }

    @Test
    fun thirtyFourClubSchedulesAlwaysWork() {
        val c = career()
        val regions = listOf("East", "North", "South", "West")
        val base = c.teamInfo
        for (a in regions) for (n in regions) {
            val extra = listOf("AFC $a" to "xa", "NFC $n" to "xn").map { (d, id) -> base[0].copy(id = id, division = d, stadium = "", city = id) }
            c.teamInfo = base + extra
            c.teams.removeAll { it.id == "xa" || it.id == "xn" }
            extra.forEach { c.teams += TeamSeason(it.id, 25, 70, 70) }
            // Every meeting of the three-year and four-year rotations comes up across the sixteen maps.
            val seasons = if (System.getenv("SCHEDULES") != null) 2027..2038 else listOf(2027 + (regions.indexOf(a) * 4 + regions.indexOf(n)) * 5 % 12)
            for (season in seasons) {
                c.season = season
                c.schedule = Schedule.forSeason(c, Random(season * 7L)).toMutableList()
                checkSchedule(c, "$a/$n $season")
            }
        }
    }

    @Test
    fun theLeagueGrowsAndKeepsRunning() {
        val c = career()
        toDraft(c)
        val new = Expansion.newClubs(c)
        assertEquals(2, new.size)
        assertEquals(setOf("AFC", "NFC"), new.map { c.info(it).conference }.toSet())
        assertEquals(34, c.teams.size)
        val before = c.teams.associate { it.id to FrontOffice.rosterOf(c, it.id).size }
        Expansion.finishDraft(c)
        assertFalse(Expansion.draftOpen(c))
        assertEquals(2 * Expansion.ROUNDS, c.growth.picks.size)
        for (t in c.teams.filter { it.id !in new }) {
            assertTrue(Expansion.lost(c, t.id) <= Expansion.MAX_LOST)
            assertEquals(before.getValue(t.id) - Expansion.lost(c, t.id), FrontOffice.rosterOf(c, t.id).size, t.id)
        }
        assertEquals(new.toSet(), Draft.order(c).take(2).toSet(), "new clubs pick first, the weaker one on top")
        while (c.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(c)
        checkSchedule(c, "first season")
        for (year in 1..2) {
            for (t in c.teams) {
                assertEquals(53, FrontOffice.rosterOf(c, t.id).count { !it.reserve }, t.id)
                assertTrue(FrontOffice.spaceK(c, t.id) >= 0, "${t.id} is under the cap")
            }
            if (year == 1) SaveCodec.decode(SaveCodec.encode(c)).let { d ->
                assertEquals(34, d.teams.size)
                assertEquals(c.info(new[0]).fullName, d.info(new[0]).fullName)
                assertEquals(c.growth.picks.size, d.growth.picks.size)
            }
            toReview(c)
            assertEquals(14, c.playoffSeeds.size)
            assertEquals(34, c.lastPlaces.size)
            assertTrue(c.teams.all { it.games == 17 })
            SeasonEngine.runOffseason(c, null)
            assertTrue(c.growth.clubs.size == 2, "it happens once")
            checkSchedule(c, "season ${c.season}")
        }
        assertFalse(Expansion.isNew(c, new[0]))
    }

    @Test
    fun youCanBuildTheNewClub() {
        val c = career(seed = 12)
        toDraft(c, take = true)
        assertTrue(Expansion.youPick(c))
        assertTrue(c.roster.size >= 40)
        Expansion.runToYou(c)
        assertTrue(Expansion.yourTurn(c))
        val (from, p) = Expansion.exposed(c).filter { it.second.salaryK < 10_000 }.maxBy { it.second.overall }
        assertNull(Expansion.pick(c, from, p.id))
        assertTrue(c.roster.any { it.name == p.name && it.formerClub == from && it.salaryK == p.salaryK })
        assertTrue(FrontOffice.rosterOf(c, from).none { it.id == p.id })
        assertNotNull(Expansion.pick(c, from, p.id), "he's gone")
        Expansion.autoPick(c)
        Expansion.finishDraft(c)
        assertEquals(Expansion.ROUNDS, c.growth.picks.count { it.teamId == c.userTeamId })
        while (c.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(c)
        assertEquals(53, FrontOffice.active(c).size)
        assertTrue(c.roster.count { r -> c.growth.picks.any { it.name == r.name } } >= 5, "some of them made the team")
        toReview(c)
    }

    @Test
    fun yourProtectedListHolds() {
        val c = career(seed = 5)
        toDraft(c)
        val staff = Expansion.yourList(c)
        assertEquals(Expansion.protectLimit(c, c.userTeamId), staff.size)
        val star = c.roster.filter { it.id in staff }.maxBy { it.overall }
        val fringe = c.roster.first { Expansion.eligible(c, it) && it.id !in staff }
        assertNotNull(Expansion.toggleSafe(c, fringe.id), "the list is full")
        assertNull(Expansion.toggleSafe(c, star.id))
        assertNull(Expansion.toggleSafe(c, fringe.id))
        assertTrue(Expansion.exposed(c).any { it.second.id == star.id })
        val list = Expansion.yourList(c)
        Expansion.finishDraft(c)
        assertTrue(list.all { id -> c.roster.any { it.id == id } }, "nobody on your list left")
        assertTrue(c.growth.picks.any { it.from == c.userTeamId && it.name == star.name }, "a star left off the list is snapped up")
        assertFalse(c.depth.values.any { star.id in it })
    }

    @Test
    fun aClubMovesAndKeepsItsHistory() {
        val c = career("jax", pace = GrowthPace.OFF)
        val names = c.teamInfo.map { it.nickname }
        val m = DataPackLoader.markets().first { it.id == "x_por" }
        Expansion.move(c, "ten", m.id, 0)
        val now = c.info("ten")
        assertEquals("Portland", now.club)
        assertEquals(m.looks[0].nickname, now.nickname)
        assertEquals("AFC South", now.division)
        assertTrue(now.logo.isEmpty())
        assertEquals(2, Uniforms.forTeam(now).size, "the old uniforms are gone")
        assertEquals(m.stadium.capacity, Tickets.capacityFor(c, "ten"))
        Expansion.move(c, "cle", "x_cmh", null)
        assertEquals("Columbus Browns", c.info("cle").fullName)
        assertEquals("", Expansion.rivalryName(c, "cin", "cle"), "no Battle of Ohio by its old name")
        assertTrue(names.size == c.teamInfo.size)
        val d = SaveCodec.decode(SaveCodec.encode(c))
        assertEquals("Portland", d.info("ten").club)
        assertEquals(2, d.growth.moves.size)
    }

    @Test
    fun yourOwnerListensToYou() {
        for (go in listOf(true, false)) {
            val c = career("jax", pace = GrowthPace.OFF)
            toReview(c)
            SeasonEngine.beginOffseason(c, null)
            c.growth.talk = MoveTalk(c.season + 1, listOf("x_stl", "x_san", "x_tor"))
            val fund = Facilities.state(c).fundK
            val mood = Fans.state(c).mood
            Expansion.answerMove(c, if (go) "x_stl" else null, if (go) 1 else null)
            assertNull(c.growth.talk)
            if (go) {
                assertEquals("St. Louis Steamboats", c.userTeam.fullName)
                assertEquals(Facilities.MAX_LEVEL, Facilities.level(c, FacilityArea.STADIUM).level)
                assertTrue(Facilities.state(c).fundK > fund)
            } else {
                assertEquals("Jaguars", c.userTeam.nickname)
                assertTrue(Fans.state(c).mood > mood)
            }
            while (c.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(c)
            if (go) assertTrue(c.schedule.filter { it.homeId == "jax" && !it.neutral }.all { it.venue == "Gateway Dome" })
            LeagueMeasure.playWeek(c)
        }
    }

    @Test
    fun anUnansweredMoveIsOffOnceTheSeasonStarts() {
        val c = career("jax", pace = GrowthPace.OFF)
        c.growth.talk = MoveTalk(c.season, listOf("x_stl"))
        Expansion.answerMove(c, "x_stl", null)
        assertEquals("Jacksonville", c.userTeam.city)
        assertTrue(c.growth.moves.isEmpty())
    }

    @Test
    fun nothingChangesWhenTurnedOffAndOldSavesLoad() {
        val c = career(pace = GrowthPace.OFF)
        repeat(30) { c.history += SeasonRecord(1990 + it, "det", Role.HC, 5, 12, "", 0, 1) }
        Expansion.leagueMeeting(c)
        assertNull(c.growth.plan)
        val old = SaveCodec.decode(java.util.zip.GZIPInputStream(File("src/test/resources/saves/nfl-v1.json.gz").inputStream()).use { it.readBytes().decodeToString() })
        assertEquals(GrowthPace.NORMAL, old.growth.pace)
        assertTrue(old.growth.clubs.isEmpty())
    }

    @Test
    fun naturalPaceWaitsForALongCareer() {
        var votes = 0
        var moves = 0
        for (seed in 1L..40L) {
            val c = career(seed = seed, pace = GrowthPace.NORMAL)
            c.league.clubs.forEach { (id, f) -> f.finishes += listOf(33 - c.info(id).brand / 3) }
            for (year in 1..15) {
                c.history += SeasonRecord(c.season, "det", Role.HC, 8, 9, "", 0, 1)
                Expansion.leagueMeeting(c)
                if (year < 5) assertTrue(c.growth.moves.isEmpty() && c.growth.plan == null, "too early")
                c.season++
            }
            if (c.growth.plan != null) votes++
            moves += c.growth.moves.size
        }
        assertTrue(votes in 30..40, "$votes of 40 careers saw expansion within 15 seasons")
        assertTrue(moves in 5..60, "$moves moves")
    }

    @Test
    fun marketsAreReadyToUse() {
        val markets = DataPackLoader.markets()
        assertTrue(markets.size >= 12)
        val looks = markets.flatMap { it.looks }.map { it.nickname }
        assertEquals(looks.size, looks.toSet().size)
        assertTrue(looks.none { n -> pack.teams.any { it.nickname == n } }, "made-up nicknames only")
        for (m in markets) {
            assertEquals(m.stadium, DataPackLoader.venue(m.stadium.name))
            assertTrue(pack.teams.none { it.abbr == m.abbr || it.city == m.city }, m.id)
            assertTrue(m.looks.all { com.pocketcoach.engine.model.TeamTheme.parse(it.primaryColor) != null && com.pocketcoach.engine.model.TeamTheme.parse(it.secondaryColor) != null })
            assertEquals(6, m.stadium.climate.size)
        }
    }

    /** The clubs' extra picks once shared number 9 with a compensatory pick, which mixed up their labels. */
    @Test
    fun extraPicksDontShareANumberWithCompensatoryPicks() {
        assertTrue(Expansion.EXTRA_PICK > DataPackLoader.load().teams.size + 2)
    }
}
