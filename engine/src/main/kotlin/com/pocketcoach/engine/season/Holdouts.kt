package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Aging
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Personality
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.personality
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import kotlin.random.Random

/** WARNING = he says he won't come to camp, OUT = he's staying home, the rest are how it ended. */
@Serializable
enum class HoldoutStage { WARNING, OUT, PAID, RAISED, REPORTED }

/** One underpaid star who wants a new contract. */
@Serializable
class Holdout(
    val playerId: Int,
    val name: String,
    /** The new deal he wants. */
    val ask: ContractOffer,
    /** How dug in he is, 0..100. It drops as he misses camp and game checks; at 0 he gives up. */
    var resolve: Int,
    var stage: HoldoutStage = HoldoutStage.WARNING,
    /** Games he has missed. */
    var games: Int = 0,
    /** Offers he has turned down since the last time things moved. */
    var tries: Int = 0,
    /** He said no to a raise on his current deal (until things move again). */
    var raiseRefused: Boolean = false,
    /** It's over, but he's still off the roster because there was no spot for him. */
    var waiting: Boolean = false,
) {
    val open get() = stage == HoldoutStage.WARNING || stage == HoldoutStage.OUT
}

@Serializable
class HoldoutState(val list: MutableList<Holdout> = mutableListOf())

/**
 * Holdouts. After the draft a star who earns far less than he's worth may announce he won't come to camp. You can give
 * him a new contract, offer a raise on the deal he has, trade him, or wait him out: every week away costs him money
 * and resolve, but he misses camp (no growth), then games, and comes back unhappy and out of shape.
 */
object Holdouts {
    /** [Player.reserveGames] while he stays away: he's on the reserve list, but not hurt and not ready to activate. */
    const val AWAY = -100
    /** He has to report by this week, or the season doesn't count toward free agency. */
    const val LAST_WEEK = 10
    private const val TRIES = 3

    private fun st(c: Career) = c.moves.holdouts

    /** Holdouts still going on (players you released or traded drop off by themselves). */
    fun open(c: Career): List<Holdout> = st(c).list.filter { h -> h.open && c.roster.any { it.id == h.playerId } }

    fun of(c: Career, playerId: Int): Holdout? = open(c).firstOrNull { it.playerId == playerId }

    private fun set(c: Career, id: Int, f: (Player) -> Player) { c.roster.replaceAll { if (it.id == id) f(it) else it } }
    private fun name(p: Player) = "${p.spotLabel} ${p.name}"

    /** "Dug in", "Wavering"... */
    fun mood(h: Holdout): String = when { h.resolve > 60 -> "Dug in"; h.resolve > 35 -> "Holding firm"; h.resolve > 15 -> "Wavering"; else -> "Close to giving in" }

    // ---------- who holds out ----------

    /** What he earns next to what he's worth (1.0 = fair). */
    private fun fairness(c: Career, p: Player): Double = p.salaryK / FrontOffice.marketK(p, FrontOffice.leagueYear(c)).toDouble().coerceAtLeast(1.0)

    /** A star past his third season, under contract, paid well under his worth. */
    fun hasCase(c: Career, p: Player): Boolean = p.overall >= 82 && p.exp >= 2 && p.contractEnd >= FrontOffice.leagueYear(c) && !p.injured &&
        p.position != Position.K && p.position != Position.P && p.age < Aging.declineAge(p.position) && fairness(c, p) < 0.55

    private fun temper(p: Player) = when (p.personality) {
        Personality.DIVA -> 20; Personality.HOTHEAD -> 14; Personality.COASTER -> 5
        Personality.TEAM_FIRST -> -22; Personality.LEADER -> -14; else -> 0
    }

    /** After the draft: does anyone tell you he won't be at camp? At most one a year, and not every year. */
    fun summer(c: Career) {
        if (st(c).list.isNotEmpty()) return
        val rng = Random(RosterGen.mix(c.worldSeed + 0x40DL, c.season.toLong()))
        val p = c.roster.filter { hasCase(c, it) && FrontOffice.ownsPosition(c.role, it.position) }
            .sortedByDescending { it.overall - fairness(c, it) * 20 + temper(it) / 2.0 }
            .firstOrNull { rng.nextInt(100) < 24 + temper(it) } ?: return
        begin(c, p, (50 + (0.55 - fairness(c, p)) * 45 + temper(p) + rng.nextInt(-12, 13)).roundToInt().coerceIn(20, 95))
        c.news.add(0, "${name(p)} says he won't come to training camp without a new contract.")
        News.move(c, "${p.name} wants a new deal", "${name(p)} (${p.overall}) earns ${FrontOffice.money(p.salaryK)} a year from ${c.userTeam.club} and says he'll skip training camp until that changes.", listOf(c.userTeamId), big = true)
    }

    /** Start a holdout (also used by tests). */
    fun begin(c: Career, p: Player, resolve: Int): Holdout {
        val a = FrontOffice.ask(c, p, c.userTeamId, own = true)
        // He gives a little for getting paid early, and always wants more years than he has.
        val years = maxOf(a.years, p.contractEnd - FrontOffice.leagueYear(c) + 2).coerceAtMost(5)
        val pay = maxOf(p.salaryK, (a.salaryK * 0.95).roundToInt() / 50 * 50)
        return Holdout(p.id, name(p), ContractOffer(years, pay, maxOf(p.guaranteedK, FrontOffice.fairGuaranteeK(p, pay, years))), resolve).also { st(c).list += it }
    }

    // ---------- what you can do ----------

    /** A new deal on top of the old one: bonus money from a restructure was already paid, so it stays on the cap. */
    private fun signed(c: Career, p: Player, o: ContractOffer) = FrontOffice.signed(c, p, o).copy(prorateK = p.prorateK, bonusLeftK = p.bonusLeftK)

    /** Offer him a new contract that replaces the one he has. Returns his answer. */
    fun pay(c: Career, id: Int, offer: ContractOffer): String {
        val h = of(c, id) ?: return "That's settled."
        val p = c.roster.first { it.id == id }
        if (!FrontOffice.ownsPosition(c.role, p.position)) return "Not your side of the ball."
        val room = FrontOffice.spaceK(c, c.userTeamId)
        if (offer.salaryK - (p.salaryK - p.reliefK) > room) return "That doesn't fit under the cap (${FrontOffice.money(room)} of room)."
        if (FrontOffice.leagueYear(c) + offer.years - 1 < p.contractEnd) return "That's shorter than the deal he already has."
        if (offer.guaranteedK < p.guaranteedK) return "He already has ${FrontOffice.money(p.guaranteedK)} guaranteed. He won't take less."
        if (h.tries >= TRIES) return "His agent has stopped calling back. Try again " + (if (c.phase == SeasonPhase.OFFSEASON) "after the next step of the offseason." else "next week.")
        // The closer he is to giving in, the less it takes.
        val enough = 0.82 + 0.15 * (h.resolve / 60.0).coerceAtMost(1.0)
        val a = FrontOffice.appeal(p, h.ask, offer)
        if (a >= enough) {
            set(c, id) { signed(c, it, offer).copy(morale = Morale.HAPPY) }
            end(c, h, HoldoutStage.PAID)
            c.chemistry = (c.chemistry + 2).coerceAtMost(100)
            val line = "${name(p)} ends his holdout: ${plural(offer.years, "year")}, ${FrontOffice.money(offer.salaryK)} a year."
            c.news.add(0, line); FrontOffice.wire(c, line)
            return "Deal! ${p.name} signs for ${plural(offer.years, "year")} at ${FrontOffice.money(offer.salaryK)} a year." + if (away(c, id)) " You need an open roster spot to activate him." else ""
        }
        h.tries++
        return (if (a >= enough - 0.08) "\"We're close.\" He wants a little more." else if (a >= enough - 0.25) "\"That's not why he's staying home.\"" else "He's insulted. That's nowhere near his market.") +
            if (h.tries >= TRIES) " His agent ends the talks for now." else ""
    }

    /** A raise on the deal he has, halfway to what he wants (thousands a year). */
    fun raiseK(c: Career, h: Holdout): Int = c.roster.firstOrNull { it.id == h.playerId }?.let { (it.salaryK + h.ask.salaryK) / 2 / 50 * 50 } ?: 0

    /** Offer the halfway raise: same years, more money. Only a player who isn't dug in takes it. */
    fun raise(c: Career, id: Int): String {
        val h = of(c, id) ?: return "That's settled."
        val p = c.roster.first { it.id == id }
        if (!FrontOffice.ownsPosition(c.role, p.position)) return "Not your side of the ball."
        val pay = raiseK(c, h)
        val room = FrontOffice.spaceK(c, c.userTeamId)
        if (pay - p.salaryK > room) return "That doesn't fit under the cap (${FrontOffice.money(room)} of room)."
        if (h.raiseRefused) return "He already said no to that."
        if (h.resolve > 45) { h.raiseRefused = true; return "\"That's half of what I'm worth.\" He says no for now." }
        set(c, id) { it.copy(salaryK = pay, morale = Morale.NEUTRAL) }
        end(c, h, HoldoutStage.RAISED)
        val line = "${name(p)} ends his holdout and takes a raise to ${FrontOffice.money(pay)} a year on the deal he has."
        c.news.add(0, line); FrontOffice.wire(c, line)
        return "He takes it. ${p.name} plays for ${FrontOffice.money(pay)} a year through ${p.contractEnd}." + if (away(c, id)) " You need an open roster spot to activate him." else ""
    }

    /** Over, but still on the reserve list because the roster is full. */
    private fun away(c: Career, id: Int) = c.roster.any { it.id == id && it.reserve }

    /** He's back: on the roster if there's room, else on the reserve list until you make some. */
    private fun end(c: Career, h: Holdout, how: HoldoutStage) {
        val was = h.stage
        h.stage = how
        if (was != HoldoutStage.OUT) return
        val season = c.phase != SeasonPhase.OFFSEASON
        // Weeks away from the building show.
        set(c, h.playerId) { it.copy(reserveGames = FrontOffice.RESERVE_GAMES, energy = if (season) minOf(it.energy, 75) else it.energy) }
        h.waiting = FrontOffice.fromReserve(c, h.playerId) != null
    }

    // ---------- time passes ----------

    /** Another week without pay. He may give in and report. */
    private fun tick(c: Career, h: Holdout, drop: Int) {
        h.resolve = (h.resolve - drop).coerceAtLeast(0)
        h.tries = 0
        h.raiseRefused = false
        if (h.resolve > 0 && !(c.phase != SeasonPhase.OFFSEASON && c.week >= LAST_WEEK)) return
        val p = c.roster.first { it.id == h.playerId }
        end(c, h, HoldoutStage.REPORTED)
        set(c, p.id) { it.copy(morale = Morale.UPSET) }
        c.news.add(0, "${name(p)} gives in and reports without a new contract. He isn't happy about it." + if (away(c, p.id)) " Open a roster spot to activate him." else "")
    }

    /** Camp opens: whoever hasn't been paid stays home. */
    fun campOpens(c: Career) {
        for (h in open(c).filter { it.stage == HoldoutStage.WARNING }) {
            h.stage = HoldoutStage.OUT
            h.tries = 0
            stayAway(c, h.playerId)
            c.chemistry = (c.chemistry - 3).coerceAtLeast(0)
            c.news.add(0, "Training camp opens without ${h.name}. The holdout is on.")
        }
        aroundTheLeague(c)
    }

    private fun stayAway(c: Career, id: Int) {
        set(c, id) { it.copy(reserve = true, reserveGames = AWAY) }
        c.depth.values.forEach { it.remove(id) }
    }

    /** Camp is over. [before] is the roster going in: a player who wasn't there is a year older but no better. */
    fun afterCamp(c: Career, before: List<Player>) {
        for (h in open(c).filter { it.stage == HoldoutStage.OUT }) {
            val old = before.firstOrNull { it.id == h.playerId }
            if (old != null) set(c, h.playerId) { if (it.overall > old.overall) it.copy(ratings = old.ratings) else it }
            stayAway(c, h.playerId)
            tick(c, h, 18)
        }
    }

    /** Final cuts, with the first game check coming up. */
    fun cutdown(c: Career) { for (h in open(c).filter { it.stage == HoldoutStage.OUT }) tick(c, h, 14) }

    /** Your game was played without him. */
    fun gameMissed(c: Career) {
        for (h in open(c).filter { it.stage == HoldoutStage.OUT }) {
            h.games++
            stayAway(c, h.playerId)
            tick(c, h, 12)
        }
    }

    /** Before kickoff: a man who has reported but found no roster spot gets one; the staff release the last man. */
    fun beforeGame(c: Career) {
        if (c.phase == SeasonPhase.OFFSEASON) return
        for (h in st(c).list.filter { it.waiting }) {
            val p = c.roster.firstOrNull { it.id == h.playerId && it.reserve } ?: run { h.waiting = false; null } ?: continue
            if (FrontOffice.active(c).size >= FrontOffice.ROSTER_LIMIT) {
                val out = FrontOffice.active(c).filter { q -> c.roster.count { it.position == q.position && it.available } > (RosterGen.rosterShape[q.position] ?: 1) }
                    .sortedBy { League.keepValue(it) }.firstOrNull { FrontOffice.release(c, it.id) == null } ?: continue
                c.news.add(0, "The staff released ${name(out)} to make room for ${p.name}.")
            }
            h.waiting = FrontOffice.fromReserve(c, p.id) != null
        }
    }

    /** Traded away: his new club gives him the contract he wanted, if it has the [roomK]. Call it while he is still on your roster. */
    fun traded(c: Career, p: Player, roomK: Int): Player {
        val h = of(c, p.id) ?: return p
        return if (roomK >= h.ask.salaryK) FrontOffice.signed(c, p, h.ask) else p
    }

    /** Other clubs have holdouts too: a star or two gets his money (or doesn't) as camp opens. */
    private fun aroundTheLeague(c: Career) {
        val rng = Random(RosterGen.mix(c.worldSeed + 0x99BL, c.season.toLong()))
        val stars = c.teams.filter { it.id != c.userTeamId }.flatMap { t -> FrontOffice.rosterOf(c, t.id).filter { hasCase(c, it) && it.overall >= 86 }.map { t.id to it } }
        for ((id, p) in stars.shuffled(rng).take(rng.nextInt(1, 4))) {
            val market = FrontOffice.marketK(p, FrontOffice.leagueYear(c))
            val deal = ContractOffer(FrontOffice.wantedYears(p).coerceAtLeast(3), market, FrontOffice.fairGuaranteeK(p, market, 3))
            val club = c.info(id).club
            if (FrontOffice.spaceK(c, id) - 12_000 >= market - p.salaryK) {
                c.league.clubs[id]?.let { f -> f.players = f.players.map { if (it.id == p.id) signed(c, it, deal) else it } }
                FrontOffice.wire(c, "$club ended a holdout by ${name(p)}: ${plural(deal.years, "year")}, ${FrontOffice.money(deal.salaryK)} a year.")
            } else FrontOffice.wire(c, "${name(p)} skipped the start of $club's camp over his contract, then reported without a new one.")
        }
    }
}
