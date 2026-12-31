package com.pocketcoach.engine

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.Side
import com.pocketcoach.engine.save.SaveCodec
import com.pocketcoach.engine.season.*
import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pro days, private workouts, visits, rumors, mock drafts and draft-night calls. */
class PreDraftTest {
    companion object {
        private val pack = DataPackLoader.load()
        private val saved = HashMap<Pair<String, Role>, String>()

        /** A career on the first day of the offseason (played once per club and job, then copied from its save). */
        fun spring(team: String = "det", role: Role = Role.HC): Career = SaveCodec.decode(saved.getOrPut(team to role) {
            val c = SeasonEngine.newCareer(pack, CareerMode.PICK_ANY, team, role, Difficulty.NO_FIRING, 8)
            LeagueMeasure.playSeason(c)
            c.phase = SeasonPhase.REVIEW
            SeasonEngine.beginOffseason(c, null)
            SaveCodec.encode(c)
        })
        fun Career.to(step: OffseasonStep) = apply { while (offseasonStep != step) SeasonEngine.advanceOffseason(this) }
    }

    @Test
    fun aProDayIsALookAtEveryoneThere() {
        val c = spring()
        val day = PreDraft.proDays(c).first()
        val before = day.prospects.associate { it.id to Draft.level(c, it.id) }
        val trips = c.road.flights
        assertNull(PreDraft.attend(c, day.college))
        assertEquals(trips - 1, c.road.flights)
        day.prospects.forEach { assertEquals((before.getValue(it.id) + 1).coerceAtMost(3), Draft.level(c, it.id)); assertNotNull(PreDraft.showing(c, it.id)) }
        assertNotNull(PreDraft.attend(c, day.college), "only once")
    }

    @Test
    fun aWorkoutTellsYouEverythingAndAVisitTellsYouWhoElseCalls() {
        val c = spring()
        assertNull(PreDraft.workout(c, 3))
        assertEquals(Draft.MAX_LEVEL, Draft.level(c, 3))
        Draft.report(c, 3).let { assertEquals(it.low, it.high) }
        val loved = c.road.loves.values.flatten().first { it != 3 }
        assertNull(PreDraft.visit(c, loved))
        assertTrue(PreDraft.rumorsAbout(c, loved).any { it.source == RumorSource.VISIT })
        c.draft.prospects.indices.filter { it !in c.road.visited }.take(29).forEach { assertNull(PreDraft.visit(c, it)) }
        assertEquals("No visits left", PreDraft.visit(c, 200))
    }

    @Test
    fun coordinatorsOnlyTravelForTheirSide() {
        val c = spring(role = Role.DC)
        val qb = Draft.prospects(c).first { it.position.side == Side.OFFENSE }
        assertNotNull(PreDraft.workout(c, qb.id))
        assertNotNull(PreDraft.visit(c, qb.id))
        assertTrue(PreDraft.proDays(c).all { d -> d.prospects.all { it.position.side == Side.DEFENSE } })
        c.to(OffseasonStep.DRAFT)
        Draft.runToYou(c)
        assertTrue(DraftCalls.waiting(c).isEmpty(), "nobody phones a coordinator")
    }

    @Test
    fun rumorsMeanSomething() {
        val c = spring().to(OffseasonStep.DRAFT)
        val talk = c.road.rumors.filter { it.source == RumorSource.TALK }
        val right = talk.count { it.prospect in c.road.loves[it.teamId].orEmpty() }
        assertTrue(talk.size >= 15 && right in talk.size / 2 until talk.size, "$right of ${talk.size} true")
        assertTrue(c.road.rumors.filter { it.source.sure }.all { it.prospect in c.road.loves.getValue(it.teamId) })
        Draft.finishAll(c)
        val got = c.road.loves.entries.sumOf { (t, ids) -> ids.count { id -> c.draft.selections.any { it.teamId == t && it.prospect == id } } }
        val all = c.road.loves.values.sumOf { it.size }
        println("clubs drafted $got of the $all players they love")
        assertTrue(got * 100 / all in 15..75, "$got of $all")
    }

    @Test
    fun mockDraftsAreUsefulButNotRight() {
        val c = spring().to(OffseasonStep.DRAFT)
        assertEquals(3, c.road.mocks.size)
        c.road.mocks.forEach { m -> assertEquals(m.picks.size, m.picks.map { it.prospect }.toSet().size) }
        // Guess everyone's odds to be there at your second pick, then see who was.
        val second = Draft.remaining(c).filter { it.owner == c.userTeamId }[1]
        val at = Draft.remaining(c).indexOf(second)
        val odds = MockDrafts.odds(c, second)
        Draft.finishAll(c)
        val goneByThen = c.draft.selections.take(at).map { it.prospect }.toSet()
        val likelyGone = odds.filterValues { it <= 20 }.keys
        assertTrue(likelyGone.count { it in goneByThen } >= likelyGone.size * 0.7, "likely gone")
        c.road.mocks.forEach { println("${it.label}: ${MockDrafts.score(c, it)}") }
        val (club, round1) = MockDrafts.score(c, c.road.mocks.last())
        assertTrue(round1 in 16..31, "round 1 names: $round1")
        assertTrue(club in 1..22, "exact: $club")
    }

    @Test
    fun clubsCallAndADealMovesYouDown() {
        var rang = 0; var turns = 0; var pushedUp = 0
        for (team in listOf("det", "chi", "nyj", "lv")) {
            val c = spring(team).to(OffseasonStep.DRAFT)
            var guard = 0
            while (!c.draft.done && guard++ < 60) {
                Draft.runToYou(c)
                if (!Draft.yourTurn(c)) continue
                turns++
                val calls = DraftCalls.waiting(c)
                if (calls.isEmpty()) { Draft.autoPick(c); continue }
                rang++
                val call = calls.first()
                val from = Draft.currentPick(c)
                assertTrue(call.gets.all { k -> c.office.picks.any { it.key == k && it.owner == call.teamId } })
                assertTrue(DraftCalls.verdict(c, call) != "Less than your pick is worth", "a fair opening offer")
                val n = call.gets.size
                DraftCalls.askForMore(c, call)
                if (call.gets.size > n) pushedUp++
                if (call !in DraftCalls.waiting(c)) { Draft.autoPick(c); continue }
                val total = c.office.picks.size + c.draft.selections.size
                val copy = SaveCodec.decode(SaveCodec.encode(c))
                val said = DraftCalls.accept(c, call)
                assertEquals(said, DraftCalls.accept(copy, DraftCalls.waiting(copy).first { it.teamId == call.teamId }), "the same after a reload")
                val sel = c.draft.selections.first { it.overall == from }
                assertEquals(call.teamId, sel.teamId, said)
                assertEquals(call.target, sel.prospect, "it takes the man it came up for")
                assertTrue(call.gets.drop(1).all { k -> c.office.picks.none { it.key == k } || c.office.picks.first { it.key == k }.owner == c.userTeamId })
                assertEquals(total, c.office.picks.size + c.draft.selections.size, "no pick lost")
            }
            assertTrue(c.draft.done)
        }
        println("phone rang on $rang of $turns turns, asking for more worked $pushedUp times")
        assertTrue(rang * 100 / turns in 15..70)
        assertTrue(pushedUp > 0)
    }

    @Test
    fun aProspectYouMetArrivesHappy() {
        val c = spring()
        c.draft.prospects.indices.take(30).forEach { PreDraft.visit(c, it) }
        c.to(OffseasonStep.DRAFT)
        Draft.runToYou(c)
        val p = Draft.available(c).first { PreDraft.metHim(c, it.id) }
        assertNull(Draft.pick(c, p.id))
        assertEquals(Morale.HAPPY, c.roster.last { it.name == p.name }.morale)
    }

    @Test
    fun savesFromBeforeThisFeatureCatchUp() {
        val old = SaveCodec.decode(GZIPInputStream(File("src/test/resources/saves/nfl-v1.json.gz").inputStream()).use { it.readBytes().decodeToString() })
        assertEquals(0, old.road.season)
        // An offseason that was already under way, and a draft that was.
        val c = spring().also { it.road = DraftRoad() }
        assertEquals(6, PreDraft.state(c).flights)
        assertTrue(c.road.loves.isNotEmpty())
        val d = spring().to(OffseasonStep.DRAFT)
        Draft.runToYou(d, 5)
        d.road = DraftRoad()
        Draft.finishAll(d)
        assertTrue(d.draft.done)
    }

    @Test
    fun nothingLeftBehindForNextYear() {
        val c = spring()
        PreDraft.visit(c, 0)
        while (c.offseasonStep != OffseasonStep.NONE) SeasonEngine.advanceOffseason(c)
        assertTrue(!PreDraft.metHim(c, 0) && PreDraft.rumorsAbout(c, 0).isEmpty())
        LeagueMeasure.playSeason(c)
        c.phase = SeasonPhase.REVIEW
        SeasonEngine.beginOffseason(c, null)
        assertEquals(PreDraft.visitsFor(c.role), c.road.visits)
        assertTrue(c.road.visited.isEmpty() && c.road.mocks.size == 1)
    }
}
