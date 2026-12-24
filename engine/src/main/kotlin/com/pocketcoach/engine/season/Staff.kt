package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.Names
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.sim.TeamFactory
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import kotlin.random.Random

/** Offensive and defensive scheme families a coordinator brings. */
@Serializable
enum class Scheme(val label: String, val offense: Boolean) {
    AIR_RAID("Spread pass", true), SPREAD_RPO("Spread RPO", true), PRO_STYLE("West Coast", true), POWER_RUN("Wide zone", true), OPTION("Vertical power", true),
    FOUR_THREE("4-3 attack", false), THREE_FOUR("3-4", false), FOUR_TWO_FIVE("4-2-5 nickel", false), THREE_THREE_FIVE("Simulated pressure", false), QUARTERS("Two-high quarters", false),
}

/** A coach on your staff or in the hiring pool. Ratings 1..99. */
@Serializable
class Coach(
    val name: String,
    val role: Role,
    /** Play calling and scheme skill (used when the computer calls that side, and for advice). */
    val calling: Int,
    /** Eye for talent: adds weekly scouting trips. */
    val scouting: Int,
    /** Player development: adds a little growth each offseason. */
    val development: Int,
    val scheme: Scheme,
    /** Yearly salary in $K. */
    val salaryK: Int,
    val age: Int,
    /** A line about where he comes from (your coaching tree), for the hiring screen. */
    val note: String = "",
    /** First season he coaches on your staff. */
    val since: Int = 0,
    /** His entry in your coaching tree (0 = none). */
    val treeId: Int = 0,
) {
    val overall get() = (calling * 0.5 + scouting * 0.25 + development * 0.25).roundToInt()
}

/**
 * Coaching staff, following docs/design/season-and-career.md: as head coach you hire your OC and DC from a pool
 * (ratings, scheme, salary against a staff budget); good coordinators get poached for head coaching jobs.
 * As a coordinator, the head coach and the other coordinator are computer coaches.
 */
object Staff {
    /** Yearly budget for the two coordinators, in $K. Real coordinators earn about $1.5-6M. */
    fun budgetK(c: Career): Int {
        val info = c.userTeam
        val brand = if (info.brand > 0) info.brand else c.userSeason.prestige
        val base = 4200 + brand * 45
        // The general manager's generosity and this season's budget meeting.
        return (base * GeneralManagers.staffBudgetFactor(c)).roundToInt()
    }

    fun payrollK(c: Career) = c.staff.filter { it.role != Role.HC }.sumOf { it.salaryK }

    fun coach(c: Career, role: Role): Coach? = c.staff.firstOrNull { it.role == role }

    /** Calling skill for a side: your own when you call it, else the coach who does. */
    fun offenseCalling(c: Career) = coach(c, Role.OC)?.calling ?: c.staffRating
    fun defenseCalling(c: Career) = coach(c, Role.DC)?.calling ?: c.staffRating

    /** Who advises you in games: the head coach advises coordinators, coordinators advise the head coach. */
    fun adviceQuality(c: Career): Int = when (c.role) {
        Role.HC -> listOfNotNull(coach(c, Role.OC), coach(c, Role.DC)).map { it.calling }.average().takeIf { !it.isNaN() }?.roundToInt() ?: c.staffRating
        else -> coach(c, Role.HC)?.calling ?: c.staffRating
    }

    /** Extra weekly scouting trips from the staff (0..4). */
    fun scoutingTrips(c: Career): Int = c.staff.sumOf { ((it.scouting - 55) / 15).coerceIn(0, 2) }.coerceAtMost(4)

    /** Extra offseason growth (0..2 overall points) from the staff's development skill. */
    fun developmentBonus(c: Career): Int = ((c.staff.map { it.development }.average().takeIf { !it.isNaN() } ?: 50.0) - 55).let { (it / 15).roundToInt().coerceIn(0, 2) }

    /** Fill any missing staff spots (new careers, old saves, a new job). */
    fun ensureStaff(c: Career) {
        val rng = Random(c.worldSeed + c.season * 211L + c.userTeamId.hashCode())
        val level = TeamFactory.coachRating(c.userSeason.prestige, c.worldSeed + c.season)
        val hired = mutableListOf<Coach>()
        // Hired now, before the season, or in the offseason for next season.
        val start = if (c.phase == SeasonPhase.REVIEW || c.phase == SeasonPhase.OFFSEASON) c.season + 1 else c.season
        for (role in Role.entries) {
            if (role == c.role || c.staff.any { it.role == role }) continue
            hired += makeCoach(role, level, rng, c, start)
        }
        c.staff.removeAll { it.role == c.role }
        // The club pays what its staff budget allows: new coordinators' salaries are scaled to fit.
        val others = payrollK(c)
        val asked = hired.filter { it.role != Role.HC }.sumOf { it.salaryK }
        val room = budgetK(c) - others
        c.staff += if (asked > 0 && asked > room) hired.map { co ->
            if (co.role == Role.HC) co else co.withSalary((co.salaryK.toLong() * room.coerceAtLeast(0) / asked).toInt().coerceAtLeast(MIN_SALARY_K))
        } else hired
        c.staffRating = c.staff.map { it.calling }.average().roundToInt()
        PositionCoaches.ensure(c)
    }

    private fun makeCoach(role: Role, level: Int, rng: Random, c: Career, since: Int = c.season + 1): Coach {
        val calling = (level + rng.nextInt(-10, 11)).coerceIn(35, 97)
        val offense = role == Role.OC || (role == Role.HC && rng.nextBoolean())
        val schemes = Scheme.entries.filter { it.offense == offense }
        val salary = when (role) {
            Role.HC -> 0
            else -> ((calling - 40) * 85 + rng.nextInt(100, 500)).coerceAtLeast(MIN_SALARY_K)
        }
        return Coach(
            "${Names.first[rng.nextInt(Names.first.size)]} ${Names.last[rng.nextInt(Names.last.size)]}", role, calling,
            (level + rng.nextInt(-15, 16)).coerceIn(30, 97), (level + rng.nextInt(-15, 16)).coerceIn(30, 97),
            schemes[rng.nextInt(schemes.size)], salary, rng.nextInt(32, 66), since = since,
        )
    }

    /**
     * Season end: your coordinators may be hired away as head coaches (more likely after a great year
     * and for highly rated coaches). Builds the hiring pool for any open spot. Returns news lines.
     */
    fun carousel(c: Career): List<String> {
        val news = mutableListOf<String>()
        val rng = Random(c.worldSeed + c.season * 223L)
        if (c.role == Role.HC) {
            val good = c.userSeason.wins >= 11
            // Two coordinators leaving in one offseason never take the same head coaching job.
            val picked = mutableSetOf<String>()
            for (co in c.staff.filter { it.role != Role.HC }.toList()) {
                val chance = ((co.calling - 66) / 2).coerceAtLeast(0) + (if (good) 12 else 0)
                if (rng.nextInt(100) < chance) {
                    val dest = c.teams.filter { it.id != c.userTeamId && it.id !in picked && !CoachingTree.taken(c, it.id, Role.HC) }.randomOrNull(rng)
                    dest?.let { picked += it.id }
                    c.staff.remove(co)
                    news += "Your ${co.role.label} ${co.name} left to become head coach at ${dest?.let { c.info(it.id).club } ?: "another club"}."
                    if (dest != null) CoachingTree.leftStaff(c, co, dest.id, Role.HC)?.let { news += "${co.name} joins your coaching tree." }
                    // He replaces the head coach there and becomes a rival you may face.
                    RivalCoaches.hireAssistant(c, co, dest?.id)
                }
            }
        }
        val level = TeamFactory.coachRating(c.userSeason.prestige, c.worldSeed + c.season + 1)
        c.coachPool = mutableListOf()
        for (role in listOf(Role.OC, Role.DC)) {
            if (role == c.role) continue
            repeat(6) { i -> c.coachPool += makeCoach(role, (level - 8 + i * 5).coerceAtMost(95), rng, c) }
            // Assistants from your coaching tree who would come back.
            CoachingTree.candidates(c, role).forEach { co ->
                c.coachPool += co
                news += "${co.name} from your coaching tree would come back as your ${co.role.label}."
            }
        }
        return news + PositionCoaches.carousel(c)
    }

    /**
     * Once a year, at the start of the offseason: everyone on your staff is a year older, and an old coordinator
     * (not the head coach you work for; his exit is in [League.carousel]) may retire. Returns news lines.
     */
    fun ageStaff(c: Career): List<String> {
        val news = mutableListOf<String>()
        val rng = Random(c.worldSeed + c.season * 227L)
        val aged = c.staff.map { it.withAge(it.age + 1) }
        c.staff.clear()
        c.staff += aged
        for (co in aged) {
            if (co.role == Role.HC || co.role == c.role) continue
            if (co.age >= 72 || co.age >= 66 && rng.nextInt(100) < 25) {
                c.staff.remove(co)
                news += "Your ${co.role.label} ${co.name} retired."
                CoachingTree.leftStaff(c, co, "", co.role)?.let { it.retired = true }
            }
        }
        return news
    }

    /** Lowest coordinator salary, in $K. */
    const val MIN_SALARY_K = 500

    private fun Coach.withSalary(k: Int) = Coach(name, role, calling, scouting, development, scheme, k, age, note, since, treeId)
    private fun Coach.withAge(a: Int) = Coach(name, role, calling, scouting, development, scheme, salaryK, a, note, since, treeId)

    /** Hire a coach from the pool. Returns a problem, or null when hired. A hire that lowers the payroll is always allowed. */
    fun hire(c: Career, coach: Coach): String? {
        if (c.role != Role.HC) return "Only the head coach hires coordinators"
        val replacing = coach(c, coach.role)
        val payroll = payrollK(c) - (replacing?.salaryK ?: 0) + coach.salaryK
        val cheaper = replacing != null && coach.salaryK <= replacing.salaryK
        if (payroll > budgetK(c) && !cheaper) return "Over the staff budget"
        replacing?.let { c.staff.remove(it); CoachingTree.leftStaff(c, it, "", it.role) }
        Fans.onHire(c, coach, replacing)
        c.staff += coach
        c.coachPool.remove(coach)
        if (coach.treeId != 0) CoachingTree.rejoined(c, coach)
        c.staffRating = c.staff.map { it.calling }.average().roundToInt()
        c.news.add(0, "You hired ${coach.name} (${coach.scheme.label}) as ${coach.role.longLabel}.")
        return null
    }

    /** Fire a coordinator (a pool replacement must be hired, or staff promote someone at season start). */
    fun fire(c: Career, coach: Coach) {
        if (c.role != Role.HC || coach.role == Role.HC) return
        c.staff.remove(coach)
        Fans.onFire(c, coach)
        CoachingTree.leftStaff(c, coach, "", coach.role)
        c.news.add(0, endSentence("You fired ${coach.role.label} ${coach.name}"))
    }
}
