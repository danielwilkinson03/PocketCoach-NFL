package com.pocketcoach.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.pocketcoach.app.ui.CoachingTreeContent
import com.pocketcoach.app.ui.DepthChartContent
import com.pocketcoach.app.ui.Fo
import com.pocketcoach.app.ui.HubActions
import com.pocketcoach.app.ui.HubShell
import com.pocketcoach.app.ui.LocalAccent
import com.pocketcoach.app.ui.LocalStudio
import com.pocketcoach.app.ui.PocketCoachTheme
import com.pocketcoach.app.ui.RankingsTab
import com.pocketcoach.app.ui.ScheduleTab
import com.pocketcoach.app.ui.SummerContent
import com.pocketcoach.app.ui.CutsStep
import com.pocketcoach.app.ui.DraftStep
import com.pocketcoach.app.ui.FreeAgencyStep
import com.pocketcoach.app.ui.ReSignStep
import com.pocketcoach.app.ui.WeekTab
import com.pocketcoach.app.ui.AppTheme
import com.pocketcoach.app.ui.HeadsetIcon
import com.pocketcoach.engine.model.TeamTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.CareerMode
import com.pocketcoach.engine.season.Difficulty
import com.pocketcoach.engine.season.Draft
import com.pocketcoach.engine.season.FrontOffice
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.WeekPlanner
import com.pocketcoach.engine.season.CoachingTree
import com.pocketcoach.engine.season.Staff
import org.junit.Rule
import org.junit.Test

/** Renders the Front Office screens (off the field) from a real Chicago career so the look can be checked without a phone. */
class FrontOfficeScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(softButtons = false))

    private val act = HubActions(go = {}, update = {}, advanceWeek = {})

    /** Chicago head coach at the start of a season, with a starting lineman hurt and the staff's scouting under way. */
    private fun career(team: String = "chi"): Career {
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, team, Role.HC, Difficulty.NORMAL, 42)
        Draft.weekly(c)
        Draft.staffScout(c)
        var guard = 0
        while (c.userGameThisWeek() == null && guard++ < 5) SeasonEngine.endWeek(c)
        WeekPlanner.staffPractice(c)
        // A hurt starter on the line shows the depth chart warning and the comparison panel.
        WeekPlanner.ordered(c, Position.OL).firstOrNull()?.let { hurt ->
            val i = c.roster.indexOfFirst { it.id == hurt.id }
            c.roster[i] = hurt.copy(injuryWeeks = 2)
        }
        return c
    }

    @Composable
    private fun Studio(c: Career, content: @Composable () -> Unit) {
        AppTheme.use(TeamTheme.of(c.userTeam))
        PocketCoachTheme {
            CompositionLocalProvider(LocalStudio provides true, LocalAccent provides Fo.Accent) {
                Box(Modifier.fillMaxSize().background(Fo.Navy)) { content() }
            }
        }
    }

    /** Camp position battles before and after the scrimmage (Detroit, staff-run game). */
    @Test
    fun campBattles() {
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "det", Role.HC, Difficulty.NORMAL, 1)
        c.phase = com.pocketcoach.engine.season.SeasonPhase.OFFSEASON
        c.offseasonStep = com.pocketcoach.engine.season.OffseasonStep.CAMP
        val s = com.pocketcoach.engine.season.CampGame.state(c)
        val before = s.battles.map { it.copy() }
        com.pocketcoach.engine.season.CampGame.simByStaff(c)
        paparazzi.snapshot {
            Studio(c) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.pocketcoach.app.ui.CampBattlesCard(c, before, decided = false)
                    com.pocketcoach.app.ui.CampBattlesCard(c, s.battles, decided = true)
                }
            }
        }
    }

    /** The pregame uniform picker: your sets (any that clash with the home team dimmed) and the set the staff lay out. */
    @Test
    fun pregameUniforms() {
        val c = career()
        val g = c.userGameThisWeek() ?: return
        val opts = com.pocketcoach.engine.season.UniformDay.options(c, g)
        val mine = com.pocketcoach.engine.season.UniformDay.defaultPick(c, g)
        val sel = opts.indexOfFirst { it.uniform.id == mine.id }.coerceAtLeast(0)
        paparazzi.snapshot {
            Studio(c) {
                Column(Modifier.padding(16.dp)) {
                    com.pocketcoach.app.ui.SectionLabel("Uniforms")
                    com.pocketcoach.app.ui.UniformPicker(opts, sel) {}
                    com.pocketcoach.app.ui.UniformLine(c.userTeam.club, mine)
                }
            }
        }
    }

    @Test
    fun weekHub() {
        val c = career()
        paparazzi.snapshot { Studio(c) { HubShell(c, HubTab.WEEK, act, 0) { WeekTab(c, act, 0) } } }
    }

    /** The four front-office pages, a prospect's page and a player's contract. */
    @Test
    fun frontOffice() {
        val c = career()
        val hub = Screen.Hub(HubTab.OFFICE)
        com.pocketcoach.app.ui.OfficeView.entries.forEach { view ->
            paparazzi.snapshot(view.name.lowercase()) { Studio(c) { HubShell(c, HubTab.OFFICE, act, 0) { com.pocketcoach.app.ui.OfficeBody(c, act, 0, view, {}, hub) } } }
        }
        Draft.state(c).scouted[4] = 2
        paparazzi.snapshot("prospect") { Studio(c) { com.pocketcoach.app.ui.ProspectPage(c, Draft.prospect(c, 4)!!, act, hub) } }
        paparazzi.snapshot("contract") { Studio(c) { Column(Modifier.padding(16.dp)) { com.pocketcoach.app.ui.ContractPanel(c, c.roster.maxBy { it.overall }, act) } } }
    }

    /** A whole offseason after a simmed season: re-signing, free agency, draft night (waiting, on the clock, done) and final cuts. */
    @Test
    fun offseasonSteps() {
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "chi", Role.HC, Difficulty.NO_FIRING, 8)
        com.pocketcoach.engine.season.SimAhead.run(c, com.pocketcoach.engine.season.SimTarget.END_OF_REGULAR_SEASON)
        paparazzi.snapshot("playoff_race") { Studio(c) { HubShell(c, HubTab.RANKINGS, act, 0) { RankingsTab(c, act) } } }
        var guard = 0
        while (c.phase != com.pocketcoach.engine.season.SeasonPhase.REVIEW && guard++ < 10) com.pocketcoach.engine.season.SimAhead.simWeek(c)
        SeasonEngine.reviewSeason(c)
        SeasonEngine.beginOffseason(c, null)
        fun shot(name: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
            paparazzi.snapshot(name) { Studio(c) { Column(Modifier.fillMaxSize()) { content() } } }
        shot("resign") { ReSignStep(c, act, 0, {}, {}) }
        SeasonEngine.advanceOffseason(c)
        FrontOffice.staffOffers(c, everywhere = true)
        shot("free_agency") { FreeAgencyStep(c, act, 0, {}, {}) }
        SeasonEngine.advanceOffseason(c)
        Draft.runToYou(c, 3)
        shot("draft_waiting") { DraftStep(c, act, 0) {} }
        Draft.runToYou(c)
        shot("draft_on_the_clock") { DraftStep(c, act, 0) {} }
        Draft.finishAll(c)
        shot("draft_done") { DraftStep(c, act, 0) {} }
        SeasonEngine.advanceOffseason(c)
        SeasonEngine.advanceOffseason(c)
        SeasonEngine.advanceOffseason(c)
        SeasonEngine.advanceOffseason(c)
        shot("cuts") { CutsStep(c, act, 0) {} }
    }

    /** Restructuring a deal, the player's contract after it, fifth-year options, and compensatory picks on the way. */
    @Test
    fun capMoves() {
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "chi", Role.HC, Difficulty.NO_FIRING, 8)
        val moves = com.pocketcoach.engine.season.CapMoves
        val star = c.roster.filter { moves.restructureProblem(c, it) == null }.maxBy { it.salaryK }
        paparazzi.snapshot("restructure") { Studio(c) { Column(Modifier.padding(16.dp).background(Fo.Card).padding(16.dp)) { com.pocketcoach.app.ui.RestructureBody(c, star, {}, {}) } } }
        moves.restructure(c, star.id, 100)
        paparazzi.snapshot("restructured") { Studio(c) { Column(Modifier.padding(16.dp)) { com.pocketcoach.app.ui.ContractPanel(c, c.roster.first { it.id == star.id }, act) } } }
        c.phase = com.pocketcoach.engine.season.SeasonPhase.OFFSEASON
        c.offseasonStep = com.pocketcoach.engine.season.OffseasonStep.RESIGN
        FrontOffice.openOffseason(c)
        paparazzi.snapshot("fifth_year") { Studio(c) { Column(Modifier.fillMaxSize()) { ReSignStep(c, act, 0, {}, {}) } } }
        listOf("gb" to 24_000, "det" to 6_500).forEachIndexed { i, (to, pay) ->
            c.office.moves += com.pocketcoach.engine.season.FreeAgentMove(listOf("Jaylon Johnson", "Cole Kmet")[i], listOf("CB", "TE")[i], "chi", to, pay, c.season + 1)
        }
        paparazzi.snapshot("comp_picks") { Studio(c) { Column(Modifier.padding(16.dp)) { com.pocketcoach.app.ui.CompPickPanel(c) } } }
    }

    /** Summer conditioning, with the offensive line pushed on strength work. */
    @Test
    fun summerConditioning() {
        val c = career()
        com.pocketcoach.engine.season.Conditioning.setChoice(c, com.pocketcoach.engine.model.PositionGroup.OL,
            com.pocketcoach.engine.season.SummerChoice(com.pocketcoach.engine.season.SummerFocus.STRENGTH, com.pocketcoach.engine.season.SummerLoad.PUSH))
        paparazzi.snapshot { Studio(c) { Column(Modifier.fillMaxSize()) { SummerContent(c, 0, {}, act) {} } } }
    }

    /** The fan pulse screen after a few weeks of games. */
    @Test
    fun fanPulse() {
        val c = career()
        repeat(4) {
            if (c.userGameThisWeek() == null) SeasonEngine.endWeek(c) else {
                SeasonEngine.prepareForGame(c)
                val sim = com.pocketcoach.engine.sim.GameSim(SeasonEngine.gameSetup(c, com.pocketcoach.engine.sim.PlayMode.QUICK_SIM, true, false))
                sim.simToEnd()
                SeasonEngine.finishUserGame(c, sim)
            }
        }
        paparazzi.snapshot { Studio(c) { com.pocketcoach.app.ui.FanPulseContent(c) } }
    }

    @Test
    fun depthChart() {
        val c = career()
        paparazzi.snapshot { Studio(c) { DepthChartContent(c, act, Position.OL) } }
    }

    /** A coaching tree after twelve seasons: former coordinators, the head coaches they became and their own branches. */
    @Test
    fun coachingTree() {
        val c = career()
        repeat(5) { Staff.coach(c, Role.OC)?.let { Staff.fire(c, it) }; Staff.coach(c, Role.DC)?.let { Staff.fire(c, it) }; Staff.ensureStaff(c) }
        repeat(12) { y ->
            c.teams.forEach { it.wins = (it.id.hashCode() + y * 7).mod(18); it.losses = 17 - it.wins }
            CoachingTree.endOfSeason(c)
            c.season++
        }
        paparazzi.snapshot { Studio(c) { CoachingTreeContent(c) {} } }
    }

    @Test
    fun schedule() {
        val c = career()
        paparazzi.snapshot { Studio(c) { HubShell(c, HubTab.SCHEDULE, act, 0) { ScheduleTab(c, act) } } }
    }

    @Test
    fun rankings() {
        val c = career()
        paparazzi.snapshot { Studio(c) { HubShell(c, HubTab.RANKINGS, act, 0) { RankingsTab(c, act) } } }
    }

    @Test
    fun coachProfile() {
        // A finished season and part of the next, so every table has rows.
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "chi", Role.HC, Difficulty.NO_FIRING, 42)
        fun play(stopAtWeek: Int) {
            var guard = 0
            while (c.phase != com.pocketcoach.engine.season.SeasonPhase.REVIEW && c.week < stopAtWeek && guard++ < 60) {
                if (c.userGameThisWeek() == null) {
                    if (c.phase == com.pocketcoach.engine.season.SeasonPhase.POSTSEASON && c.champion != null) break
                    SeasonEngine.endWeek(c); continue
                }
                SeasonEngine.prepareForGame(c)
                val sim = com.pocketcoach.engine.sim.GameSim(SeasonEngine.gameSetup(c, com.pocketcoach.engine.sim.PlayMode.QUICK_SIM, true, true))
                sim.simToEnd()
                SeasonEngine.finishUserGame(c, sim)
            }
        }
        play(99)
        SeasonEngine.reviewSeason(c)
        SeasonEngine.runOffseason(c, null)
        play(6)
        com.pocketcoach.app.ui.ProfileTab.entries.forEach { t ->
            paparazzi.snapshot(t.name.lowercase()) { Studio(c) { com.pocketcoach.app.ui.CoachProfileContent(c, t) {} } }
        }
    }

    /** The club theme on a green-and-gold, a red-and-gold and a silver-and-blue club. */
    @Test
    fun themedWeekHubs() {
        listOf("gb", "kc", "det").forEach { id ->
            val c = career(id)
            paparazzi.snapshot(id) { Studio(c) { HubShell(c, HubTab.WEEK, act, 0) { WeekTab(c, act, 0) } } }
        }
    }

    /** A finished season's yearbook page (Philadelphia, quick-simmed). */
    @Test
    fun yearbookPage() {
        val c = SeasonEngine.newCareer(DataPackLoader.load(), CareerMode.PICK_ANY, "phi", Role.HC, Difficulty.NO_FIRING, 21)
        var guard = 0
        while (c.phase != com.pocketcoach.engine.season.SeasonPhase.REVIEW && guard++ < 40) {
            if (c.userGameThisWeek() == null) { SeasonEngine.endWeek(c); continue }
            SeasonEngine.prepareForGame(c)
            val sim = com.pocketcoach.engine.sim.GameSim(SeasonEngine.gameSetup(c, com.pocketcoach.engine.sim.PlayMode.QUICK_SIM, true, true))
            sim.simToEnd()
            SeasonEngine.finishUserGame(c, sim)
        }
        SeasonEngine.reviewSeason(c)
        val page = com.pocketcoach.engine.season.Scrapbook.page(c, c.season)!!
        paparazzi.snapshot {
            Studio(c) {
                Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(14.dp)) {
                    com.pocketcoach.app.ui.YearbookPageBody(c, page) {}
                }
            }
        }
    }

    /** The home screen widget's picture in both looks, from a real career, plus the real widget layout file. */
    @Test
    fun homeWidget() {
        val c = career("phi")
        val w = com.pocketcoach.engine.season.HomeWidget.career(c)
        val save = com.pocketcoach.engine.exhibition.ExhibitionSave()
        com.pocketcoach.engine.exhibition.Exhibition.recordDaily(save, 20_000, true)
        com.pocketcoach.engine.exhibition.Exhibition.recordDaily(save, 20_001, true)
        val daily = com.pocketcoach.engine.season.HomeWidget.standalone(save, 20_001)
        val all = com.pocketcoach.engine.season.WidgetStat.entries
        paparazzi.snapshot("looks") {
            AppTheme.use(TeamTheme.DEFAULT_MENU.colors)
            PocketCoachTheme {
                CompositionLocalProvider(LocalStudio provides true, LocalAccent provides Fo.Accent) {
                    Column(Modifier.fillMaxSize().background(Fo.Navy).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        com.pocketcoach.app.ui.WidgetPreview(w, daily, com.pocketcoach.app.widget.WidgetSetup())
                        com.pocketcoach.app.ui.WidgetPreview(w, daily, com.pocketcoach.app.widget.WidgetSetup(stats = all.take(5), clubColors = true))
                        com.pocketcoach.app.ui.WidgetPreview(w, daily, com.pocketcoach.app.widget.WidgetSetup(stats = all.drop(5).take(5)))
                    }
                }
            }
        }
        val view = paparazzi.inflate<android.view.View>(R.layout.widget_home)
        paparazzi.snapshot(view, "layout")
    }

    /** The coach-headset launcher icon in a spread of club colors. */
    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun appIcons() {
        val teams = DataPackLoader.load().teams.sortedByDescending { it.overall }.take(30)
        paparazzi.snapshot {
            Studio(career()) {
                FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    HeadsetIcon(TeamTheme.DEFAULT_MENU.colors, 64.dp)
                    teams.forEach { HeadsetIcon(TeamTheme.of(it), 64.dp) }
                }
            }
        }
    }

    /** The no-club menu look (metallic black and gold): top bar with its main button, the stripe, a main button and the default icon. */
    @Test
    fun menuLook() {
        paparazzi.snapshot {
            AppTheme.use(TeamTheme.DEFAULT_MENU.colors)
            PocketCoachTheme {
                CompositionLocalProvider(LocalStudio provides true, LocalAccent provides Fo.Accent) {
                    Column(Modifier.fillMaxSize().background(Fo.Navy)) {
                        com.pocketcoach.app.ui.FoTopBar(title = "Exhibition", subtitle = "Pick any two teams", onBack = {}, action = "Kick off", onAction = {})
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            com.pocketcoach.app.ui.BigButton("Start career", Modifier.fillMaxWidth(), gold = true) {}
                            HeadsetIcon(TeamTheme.DEFAULT_MENU.colors, 120.dp)
                        }
                    }
                }
            }
        }
    }
}
