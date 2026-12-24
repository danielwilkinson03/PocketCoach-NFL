package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.random.Random

/** A club on the phone: it wants your pick on the clock and offers [gets] (pick keys) for it. */
@Serializable
class DraftCall(
    val teamId: String,
    /** Your pick, by [DraftPick.key]. */
    val sends: String,
    val gets: MutableList<String>,
    /** Who it is moving up for. The player only learns the position. */
    val target: Int,
    /** The most it will pay, in pick value. */
    val limit: Double,
    /** You already asked for more. */
    var pushed: Boolean = false,
)

/** Draft night phone calls: clubs behind you offer picks to move up while you are on the clock. */
object DraftCalls {
    /** You're on the clock: see who calls. Does nothing if this pick's calls already came in. */
    internal fun ring(c: Career) {
        if (!Draft.yourTurn(c)) return
        val road = PreDraft.state(c)
        val overall = Draft.currentPick(c)
        if (road.callPick == overall) return
        road.callPick = overall
        road.calls.clear()
        val pick = Draft.onClock(c) ?: return
        val rng = Random(RosterGen.mix(c.worldSeed xor 0xCA11L, c.season * 1_000L + overall))
        val chance = when (pick.round) { 1 -> 0.65; 2, 3 -> 0.4; else -> 0.18 }
        if (rng.nextDouble() > chance) return
        val most = if (pick.round == 1) rng.nextInt(1, 4) else 1
        val coming = Draft.remaining(c)
        val worth = FrontOffice.pickValue(c, pick)
        // Clubs that pick soon after you, and are afraid somebody else takes their man first.
        val behind = coming.drop(1).take(if (pick.round <= 3) 22 else 40).map { it.owner }.distinct().filter { it != c.userTeamId && it !in c.office.hungUp }
        val wants = behind.mapNotNull { team ->
            val id = Draft.choose(c, DraftPick(pick.season, pick.round, pick.from, team)) ?: return@mapNotNull null
            val love = id in road.loves[team].orEmpty()
            val qb = c.draft.prospects[id].position == Position.QB
            Triple(team, id, (if (love) 3.0 else 0.0) + (if (qb) 2.0 else 0.0) + rng.nextDouble() * 3)
        }.sortedByDescending { it.third }
        for ((team, id, heat) in wants) {
            if (road.calls.size >= most) break
            // Two clubs after the same man would both call, but one of each keeps the choice interesting.
            val next = coming.first { it !== pick && it.owner == team }
            val need = worth * (0.97 + rng.nextDouble() * 0.12) - FrontOffice.pickValue(c, next)
            val extra = sweeteners(c, team, next, need) ?: continue
            val call = DraftCall(team, pick.key, (listOf(next) + extra).map { it.key }.toMutableList(), id, worth * (1.05 + heat * 0.03))
            if (FrontOffice.tradeProblem(c, offer(call)) == null) road.calls += call
        }
    }

    /** Up to three more picks from [team] that come closest to [need] without falling short; null when nothing fits. */
    private fun sweeteners(c: Career, team: String, next: DraftPick, need: Double): List<DraftPick>? {
        if (need <= 0) return emptyList()
        val pool = c.office.picks.filter { it.owner == team && it !== next && it.season <= FrontOffice.nextDraft(c) + 1 }.map { it to FrontOffice.pickValue(c, it) }
        var best: List<DraftPick>? = null
        var off = Double.MAX_VALUE
        fun check(sum: Double, picks: () -> List<DraftPick>, size: Int) {
            if (sum < need || sum > need * 1.2 + 12) return
            // A shorter list is a better phone call.
            val d = abs(sum - need) + size * 6
            if (d < off) { off = d; best = picks() }
        }
        for (i in pool.indices) {
            val (a, va) = pool[i]
            check(va, { listOf(a) }, 1)
            for (j in i + 1 until pool.size) {
                val (b, vb) = pool[j]
                check(va + vb, { listOf(a, b) }, 2)
                for (k in j + 1 until pool.size) check(va + vb + pool[k].second, { listOf(a, b, pool[k].first) }, 3)
            }
        }
        return best
    }

    /** Clubs on the line right now. */
    fun waiting(c: Career): List<DraftCall> =
        if (c.role != Role.HC || c.road.season != c.draft.season || !Draft.yourTurn(c) || c.road.callPick != Draft.currentPick(c)) emptyList() else c.road.calls.toList()

    private fun offer(call: DraftCall) = TradeOffer(call.teamId, sendPicks = listOf(call.sends), getPicks = call.gets.toList())

    private fun pickOf(c: Career, key: String) = c.office.picks.firstOrNull { it.key == key }

    /** The pick you would drop to. */
    fun dropsTo(c: Career, call: DraftCall): DraftPick? = pickOf(c, call.gets.first())

    private fun total(c: Career, call: DraftCall) = call.gets.sumOf { k -> pickOf(c, k)?.let { FrontOffice.pickValue(c, it) } ?: 0.0 }

    /** The offer in plain words, by the pick value chart. */
    fun verdict(c: Career, call: DraftCall): String {
        val worth = pickOf(c, call.sends)?.let { FrontOffice.pickValue(c, it) } ?: return ""
        val r = total(c, call) / worth
        return when { r >= 1.15 -> "A clear win for you"; r >= 1.03 -> "A little better than fair"; r >= 0.95 -> "About fair"; else -> "Less than your pick is worth" }
    }

    /** "2027 2nd-round pick (No. 45)": a pick with its place in this draft. */
    fun label(c: Career, key: String): String {
        val p = pickOf(c, key) ?: return "a pick that's gone"
        return FrontOffice.pickLabel(c, key).substringBefore(" (") + if (p.season == c.season + 1) " (No. ${Draft.slotOf(c, p)})" else ""
    }

    /** Ask for a little more, once. They add a pick, hold firm, or hang up. */
    fun askForMore(c: Career, call: DraftCall): String {
        val club = c.info(call.teamId).club
        if (call !in waiting(c)) return "They're off the line."
        if (call.pushed) return "$club: \"That's our final offer.\""
        call.pushed = true
        val room = call.limit - total(c, call)
        val add = c.office.picks.filter { it.owner == call.teamId && it.key !in call.gets && it.season <= FrontOffice.nextDraft(c) + 1 }
            .map { it to FrontOffice.pickValue(c, it) }.filter { it.second <= room }.maxByOrNull { it.second }?.first
        if (add != null) {
            call.gets += add.key
            return "$club adds a ${label(c, add.key)}."
        }
        val rng = Random(RosterGen.mix(c.worldSeed xor 0xCA12L, c.season * 1_000L + c.road.callPick + call.teamId.hashCode()))
        if (rng.nextDouble() < 0.35) { c.road.calls.remove(call); return "$club hung up." }
        return "$club: \"That's our final offer.\""
    }

    fun decline(c: Career, call: DraftCall) { c.road.calls.remove(call) }

    /** Take the deal: the club moves up and makes its pick straight away. Returns what happened, and leaves the call open if it can't be done. */
    fun accept(c: Career, call: DraftCall): String {
        if (call !in waiting(c)) return "They're off the line."
        val overall = Draft.currentPick(c)
        val t = offer(call)
        FrontOffice.tradeProblem(c, t)?.let { return it }
        FrontOffice.carryOut(c, t)
        c.road.calls.clear()
        c.road.movedUp[call.sends] = call.target
        Draft.runToYou(c, 1)
        val taken = c.draft.selections.firstOrNull { it.overall == overall }?.let { Draft.prospect(c, it.prospect) }
        return endSentence("${c.info(call.teamId).club} moves up to No. $overall" + (taken?.let { " and takes ${it.position.label} ${it.name}" } ?: ""))
    }
}
