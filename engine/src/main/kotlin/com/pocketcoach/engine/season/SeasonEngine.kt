package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.RosterGen
import com.pocketcoach.engine.model.DataPack
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Ratings
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.TeamInfo
import com.pocketcoach.engine.sim.GameSetup
import com.pocketcoach.engine.sim.Clip
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.GameTeam
import com.pocketcoach.engine.sim.PlayMode
import com.pocketcoach.engine.sim.TeamFactory
import com.pocketcoach.engine.sim.TeamSide
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random


/** Season rules: creating a career, schedules, simulating weeks, rankings, postseason and the offseason. */
object SeasonEngine {

    // ---------- new career ----------

    fun newCareer(pack: DataPack, mode: CareerMode, teamId: String, role: Role, difficulty: Difficulty, seed: Long): Career {
        val teams = pack.teams.map { TeamSeason(it.id, it.prestige, rating = it.overall) }.toMutableList()
        val info = pack.teams.first { it.id == teamId }
        val c = Career(
            worldSeed = seed,
            mode = mode,
            season = pack.season,
            userTeamId = teamId,
            role = role,
            difficulty = difficulty,
            teamInfo = pack.teams,
            divisions = pack.divisions,
            teams = teams,
            schedule = mutableListOf(),
            roster = mutableListOf(),
            depth = mutableMapOf(),
            reputation = if (mode == CareerMode.CAREER) 25 else info.prestige / 2 + 20,
        )
        val (active, _) = League.packRoster(c, teamId)
        c.roster = active.mapIndexed { i, p -> p.copy(id = i + 1) }.toMutableList()
        c.nextPlayerId = c.roster.size + 1
        c.depth = TeamFactory.bestDepth(c.roster).mapValues { it.value.toMutableList() }.toMutableMap()
        League.ensure(c)
        realPicks(c, pack)
        FrontOffice.fillSquad(c)
        startSeason(c)
        Rivalries.state(c)
        return c
    }

    /** Every club starts with its own picks in the next three drafts. */
    private fun realPicks(c: Career, pack: DataPack) {
        if (pack.season == c.season) FrontOffice.ensurePicks(c)
    }

    /** Coordinator jobs with struggling clubs offered at the start of career mode. */
    fun careerStartOptions(pack: DataPack, seed: Long): List<Pair<TeamInfo, Role>> {
        val rng = Random(seed)
        return pack.teams.sortedBy { it.prestige }.take(12).shuffled(rng).take(4)
            .mapIndexed { i, t -> t to if (i % 2 == 0) Role.OC else Role.DC }
    }

    fun startSeason(c: Career) {
        val rng = Random(c.worldSeed + c.season * 101L)
        c.phase = SeasonPhase.REGULAR
        Discipline.seasonStart(c)
        // Computer teams: this season's real rosters set their strength (and their team overall).
        League.ensure(c)
        for (t in c.teams) {
            if (t.id == c.userTeamId) continue
            val gt = League.gameTeam(c, t.id)
            t.offense = gt.offenseRating
            t.defense = gt.defenseRating
            t.rating = League.teamOverall(gt)
        }
        refreshUserRatings(c)
        c.teams.forEach { it.wins = 0; it.losses = 0; it.ties = 0; it.divWins = 0; it.divLosses = 0; it.divTies = 0; it.pointsFor = 0; it.pointsAgainst = 0; it.divChampion = false }
        c.schedule = Schedule.forSeason(c, rng).toMutableList()
        c.week = 1
        c.phase = SeasonPhase.REGULAR
        c.playoffSeeds.clear()
        c.champion = null
        c.offers.clear()
        c.prep = WeekPrep()
        WeekPlanner.newSeasonChemistry(c)
        c.goals = Goals.forSeason(c).toMutableList()
        c.staffRating = TeamFactory.coachRating(c.info(c.userTeamId).prestige, c.worldSeed + c.season)
        Staff.ensureStaff(c)
        Contracts.state(c)
        Facilities.startOfSeason(c)
        GeneralManagers.seasonStart(c)
        Tickets.startOfSeason(c)
        c.offseasonStep = OffseasonStep.NONE
        c.liveGame = null
        FrontOffice.ensurePicks(c)
        Draft.state(c)
        Draft.weekly(c)
        updateRankings(c)
        Captains.holdVote(c)
        News.seasonStart(c)
        Atmosphere.announce(c)
        Fans.seasonStart(c)
        Media.mediaDays(c)
        RivalryWeek.weekStart(c)
        c.news.add(0, "${c.season} season begins. ${c.userTeam.club} is ${rankText(c, c.userTeamId)} in the preseason power rankings.")
    }

    fun refreshUserRatings(c: Career) {
        val gt = userGameTeam(c, emptySet(), restStarters = false)
        c.userSeason.offense = gt.offenseRating
        c.userSeason.defense = gt.defenseRating
    }

    // ---------- game teams ----------

    fun userGameTeam(c: Career, plan: Set<com.pocketcoach.engine.sim.GamePlanPoint>, film: com.pocketcoach.engine.sim.FilmReads = com.pocketcoach.engine.sim.FilmReads.NONE, restStarters: Boolean = true): GameTeam {
        val info = c.userTeam
        val seed = TeamFactory.teamSeed(c.worldSeed, info.id, c.season)
        // Suspended players and players on injured reserve don't dress.
        val roster = Injuries.gameDayRoster(c).filter { !it.suspended && !it.reserve }.map { p ->
            // Upset players play slightly worse; it shows up as lower energy.
            if (p.morale == Morale.UPSET) p.copy(energy = max(40, p.energy - 8)) else p
        }.let { if (restStarters) RestStarters.userPlayers(c, it) else it }
        val chem = when {
            c.chemistry >= 70 -> 1
            c.chemistry <= 35 -> -1
            else -> 0
        }
        return GameTeam(
            info = info,
            players = roster,
            depth = c.depth,
            offenseCoach = Staff.offenseCalling(c),
            defenseCoach = Staff.defenseCalling(c),
            defTendencies = TeamFactory.defTendencies(seed),
            offTendencies = TeamFactory.offTendencies(seed),
            gamePlan = plan,
            chemistry = chem,
            film = film,
            rotation = c.rotation,
        ).also { it.injuryFactor = Facilities.gameInjuryFactor(c) }
    }

    fun opponentGameTeam(c: Career, opponentId: String): GameTeam {
        val gt = computerTeam(c, opponentId)
        val report = opponentReport(c, opponentId, gt.players)
        return preparedLikeYou(GameTeam(gt.info, RestStarters.clubPlayers(c, gt, Injuries.applyReport(gt.players, report)), TeamFactory.bestDepth(gt.players), gt.offenseCoach, gt.defenseCoach, gt.defTendencies, gt.offTendencies, gt.gamePlan, gt.chemistry), RivalCoaches.style(c, opponentId), TravelRest.clubEnergy(c, opponentId))
    }

    /** A computer team's availability report this week. */
    fun opponentReport(c: Career, opponentId: String, players: List<com.pocketcoach.engine.model.Player>? = null): List<Injuries.ReportLine> {
        if (c.ts(opponentId) == null) return emptyList()
        return Injuries.computerReport(c.worldSeed, opponentId, c.season, c.week, players ?: computerTeam(c, opponentId).players)
    }

    /** Game-day energy after the staff's standard practice week (the same week your staff would run). */
    val STANDARD_WEEK_ENERGY: Int = (106 - WeekPrep.defaultPractice().values.first().sumOf { it.load }).coerceIn(40, 100)

    /**
     * Your opponent practiced this week too: its players take the field at the energy of a standard week, the same
     * as yours would, so neither side gets a free edge from fatigue. [rest] is what its rest and travel add or cost.
     */
    private fun preparedLikeYou(gt: GameTeam, style: com.pocketcoach.engine.sim.CoachStyle = gt.style, rest: Int = 0): GameTeam {
        val energy = (STANDARD_WEEK_ENERGY + rest).coerceIn(40, 100)
        val players = gt.players.map { if (it.energy > energy) it.copy(energy = energy) else it }
        return GameTeam(gt.info, players, TeamFactory.bestDepth(players), gt.offenseCoach, gt.defenseCoach, gt.defTendencies, gt.offTendencies, gt.gamePlan, gt.chemistry, style)
    }

    /** A computer team as it stands this week, in-season development included. */
    fun computerTeam(c: Career, id: String): GameTeam {
        return League.gameTeam(c, id, Development.weeksFor(c, id))
    }

    /** Re-rate computer teams after their in-season growth (used for the scores of games you don't play, and rankings). */
    fun refreshComputerRatings(c: Career) {
        for (t in c.teams) {
            if (t.id == c.userTeamId) continue
            val gt = computerTeam(c, t.id)
            t.offense = gt.offenseRating
            t.defense = gt.defenseRating
        }
    }

    /** Build the setup for this week's game for the user. */
    fun gameSetup(c: Career, mode: PlayMode, hcOffense: Boolean, hcDefense: Boolean, scouting: Boolean = true, playbook: com.pocketcoach.engine.sim.CustomPlaybook = c.customPlays, separateAnimRng: Boolean = true, rules: com.pocketcoach.engine.sim.GameRules = c.rulebook.rules, uniform: Int = -1, gate: Boolean = true): GameSetup {
        val game = c.userGameThisWeek() ?: error("No game this week")
        val userHome = game.homeId == c.userTeamId
        val me = userGameTeam(c, c.prep.gamePlan, SuperBowlWeek.film(c, OpponentFilm.reads(c)))
        val opp = opponentGameTeam(c, game.opponentOf(c.userTeamId))
        // Bulletin-board material from your press conference fires them up.
        if (Media.opponentFiredUp(c) || SuperBowlWeek.opponentFiredUp(c)) opp.chemistry = (opp.chemistry + 1).coerceAtMost(1)
        // Sending out the backups is an insult to a division rival.
        if (RestStarters.insulted(c)) opp.chemistry = (opp.chemistry + 1).coerceAtMost(1)
        me.matchups = WeekPlanner.gameMatchups(c, me, opp)
        // A feud with the other head coach: his team plays fired up, and yours does too if he won the last one.
        RivalCoaches.edge(c, game.opponentOf(c.userTeamId))?.let { e ->
            if (e.opponentFiredUp) opp.chemistry = (opp.chemistry + 1).coerceAtMost(1)
            if (e.revenge) me.chemistry = (me.chemistry + 1).coerceAtMost(1)
        }
        // Hate week: "Embrace the hate" sends your team out with extra fire (it can go one past the usual best).
        me.chemistry += RivalryWeek.gameFire(c)
        val callsOff = when (c.role) { Role.OC -> true; Role.DC -> false; Role.HC -> hcOffense }
        val callsDef = when (c.role) { Role.OC -> false; Role.DC -> true; Role.HC -> hcDefense }
        val wx = GameDay.conditions(c, game)
        return GameSetup(
            home = if (userHome) me else opp,
            away = if (userHome) opp else me,
            userSide = if (userHome) TeamSide.HOME else TeamSide.AWAY,
            userCallsOffense = callsOff,
            userCallsDefense = callsDef,
            userBigDecisions = c.role == Role.HC,
            mode = mode,
            seed = c.worldSeed * 7 + c.season * 1000L + c.week,
            neutralSite = game.neutral,
            postseason = Postseason.isPlayoffGame(game),
            adviceQuality = if (c.settings.advice) Staff.adviceQuality(c) else 0,
            ocTrust = (35 + c.reputation / 2).coerceIn(30, 85),
            conditions = wx,
            crowd = GameDay.crowd(c, game, wx, gate = gate),
            scouting = scouting,
            userFilm = if (scouting) c.userFilm else null,
            customPlays = playbook,
            separateAnimRng = separateAnimRng,
            uniforms = UniformDay.matchup(c, game, uniform),
            injuries = true,
            rules = rules,
            longHalftime = Postseason.isSuperBowl(game),
        )
    }

    /**
     * Version of the rules that build the two teams for your game. A game in progress from older rules would replay
     * differently, so it restarts.
     */
    const val TEAM_RULES = 2

    /** Start (or restart) this week's game and remember it so it can be resumed after the app closes. */
    fun startLiveGame(c: Career, mode: PlayMode, hcOffense: Boolean, hcDefense: Boolean, uniform: Int = -1): GameSim {
        val setup = gameSetup(c, mode, hcOffense, hcDefense, uniform = uniform)
        val sim = GameSim(setup)
        val game = c.userGameThisWeek()!!
        val mine = if (game.homeId == c.userTeamId) setup.uniforms!!.home else setup.uniforms!!.away
        UniformDay.recordWorn(c, game, mine)
        c.liveGame = LiveGameLog(c.season, c.week, mode, hcOffense, hcDefense, scouting = true, rules = GameSim.RULES_VERSION, playbook = c.customPlays, separateAnimRng = true, teams = TEAM_RULES, uniform = mine.index, gameRules = c.rulebook.rules, gate = true)
        return sim
    }

    /** Rebuild a saved game in progress, or null if there is none for this week. */
    fun resumeLiveGame(c: Career): GameSim? {
        val log = c.liveGame ?: return null
        if (log.season != c.season || log.week != c.week || c.userGameThisWeek() == null) { c.liveGame = null; return null }
        if (log.rules != GameSim.RULES_VERSION || log.teams != TEAM_RULES) { c.liveGame = null; return null }
        return runCatching { GameSim.replay(gameSetup(c, log.mode, log.hcOffense, log.hcDefense, log.scouting, log.playbook ?: c.customPlays, log.separateAnimRng, log.gameRules ?: com.pocketcoach.engine.sim.GameRules(), log.uniform, log.gate), log.actions) }
            // A saved game that can't be rebuilt is dropped, so the week doesn't stay stuck on it.
            .onFailure { c.liveGame = null }.getOrNull()
    }

    /** Copy the game's inputs into the save (call after each snap, before autosaving). */
    fun recordLiveGame(c: Career, sim: GameSim) {
        val log = c.liveGame ?: return
        log.actions.clear()
        log.actions += sim.actions
    }

    // ---------- week flow ----------

    /**
     * Called when the user taps Play Game: staff fill untouched tiles, practice is applied. Safe to call twice in a
     * week (a restarted game): the week's practice, its growth and its injury rolls happen only once.
     */
    fun prepareForGame(c: Career) {
        Waivers.settle(c)
        Holdouts.beforeGame(c)
        FrontOffice.housekeeping(c).forEach { c.news.add(0, it) }
        if (!c.prep.planSet) WeekPlanner.staffGamePlan(c)
        if (!c.prep.depthSet) WeekPlanner.bestLineup(c)
        if (!c.prep.lockerSet) c.event?.let { WeekPlanner.answerEvent(c, it.choices.size / 2) }
        if (c.discipline.case != null) Discipline.staffDecides(c)
        if (!c.prep.practiceApplied) {
            WeekPlanner.applyPractice(c)
            SuperBowlWeek.afterPractice(c)
            c.prep.practiceApplied = true
        }
    }

    /** Record the user's finished game, simulate the rest of the week, and move on. */
    fun finishUserGame(c: Career, sim: GameSim, keyCalls: List<KeyCallGrade> = emptyList()) {
        // Only a finished game between this week's two teams counts, and only once: a second call (a double tap)
        // must not hand this result to next week's opponent.
        val thisWeek = c.userGameThisWeek() ?: return
        if (!sim.isOver || setOf(sim.setup.home.info.id, sim.setup.away.info.id) != setOf(thisWeek.homeId, thisWeek.awayId)) return
        c.liveGame = null
        // Rotation changes you made during the game carry into the next one (only for the groups you run).
        val mine = sim.team(sim.setup.userSide)
        for (pos in com.pocketcoach.engine.sim.Rotation.groups) if (sim.userControlsDepth(pos)) {
            val plan = mine.rotation(pos)
            if (plan == com.pocketcoach.engine.sim.Rotation.default(pos)) c.rotation.remove(pos) else c.rotation[pos] = plan
        }
        val game = c.userGameThisWeek() ?: return
        // Opponents get this game's film.
        if (sim.setup.scouting && sim.tendencies.snaps.isNotEmpty()) c.userFilm = sim.tendencies.mergedFilm(c.userFilm)
        // The odds before kickoff, for judging the result (a loss as a big favorite hurts more).
        val preChance = Analysis.winChance(c, game)
        val satOut = RestStarters.sitting(c)
        val (prePf, prePa) = Analysis.projectedScore(c, game)
        // The report card, graded against the odds before kickoff.
        GameGrades.forCareer(c, sim, game, keyCalls, preChance, prePf, prePa)
        game.homeScore = sim.homeScore
        game.awayScore = sim.awayScore
        applyResult(c, game)
        NationalStats.recordUserGame(c, sim, game)
        FilmGrades.record(c, sim, game)
        Retirement.afterGame(c, game)
        c.news.addAll(0, Honors.recordWatch(c, game.week))
        val won = game.winnerId() == c.userTeamId
        val dressed = WeekTodo.starterIds(c)
        val hurtToday = WeekPlanner.afterGame(c, sim, won, satOut)
        RestStarters.afterGame(c, satOut)
        val opp = c.info(game.opponentOf(c.userTeamId))
        val us = if (game.homeId == c.userTeamId) sim.homeScore else sim.awayScore
        val them = if (game.homeId == c.userTeamId) sim.awayScore else sim.homeScore
        c.news.add(0, "${if (won) "W" else if (us == them) "T" else "L"} $us-$them ${if (game.homeId == c.userTeamId) "vs" else "at"} ${opp.club}")
        c.hotSeat = (c.hotSeat + GeneralManagers.scaleHotSeat(c, Goals.hotSeatAfterGame(c, won, us, them, preChance, prePf, prePa))).coerceIn(0, 100)
        GeneralManagers.afterGame(c, game, won, preChance)
        val media = Media.context(c, game, sim)
        RivalCoaches.afterUserGame(c, game, sim, preChance, Media.opponentFiredUp(c)).forEach { c.news.add(0, it) }
        News.trimFeed(c)
        Media.afterGame(c, media)
        Fans.afterGame(c, game, media, preChance)
        // Rivalry games matter more to fans, the owner and the locker room.
        if (game.rivalry.isNotEmpty() || Rivalries.series(c, game.homeId, game.awayId)?.trophy?.isNotEmpty() == true) {
            // Your hate-week approach makes the swing bigger (embrace the hate) or softer (business as usual).
            val (heat, chem) = RivalryWeek.resultSwing(c, won)
            c.hotSeat = (c.hotSeat + (if (won) -2 else 4) + heat).coerceIn(0, 100)
            c.chemistry = (c.chemistry + Captains.softenDrop(c, (if (won) 3 else -2) + chem)).coerceIn(0, 100)
        }
        Atmosphere.afterUserGame(c, game, won).forEach { c.news.add(0, it) }
        val line = TopPlays.gameLine(c, game)
        Scrapbook.noteGame(c, sim, game) { clipId(c, it) }
        val userClips = sim.highlights(3).mapNotNull { r -> Clip.of(r, sim, c.season, c.week, line, userGame = true, id = clipId(c, r.index)) }
        endWeek(c, userClips, hurtToday)
        // A fight ejection: the league's suspension starts with the next game.
        Discipline.afterGame(c, dressed)
        Media.pressAfterGame(c, media)
    }

    /** A stable id for a play of the user's game this week (so a play can't be starred twice). */
    fun clipId(c: Career, playIndex: Int) = c.season * 1_000_000L + c.week * 1000L + playIndex

    /** Star a play to keep it in the highlights reel. Returns false if it was already saved. */
    fun saveHighlight(c: Career, clip: Clip): Boolean {
        if (c.savedHighlights.any { it.id == clip.id }) return false
        c.savedHighlights.add(0, clip)
        while (c.savedHighlights.size > Career.MAX_SAVED_HIGHLIGHTS) c.savedHighlights.removeAt(c.savedHighlights.lastIndex)
        return true
    }

    /**
     * Advance a week where the user has no game (bye) or after their game. Returns false and changes nothing while
     * the user's own game this week is still unplayed (a double tap on "Next week" must never sim it).
     * [hurtInGame] = players injured in the user's game this week: their weeks out start counting next week.
     */
    fun endWeek(c: Career, userClips: List<Clip> = emptyList(), hurtInGame: Set<Int> = emptySet()): Boolean {
        if (c.userGameThisWeek() != null) return false
        if (c.phase == SeasonPhase.REVIEW || c.phase == SeasonPhase.OFFSEASON) return false
        // Super Bowl week without you: the game is played and the season is over.
        if (BigStage.isWeek(c)) { Postseason.simWithoutYou(c, through = true); return true }
        val rng = Random(c.worldSeed + c.season * 977L + c.week * 13L)
        // A bye week: the practice plan still runs (development and injury risk), and players get extra rest.
        val bye = c.phase == SeasonPhase.REGULAR && c.schedule.none { it.week == c.week && it.involves(c.userTeamId) }
        if (bye && !c.prep.practiceApplied) {
            WeekPlanner.applyPractice(c)
            c.prep.practiceApplied = true
        }
        val summary = mutableListOf<String>()
        refreshComputerRatings(c)
        for (g in c.schedule.filter { it.week == c.week && !it.played }) {
            simOther(c, g, rng)
            applyResult(c, g)
        }
        // Headlines: ties, and a top-five club losing to one from the bottom half.
        for (g in c.schedule.filter { it.week == c.week && it.played }) {
            if (g.tied) { summary += "${c.info(g.awayId).club} and ${c.info(g.homeId).club} tied, ${g.homeScore}-${g.awayScore}."; continue }
            val loser = if (g.winnerId() == g.homeId) g.awayId else g.homeId
            val lr = c.ts(loser)?.rank ?: 0
            if (lr in 1..5 && (c.ts(g.winnerId()!!)?.rank ?: 0) > 16) summary += "Upset! No. $lr ${c.info(loser).club} loses to ${c.info(g.winnerId()!!).club}, ${max(g.homeScore!!, g.awayScore!!)}-${min(g.homeScore!!, g.awayScore!!)}."
        }
        summary += c.legacy.pending.take(3)
        c.legacy.pending.clear()
        c.lastWeekSummary = summary.take(7).toMutableList()
        News.weekResults(c)
        if (c.phase == SeasonPhase.REGULAR || userClips.isNotEmpty()) {
            c.topPlays = TopPlays.build(c, userClips).toMutableList()
            c.topPlaysLabel = TopPlays.weekLabel(c)
        }
        updateRankings(c)
        News.rankingsOut(c)
        WeekPlanner.recoverAndHeal(c, hurtInGame, bye)
        // Suspensions count games, not weeks: a bye doesn't shorten one.
        if (c.schedule.any { it.week == c.week && it.involves(c.userTeamId) && it.played }) {
            Discipline.gamePlayed(c)
            FrontOffice.countReserve(c)
            Holdouts.gameMissed(c)
        }
        if (c.phase == SeasonPhase.REGULAR) Discipline.weekly(c)
        WeekPlanner.settleChemistry(c)
        Captains.weekly(c)
        // Scouting trips you didn't use go to the staff, and a new week's worth comes in.
        FrontOffice.healFreeAgents(c)
        Waivers.settle(c)
        Draft.staffScout(c)
        Draft.weekly(c)
        Fans.weekEnd(c)
        c.week++
        c.prep = WeekPrep(practice = c.prep.practice, focus = c.prep.focus)
        GameWeek.weekStart(c)
        WeekPlanner.maybeEvent(c, rng)
        Media.weekStart(c)
        RivalryWeek.weekStart(c)
        GeneralManagers.weekStart(c)
        when {
            c.phase == SeasonPhase.REGULAR && c.week > c.regularWeeks -> {
                c.phase = SeasonPhase.POSTSEASON
                Postseason.begin(c)
                Honors.announceAwards(c)
                if (c.userGameThisWeek() == null) Postseason.simWithoutYou(c)
            }
            c.phase == SeasonPhase.POSTSEASON -> {
                Postseason.advance(c)
                if (c.phase == SeasonPhase.POSTSEASON && c.userGameThisWeek() == null) Postseason.simWithoutYou(c)
            }
        }
        // The deadline news, and maybe a call from another club.
        if (c.phase == SeasonPhase.REGULAR) {
            if (c.week == FrontOffice.TRADE_DEADLINE) c.news.add(0, "Trade deadline: this is the last week to make a deal.")
            FrontOffice.maybeCall(c)
            Waivers.weekStart(c)
        }
        Atmosphere.announce(c)
        return true
    }

    fun applyResult(c: Career, g: ScheduledGame) {
        // The gate is counted before the standings change (the crowd came in on the record before the game).
        Tickets.recordGame(c, g)
        if (g.involves(c.userTeamId)) CoachProfile.recordGame(c, g)
        val headlines = Rivalries.recordGame(c, g)
        if (headlines.isNotEmpty()) {
            if (g.involves(c.userTeamId)) headlines.forEach { c.news.add(0, it) } else c.legacy.pending += headlines
            headlines.forEach { News.rivalry(c, g, it) }
        }
        val h = c.ts(g.homeId)
        val a = c.ts(g.awayId)
        val hs = g.homeScore!!
        val asc = g.awayScore!!
        fun add(t: TeamSeason, us: Int, them: Int) {
            t.pointsFor += us; t.pointsAgainst += them
            // Playoff games don't touch the standings.
            if (Postseason.isPlayoffGame(g)) return
            when { us > them -> t.wins++; us < them -> t.losses++; else -> t.ties++ }
            if (g.division) when { us > them -> t.divWins++; us < them -> t.divLosses++; else -> t.divTies++ }
        }
        h?.let { add(it, hs, asc) }
        a?.let { add(it, asc, hs) }
    }

    private fun gauss(rng: Random): Double {
        val u1 = rng.nextDouble().coerceAtLeast(1e-9)
        return kotlin.math.sqrt(-2.0 * kotlin.math.ln(u1)) * kotlin.math.cos(2 * Math.PI * rng.nextDouble())
    }

    /** Fast score model for games the user isn't in. */
    fun simOther(c: Career, g: ScheduledGame, rng: Random) {
        val h = c.ts(g.homeId)
        val a = c.ts(g.awayId)
        // Points better or worse than an average club, on offense and on defense.
        val off = unitPoints(c) { it.offense }
        val def = unitPoints(c) { it.defense }
        val homeEdge = (if (g.neutral) 0.0 else 0.9) + TravelRest.homeEdge(c, g) / 2
        fun rest(id: String, side: com.pocketcoach.engine.model.Side) = RestStarters.cost(c, id, g, side)
        val hRest = rest(g.homeId, com.pocketcoach.engine.model.Side.OFFENSE) - rest(g.awayId, com.pocketcoach.engine.model.Side.DEFENSE)
        val aRest = rest(g.awayId, com.pocketcoach.engine.model.Side.OFFENSE) - rest(g.homeId, com.pocketcoach.engine.model.Side.DEFENSE)
        var hs = snap((22.6 + off(h) - def(a) + homeEdge - hRest + gauss(rng) * 9.2).roundToInt().coerceAtLeast(0))
        var asc = snap((22.6 + off(a) - def(h) - homeEdge - aRest + gauss(rng) * 9.2).roundToInt().coerceAtLeast(0))
        if (hs == asc) {
            // Overtime: about one in fifteen ends in a tie, never in the playoffs.
            if (Postseason.isPlayoffGame(g) || rng.nextInt(15) > 0) { val n = if (rng.nextInt(10) < 6) 3 else 6; if (rng.nextBoolean()) hs += n else asc += n }
        }
        g.homeScore = hs
        g.awayScore = asc
    }

    /**
     * What a unit is worth in points a game against the league's average one. The gap between the best and the worst
     * is set from the real NFL, where the usual club is about 5 or 6 points a game better or worse than average.
     */
    private fun unitPoints(c: Career, rating: (TeamSeason) -> Int): (TeamSeason?) -> Double {
        val all = c.teams.map { rating(it).toDouble() }
        val mean = all.average()
        val sd = kotlin.math.sqrt(all.sumOf { (it - mean) * (it - mean) } / all.size)
        val scale = (UNIT_SPREAD / sd.coerceAtLeast(1.0)).coerceAtMost(2.2)
        return { t -> if (t == null) 0.0 else (rating(t) - mean) * scale }
    }

    private const val UNIT_SPREAD = 3.7

    /** Round to scores football actually produces. */
    private fun snap(p: Int): Int = when (p) {
        1 -> 0; 2 -> 3; 4, 5 -> 3; 8 -> 7; 11 -> 10; 12 -> 13; 15 -> 14; 18 -> 17; 19 -> 20; 22 -> 21; 25 -> 24; 26 -> 27; 29 -> 28
        else -> p
    }

    // ---------- rankings ----------

    fun updateRankings(c: Career) {
        val scored = powerScores(c)
        c.teams.forEach { it.rank = 0 }
        scored.forEachIndexed { i, (t, _) -> t.rank = i + 1 }
    }

    /** Every club's power score, best first (record, strength, schedule, point margin): the power rankings. */
    fun powerScores(c: Career): List<Pair<TeamSeason, Double>> {
        val underWay = c.teams.any { it.games > 0 }
        val scored = c.teams.map { t ->
            val played = t.games
            val oppStrength = c.schedule.filter { it.played && it.involves(t.id) }.map { c.ts(it.opponentOf(t.id))?.strength ?: 80 }.average().let { if (it.isNaN()) 80.0 else it }
            // A new club that hasn't played yet sits below everyone who has.
            val score = if (played == 0 && underWay) -100.0 + t.strength * 0.1
            else if (played == 0) t.strength * 1.0 + t.prestige * 0.08
            // Early on the roster still counts for a lot; by December it's what you've done.
            else (t.pct - 0.5) * 40 * (played / (played + 3.0)) + (t.strength - 80) * 0.7 + (oppStrength - 80) * 0.5 +
                (t.pointsFor - t.pointsAgainst) / played.toDouble() * 0.5 + Postseason.roundReached(c, t.id) * 4
            t to score
        }.sortedByDescending { it.second }
        return scored
    }

    fun rankText(c: Career, id: String): String {
        val r = c.ts(id)?.rank ?: 0
        return if (r > 0) "No. $r" else "in the bottom of the league"
    }

    /** Everyone in the power rankings, best first. */
    fun ranked(c: Career): List<TeamSeason> = c.teams.filter { it.rank > 0 }.sortedBy { it.rank }

    /** A division's standings, ties broken by the league's real procedure ([TieBreakers]). */
    fun standings(c: Career, division: String): List<TeamSeason> = TieBreakers.standings(c, division).table

    // ---------- season end and offseason ----------

    /** Grades the season: goals, hot seat, firing, job offers. */
    fun reviewSeason(c: Career) {
        // Only once the season is over (the last game is played and the phase moved to the review).
        if (c.phase != SeasonPhase.REVIEW) return
        if (c.history.any { it.season == c.season }) return
        c.phase = SeasonPhase.REVIEW
        Rivalries.closeSeason(c)
        Honors.closeSeason(c)
        Goals.evaluate(c)
        val met = c.goals.count { it.met == true }
        val total = c.goals.size
        val missedMajority = met * 2 < total
        if (missedMajority) c.missedGoalSeasons++ else c.missedGoalSeasons = 0
        c.hotSeat = (c.hotSeat + GeneralManagers.scaleHotSeat(c, Goals.hotSeatAtSeasonEnd(c, met, total))).coerceIn(0, 100)
        val us = c.userSeason
        val finish = when {
            c.champion == c.userTeamId -> "Super Bowl champion"
            Postseason.roundReached(c, c.userTeamId) == 4 -> "Conference champion"
            Postseason.seed(c, c.userTeamId) > 0 -> "Playoffs (${if (us.divChampion) "division winner, " else ""}No. ${Postseason.seed(c, c.userTeamId)} seed)"
            else -> "Missed the playoffs"
        }
        Fans.seasonEnd(c, finish)
        GeneralManagers.closeSeason(c, met, total).forEach { c.news.add(0, it) }
        c.fired = GeneralManagers.decideFiring(c, Goals.firedAtSeasonEnd(c))
        // Reputation follows your resume (graded seasons), not a running total.
        val grade = Reputation.seasonGrade(c, met, total)
        val before = c.reputation
        c.history += SeasonRecord(c.season, c.userTeamId, c.role, us.wins, us.losses, finish, met, total, grade, before, rank = us.rank, divChampion = us.divChampion, ties = us.ties)
        Reputation.closeSeason(c)
        c.history[c.history.lastIndex] = SeasonRecord(c.season, c.userTeamId, c.role, us.wins, us.losses, finish, met, total, grade, before, c.reputation, us.rank, us.divChampion, us.ties)
        c.news.addAll(0, GmSay.closeSeason(c, grade))
        Honors.coachRing(c)
        // Paid for the season; a deal that ran out is renewed or not (which can put you on the market).
        Contracts.closeSeason(c, grade)
        // The GM's season review, once it's settled whether you're coming back (a deal not renewed means no meeting).
        GeneralManagers.reviewMeeting(c)
        News.trimFeed(c)
        Scrapbook.writePage(c)
        c.lastPlaces = c.divisions.flatMap { d -> standings(c, d).map { it.id } }.toMutableList()
        c.lastChampion = c.champion ?: ""
        // Every computer head coach's season goes on his record.
        RivalCoaches.reviewSeason(c)
        // Clubs that join next season open their doors, and one may want you.
        Expansion.foundClubs(c)
        c.offers = (Jobs.offers(c) + listOfNotNull(Expansion.jobOffer(c))).toMutableList()
        c.offers.forEach { Contracts.terms(c, it) }
        Contracts.offerExtension(c, grade)
        // After a second season everyone knows what kind of developer a player is.
        c.roster = c.roster.map { if (it.exp >= 1) it.copy(devTraitRevealed = true) else it }.toMutableList()
        // Your farewell season: nobody fires a coach on his way out, and nobody offers him a job.
        Retirement.closeFarewellSeason(c)
    }

    /** Accept a job (or stay), then run the whole offseason with staff decisions and start the next season. */
    fun runOffseason(c: Career, accept: JobOffer?) {
        beginOffseason(c, accept)
        while (c.offseasonStep != OffseasonStep.NONE) advanceOffseason(c)
    }

    /**
     * After the season review: take a job or stay. Club standings drift, your coordinators may be hired away,
     * veterans retire, and the offseason calendar starts with your expiring contracts.
     */
    fun beginOffseason(c: Career, accept: JobOffer?, signExtension: Boolean = true) {
        // Only from the season review: mid-season (or a second call) it does nothing.
        if (c.phase != SeasonPhase.REVIEW) return
        val rng = Random(c.worldSeed + c.season * 31L)
        // Fired with offers on the table: staying is not an option, so the best offer is taken.
        // Only a real offer can be taken: a job you haven't interviewed for (or lost) is not one.
        @Suppress("NAME_SHADOWING") val accept = accept?.takeIf { it.status == OfferStatus.OFFERED } ?: if (c.fired) Interviews.takeable(c).firstOrNull()?.also {
            c.news.add(0, "You were fired by ${c.userTeam.club}.")
        } else null
        // A new club's roster is the one you saw on the field this season (same players, same ratings).
        val inherited = accept?.let { offer -> League.roster(c, offer.teamId, Development.weeksFor(c, offer.teamId)).zip(League.club(c, offer.teamId)?.players.orEmpty()) { a, b -> b.copy(ratings = a.ratings) } }
        // Your coaching tree's careers move on, using this season's records (before any of your staff leaves).
        val treeNews = CoachingTree.endOfSeason(c)
        // Your staff are a year older (an old coordinator may retire).
        val staffAgeNews = Staff.ageStaff(c)
        Reputation.updatePrestige(c, rng)
        // Computer head coaches retire, get fired or get hired away (their teams' strength comes from their rosters).
        c.news.addAll(0, League.carousel(c, userLeaving = accept != null))
        if (accept != null) Contracts.takeJob(c, accept) else Contracts.stay(c, signExtension)
        if (accept != null) {
            val oldTeam = c.userTeamId
            val oldRole = c.role
            // Your coordinators stay behind at the old club and join your coaching tree.
            CoachingTree.leavingClub(c)
            c.userTeamId = accept.teamId
            c.role = accept.role
            val info = c.info(accept.teamId)
            // The roster you built stays at your old club, which hires a new head coach.
            League.userLeft(c, oldTeam, c.roster, newHeadCoach = oldRole == Role.HC)
            League.userArrived(c, accept.teamId)
            // The new club's current roster: contracts, growth and aging come later in the offseason.
            c.roster = inherited!!.mapIndexed { i, p -> p.copy(id = c.nextPlayerId + i) }.toMutableList()
            c.nextPlayerId = c.roster.maxOf { it.id } + 1
            c.depth = TeamFactory.bestDepth(c.roster).mapValues { it.value.toMutableList() }.toMutableMap()
            c.hotSeat = Interviews.startingHotSeat(accept)
            c.missedGoalSeasons = 0
            c.chemistry = 55
            c.discipline = DisciplineState(log = c.discipline.log)
            c.staff.clear()
            c.positionCoaches.clear()
            c.positionPool.clear()
            CoachingTree.arrived(c)
            Staff.ensureStaff(c)
            RivalCoaches.syncBoss(c)
            // The old club's scouting board and practice squad stay behind.
            c.draft = DraftState(past = mutableListOf())
            c.office.practiceSquad = emptyList()
            c.office.offers.clear()
            // Leftovers from the old job: ticket office, film room, storylines and captains start over here.
            c.tickets.games.clear()
            c.tickets.lastSeasonRevenueK = 0
            c.tickets.lastSeasonAverage = 0
            c.tickets.seasonTickets = 0
            c.tickets.price = TicketPrice.NORMAL
            c.film.games.clear()
            c.media.storylines.clear()
            c.media.pinned.clear()
            c.media.press = null
            c.media.pledge = null
            c.captains.captains.clear()
            c.captains.votes.clear()
            Fans.newJob(c, oldTeam)
            c.news.add(0, "You are the new ${c.role.longLabel} at ${info.club} (leaving ${c.info(oldTeam).club}).")
        }
        if (accept == null) GeneralManagers.offseason(c).reversed().forEach { c.news.add(0, it) }
        else GeneralManagers.state(c).let { s -> c.news.add(0, "Your new boss: general manager ${s.gm.name} (${s.gm.style.label.lowercase()}).") }
        c.fired = false
        // A locker-room event left over from the season does not carry into the offseason (or to a new club).
        c.event = null
        c.news.addAll(0, treeNews)
        if (accept == null) c.news.addAll(0, staffAgeNews)
        c.news.addAll(0, Staff.carousel(c))
        RivalCoaches.coolDown(c)
        c.news.addAll(0, RivalCoaches.afterCarousel(c))
        News.trimFeed(c)
        c.phase = SeasonPhase.OFFSEASON
        c.offseasonStep = OffseasonStep.RESIGN
        // Careers end first: yours, then around the league.
        val done = c.roster.filter { League.retires(c, it) }
        for (p in done) {
            CapMoves.retired(c, c.userTeamId, p)
            c.roster.removeAll { it.id == p.id }
            c.depth.values.forEach { it.remove(p.id) }
            Honors.playerRetired(c, c.userTeamId, p)?.let { c.news.add(0, it) }
            if (p.overall >= 68) c.news.add(0, "${p.position.label} ${p.name} announced his retirement after ${plural(p.exp + 1, "season")}.")
        }
        c.news.addAll(0, League.retirements(c))
        FrontOffice.openOffseason(c)
        Draft.holdCombine(c)
        PreDraft.open(c)
        // The competition committee meets in March: maybe a rule change for next season, which you can weigh in on.
        RulesCommittee.meet(c)
        Expansion.leagueMeeting(c)
    }

    /** Move to the next offseason step, letting staff make any decision you skipped. */
    fun advanceOffseason(c: Career, campFocus: Focus? = null) {
        c.office.hungUp.clear()
        when (c.offseasonStep) {
            OffseasonStep.NONE -> {}
            OffseasonStep.RESIGN -> {
                Expansion.finishDraft(c)
                val gone = FrontOffice.closeReSigning(c)
                if (gone.isNotEmpty()) c.news.add(0, "${plural(gone.size, "player")} on your roster hit free agency: " +
                    gone.take(4).joinToString { "${it.position.label} ${it.name}" } + (if (gone.size > 4) " and more." else "."))
                Fans.lostPlayers(c, gone)
                c.offseasonStep = OffseasonStep.FREE_AGENCY
                PreDraft.step(c)
                FrontOffice.maybeCall(c)
            }
            OffseasonStep.FREE_AGENCY -> {
                while (c.office.wave > 0) nextWave(c)
                c.offseasonStep = OffseasonStep.DRAFT
                PreDraft.step(c)
                Draft.staffScout(c)
                Draft.open(c)
                FrontOffice.maybeCall(c)
            }
            OffseasonStep.DRAFT -> {
                Draft.finishAll(c)
                CapMoves.closeOptions(c)
                Fans.draftPosts(c)
                c.offseasonStep = OffseasonStep.SUMMER
                Holdouts.summer(c)
                HardKnocks.choose(c)
            }
            OffseasonStep.SUMMER -> {
                Conditioning.runSummer(c)
                c.offseasonStep = OffseasonStep.CAMP
                Holdouts.campOpens(c)
                CampGame.state(c)
                HardKnocks.campOpens(c)
            }
            OffseasonStep.CAMP -> {
                finishCamp(c, campFocus ?: Focus.FUNDAMENTALS)
                c.offseasonStep = OffseasonStep.PRESEASON
                Preseason.open(c)
            }
            OffseasonStep.PRESEASON -> {
                Preseason.finish(c)
                c.offseasonStep = OffseasonStep.CUTS
                HardKnocks.cutdownDay(c)
            }
            OffseasonStep.CUTS -> {
                Holdouts.cutdown(c)
                Preseason.staffReserve(c)
                val cut = FrontOffice.staffCuts(c)
                if (cut.isNotEmpty()) c.news.add(0, "Final cuts: ${plural(cut.size, "player")} released to get to ${FrontOffice.ROSTER_LIMIT}.")
                Waivers.clearYourCuts(c).forEach { c.news.add(0, it) }
                FrontOffice.fillSquad(c)
                startNextSeason(c)
                Preseason.openingDay(c)
                HardKnocks.finale(c)
            }
        }
    }

    /** One wave of free agency: the staff add offers where the roster is thin, then the players decide. */
    fun nextWave(c: Career): List<String> {
        FrontOffice.staffOffers(c)
        val lines = FrontOffice.runWave(c)
        lines.forEach { c.news.add(0, it) }
        return lines
    }

    /** How many more players a position needs to reach a normal roster. */
    fun needAt(c: Career, pos: Position): Int = (RosterGen.rosterTarget[pos] ?: 0) - c.roster.count { it.position == pos }

    /** Training camp: position changes settle in, the scrimmage decides the battles, and everyone gets better or older. */
    fun finishCamp(c: Career, campFocus: Focus) {
        val rng = Random(c.worldSeed + c.season * 37L)
        PositionChanges.campLearning(c, campFocus).take(4).forEach { c.news.add(0, it) }
        // The camp scrimmage settles the position battles (the staff run it if you didn't). One that cannot be
        // played must never block the offseason: it is called off instead.
        try { CampGame.simByStaff(c) } catch (e: Exception) { CampGame.callOff(c) }
        CampGame.applyBoosts(c)
        val before = c.roster.toList()
        growRoster(c, rng, campFocus)
        Holdouts.afterCamp(c, before)
        c.depth = TeamFactory.bestDepth(c.roster).mapValues { it.value.toMutableList() }.toMutableMap()
        CampGame.honorBattles(c, c.depth)
        c.roster.filter { it.exp == 0 }.maxByOrNull { it.overall }?.let { c.news.add(0, "Training camp: rookie ${it.position.label} ${it.name} (${it.overall}) is turning heads.") }
    }

    /** After the cuts: the new season begins. */
    fun startNextSeason(c: Career) {
        // Every other club's roster ages, grows and gets down to 53.
        League.advance(c)
        // Last offseason's position changes can no longer be undone.
        c.positionMoves.clear()
        // New season, new roster: last year's film still counts, but less.
        c.userFilm = c.userFilm?.faded(0.5)
        // The proposal becomes a rule (unless it was voted down).
        RulesCommittee.enact(c)
        c.season++
        startSeason(c)
        News.trimFeed(c)
    }

    /** One offseason for your roster: a year older, with growth from coaching, mentors, facilities and the camp focus. */
    fun growRoster(c: Career, rng: Random, campFocus: Focus = Focus.FUNDAMENTALS) {
        val dev = Staff.developmentBonus(c) + Facilities.offseasonGrowthBonus(c)
        // Mentoring rolls on its own seed so it never changes the rest of the offseason's dice.
        val mentored = Mentoring.offseasonBonus(c, Random(c.worldSeed + c.season * 53L + 7))
        c.roster = c.roster.map { p ->
            val extra = (if (p.position.group in campFocus.groups) (if (campFocus == Focus.FUNDAMENTALS) 0.3 else 1.0) else 0.0) +
                dev * 0.4 + (mentored[p.id] ?: 0) * 0.5 + PositionCoaches.offseasonBonus(c, p.position.group) * 0.5
            val g = League.grow(p, extra.coerceAtMost(3.0), rng)
            PositionChanges.shareGrowth(p, g).copy(morale = Morale.NEUTRAL, energy = 100, injuryWeeks = 0, injuryType = null, concussions = 0, knock = false, startStreak = 0,
                reserve = false, reserveGames = 0)
        }.toMutableList()
    }

    /** Raise the ratings that matter for a position by about [gain] overall points. */
    fun boost(r: Ratings, pos: Position, gain: Int): Ratings {
        if (gain <= 0) return r
        return RosterGen.shift(r, pos, gain)
    }
}
