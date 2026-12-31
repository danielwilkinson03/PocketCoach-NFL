package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.Market
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.TeamInfo
import kotlinx.serialization.Serializable
import kotlin.random.Random

/** How often the map of the league changes in a career. The player can change it at any time. */
@Serializable
enum class GrowthPace(val label: String, val blurb: String) {
    OFF("Never", "No club moves and no new clubs join."),
    NORMAL("Natural", "A club may move after five seasons or so, and two new clubs may join after about ten."),
    SOON("Soon", "The owners vote on two new clubs at the next league meeting, and clubs move more often."),
}

/** A city that has been promised a club. */
@Serializable
class PromisedClub(val info: TeamInfo, val marketId: String)

/** The owners voted to grow the league: two clubs that play their first game in [firstSeason]. */
@Serializable
class ExpansionPlan(val firstSeason: Int, val clubs: List<PromisedClub>)

/** A club that joined the league during this career. */
@Serializable
class NewClub(val teamId: String, val firstSeason: Int, val marketId: String)

/** A club that moved. [season] is its first in the new city. */
@Serializable
class ClubMove(val season: Int, val teamId: String, val from: String, val to: String, val marketId: String, val renamed: Boolean)

/** Your owner wants to move the club, and you have a say. [options] are market ids. */
@Serializable
class MoveTalk(val season: Int, val options: List<String>)

/** One pick of the expansion draft. [playerId] is his id at the new club. */
@Serializable
class ExpansionPick(val overall: Int, val teamId: String, val from: String, val playerId: Int, val name: String, val pos: Position, val rating: Int)

/** Everything about a changing league: moves, new clubs and the expansion draft. */
@Serializable
class GrowthState(
    var pace: GrowthPace = GrowthPace.NORMAL,
    var plan: ExpansionPlan? = null,
    val clubs: MutableList<NewClub> = mutableListOf(),
    val moves: MutableList<ClubMove> = mutableListOf(),
    var talk: MoveTalk? = null,
    /** The players you protect in the expansion draft, and the season you chose them (0 = the staff's list). */
    val safe: MutableSet<Int> = mutableSetOf(),
    var safeSeason: Int = 0,
    val picks: MutableList<ExpansionPick> = mutableListOf(),
    var draftDone: Boolean = false,
)

/**
 * The league map over a long career. Struggling clubs in small markets can move to a new city, and once a career the
 * owners can add two clubs, one per conference. The new clubs are founded at the season review before their first season,
 * sign players off the street, and then stock their rosters in the expansion draft at the end of the re-signing period.
 * New cities come from datapack/expansion.json.
 */
object Expansion {
    /** The most players a club has to leave open in the expansion draft (never more than two in five of those who can be picked). */
    const val OPEN = 10
    /** After losing a player, a club pulls this many more off the list. */
    const val PULL_BACK = 2
    /** The most players one club can lose. */
    const val MAX_LOST = 2
    /** Picks for each new club. */
    const val ROUNDS = 25
    /** Money your owner puts in the facilities fund when you agree to move (thousands). */
    const val MOVE_FUND_K = 15_000
    /** Marks a new club's extra draft picks, above the numbers compensatory picks use (one per club at most). */
    const val EXTRA_PICK = 99

    fun market(id: String): Market? = DataPackLoader.markets().firstOrNull { it.id == id }

    /** A club that has been founded but hasn't played a season yet. */
    fun isNew(c: Career, teamId: String): Boolean = c.growth.clubs.any { it.teamId == teamId && it.firstSeason > c.season }

    /** The new clubs in this offseason's expansion draft, first pick first. */
    fun newClubs(c: Career): List<String> = c.growth.clubs.filter { it.firstSeason > c.season }.map { it.teamId }

    /** Has this club changed cities during the career? */
    fun moved(c: Career, teamId: String): Boolean = c.growth.moves.any { it.teamId == teamId }

    /** How many clubs drafted in the spring before [season]. */
    fun clubsIn(c: Career, season: Int): Int = c.teams.size - c.growth.clubs.count { it.firstSeason > season }

    /** The rivalry's name, unless one of the clubs left town: then the old name no longer fits. */
    fun rivalryName(c: Career, a: String, b: String): String = if (moved(c, a) || moved(c, b)) "" else Rivalries.nameFor(a, b)

    // ---------- the league meeting ----------

    /** The owners' meeting each March: a vote on new clubs, or a club that wants to move. Called as the offseason begins. */
    fun leagueMeeting(c: Career) {
        val g = c.growth
        g.talk = null
        if (g.pace == GrowthPace.OFF) return
        val rng = Random(RosterGen.mix(c.worldSeed xor 0x6A09E6L, c.season * 6_151L))
        val seasons = c.history.size
        val soon = g.pace == GrowthPace.SOON
        if (g.clubs.isEmpty() && g.plan == null) {
            val chance = if (soon) 1.0 else if (seasons < 8) 0.0 else 0.15 + (seasons - 8) * 0.1
            if (rng.nextDouble() < chance) { approve(c, rng); return }
        }
        // One big change at a time: nobody moves while new clubs are on the way.
        if (g.plan != null || newClubs(c).isNotEmpty()) return
        val last = g.moves.maxOfOrNull { it.season } ?: 0
        if (seasons < (if (soon) 1 else 5) || c.season + 1 - last < (if (soon) 2 else 4) || g.moves.size >= MAX_MOVES) return
        if (rng.nextDouble() >= (if (soon) 0.6 else 0.14)) return
        val team = restless(c, rng) ?: return
        val options = openMarkets(c, c.info(team).division, rng).take(3)
        if (options.isEmpty()) return
        if (team == c.userTeamId && c.role == Role.HC) {
            g.talk = MoveTalk(c.season + 1, options.map { it.id })
            c.news.add(0, "Your owner is talking to other cities about moving ${c.userTeam.club}, and wants to know where you stand. See League map.")
        } else {
            val m = options.first()
            // Most clubs take their name along; some start over.
            move(c, team, m.id, if (rng.nextInt(100) < 40) freeLook(c, m, rng) else null)
        }
    }

    private const val MAX_MOVES = 4

    /** A club that may leave town: a small market and years of losing. */
    private fun restless(c: Career, rng: Random): String? {
        val list = c.teams.mapNotNull { t ->
            if (c.growth.clubs.any { it.teamId == t.id } || moved(c, t.id)) return@mapNotNull null
            val brand = c.info(t.id).brand
            val finish = c.league.clubs[t.id]?.finishes?.takeIf { it.isNotEmpty() }?.average() ?: return@mapNotNull null
            if (brand >= 66 || finish <= c.teams.size / 2) return@mapNotNull null
            val weight = (66 - brand) + (finish - c.teams.size / 2) * 2
            t.id to if (t.id == c.userTeamId) weight * 3 else weight
        }
        var roll = rng.nextDouble() * list.sumOf { it.second }
        return list.firstOrNull { roll -= it.second; roll < 0 }?.first
    }

    /** Cities without a club, the best fits for a division first. */
    private fun openMarkets(c: Career, division: String, rng: Random): List<Market> {
        val g = c.growth
        val used = (g.clubs.map { it.marketId } + g.moves.map { it.marketId } + g.plan?.clubs.orEmpty().map { it.marketId }).toSet()
        return DataPackLoader.markets().filter { m -> m.id !in used && m.looks.any { free(c, it.nickname) } && c.teamInfo.none { it.city == m.city } }
            .map { it to it.brand * 0.4 + (if (division.endsWith(it.region)) 12 else 0) + rng.nextDouble() * 25 }.sortedByDescending { it.second }.map { it.first }
    }

    private fun free(c: Career, nickname: String) = c.teamInfo.none { it.nickname == nickname } && c.growth.plan?.clubs.orEmpty().none { it.info.nickname == nickname }

    private fun freeLook(c: Career, m: Market, rng: Random): Int = m.looks.indices.filter { free(c, m.looks[it].nickname) }.random(rng)

    // ---------- moving ----------

    /** Move a club. [look] is the new identity from the market's list, or null to keep the name, colors and logo. */
    fun move(c: Career, teamId: String, marketId: String, look: Int?) {
        val m = market(marketId) ?: return
        val old = c.info(teamId)
        val id = look?.let { m.looks.getOrNull(it) }
        val now = old.copy(
            club = m.club, abbr = m.abbr, city = m.city, state = m.state, stadium = m.stadium.name,
            brand = ((old.brand + m.brand) / 2 + 5).coerceAtMost(90), facilities = maxOf(old.facilities, 80),
            nickname = id?.nickname ?: old.nickname, primaryColor = id?.primaryColor ?: old.primaryColor, secondaryColor = id?.secondaryColor ?: old.secondaryColor,
            logo = if (id == null) old.logo else "", rebranded = old.rebranded || id != null,
        )
        c.teamInfo = c.teamInfo.map { if (it.id == teamId) now else it }
        c.growth.moves += ClubMove(c.season + 1, teamId, old.fullName, now.fullName, m.id, renamed = id != null)
        Rivalries.state(c).series.filter { it.involves(teamId) }.forEach { it.name = "" }
        val line = "The ${old.fullName} are moving to ${m.city}" + (if (id != null) " and will be called the ${now.fullName}." else ".")
        c.news.add(0, line)
        News.move(c, "${old.fullName} are moving to ${m.city}", "$line They open the ${c.season + 1} season at ${m.stadium.name}." +
            " They stay in the ${old.division}.", listOf(teamId), big = true)
        if (teamId == c.userTeamId) settleIn(c)
    }

    /** Your own club in its new home: a new stadium, money for the rest, and fans who don't know you yet. */
    private fun settleIn(c: Career) {
        val f = Facilities.state(c)
        f.projects.removeAll { it.area == FacilityArea.STADIUM }
        f.areas.first { it.area == FacilityArea.STADIUM }.let { it.level = Facilities.MAX_LEVEL; it.condition = 100 }
        f.fundK += MOVE_FUND_K
        c.chemistry = (c.chemistry - 5).coerceAtLeast(0)
        val fans = Fans.state(c)
        fans.mood = 50
        fans.drivers.add(0, FanDriver(c.season, "Offseason", "A new city", 0))
    }

    /** Your owner's question about moving, while it can still be answered: once the season starts, the club stays. */
    fun talk(c: Career): MoveTalk? = c.growth.talk?.takeIf { c.phase == SeasonPhase.OFFSEASON }

    /** What you told your owner: move to [marketId] with a new [look] (or null to keep the name), or stay when [marketId] is null. */
    fun answerMove(c: Career, marketId: String?, look: Int?) {
        val talk = talk(c) ?: return
        if (marketId != null && marketId !in talk.options) return
        c.growth.talk = null
        if (marketId != null) { move(c, c.userTeamId, marketId, look); return }
        val fans = Fans.state(c)
        fans.mood = (fans.mood + 10).coerceAtMost(100)
        fans.drivers.add(0, FanDriver(c.season, "Offseason", "You fought to keep the club in town", 10))
        val gm = GeneralManagers.state(c)
        gm.confidence = (gm.confidence - 6).coerceAtLeast(0)
        c.news.add(0, "${c.userTeam.club} is staying put. You told the owner the club belongs in ${c.userTeam.city}, and the fans noticed.")
    }

    // ---------- new clubs ----------

    private fun approve(c: Career, rng: Random) {
        // One club per conference, each in a division that suits its city.
        val conferences = Postseason.CONFERENCES.shuffled(rng)
        val markets = openMarkets(c, "", rng).take(2)
        if (markets.size < 2) return
        val names = mutableSetOf<String>()
        val clubs = markets.zip(conferences).map { (m, conf) ->
            val look = m.looks.filter { free(c, it.nickname) && it.nickname !in names }.random(rng)
            names += look.nickname
            PromisedClub(TeamInfo(
                id = m.id, club = m.club, nickname = look.nickname, abbr = m.abbr, division = "$conf ${m.region}", primaryColor = look.primaryColor,
                secondaryColor = look.secondaryColor, state = m.state, prestige = 25, city = m.city, stadium = m.stadium.name, brand = m.brand,
                rating = 72, facilities = 75, rebranded = true,
            ), m.id)
        }
        val first = c.season + 2
        c.growth.plan = ExpansionPlan(first, clubs)
        val (a, b) = clubs.map { it.info }
        c.news.add(0, "The owners voted to add two clubs: the ${a.fullName} (${a.division}) and the ${b.fullName} (${b.division}) join the league in $first.")
        News.move(c, "The league is growing: ${a.city} and ${b.city} get clubs", "The ${a.fullName} join the ${a.division} and the ${b.fullName} the ${b.division} in $first. " +
            "Next spring they stock their rosters in an expansion draft, and every club can lose up to two players.", emptyList(), big = true)
    }

    /**
     * The season review before their first season: the promised clubs join the league with a head coach, 41 players signed
     * off the street and their own draft picks. Does nothing when there's no plan for next season.
     */
    fun foundClubs(c: Career) {
        val g = c.growth
        val plan = g.plan?.takeIf { it.firstSeason == c.season + 1 } ?: return
        g.plan = null
        g.picks.clear(); g.safe.clear(); g.safeSeason = 0; g.draftDone = false
        val rng = Random(RosterGen.mix(c.worldSeed xor 0xBB67AEL, c.season * 4_099L))
        val lg = League.ensure(c)
        val clubs = plan.clubs.shuffled(rng)
        val rosters = clubs.associate { it.info.id to mutableListOf<Player>() }
        val pool = lg.freeAgents.filter { it.available }.sortedByDescending { League.keepValue(it) }.toMutableList()
        for ((pos, n) in RosterGen.rosterShape) repeat(n) {
            for (club in clubs) {
                val p = pool.firstOrNull { it.position == pos }?.also { pool.remove(it) } ?: RosterGen.player(0, pos, rng.nextInt(58, 65), rng, 24, 1, RosterGen.college(rng))
                rosters.getValue(club.info.id) += p.copy(id = lg.nextId++, salaryK = FrontOffice.minimumK(p, c.season + 1), contractEnd = c.season + 1, guaranteedK = 0, energy = 100, morale = Morale.NEUTRAL)
            }
        }
        val signed = rosters.values.flatten().map { it.name to it.position }.toSet()
        lg.freeAgents = lg.freeAgents.filterNot { (it.name to it.position) in signed }
        val seasons = c.office.picks.map { it.season }.distinct()
        for (club in clubs) {
            val info = club.info
            c.teamInfo = c.teamInfo + info
            c.teams += TeamSeason(info.id, info.prestige, rating = info.rating)
            League.foundClub(c, info.id, rosters.getValue(info.id))
            League.gameTeam(c, info.id).let { gt -> c.ts(info.id)!!.apply { offense = gt.offenseRating; defense = gt.defenseRating; rating = League.teamOverall(gt) } }
            for (s in seasons) for (r in 1..Draft.ROUNDS) c.office.picks += DraftPick(s, r, info.id, info.id)
            // A little help at the start, as real expansion clubs got: an extra pick in Rounds 2 to 4 of the first two drafts.
            for (s in seasons.sorted().take(2)) for (r in 2..4) c.office.picks += DraftPick(s, r, info.id, info.id, comp = EXTRA_PICK)
            c.lastPlaces += info.id
            val legacy = Rivalries.state(c)
            legacy.clubs[info.id] = ClubState(info.id, firstSeason = c.season + 1, allTime = false)
            c.teams.map { it.id }.filter { it != info.id && c.info(it).division == info.division }.forEach { foe ->
                legacy.series += SeriesState(info.id, foe, "", firstYear = c.season + 1)
            }
            g.clubs += NewClub(info.id, c.season + 1, club.marketId)
            c.news.add(0, "The ${info.fullName} are open for business and looking for a coach. The expansion draft comes at the end of the re-signing period.")
        }
    }

    /** One of the new clubs calls you: a job with no history, no bad contracts and no excuses. */
    fun jobOffer(c: Career): JobOffer? {
        val clubs = newClubs(c)
        if (clubs.isEmpty()) return null
        val role = if (c.role == Role.HC && !c.fired || c.reputation >= 45) Role.HC else c.role
        val club = clubs[Random(c.worldSeed + c.season * 173L).nextInt(clubs.size)]
        return JobOffer(club, role, if (role == Role.HC) "A brand-new club. You'd make the expansion draft picks and build it your way." else "A brand-new club that needs a staff.",
            status = OfferStatus.INTERVIEW)
    }

    // ---------- the expansion draft ----------

    /** The expansion draft hasn't been held yet this offseason (it closes with the re-signing period). */
    fun draftOpen(c: Career): Boolean = c.phase == SeasonPhase.OFFSEASON && c.offseasonStep == OffseasonStep.RESIGN && !c.growth.draftDone && newClubs(c).isNotEmpty()

    /** You make the picks: you're the head coach of a new club. */
    fun youPick(c: Career): Boolean = c.role == Role.HC && isNew(c, c.userTeamId)

    /** You choose who to protect: you're the head coach anywhere else. */
    fun youProtect(c: Career): Boolean = c.role == Role.HC && !isNew(c, c.userTeamId)

    /** Can a new club take him at all? Expiring deals and players finishing their first season are off limits. */
    fun eligible(c: Career, p: Player): Boolean = p.contractEnd > c.season && p.exp > 0

    /** What a club loses if he goes: talent and upside, less what his contract costs beyond his worth. */
    fun worth(c: Career, p: Player): Double {
        val deal = ((FrontOffice.marketK(p, c.season + 1) - p.salaryK) / 1000.0 * 0.5).coerceIn(-5.0, 4.0)
        val spot = when (p.position) { Position.QB -> 4.0; Position.K, Position.P -> -10.0; else -> 0.0 }
        return League.keepValue(p) + deal + spot - ((p.age - 29) * 1.0).coerceIn(0.0, 6.0)
    }

    fun lost(c: Career, teamId: String): Int = c.growth.picks.count { it.from == teamId }

    /** The players the staff would protect, best first. */
    private fun staffList(c: Career, players: List<Player>, n: Int): List<Player> = players.filter { eligible(c, it) }.sortedByDescending { worth(c, it) }.take(n)

    /** How many players a club can protect: all it has under contract but ten, or three in five when it's short. */
    fun protectLimit(c: Career, teamId: String): Int {
        // Counted as the list was before anyone left.
        val n = FrontOffice.rosterOf(c, teamId).count { eligible(c, it) } + lost(c, teamId)
        return n - minOf(OPEN, (n * 2 + 4) / 5)
    }

    /** Who a club has protected right now (it adds two after every loss). */
    fun safeIds(c: Career, teamId: String): Set<Int> {
        val roster = FrontOffice.rosterOf(c, teamId)
        val n = protectLimit(c, teamId) + PULL_BACK * lost(c, teamId)
        if (teamId != c.userTeamId || !youProtect(c) || c.growth.safeSeason != c.season) return staffList(c, roster, n).map { it.id }.toSet()
        val mine = roster.filter { it.id in c.growth.safe && eligible(c, it) }
        // The staff fill any places you left open.
        return (mine + staffList(c, roster - mine.toSet(), n - mine.size)).map { it.id }.toSet()
    }

    /** Protect a player, or take him off the list. Returns why you can't, or null. */
    fun toggleSafe(c: Career, id: Int): String? {
        val g = c.growth
        val p = c.roster.firstOrNull { it.id == id } ?: return "Not on your roster"
        if (!eligible(c, p)) return "He can't be picked"
        if (g.safeSeason != c.season) { val start = safeIds(c, c.userTeamId); g.safe.clear(); g.safe += start; g.safeSeason = c.season }
        g.safe.retainAll(c.roster.map { it.id }.toSet())
        if (id in g.safe) { g.safe -= id; return null }
        val limit = protectLimit(c, c.userTeamId)
        if (g.safe.size >= limit) return "You can protect $limit. Take someone off the list first."
        g.safe += id
        return null
    }

    /** Your protected list as you've set it (the staff's until you change something). */
    fun yourList(c: Career): Set<Int> = if (c.growth.safeSeason == c.season) c.growth.safe.toSet() else safeIds(c, c.userTeamId)

    /** Everyone the new clubs can take now: the club he plays for and the player. */
    fun exposed(c: Career): List<Pair<String, Player>> {
        val new = newClubs(c)
        return c.teams.map { it.id }.filter { it !in new && lost(c, it) < MAX_LOST }.flatMap { id ->
            val safe = safeIds(c, id)
            FrontOffice.rosterOf(c, id).filter { eligible(c, it) && it.id !in safe }.map { id to it }
        }
    }

    /** The club on the clock, or null when the draft is over. The order turns around every round. */
    fun onClock(c: Career): String? {
        val clubs = newClubs(c)
        val n = c.growth.picks.size
        if (c.growth.draftDone || clubs.isEmpty() || n >= clubs.size * ROUNDS) return null
        val i = n % clubs.size
        return if (n / clubs.size % 2 == 0) clubs[i] else clubs[clubs.size - 1 - i]
    }

    fun yourTurn(c: Career): Boolean = youPick(c) && onClock(c) == c.userTeamId

    /** New clubs keep this much room for free agency (thousands). */
    private fun reserveK(c: Career) = FrontOffice.capK(c.season + 1) / 4

    /** Why you can't take him, or null. */
    fun pickProblem(c: Career, teamId: String, p: Player): String? =
        if (p.salaryK > FrontOffice.spaceK(c, teamId)) "His contract doesn't fit under your cap" else null

    /** You're on the clock: take him. Computer picks up to your next turn follow. */
    fun pick(c: Career, from: String, id: Int): String? {
        if (!draftOpen(c) || !yourTurn(c)) return "You're not on the clock"
        val p = exposed(c).firstOrNull { it.first == from && it.second.id == id }?.second ?: return "He's protected or already gone"
        pickProblem(c, c.userTeamId, p)?.let { return it }
        take(c, c.userTeamId, from, p)
        runToYou(c)
        return null
    }

    /** The other club picks until it's your turn or the draft is over. */
    fun runToYou(c: Career) {
        if (!draftOpen(c)) return
        while (!yourTurn(c)) { if (!staffPick(c)) break }
        if (onClock(c) == null) close(c)
    }

    /** Your staff make this pick. */
    fun autoPick(c: Career) {
        if (!draftOpen(c)) return
        staffPick(c)
        runToYou(c)
    }

    /** Every pick still to come, made by the staffs. Safe to call when there is no draft. */
    fun finishDraft(c: Career) {
        if (!draftOpen(c)) return
        while (staffPick(c)) Unit
        close(c)
    }

    /** What a computer club that just joined pays on the open market compared with everyone else: nobody signs with an empty trophy case for less. */
    fun payFactor(c: Career, teamId: String): Double {
        val first = c.growth.clubs.firstOrNull { it.teamId == teamId }?.firstSeason ?: return 1.0
        return when (c.season + 1 - first) { 0 -> 1.2; 1 -> 1.12; 2 -> 1.06; else -> 1.0 }
    }

    private fun staffPick(c: Career): Boolean {
        val team = onClock(c) ?: return false
        val roster = FrontOffice.rosterOf(c, team)
        val mine = c.growth.picks.filter { it.teamId == team }.groupingBy { it.pos }.eachCount()
        val room = FrontOffice.spaceK(c, team) - reserveK(c)
        val rng = Random(RosterGen.mix(c.worldSeed + c.season, c.growth.picks.size * 271L))
        val list = exposed(c).filter { (_, p) -> (mine[p.position] ?: 0) < when (p.position) { Position.K, Position.P -> 1; Position.QB -> 2; else -> RosterGen.startersAt(p.position) + 1 } }
        val best = (list.filter { it.second.salaryK <= room }.ifEmpty { list.filter { it.second.salaryK <= FrontOffice.spaceK(c, team) } })
            .maxByOrNull { (_, p) -> worth(c, p) + FrontOffice.need(roster, p.position) * 0.25 + rng.nextDouble() * 3 } ?: run { c.growth.draftDone = true; return false }
        take(c, team, best.first, best.second)
        return true
    }

    /** He changes clubs with his contract; bonus money already paid stays on his old club's cap. The new club lets go of its weakest street signing at his position. */
    private fun take(c: Career, team: String, from: String, p: Player) {
        val lg = c.league
        if (from == c.userTeamId) {
            c.roster.removeAll { it.id == p.id }
            c.depth.values.forEach { it.remove(p.id) }
            c.office.talks.remove(p.id); c.office.tries.remove(p.id)
            c.growth.safe -= p.id
        } else lg.clubs[from]?.let { f -> f.players = f.players.filter { it.id != p.id } }
        if (p.bonusLeftK > 0) c.office.deadK[from] = (c.office.deadK[from] ?: 0) + p.bonusLeftK
        val mine = team == c.userTeamId
        val him = p.copy(prorateK = 0, bonusLeftK = 0, id = if (mine) c.nextPlayerId++ else lg.nextId++, formerClub = from, morale = Morale.NEUTRAL, reserve = false, reserveGames = 0, startStreak = 0)
        val drafted = c.growth.picks.filter { it.teamId == team }.map { it.playerId }.toSet()
        val spare = FrontOffice.rosterOf(c, team).filter { it.position == p.position && it.id !in drafted }
            .takeIf { FrontOffice.rosterOf(c, team).count { it.position == p.position } >= (RosterGen.rosterShape[p.position] ?: 1) }?.minByOrNull { League.keepValue(it) }
        if (mine) {
            c.roster.removeAll { it.id == spare?.id }
            c.depth.values.forEach { it.remove(spare?.id) }
            c.roster += him
            c.depth.getOrPut(him.position) { mutableListOf() }.add(him.id)
        } else lg.clubs.getValue(team).let { f -> f.players = f.players.filter { it.id != spare?.id } + him }
        if (spare != null) lg.freeAgents = lg.freeAgents + FrontOffice.unsigned(spare, team).copy(id = lg.nextId++)
        c.growth.picks += ExpansionPick(c.growth.picks.size + 1, team, from, him.id, p.name, p.position, p.overall)
    }

    private fun close(c: Career) {
        val g = c.growth
        g.draftDone = true
        val best = g.picks.maxByOrNull { it.rating } ?: return
        c.news.add(0, "Expansion draft: ${newClubs(c).joinToString(" and ") { c.info(it).club }} took ${plural(g.picks.size, "player")}. The biggest name was ${best.pos.label} ${best.name} of ${c.info(best.from).club}.")
        val ours = g.picks.filter { it.from == c.userTeamId }
        if (ours.isNotEmpty()) c.news.add(0, "You lost ${ours.joinToString(" and ") { "${it.pos.label} ${it.name} (${it.rating}) to ${c.info(it.teamId).club}" }} in the expansion draft.")
        else if (!isNew(c, c.userTeamId)) c.news.add(0, "You didn't lose anyone in the expansion draft.")
        for (id in newClubs(c)) {
            val top = g.picks.filter { it.teamId == id }.sortedByDescending { it.rating }.take(3)
            News.move(c, "${c.info(id).club} picks its first team", "The ${c.info(id).fullName} came out of the expansion draft with " + top.joinToString(", ") { "${it.pos.label} ${it.name} (from ${c.info(it.from).club})" } + " and more.", listOf(id))
        }
    }

    /** One line for buttons and cards: what's happening on the league map. */
    fun headline(c: Career): String {
        val g = c.growth
        val plan = g.plan
        return when {
            talk(c) != null -> "Your owner is thinking about moving. He wants your answer."
            draftOpen(c) && youPick(c) -> "Expansion draft: you're building the team"
            draftOpen(c) -> "Expansion draft: protect your players"
            plan != null -> plan.clubs.joinToString(" and ") { it.info.club } + " join in ${plan.firstSeason}"
            g.moves.isEmpty() && g.clubs.isEmpty() -> "${c.teams.size} clubs. Nobody has moved in your career."
            else -> "${c.teams.size} clubs, ${plural(g.moves.size, "move")} in your career"
        }
    }
}
