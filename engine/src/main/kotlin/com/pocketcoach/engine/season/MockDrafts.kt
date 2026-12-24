package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Position
import kotlinx.serialization.Serializable
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.random.Random

/** Why a mock draft has a club taking a player. */
@Serializable
enum class MockReason(val label: String) { NEED("fills a need"), BEST("best player left"), LINKED("linked to him") }

@Serializable
class MockPick(val teamId: String, val prospect: Int, val reason: MockReason)

/** A media guess at round 1, frozen on the day it came out. */
@Serializable
class MockDraft(val label: String, val picks: List<MockPick>)

/**
 * Mock drafts and the odds a prospect is still there when you pick. Both use only what everyone can see (the media's
 * ranking, roster needs, rumors), never the true grades.
 */
object MockDrafts {
    private const val RUNS = 40

    /** What the public knows about a club: how thin it is everywhere and whether it is set at quarterback. */
    private class Room(val needs: Map<Position, Double>, val setAtQb: Boolean, val setAtKicker: Boolean)

    private fun rooms(c: Career, picks: List<DraftPick>): Map<String, Room> = picks.map { it.owner }.toSet().associateWith { id ->
        val roster = FrontOffice.rosterOf(c, id)
        val qb = League.at(roster, Position.QB).firstOrNull()
        Room(Position.entries.associateWith { FrontOffice.need(roster, it).coerceAtMost(16.0) * 0.28 }, qb != null && qb.overall >= 80 && qb.age <= 33,
            listOf(Position.K, Position.P).all { (League.at(roster, it).firstOrNull()?.overall ?: 0) >= 75 })
    }

    /** One guess at how [picks] go. [linked] says whether word has it a club likes a prospect. */
    private fun run(c: Career, picks: List<DraftPick>, rooms: Map<String, Room>, gone: Set<Int>, noise: Double, rng: Random, linked: (String, Int) -> Boolean): List<MockPick> {
        val class_ = c.draft.prospects
        // Prospects still there, in the media's order: only the front of the list is ever looked at.
        val left = class_.indices.filterTo(ArrayList()) { it !in gone }
        val taken = HashMap<String, MutableList<Position>>()
        return picks.mapNotNull { pick ->
            val room = rooms.getValue(pick.owner)
            val had = taken.getOrPut(pick.owner) { mutableListOf() }
            var best = -1
            var top = -1e9
            for (at in 0 until minOf(24, left.size)) {
                val i = left[at]
                val pos = class_[i].position
                var v = 20 * exp(-0.0105 * i) + (room.needs[pos] ?: 0.0) + RosterGen.gauss(rng) * noise - had.count { it == pos } * 3.0
                if (pos == Position.QB && room.setAtQb) v -= if (pick.round <= 3) 14 else 5
                if ((pos == Position.K || pos == Position.P) && room.setAtKicker) v -= 20
                if (linked(pick.owner, i)) v += 4
                if (v > top) { top = v; best = at }
            }
            if (best < 0) return@mapNotNull null
            val id = left.removeAt(best)
            had += class_[id].position
            MockPick(pick.owner, id, when {
                linked(pick.owner, id) -> MockReason.LINKED
                (room.needs[class_[id].position] ?: 0.0) >= 1.4 -> MockReason.NEED
                else -> MockReason.BEST
            })
        }
    }

    /** The media put out a new mock draft: after the combine, after free agency starts, and on the eve of the draft. */
    internal fun publish(c: Career) {
        val road = c.road
        val n = road.mocks.size
        if (n >= 3 || c.draft.started) return
        val picks = Draft.remaining(c).filter { it.round == 1 }
        val rng = Random(RosterGen.mix(c.worldSeed xor 0x30CCL, c.season * 10L + n))
        // Reporters hear more as the draft gets close.
        val know = 0.3 + n * 0.2
        val heard = road.loves.flatMap { (t, ids) -> ids.map { t to it } }.sortedWith(compareBy({ it.first }, { it.second })).filter { rng.nextDouble() < know }.toSet()
        val mock = MockDraft(listOf("After the combine", "During free agency", "Final mock")[n], run(c, picks, rooms(c, picks), emptySet(), 1.6 - n * 0.3, rng) { t, i -> (t to i) in heard })
        road.mocks += mock
        val first = mock.picks.firstOrNull() ?: return
        fun who(p: MockPick) = c.draft.prospects[p.prospect].let { "${it.spotLabel} ${it.name}" }
        val at = mock.picks.indexOfFirst { it.teamId == c.userTeamId }
        c.news.add(0, "New mock draft: ${who(first)} goes first to ${c.info(first.teamId).club}" + if (at > 0) ", and you take ${who(mock.picks[at])} at No. ${at + 1}." else ".")
    }

    /** How a mock did: how many players went to the club it said, and how many went in round 1 at all. */
    fun score(c: Career, m: MockDraft): Pair<Int, Int> {
        val real = c.draft.selections.filter { it.round == 1 }
        return m.picks.count { p -> real.any { it.teamId == p.teamId && it.prospect == p.prospect } } to m.picks.count { p -> real.any { it.prospect == p.prospect } }
    }

    /** Your next pick after the one on the clock (or your first, if you're not up). */
    fun yourNext(c: Career): DraftPick? = Draft.remaining(c).drop(if (Draft.yourTurn(c)) 1 else 0).firstOrNull { it.owner == c.userTeamId }

    /**
     * The chance, 0 to 100, that each prospect lasts until [until] is on the clock, from quick mock drafts that use the
     * rumors you've heard. Prospects missing from the map are as good as sure to be there. [clockOwner]: who makes the pick
     * on the clock, if it isn't its owner (a club trading up with you).
     */
    fun odds(c: Career, until: DraftPick, clockOwner: String? = null): Map<Int, Int> {
        val s = c.draft
        val all = Draft.remaining(c)
        val before = all.takeWhile { it !== until }.mapIndexedNotNull { i, p ->
            when {
                p.owner != c.userTeamId -> p
                i == 0 && clockOwner != null -> DraftPick(p.season, p.round, p.from, clockOwner)
                // What you do with your own picks in between is up to you.
                else -> null
            }
        }
        if (before.isEmpty()) return emptyMap()
        val rooms = rooms(c, before)
        val heard = c.road.rumors.map { it.teamId to it.prospect }.toSet()
        val rng = Random(RosterGen.mix(c.worldSeed xor 0x0DD5L, c.season * 1_000L + s.selections.size))
        val gone = s.selections.map { it.prospect }.toSet()
        val hits = HashMap<Int, Int>()
        repeat(RUNS) { run(c, before, rooms, gone, 3.0, rng) { t, i -> (t to i) in heard }.forEach { hits.merge(it.prospect, 1, Int::plus) } }
        // Nothing is certain on draft night.
        return hits.mapValues { (_, n) -> (100.0 * (RUNS - n) / RUNS / 5).roundToInt().times(5).coerceIn(5, 95) }
    }
}
