@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package com.pocketcoach.engine.model

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

/** Position on the depth chart. */
@Serializable
enum class Position(val label: String, val group: PositionGroup, val side: Side) {
    QB("QB", PositionGroup.QB, Side.OFFENSE),
    RB("RB", PositionGroup.RB, Side.OFFENSE),
    WR("WR", PositionGroup.WR, Side.OFFENSE),
    TE("TE", PositionGroup.TE, Side.OFFENSE),
    OL("OL", PositionGroup.OL, Side.OFFENSE),
    DL("DL", PositionGroup.DL, Side.DEFENSE),
    LB("LB", PositionGroup.LB, Side.DEFENSE),
    CB("CB", PositionGroup.DB, Side.DEFENSE),
    S("S", PositionGroup.DB, Side.DEFENSE),
    K("K", PositionGroup.ST, Side.SPECIAL),
    P("P", PositionGroup.ST, Side.SPECIAL),
}

@Serializable
enum class Side { OFFENSE, DEFENSE, SPECIAL }

/** Practice groups from the weekly practice design. */
@Serializable
enum class PositionGroup(val label: String) {
    QB("QB"), RB("RB"), WR("WR"), TE("TE"), OL("OL"), DL("DL"), LB("LB"), DB("DB"), ST("Special teams")
}

/** Where a player is in his career: worked out from his age, experience and position (see [Aging]). */
@Serializable
enum class Stage(val label: String) { ROOKIE("Rookie"), YOUNG("Young"), PRIME("Prime"), VETERAN("Veteran") }

@Serializable
enum class DevTrait { NORMAL, FAST, LATE_BLOOMER, ELITE }

@Serializable
enum class Morale { HAPPY, NEUTRAL, UPSET }

/** Every rating runs 1..99. Position skills that don't apply to a position stay low and unused. */
@Serializable
data class Ratings(
    val speed: Int,
    val acceleration: Int,
    val strength: Int,
    val agility: Int,
    val stamina: Int,
    val injury: Int,
    val awareness: Int,
    // QB
    val throwPower: Int = 30,
    val shortAccuracy: Int = 30,
    val deepAccuracy: Int = 30,
    val decisions: Int = 30,
    // ball carriers / receivers
    val carrying: Int = 30,
    val vision: Int = 30,
    val elusiveness: Int = 30,
    val catching: Int = 30,
    val routeRunning: Int = 30,
    val release: Int = 30,
    val blocking: Int = 30,
    // OL
    val runBlock: Int = 30,
    val passBlock: Int = 30,
    // front seven
    val blockShedding: Int = 30,
    val tackling: Int = 30,
    val passRush: Int = 30,
    val runStop: Int = 30,
    // coverage
    val manCoverage: Int = 30,
    val zoneCoverage: Int = 30,
    val ballSkills: Int = 30,
    // kickers
    val kickPower: Int = 30,
    val kickAccuracy: Int = 30,
)

/** Position-change fields are left out of the save when unused, to keep saves small. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
/**
 * Fields at their usual value (full energy, healthy, no suspension...) are left out of the save file, which keeps
 * the thousands of players in a save small; they read back as the same defaults.
 */
data class Player(
    val id: Int,
    val firstName: String,
    val lastName: String,
    val position: Position,
    val ratings: Ratings,
    val potential: Int,
    val devTrait: DevTrait,
    /** Age this season, and seasons already played in the league (0 = rookie). */
    val age: Int = 24,
    val exp: Int = 0,
    val college: String = "",
    /** Overall pick he was drafted with (0 = undrafted). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val draftPick: Int = 0,
    /** Exact spot when his position covers several (OT, OG, C, EDGE, DT). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val spot: String = "",
    /** Yearly cap cost of his deal, in thousands of dollars. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val salaryK: Int = 0,
    /** Last season of his deal (0 = no contract). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val contractEnd: Int = 0,
    /** Guaranteed money still owed (thousands): it stays on the cap if he is released. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val guaranteedK: Int = 0,
    /** 0..100, game-day energy. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val energy: Int = 100,
    /** Weeks left injured; 0 = healthy. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val injuryWeeks: Int = 0,
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val morale: Morale = Morale.NEUTRAL,
    /** Hidden until revealed in a season review. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val devTraitRevealed: Boolean = false,
    /** Weeks in a row this player has started (feeds group chemistry). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val startStreak: Int = 0,
    /** Inches and pounds (0 = unknown) and jersey number. */
    val height: Int = 0,
    val weight: Int = 0,
    val jersey: Int = 0,
    /** Technique points still to learn after an offseason position change (0 = knows his position). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val learning: Int = 0,
    /** The position he played before his latest position change, if any. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val movedFrom: Position? = null,
    /** A rare two-way player also plays this position on the other side of the ball. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val twoWay: Position? = null,
    /** Games left to sit out for a suspension (team or league). [Discipline.INDEFINITE] = until further notice. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val suspendedGames: Int = 0,
    /** What the injury is (null with [injuryWeeks] > 0 = undisclosed). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val injuryType: InjuryType? = null,
    /** Concussions this season: each one takes longer to clear. Reset every offseason. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val concussions: Int = 0,
    /** Played through a minor knock last game: listed probable this week. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val knock: Boolean = false,
    /** On injured reserve: off the 53-man roster until he is brought back. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val reserve: Boolean = false,
    /** Regular-season games he has missed on injured reserve so far (he can come back after four). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val reserveGames: Int = 0,
    /** Team id of the club he played for before this one ("" = none or not known). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val formerClub: String = "",
    /** Restructured money: the bonus charge added to every year left, and all of it still to be charged (this year's included). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val prorateK: Int = 0,
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val bonusLeftK: Int = 0,
    /** Salary turned into a bonus this league year: it comes off this year's cap hit. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val reliefK: Int = 0,
    /** What the last year of his deal pays when his fifth-year option was picked up (0 = no option). */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val optionK: Int = 0,
) {
    /** What he counts on this league year's cap. */
    val capHitK: Int get() = salaryK - reliefK + prorateK
    /** What stays on the cap if he goes today: guaranteed money and bonus money not charged yet. */
    val deadMoneyK: Int get() = guaranteedK + bonusLeftK
    /** This year's cost to a club that trades for him (the bonus stays with the old one). */
    val tradeHitK: Int get() = salaryK - reliefK
    val name: String get() = "$firstName $lastName"
    val shortName: String get() = "${firstName.first()}. $lastName"
    val overall: Int get() = Overall.of(position, ratings)
    /** Where he is in his career. */
    val year: Stage get() = Aging.stage(this)
    /** "OT", "EDGE"... when known, else his position. */
    val spotLabel: String get() = spot.ifEmpty { position.label }
    /** How good he is at [pos] (his own position, or a two-way player's second one). */
    fun overallAt(pos: Position): Int = if (pos == position) overall else Overall.of(pos, ratings)
    /** Does he play [pos] (his position, or his second position as a two-way player)? */
    fun plays(pos: Position): Boolean = position == pos || twoWay == pos
    val injured: Boolean get() = injuryWeeks > 0
    /** Staying home until he gets a new contract ([com.pocketcoach.engine.season.Holdouts]). */
    val holdingOut: Boolean get() = reserve && reserveGames < 0
    val suspended: Boolean get() = suspendedGames > 0
    /** Can play this week: healthy, active and not suspended. */
    val available: Boolean get() = !injured && !suspended && !reserve
    /** Why he can't play, or null when he can ("Injured, 2 wk", "Suspended, 1 game"). */
    val outReason: String?
        get() = when {
            holdingOut -> "Holding out"
            reserve -> if (injured) "Injured reserve, $injuryWeeks wk" else "Injured reserve"
            injured -> "Injured, $injuryWeeks wk"
            suspendedGames >= 99 -> "Suspended indefinitely"
            suspended -> "Suspended, $suspendedGames game${if (suspendedGames == 1) "" else "s"}"
            else -> null
        }
    /** "Rookie", or his age. */
    val classLabel: String get() = if (exp == 0) "Rookie" else "Age $age"
    /** "Rookie", "2nd season"... */
    val seasonLabel: String get() = when (exp) { 0 -> "Rookie"; 1 -> "2nd season"; 2 -> "3rd season"; else -> "${exp + 1}th season" }
}

/**
 * How careers rise and fall. Players climb toward their potential into their mid 20s, hold through their prime, then
 * slip a little more every year. Backs fade first; quarterbacks and kickers last longest.
 */
object Aging {
    /** Age at which a position starts to decline. */
    fun declineAge(pos: Position): Int = when (pos) {
        Position.RB -> 28
        Position.WR, Position.CB, Position.LB -> 30
        Position.DL, Position.S, Position.TE -> 31
        Position.OL -> 32
        Position.QB -> 37
        Position.K, Position.P -> 41
    }

    /** Age by which most players have finished growing. */
    fun peakAge(pos: Position): Int = when (pos) { Position.QB -> 28; Position.RB -> 25; Position.OL -> 27; else -> 26 }

    fun stage(p: Player): Stage = when {
        p.exp == 0 -> Stage.ROOKIE
        p.age >= declineAge(p.position) -> Stage.VETERAN
        p.age < peakAge(p.position) -> Stage.YOUNG
        else -> Stage.PRIME
    }

    /** Overall points a player gains (or loses) over one offseason, before coaching. */
    fun offseasonChange(p: Player, rng: kotlin.random.Random): Int {
        val room = (p.potential - p.overall).coerceAtLeast(0)
        val past = p.age + 1 - declineAge(p.position)
        if (past >= 0) return -(rng.nextInt(0, 3) + past / 2).coerceAtMost(7)
        // Some years a player just stalls.
        if (rng.nextInt(100) < 25) return 0
        val base = when (p.devTrait) {
            DevTrait.NORMAL -> 2; DevTrait.FAST -> 3; DevTrait.ELITE -> 4
            DevTrait.LATE_BLOOMER -> if (p.exp >= 2) 4 else 1
        }
        val slow = if (p.age >= peakAge(p.position)) 1 else 0
        return minOf(room, (base - slow + rng.nextInt(-1, 2)).coerceAtLeast(0))
    }

    /** Chance he retires after a season, from his age against his position's decline and how good he still is. */
    fun retireChance(p: Player): Double {
        val past = p.age + 1 - declineAge(p.position)
        if (past < 1) return if (p.injuryWeeks > 40 && p.age >= 30) 0.05 else 0.0
        val fading = if (p.overall < 70) 0.12 else if (p.overall < 78) 0.04 else 0.0
        // Stars keep playing: teams still want them.
        val star = if (p.overall >= 88) 0.4 else if (p.overall >= 83) 0.7 else 1.0
        return ((0.02 + past * 0.05) * star + fading * past.coerceAtMost(3)).coerceAtMost(0.95)
    }
}

object Overall {
    fun of(pos: Position, r: Ratings): Int {
        val v: Double = when (pos) {
            Position.QB -> 0.25 * r.shortAccuracy + 0.2 * r.deepAccuracy + 0.2 * r.decisions + 0.15 * r.throwPower + 0.1 * r.awareness + 0.1 * r.speed
            Position.RB -> 0.2 * r.speed + 0.15 * r.acceleration + 0.15 * r.carrying + 0.15 * r.vision + 0.15 * r.elusiveness + 0.1 * r.strength + 0.1 * r.catching
            Position.WR -> 0.25 * r.catching + 0.2 * r.routeRunning + 0.25 * r.speed + 0.1 * r.release + 0.1 * r.acceleration + 0.1 * r.agility
            Position.TE -> 0.2 * r.catching + 0.15 * r.routeRunning + 0.25 * r.blocking + 0.15 * r.strength + 0.15 * r.speed + 0.1 * r.awareness
            Position.OL -> 0.35 * r.runBlock + 0.35 * r.passBlock + 0.2 * r.strength + 0.1 * r.awareness
            Position.DL -> 0.25 * r.passRush + 0.25 * r.runStop + 0.2 * r.blockShedding + 0.2 * r.strength + 0.1 * r.tackling
            Position.LB -> 0.2 * r.tackling + 0.2 * r.runStop + 0.15 * r.zoneCoverage + 0.15 * r.blockShedding + 0.15 * r.speed + 0.15 * r.awareness
            Position.CB -> 0.25 * r.manCoverage + 0.2 * r.zoneCoverage + 0.25 * r.speed + 0.1 * r.ballSkills + 0.1 * r.agility + 0.1 * r.tackling
            Position.S -> 0.25 * r.zoneCoverage + 0.15 * r.manCoverage + 0.2 * r.tackling + 0.15 * r.speed + 0.15 * r.awareness + 0.1 * r.ballSkills
            Position.K, Position.P -> 0.55 * r.kickPower + 0.45 * r.kickAccuracy
        }
        return v.toInt().coerceIn(1, 99)
    }
}
