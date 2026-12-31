package com.pocketcoach.engine.season

import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.PositionGroup
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.TeamInfo
import com.pocketcoach.engine.sim.GamePlanPoint
import com.pocketcoach.engine.sim.MatchupAdjustment
import com.pocketcoach.engine.sim.PlayMode
import kotlinx.serialization.Serializable

@Serializable
enum class CareerMode(val label: String, val blurb: String) {
    CAREER("Career mode", "Start as a coordinator with a struggling club and earn better jobs by winning."),
    PICK_ANY("Pick any job", "Choose any team and role from day one."),
}

@Serializable
enum class Difficulty(val label: String) { RELAXED("Relaxed"), NORMAL("Normal"), RUTHLESS("Ruthless"), NO_FIRING("Firing off") }

@Serializable
enum class SeasonPhase { REGULAR, POSTSEASON, REVIEW, OFFSEASON }

/** The offseason calendar: your expiring contracts, free agency, the draft, summer work, training camp and the cut to 53. */
@Serializable
enum class OffseasonStep(val label: String) {
    NONE("Season"), RESIGN("Your free agents"), FREE_AGENCY("Free agency"), DRAFT("NFL Draft"), SUMMER("Summer conditioning"),
    CAMP("Training camp"), PRESEASON("Preseason"), CUTS("Cut to 53"),
}

@Serializable
enum class Intensity(val label: String, val load: Int, val dev: Int, val injury: Double) {
    REST("Rest", 0, 0, 0.0), LIGHT("Light", 3, 1, 0.001), NORMAL("Normal", 6, 2, 0.004), HARD("Hard", 10, 4, 0.012);

    fun next() = entries[(ordinal + 1) % entries.size]
}

@Serializable
enum class Focus(val label: String, val groups: Set<PositionGroup>) {
    PASSING("Passing game", setOf(PositionGroup.QB, PositionGroup.WR, PositionGroup.TE)),
    RUNNING("Run game", setOf(PositionGroup.RB, PositionGroup.OL, PositionGroup.TE)),
    PASS_DEFENSE("Pass defense", setOf(PositionGroup.DB, PositionGroup.LB)),
    RUN_DEFENSE("Run defense", setOf(PositionGroup.DL, PositionGroup.LB)),
    FUNDAMENTALS("Fundamentals", PositionGroup.entries.toSet()),
}

@Serializable
class TeamSeason(
    val id: String,
    var prestige: Int,
    var offense: Int = 60,
    var defense: Int = 60,
    var wins: Int = 0,
    var losses: Int = 0,
    var divWins: Int = 0,
    var divLosses: Int = 0,
    var pointsFor: Int = 0,
    var pointsAgainst: Int = 0,
    var rank: Int = 0,
    var divChampion: Boolean = false,
    /** Team overall this season. */
    var rating: Int = 0,
    var ties: Int = 0,
    var divTies: Int = 0,
) {
    val strength get() = (offense + defense) / 2
    val games get() = wins + losses + ties
    /** Winning percentage: a tie is half a win. */
    val pct get() = if (games == 0) 0.0 else (wins + ties * 0.5) / games
    val record get() = if (ties > 0) "$wins-$losses-$ties" else "$wins-$losses"
    val divRecord get() = if (divTies > 0) "$divWins-$divLosses-$divTies" else "$divWins-$divLosses"
}

@Serializable
class ScheduledGame(
    val week: Int,
    val homeId: String,
    val awayId: String,
    val division: Boolean,
    val label: String = "",
    val neutral: Boolean = false,
    var homeScore: Int? = null,
    var awayScore: Int? = null,
    /** Stadium and city ("Lambeau Field", "Green Bay"), when known. */
    val venue: String = "",
    val city: String = "",
    /** Real calendar date (yyyy-mm-dd) of the game, when known. */
    var date: String = "",
    /** Kickoff time, Eastern ("20:20"), when known. */
    var time: String = "",
    /** Named rivalry trophy/game, if any. */
    val rivalry: String = "",
) {
    val played get() = homeScore != null
    fun involves(id: String) = homeId == id || awayId == id
    fun opponentOf(id: String) = if (homeId == id) awayId else homeId
    /** Who won, or null when it hasn't been played or ended in a tie. */
    fun winnerId(): String? = if (!played || tied) null else if (homeScore!! > awayScore!!) homeId else awayId
    val tied get() = homeScore != null && homeScore == awayScore
}

@Serializable
class WeekPrep(
    var practice: MutableMap<PositionGroup, MutableList<Intensity>> = defaultPractice(),
    var focus: Focus = Focus.FUNDAMENTALS,
    var gamePlan: MutableSet<GamePlanPoint> = mutableSetOf(),
    var rested: MutableSet<Int> = mutableSetOf(),
    var practiceSet: Boolean = false,
    var planSet: Boolean = false,
    var depthSet: Boolean = false,
    var lockerSet: Boolean = false,
    /** This week's practice has been run (growth and injury rolls happen once a week). */
    var practiceApplied: Boolean = false,
    /** MatchupAdjustment adjustments you picked for your side(s) of the ball. Only used once [matchupsSet]. */
    var matchups: MutableSet<MatchupAdjustment> = mutableSetOf(),
    /** You chose the matchup adjustments yourself; until then the staff picks them at kickoff. */
    var matchupsSet: Boolean = false,
    /** Play or sit questionable and doubtful players this week (missing = the trainers decide). */
    var injuryCalls: MutableMap<Int, com.pocketcoach.engine.model.InjuryCall> = mutableMapOf(),
    /** Film room answers this week, one per clip in [OpponentFilm.clips] order (-1 = skipped). */
    var filmQuiz: MutableList<Int> = mutableListOf(),
) {
    companion object {
        fun defaultPractice(): MutableMap<PositionGroup, MutableList<Intensity>> =
            PositionGroup.entries.associateWith { mutableListOf(Intensity.NORMAL, Intensity.HARD, Intensity.NORMAL, Intensity.LIGHT) }.toMutableMap()
    }
}

@Serializable
class ChemistryEvent(
    val title: String,
    val body: String,
    val choices: List<ChemistryChoice>,
    val playerId: Int? = null,
)

@Serializable
class ChemistryChoice(
    val label: String,
    val effect: String,
    val teamChem: Int,
    val playerMorale: Int,
)

@Serializable
class Goal(
    val text: String,
    val kind: GoalKind,
    val target: Int,
    var met: Boolean? = null,
    /** Why the boss set this target (the preseason projection behind it). */
    val note: String = "",
    /** The rival for [GoalKind.BEAT_RIVAL]. */
    val opponentId: String = "",
)

@Serializable
enum class GoalKind { WINS, POINTS_FOR_PER_GAME, POINTS_AGAINST_PER_GAME, WINNING_SEASON, MAKE_PLAYOFF, DIV_WINS, BEAT_RIVAL }

@Serializable
class JobOffer(
    val teamId: String,
    val role: Role,
    val pitch: String,
    /** Salary, years and buyout terms on the table (filled in by [Contracts.terms] when missing). */
    var terms: ContractTerms? = null,
    /** The result of contract talks, once you've negotiated (one try per offer). */
    var talks: String = "",
    /** An interview comes before the offer ([Interviews]). */
    var status: OfferStatus = OfferStatus.OFFERED,
    var interview: InterviewResult? = null,
    /** A club above your usual range that will only hire you after a great interview. */
    val reach: Boolean = false,
)

@Serializable
class SeasonRecord(
    val season: Int,
    val teamId: String,
    val role: Role,
    val wins: Int,
    val losses: Int,
    val finish: String,
    val goalsMet: Int,
    val goalsTotal: Int,
    /** The season's coaching grade 0-100 that feeds reputation (-1 = not graded). */
    val grade: Int = -1,
    /** Reputation before and after this season. */
    val reputationBefore: Int = -1,
    val reputationAfter: Int = -1,
    /** Final place in the power rankings (0 = unknown). */
    val rank: Int = 0,
    /** Won the division title. */
    val divChampion: Boolean = false,
    val ties: Int = 0,
) {
    val record get() = if (ties > 0) "$wins-$losses-$ties" else "$wins-$losses"
}

@Serializable
class Settings(
    var defaultMode: PlayMode = PlayMode.FULL,
    var hcCallsOffense: Boolean = true,
    var hcCallsDefense: Boolean = false,
    var advice: Boolean = true,
    var playSpeedFast: Boolean = false,
    /** What stops "sim ahead". */
    var simStopInjury: Boolean = true,
    /** Sim ahead stops when another club calls with a trade offer. */
    var simStopTrade: Boolean = true,
    var simStopBigGame: Boolean = true,
    var simStopLocker: Boolean = true,
    /** Sim ahead stops for a discipline decision. */
    var simStopDiscipline: Boolean = true,
)

/** The whole saved game. Mutable; the app bumps a version counter after changes. */
@Serializable
class Career(
    var saveVersion: Int = CURRENT_SAVE_VERSION,
    val worldSeed: Long,
    val mode: CareerMode,
    var season: Int,
    var userTeamId: String,
    var role: Role,
    val difficulty: Difficulty,
    /** Copy of the data pack's teams, so later data updates never break a save. */
    var teamInfo: List<TeamInfo>,
    val divisions: List<String>,
    var teams: MutableList<TeamSeason>,
    var schedule: MutableList<ScheduledGame>,
    var week: Int = 1,
    var phase: SeasonPhase = SeasonPhase.REGULAR,
    var roster: MutableList<Player>,
    var depth: MutableMap<Position, MutableList<Int>>,
    var prep: WeekPrep = WeekPrep(),
    var chemistry: Int = 55,
    var event: ChemistryEvent? = null,
    var goals: MutableList<Goal> = mutableListOf(),
    var hotSeat: Int = 20,
    var reputation: Int = 30,
    var missedGoalSeasons: Int = 0,
    /** The boss's preseason projection of regular-season wins (0 = not set; older saves). */
    var expectedWins: Double = 0.0,
    var history: MutableList<SeasonRecord> = mutableListOf(),
    var news: MutableList<String> = mutableListOf(),
    var offers: MutableList<JobOffer> = mutableListOf(),
    var fired: Boolean = false,
    var nextPlayerId: Int = 1,
    var settings: Settings = Settings(),
    /** Team ids in the playoff, by seed. */
    var playoffSeeds: MutableList<String> = mutableListOf(),
    var champion: String? = null,
    /** The user's own coordinators/head coach skill, used for advice and AI calls. */
    var staffRating: Int = 65,
    var lastWeekSummary: MutableList<String> = mutableListOf(),
    /** Regular-season weeks. */
    var regularWeeks: Int = Schedule.WEEKS,
    /** Cap, contracts, picks, practice squad and transactions. */
    var office: OfficeState = OfficeState(),
    /** The coming draft: the class, your scouting and your board. */
    var draft: DraftState = DraftState(),
    /** Last season's division places (every division's clubs in order) and champion: they set the next schedule. */
    var lastPlaces: MutableList<String> = mutableListOf(),
    var lastChampion: String = "",
    var offseasonStep: OffseasonStep = OffseasonStep.NONE,
    /** Your coaching staff; empty in older saves until the next season starts. */
    var staff: MutableList<Coach> = mutableListOf(),
    /** Coaches available to hire this offseason. */
    var coachPool: MutableList<Coach> = mutableListOf(),
    /** Position coaches, one per practice group (filled in when an older save loads). */
    var positionCoaches: MutableList<PositionCoach> = mutableListOf(),
    /** Position coaches available to hire. */
    var positionPool: MutableList<PositionCoach> = mutableListOf(),
    /** A game in progress: the setup seed and every call made so far, replayed on load. */
    var liveGame: LiveGameLog? = null,
    /** Your personal call sheet: pinned plays per situation. */
    var callSheet: com.pocketcoach.engine.sim.CallSheet = com.pocketcoach.engine.sim.CallSheet(),
    /** Practice plans you saved to reuse. */
    var practicePlans: MutableList<PracticePlan> = mutableListOf(),
    /** Your club's facilities and facilities fund; built from the data pack when missing. */
    var facilities: FacilityState? = null,
    /** News section: stories, last power rankings and the preview show's pick records. */
    var desk: NewsDesk = NewsDesk(),
    /** Your play-calling tendencies from recent games, which opponents study. */
    var userFilm: com.pocketcoach.engine.sim.TendencyFilm? = null,
    /** Press conferences and player storylines. */
    var media: MediaState = MediaState(),
    /** Rivalry series, trophies, win streaks and club history (built from the data pack on first use). */
    var legacy: LegacyState = LegacyState(),
    /** Plays drawn in the play editor. */
    var customPlays: com.pocketcoach.engine.sim.CustomPlaybook = com.pocketcoach.engine.sim.CustomPlaybook(),
    /** Plays the user starred to keep, newest first. */
    var savedHighlights: MutableList<com.pocketcoach.engine.sim.Clip> = mutableListOf(),
    /** The national Top 5 plays of the latest week, best first. */
    var topPlays: MutableList<com.pocketcoach.engine.sim.Clip> = mutableListOf(),
    var topPlaysLabel: String = "",
    /** Awards, record books, Rings of Honor and the Hall of Fame. */
    var honors: HonorsState = HonorsState(),
    /** The rulebook games are played under, the competition committee's proposal and past changes. */
    var rulebook: Rulebook = Rulebook(),
    /** Your contract, career earnings and any extension on the table (built on first use). */
    var contracts: ContractState = ContractState(),
    /** Legends day, color-out and pregame-show picks for this season. */
    var atmosphere: AtmosphereState = AtmosphereState(),
    /** Every club's roster and head coach, and the free agents; built from the data pack when empty. */
    var league: LeagueState = LeagueState(),
    /** Weekly 0-100 film grades for your players; starts empty. */
    var film: FilmRoom = FilmRoom(),
    /** The season you announced as your last (0 = none). */
    var farewellSeason: Int = 0,
    /** Moments from the farewell tour, for the yearbook. */
    var farewellNotes: MutableList<String> = mutableListOf(),
    /** Set when you retire: the career is over and this save lives in the Retired section. */
    var retired: Yearbook? = null,
    /** Your hate-week approach for this week's rivalry game. */
    var rivalryWeek: RivalryWeekState = RivalryWeekState(),
    /** Your coaching tree: assistants who worked under you, their branches and your mentors. */
    var tree: CoachingTreeState = CoachingTreeState(),
    /** Discipline cases, and suspensions. */
    var discipline: DisciplineState = DisciplineState(),
    /** Team captains voted in before each season; the vote is held on first use. */
    var captains: CaptainState = CaptainState(),
    /** Mentors you picked for rookies: rookie id to veteran id. The staff pairs everyone else. */
    var mentorPicks: MutableMap<Int, Int> = mutableMapOf(),
    /** Fan reactions feed and fan mood meter. */
    var fans: FanState = FanState(),
    /** Every game you've coached, for your coach profile (starts with the season in progress). */
    var coachLog: CoachLog = CoachLog(),
    /** Every computer club's head coach: personalities, careers and feuds with you (built on first use). */
    var coaches: CoachLeagueState = CoachLeagueState(),
    /** Post-game report cards: grades for both sidelines' coaches and your key calls. */
    var grades: GradeBook = GradeBook(),
    /** Summer strength and conditioning plan per position group and last summer's results. */
    var summer: SummerState = SummerState(),
    /** This offseason's camp scrimmage and its position battles; last summer's winners start next season. */
    var camp: CampGameState? = null,
    /** How hard each position group rotates in your games; missing groups use the staff's default. */
    var rotation: MutableMap<com.pocketcoach.engine.model.Position, com.pocketcoach.engine.sim.RotationPlan> = mutableMapOf(),
    /** Which uniform sets you wore in recent games. */
    var uniforms: UniformState = UniformState(),
    /** Your club's general manager and your relationship with them (created on first use). */
    var gm: GmState? = null,
    /** Ticket office: season tickets, price and each home game's crowd. */
    var tickets: TicketState = TicketState(),
    /** Yearbook pages for every season and the season's signature play so far. */
    var yearbook: YearbookState = YearbookState(),
    /** Offseason position changes, kept so this offseason's moves can be undone. */
    var positionMoves: MutableList<PositionMove> = mutableListOf(),
    /** The road to the draft: pro days, visits, rumors, mock drafts and draft-night calls. */
    var road: DraftRoad = DraftRoad(),
    /** Preseason games and the Hard Knocks show. */
    var summerCamp: SummerCampState = SummerCampState(),
    /** Flexed games, early flights and resting starters. */
    var gameWeek: GameWeekState = GameWeekState(),
    /** Clubs that moved or joined the league, and the expansion draft. */
    var growth: GrowthState = GrowthState(),
    /** Super Bowl week, the Pro Bowl Games, NFL Honors night and Hall of Fame day. */
    var bigStage: BigStageState = BigStageState(),
    /** The waiver wire, holdouts and your say with the GM. */
    var moves: RosterMoves = RosterMoves(),
) {
    val firstPostseasonWeek get() = regularWeeks + 1

    fun info(id: String): TeamInfo = teamInfo.firstOrNull { it.id == id } ?: UNKNOWN_TEAM
    fun ts(id: String): TeamSeason? = teams.firstOrNull { it.id == id }
    val userTeam get() = info(userTeamId)
    val userSeason get() = ts(userTeamId)!!

    fun gamesFor(id: String) = schedule.filter { it.involves(id) }.sortedBy { it.week }
    fun userGameThisWeek(): ScheduledGame? = schedule.firstOrNull { it.week == week && it.involves(userTeamId) && !it.played }

    companion object {
        const val CURRENT_SAVE_VERSION = 1
        /** Most starred highlights kept; the oldest drop off. */
        const val MAX_SAVED_HIGHLIGHTS = 40
        val UNKNOWN_TEAM = TeamInfo("none", "Visitors", "Visitors", "VIS", "", "#5A6274", "#C8D0E6", state = "", prestige = 50)
    }
}

/** A game in progress, saved so closing the app mid-game loses nothing. Rebuilt with [com.pocketcoach.engine.sim.GameSim.replay]. */
@Serializable
class LiveGameLog(
    val season: Int,
    val week: Int,
    val mode: com.pocketcoach.engine.sim.PlayMode,
    val hcOffense: Boolean,
    val hcDefense: Boolean,
    val actions: MutableList<com.pocketcoach.engine.sim.GameAction> = mutableListOf(),
    /** Computer coaches learn your tendencies. */
    val scouting: Boolean = false,
    /**
     * Which version of the game-sim rules recorded these inputs ([com.pocketcoach.engine.sim.GameSim.RULES_VERSION]).
     * A rules change (like the realism rebalance) makes old inputs replay into a different game, so an
     * unfinished game from older rules is set aside and that week's game starts fresh. Old saves read as 1.
     */
    val rules: Int = 1,
    /** The custom playbook as it was at kickoff, so editing plays later never changes a saved game's replay. */
    val playbook: com.pocketcoach.engine.sim.CustomPlaybook? = null,
    /** Draw plays with their own dice, so the animation never changes a result. */
    val separateAnimRng: Boolean = false,
    /**
     * Which version of the team-building rules (rosters, game-day energy) the game started with
     * ([com.pocketcoach.engine.season.SeasonEngine.TEAM_RULES]). Older games are set aside like a rules change. Old saves read as 1.
     */
    val teams: Int = 1,
    /** Your uniform set for this game (index into the club's sets; -1 = the usual one). */
    val uniform: Int = -1,
    /** The rulebook at kickoff, so a rule change can never alter a saved game's replay. Null in older saves: the real 2026 rules. */
    val gameRules: com.pocketcoach.engine.sim.GameRules? = null,
    /** Size the crowd from ticket sales. */
    val gate: Boolean = false,
)
