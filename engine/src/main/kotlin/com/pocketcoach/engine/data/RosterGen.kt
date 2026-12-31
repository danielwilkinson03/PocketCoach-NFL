package com.pocketcoach.engine.data

import com.pocketcoach.engine.model.DevTrait
import com.pocketcoach.engine.model.Overall
import com.pocketcoach.engine.model.PackPlayer
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Ratings
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/** Builds rosters: real ones from the data pack, and generated players. Same seed in, same roster out. */
object RosterGen {
    /** The fewest players a club carries at each position. */
    val rosterShape: Map<Position, Int> = linkedMapOf(
        Position.QB to 2, Position.RB to 3, Position.WR to 5, Position.TE to 2, Position.OL to 8,
        Position.DL to 7, Position.LB to 5, Position.CB to 4, Position.S to 3, Position.K to 1, Position.P to 1,
    )

    /** A typical 53-man roster. */
    val rosterTarget: Map<Position, Int> = linkedMapOf(
        Position.QB to 3, Position.RB to 4, Position.WR to 6, Position.TE to 3, Position.OL to 9,
        Position.DL to 9, Position.LB to 7, Position.CB to 6, Position.S to 4, Position.K to 1, Position.P to 1,
    )

    /** Average starter overall for a club of this standing. */
    fun starterTalent(prestige: Int): Int = (74 + prestige * 0.1).toInt().coerceIn(70, 86)

    /** Map a listed position to the game's positions. */
    fun mapPosition(pos: String): Position? = when (pos.uppercase()) {
        "QB" -> Position.QB
        "RB", "FB", "HB" -> Position.RB
        "WR" -> Position.WR
        "TE" -> Position.TE
        "OL", "OT", "OG", "G", "T", "C", "IOL" -> Position.OL
        "DL", "DE", "DT", "NT", "EDGE" -> Position.DL
        "LB", "OLB", "ILB", "MLB" -> Position.LB
        "CB", "DB" -> Position.CB
        "S", "SAF", "FS", "SS" -> Position.S
        "K", "PK" -> Position.K
        "P" -> Position.P
        else -> null // long snappers
    }

    /**
     * Real players from the data pack: names, sizes, ages, colleges and contracts are real; the overall and potential
     * come from the pack, and the individual ratings behind them are rolled from [seed].
     */
    fun fromPack(entries: List<PackPlayer>, seed: Long, idBase: Int): List<Player> {
        var nextId = idBase
        return entries.mapNotNull { e ->
            val pos = mapPosition(e.pos) ?: return@mapNotNull null
            val rng = Random(mix(seed, "${e.f} ${e.l}|${e.pos}".hashCode().toLong()))
            val rolled = player(nextId++, pos, e.ovr, rng, e.age, e.exp, e.col)
            withOverall(rolled, e.ovr).copy(
                firstName = e.f, lastName = e.l, height = e.ht, weight = e.wt, jersey = e.no, spot = e.spot, draftPick = e.pick,
                potential = e.pot.coerceAtLeast(e.ovr), salaryK = e.apy, contractEnd = e.end, guaranteedK = e.gtd,
                devTraitRevealed = e.exp >= 3,
            ).let { p -> mapPosition(e.two)?.let { com.pocketcoach.engine.season.PositionChanges.realTwoWay(p, it) } ?: p }
        }
    }

    /** [p] with his ratings moved so that his overall is [ovr]. */
    fun withOverall(p: Player, ovr: Int): Player {
        var r = p.ratings
        repeat(6) {
            val d = ovr - Overall.of(p.position, r)
            if (d == 0) return p.copy(ratings = r, potential = p.potential.coerceAtLeast(ovr))
            r = shift(r, p.position, d)
        }
        return p.copy(ratings = r, potential = p.potential.coerceAtLeast(Overall.of(p.position, r)))
    }

    /** Move the ratings that matter for a position by about [d] overall points (up or down). */
    fun shift(r: Ratings, pos: Position, d: Int): Ratings {
        if (d == 0) return r
        fun b(v: Int) = (v + d).coerceIn(15, 99)
        val base = r.copy(awareness = b(r.awareness), stamina = b(r.stamina))
        return when (pos) {
            Position.QB -> base.copy(shortAccuracy = b(r.shortAccuracy), deepAccuracy = b(r.deepAccuracy), decisions = b(r.decisions), throwPower = b(r.throwPower))
            Position.RB -> base.copy(carrying = b(r.carrying), vision = b(r.vision), elusiveness = b(r.elusiveness), speed = b(r.speed), acceleration = b(r.acceleration), strength = b(r.strength), catching = b(r.catching))
            Position.WR -> base.copy(catching = b(r.catching), routeRunning = b(r.routeRunning), release = b(r.release), speed = b(r.speed), acceleration = b(r.acceleration), agility = b(r.agility))
            Position.TE -> base.copy(catching = b(r.catching), routeRunning = b(r.routeRunning), blocking = b(r.blocking), strength = b(r.strength), speed = b(r.speed))
            Position.OL -> base.copy(runBlock = b(r.runBlock), passBlock = b(r.passBlock), strength = b(r.strength))
            Position.DL -> base.copy(passRush = b(r.passRush), runStop = b(r.runStop), blockShedding = b(r.blockShedding), strength = b(r.strength), tackling = b(r.tackling))
            Position.LB -> base.copy(tackling = b(r.tackling), runStop = b(r.runStop), zoneCoverage = b(r.zoneCoverage), blockShedding = b(r.blockShedding), speed = b(r.speed))
            Position.CB -> base.copy(manCoverage = b(r.manCoverage), zoneCoverage = b(r.zoneCoverage), speed = b(r.speed), ballSkills = b(r.ballSkills), agility = b(r.agility), tackling = b(r.tackling))
            Position.S -> base.copy(zoneCoverage = b(r.zoneCoverage), manCoverage = b(r.manCoverage), tackling = b(r.tackling), speed = b(r.speed), ballSkills = b(r.ballSkills))
            Position.K, Position.P -> base.copy(kickPower = b(r.kickPower), kickAccuracy = b(r.kickAccuracy))
        }
    }

    fun mix(a: Long, b: Long): Long {
        var z = a * -0x61c8864680b583ebL + b
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    fun gauss(rng: Random): Double {
        val u = rng.nextDouble().coerceAtLeast(1e-9)
        return sqrt(-2 * ln(u)) * kotlin.math.cos(2 * Math.PI * rng.nextDouble())
    }

    fun heightFor(pos: Position, rng: Random) = when (pos) {
        Position.OL, Position.DL -> rng.nextInt(74, 79); Position.QB, Position.TE -> rng.nextInt(73, 78)
        Position.WR, Position.LB, Position.S -> rng.nextInt(70, 76); else -> rng.nextInt(68, 74)
    }

    fun weightFor(pos: Position, rng: Random) = when (pos) {
        Position.OL -> rng.nextInt(290, 330); Position.DL -> rng.nextInt(250, 310); Position.TE -> rng.nextInt(230, 255)
        Position.LB -> rng.nextInt(215, 240); Position.QB -> rng.nextInt(195, 225); Position.RB -> rng.nextInt(195, 220)
        Position.K, Position.P -> rng.nextInt(175, 205); else -> rng.nextInt(175, 200)
    }

    fun jerseyFor(pos: Position, rng: Random) = when (pos) {
        Position.QB, Position.K, Position.P -> rng.nextInt(1, 20)
        Position.OL -> rng.nextInt(50, 80); Position.DL -> rng.nextInt(90, 100); Position.LB -> rng.nextInt(40, 60)
        Position.TE -> rng.nextInt(80, 90); Position.WR -> if (rng.nextBoolean()) rng.nextInt(10, 20) else rng.nextInt(80, 90)
        else -> rng.nextInt(20, 40)
    }

    /** The same player re-rated around [talent] (a named star in a historic game). Keeps name, number and size. */
    fun rerate(p: Player, talent: Int, seed: Long): Player =
        withOverall(player(p.id, p.position, talent.coerceIn(30, 99), Random(seed), p.age, p.exp, p.college), talent.coerceIn(30, 99))
            .copy(firstName = p.firstName, lastName = p.lastName, height = p.height, weight = p.weight, jersey = p.jersey)

    /** A college a player could have come from: the ones that send the most players to the league come up most. */
    fun college(rng: Random): String {
        val all = DataPackLoader.colleges()
        if (all.isEmpty()) return ""
        var roll = rng.nextInt(all.sumOf { it.second })
        for ((name, n) in all) { roll -= n; if (roll < 0) return name }
        return all.last().first
    }

    /** A made-up roster for a club of this standing (used when the data pack has no roster). */
    fun generate(prestige: Int, seed: Long, idBase: Int): List<Player> {
        val rng = Random(seed)
        val players = mutableListOf<Player>()
        var nextId = idBase
        val talent = starterTalent(prestige)
        for ((pos, count) in rosterTarget) {
            repeat(count) { depth ->
                val drop = if (depth < startersAt(pos)) 0 else 8 + (depth - startersAt(pos)) * 3
                val exp = rng.nextInt(0, 8)
                players += player(nextId++, pos, (talent - drop + rng.nextInt(-5, 6)).coerceIn(50, 95), rng, 22 + exp, exp, college(rng))
            }
        }
        return players
    }

    fun startersAt(pos: Position): Int = when (pos) {
        Position.QB, Position.RB, Position.TE, Position.K, Position.P -> 1
        Position.WR -> 3
        Position.OL -> 5
        Position.DL -> 4
        Position.LB -> 3
        Position.CB -> 3 // CB3 plays nickel
        Position.S -> 2
    }

    fun player(id: Int, pos: Position, t: Int, rng: Random, age: Int = 24, exp: Int = 0, college: String = ""): Player {
        fun r(center: Int, spread: Int = 6) = (center + rng.nextInt(-spread, spread + 1)).coerceIn(15, 99)
        val hi = t + 4
        val mid = t - 2
        val lo = t - 22
        val ratings = when (pos) {
            Position.QB -> Ratings(
                speed = r(t - 12, 12), acceleration = r(t - 8), strength = r(lo + 10), agility = r(t - 8), stamina = r(t),
                injury = r(t), awareness = r(mid), throwPower = r(hi), shortAccuracy = r(hi), deepAccuracy = r(mid),
                decisions = r(t), carrying = r(lo + 15), vision = r(lo + 10),
            )
            Position.RB -> Ratings(
                speed = r(hi), acceleration = r(hi), strength = r(mid), agility = r(hi), stamina = r(t), injury = r(t),
                awareness = r(mid), carrying = r(t), vision = r(t), elusiveness = r(t), catching = r(mid - 4), blocking = r(lo + 10),
                routeRunning = r(lo + 12),
            )
            Position.WR -> Ratings(
                speed = r(hi + 2), acceleration = r(hi), strength = r(lo + 10), agility = r(hi), stamina = r(t), injury = r(t),
                awareness = r(mid), catching = r(t), routeRunning = r(t), release = r(mid), elusiveness = r(mid - 4),
                carrying = r(mid - 6), blocking = r(lo + 5), vision = r(mid - 6),
            )
            Position.TE -> Ratings(
                speed = r(mid - 6), acceleration = r(mid - 4), strength = r(hi), agility = r(mid - 6), stamina = r(t),
                injury = r(t), awareness = r(mid), catching = r(mid), routeRunning = r(mid - 4), release = r(mid - 6),
                blocking = r(t), carrying = r(lo + 10), runBlock = r(mid - 4), passBlock = r(mid - 6),
            )
            Position.OL -> Ratings(
                speed = r(lo), acceleration = r(lo + 6), strength = r(hi + 4), agility = r(lo + 6), stamina = r(t),
                injury = r(t), awareness = r(mid), runBlock = r(t), passBlock = r(t), blocking = r(t),
            )
            Position.DL -> Ratings(
                speed = r(mid - 10), acceleration = r(mid - 4), strength = r(hi + 2), agility = r(mid - 8), stamina = r(t),
                injury = r(t), awareness = r(mid), blockShedding = r(t), tackling = r(mid), passRush = r(t), runStop = r(t),
            )
            Position.LB -> Ratings(
                speed = r(mid), acceleration = r(mid), strength = r(mid), agility = r(mid), stamina = r(t), injury = r(t),
                awareness = r(t), blockShedding = r(mid), tackling = r(hi), passRush = r(mid - 6), runStop = r(t),
                zoneCoverage = r(mid - 4), manCoverage = r(lo + 10),
            )
            Position.CB -> Ratings(
                speed = r(hi + 2), acceleration = r(hi), strength = r(lo + 8), agility = r(hi), stamina = r(t), injury = r(t),
                awareness = r(mid), tackling = r(mid - 8), manCoverage = r(t), zoneCoverage = r(t), ballSkills = r(mid),
            )
            Position.S -> Ratings(
                speed = r(t), acceleration = r(t), strength = r(mid - 6), agility = r(mid), stamina = r(t), injury = r(t),
                awareness = r(t), tackling = r(t), manCoverage = r(mid - 4), zoneCoverage = r(t), ballSkills = r(mid),
                runStop = r(mid - 4),
            )
            Position.K, Position.P -> Ratings(
                speed = r(lo), acceleration = r(lo), strength = r(lo), agility = r(lo), stamina = r(t), injury = r(t + 10),
                awareness = r(mid), kickPower = r(t), kickAccuracy = r(t),
            )
        }
        val trait = when (rng.nextInt(100)) {
            in 0..59 -> DevTrait.NORMAL
            in 60..79 -> DevTrait.LATE_BLOOMER
            in 80..94 -> DevTrait.FAST
            else -> DevTrait.ELITE
        }
        val potential = (t + (if (age >= 27) 0 else rng.nextInt(0, 14)) + if (trait == DevTrait.ELITE) 5 else 0).coerceIn(t, 99)
        val first = Names.first[rng.nextInt(Names.first.size)]
        return Player(
            id = id, firstName = first, lastName = Names.lastFor(first, rng), position = pos, ratings = ratings,
            potential = potential, devTrait = trait, age = age, exp = exp, college = college,
            height = heightFor(pos, rng), weight = weightFor(pos, rng), jersey = jerseyFor(pos, rng),
        )
    }
}
