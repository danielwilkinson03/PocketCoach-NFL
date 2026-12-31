package com.pocketcoach.engine.model

import kotlinx.serialization.Serializable

/** Static club info from the data pack. Never hard-code club names in logic. */
@Serializable
data class TeamInfo(
    val id: String,
    /** Place name used on scoreboards and in stories ("Buffalo", "NY Giants"). */
    val club: String,
    val nickname: String,
    val abbr: String,
    /** Conference and division together ("AFC East"). */
    val division: String,
    val primaryColor: String,
    val secondaryColor: String,
    val state: String,
    /** How the club stands around the league, 1..99: drives free agents' interest and the owner's expectations. */
    val prestige: Int,
    val city: String = "",
    val stadium: String = "",
    /** Long-term brand 1..99 (the league's biggest names high), separate from how good the team is right now. */
    val brand: Int = 0,
    /** Team overall today, and its offense/defense split (0 = derive from prestige). */
    val rating: Int = 0,
    val offenseRating: Int = 0,
    val defenseRating: Int = 0,
    /** Team star tier 0.5..5. */
    val stars: Double = 0.0,
    /** Facilities grade 1..99. */
    val facilities: Int = 50,
    /** Real Super Bowl wins, by season. */
    val titles: List<Int> = emptyList(),
    /** Logo file inside the data pack folder (datapack/logos/...). */
    val logo: String = "",
    /** Took a new name and colors during the career (or joined the league in it): the real uniforms no longer apply. */
    val rebranded: Boolean = false,
) {
    /** "AFC" or "NFC". */
    val conference: String get() = division.substringBefore(' ')
    /** "Buffalo Bills", "NY Giants". */
    val fullName: String get() = if (club.endsWith(nickname)) club else "$club $nickname"
    /** Team overall: the data pack's rating, or one derived from prestige. */
    val overall: Int get() = if (rating > 0) rating else (72 + prestige * 0.18).toInt()
    val offOverall: Int get() = if (offenseRating > 0) offenseRating else overall
    val defOverall: Int get() = if (defenseRating > 0) defenseRating else overall
    val starTier: Double get() = if (stars > 0) stars else when {
        overall >= 88 -> 5.0; overall >= 86 -> 4.5; overall >= 84 -> 4.0; overall >= 82 -> 3.5; overall >= 80 -> 3.0
        overall >= 78 -> 2.5; overall >= 76 -> 2.0; overall >= 74 -> 1.5; else -> 1.0
    }
}

/** One game of the real schedule in the data pack. */
@Serializable
data class PackGame(
    val week: Int,
    val home: String,
    val away: String,
    val neutral: Boolean = false,
    val venue: String = "",
    val city: String = "",
    val date: String = "",
    /** Real kickoff time, US Eastern ("20:20"). */
    val time: String = "",
)

@Serializable
data class PackSchedule(val season: Int, val regularWeeks: Int, val games: List<PackGame>)

/** A real roster entry: name, position, size, college, experience, contract and the game's rating. */
@Serializable
data class PackPlayer(
    val f: String,
    val l: String,
    val pos: String,
    val ht: Int = 0,
    val wt: Int = 0,
    val no: Int = 0,
    val col: String = "",
    val age: Int = 25,
    val exp: Int = 0,
    /** Overall draft pick (0 = undrafted). */
    val pick: Int = 0,
    val ovr: Int = 60,
    val pot: Int = 60,
    /** Yearly cap cost in thousands, the last season of the deal, and guaranteed money still owed (thousands). */
    val apy: Int = 0,
    val end: Int = 0,
    val gtd: Int = 0,
    /** Exact spot when the listed position is broader (OT, OG, C, EDGE, DT). */
    val spot: String = "",
    /** Second position of a real two-way player ("CB" for Travis Hunter). */
    val two: String = "",
    /** "P" = practice squad, "R" = injured reserve. */
    val sq: String = "",
)

/** A real head coach (datapack/coaches.json). */
@Serializable
data class PackCoach(val team: String, val name: String, val since: Int = 0)

@Serializable
data class PackCoaches(val coaches: List<PackCoach> = emptyList())

/** Typical weather for one month at a stadium, averaged over recent seasons (Open-Meteo archive). */
@Serializable
data class MonthClimate(
    /** Average daily high and low, Fahrenheit. */
    val high: Int,
    val low: Int,
    /** Share of days with rain (0.08 in or more), heavy rain (0.5 in or more) and snow. */
    val rain: Double = 0.0,
    val heavy: Double = 0.0,
    val snow: Double = 0.0,
    /** Average daily peak wind, mph. */
    val wind: Int = 10,
)

/** A real stadium: roof, playing surface, location, size and local climate. */
@Serializable
data class VenueInfo(
    val name: String,
    val city: String = "",
    val state: String = "",
    val indoor: Boolean = false,
    /** Artificial turf (false = natural grass). */
    val turf: Boolean = false,
    val elevationFt: Int = 0,
    val lat: Double = 0.0,
    /** IANA time zone ("America/New_York"), for local kickoff times. */
    val timezone: String = "",
    /** Real seating capacity. */
    val capacity: Int = 0,
    /** Month number ("9" = September) to typical weather. */
    val climate: Map<String, MonthClimate> = emptyMap(),
    /** Painted field color ("#1F4FB8") for the few famous non-green fields; null = green. Hand-kept in tools/datapack/venue_overrides.json. */
    val turfColor: String? = null,
)

/** A name and two colors a club can take in a new city. */
@Serializable
data class MarketLook(val nickname: String, val primaryColor: String, val secondaryColor: String)

/** A city without a club (datapack/expansion.json): clubs can move there, or it can win an expansion club. [region] is the division that suits it. */
@Serializable
data class Market(
    val id: String,
    val club: String,
    val abbr: String,
    val city: String,
    val state: String,
    val region: String,
    val brand: Int,
    val looks: List<MarketLook>,
    val stadium: VenueInfo,
)

@Serializable
data class PackMarkets(val markets: List<Market> = emptyList())

@Serializable
data class PackVenues(val venues: List<VenueInfo>)

@Serializable
data class DataPack(
    val season: Int,
    val note: String = "",
    val teams: List<TeamInfo>,
) {
    /** The eight divisions, AFC first. */
    val divisions: List<String> by lazy { teams.map { it.division }.distinct().sorted() }
}

@Serializable
enum class Role(val label: String, val longLabel: String) {
    OC("OC", "Offensive Coordinator"),
    DC("DC", "Defensive Coordinator"),
    HC("HC", "Head Coach");

    val callsOffenseByDefault get() = this == OC || this == HC
    val callsDefenseByDefault get() = this == DC
}

/** A real rivalry from datapack/rivalries.json: series record through [PackRivalries.lastSeason]. teams[0] is "A". */
@Serializable
data class PackRivalry(
    val teams: List<String>,
    val name: String,
    val trophy: String = "",
    val group: String = "",
    /** False when the real series record couldn't be read; the game then counts from its first season. */
    val known: Boolean = false,
    val firstYear: Int = 0,
    val winsA: Int = 0,
    val winsB: Int = 0,
    val ties: Int = 0,
    val streakTeam: String = "",
    val streak: Int = 0,
    val longestTeam: String = "",
    val longest: Int = 0,
    val longestYears: String = "",
    val lastYear: Int = 0,
    val lastWinner: String = "",
    val lastScore: String = "",
    val bigWinTeam: String = "",
    val bigWinMargin: Int = 0,
    val bigWinText: String = "",
    /** The last ten real meetings before the game's first season (nflverse), oldest first. */
    val recent: List<PackMeeting> = emptyList(),
)

/** One real past meeting of a rivalry: scores of teams[0] ("A") and teams[1], and the home team ("" = neutral site). */
@Serializable
data class PackMeeting(val season: Int, val scoreA: Int, val scoreB: Int, val home: String = "")

/** A trophy shared by more than two clubs. */
@Serializable
data class PackTrophyGroup(val id: String, val name: String, val teams: List<String>, val holder: String = "")

@Serializable
data class PackRivalries(val lastSeason: Int, val rivalries: List<PackRivalry>, val groups: List<PackTrophyGroup> = emptyList())

