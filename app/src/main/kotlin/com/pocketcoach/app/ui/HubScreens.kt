package com.pocketcoach.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketcoach.app.AppViewModel
import com.pocketcoach.app.HubTab
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.injuryStatus
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.PositionGroup
import com.pocketcoach.engine.season.FrontOffice
import com.pocketcoach.engine.season.Award
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.Goals
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.TieBreakers
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.WeekPlanner

/** What hub screens can do, so they can be drawn in tests without the app's view model. */
class HubActions(
    val go: (Screen) -> Unit,
    val update: ((Career) -> Unit) -> Unit,
    val advanceWeek: () -> Unit,
    val tick: () -> Unit = {},
    val drag: DragHandler? = null,
    /** Present in the real app; null in screenshot tests. */
    val vm: AppViewModel? = null,
)

/** Hooks the depth chart needs for drag and drop (vibration on pick-up). */
class DragHandler(val onPick: () -> Unit)

fun AppViewModel.hubActions() = HubActions(go = ::go, update = ::update, advanceWeek = ::advanceWeek, tick = { haptics.tick() }, vm = this)

@Composable
fun HubScreen(vm: AppViewModel, tab: HubTab) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    HubShell(c, tab, vm.hubActions(), v) {
        when (tab) {
            HubTab.WEEK -> WeekTab(c, vm.hubActions(), v)
            HubTab.OFFICE -> OfficeTab(c, vm.hubActions(), v)
            HubTab.SCHEDULE -> ScheduleTab(c, vm.hubActions())
            HubTab.RANKINGS -> RankingsTab(c, vm.hubActions())
            HubTab.TEAM -> TeamTab(vm, c)
            HubTab.CAREER -> CareerTab(vm, c)
        }
    }
}

/** The five main sections and the tab they open. Schedule and standings live together under League. */
private val NavSections = listOf(
    Triple("Home", LineIcons.Home, HubTab.WEEK),
    Triple("Squad", LineIcons.Squad, HubTab.TEAM),
    Triple("Office", LineIcons.Recruit, HubTab.OFFICE),
    Triple("League", LineIcons.League, HubTab.SCHEDULE),
    Triple("Career", LineIcons.Career, HubTab.CAREER),
)

private fun sectionOf(tab: HubTab) = if (tab == HubTab.RANKINGS) HubTab.SCHEDULE else tab

/** Top bar with the Continue action, the section's content, and the bottom navigation. */
@Composable
fun HubShell(c: Career, tab: HubTab, act: HubActions, version: Int, content: @Composable () -> Unit) {
    val game = c.userGameThisWeek()
    val weekLabel = when {
        com.pocketcoach.engine.season.BigStage.isWeek(c) -> "Super Bowl week"
        c.phase == SeasonPhase.POSTSEASON -> "Playoffs"
        else -> "Week ${c.week}"
    }
    val title = when (sectionOf(tab)) {
        HubTab.WEEK -> c.userTeam.club + " " + c.userTeam.nickname
        HubTab.TEAM -> "Squad"
        HubTab.OFFICE -> "Front office"
        HubTab.SCHEDULE -> "League"
        else -> "Career"
    }
    Column(Modifier.fillMaxSize()) {
        FoTopBar(
            title = title,
            subtitle = "${c.season} · $weekLabel · ${c.userSeason.record}${SeasonEngine.rankText(c, c.userTeamId).let { if (it.isBlank()) "" else " · $it" }}",
            team = c.userTeam,
            action = if (game != null) "Continue" else "Next week",
            onAction = { if (game != null) act.go(Screen.PreGame) else act.advanceWeek() },
        )
        Box(Modifier.weight(1f)) { content() }
        Hairline()
        Row(Modifier.fillMaxWidth().background(Fo.NavyDark).padding(bottom = 4.dp)) {
            NavSections.forEach { (label, icon, t) ->
                NavItem(label, icon, sectionOf(tab) == t) { act.go(Screen.Hub(t)) }
            }
        }
    }
}

private val OfficeViewSaver = androidx.compose.runtime.saveable.Saver<androidx.compose.runtime.MutableState<OfficeView>, String>({ it.value.name }, { mutableStateOf(OfficeView.valueOf(it)) })

@Composable
private fun OfficeTab(c: Career, act: HubActions, version: Int) {
    val view = rememberSaveable(saver = OfficeViewSaver) { mutableStateOf(OfficeView.ROSTER) }
    OfficeBody(c, act, version, view.value, { view.value = it }, Screen.Hub(HubTab.OFFICE))
}

/** Home: next match, the matchup read, this week's preparation, and the inbox. */
@Composable
fun WeekTab(c: Career, act: HubActions, version: Int) {
    val game = c.userGameThisWeek()
    val report = remember(version, c.season, c.week) { com.pocketcoach.engine.season.Analysis.matchup(c) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        act.vm?.let { SimReportCard(it) }
        act.vm?.let { if (!it.guide.active) ClinicTipCard(it, Screen.Hub()) }
        act.vm?.let { PressCard(it, c) }
        HandshakeCard(c)
        IncomingTradeCard(c, act)
        SuperBowlWeekCard(c, act, version)
        if (game != null) {
            val oppId = game.opponentOf(c.userTeamId)
            val opp = c.info(oppId)
            val home = game.homeId == c.userTeamId
            val dateText = game.date.takeIf { it.isNotBlank() }?.let { prettyDate(it) }
            Panel(
                listOfNotNull("Next game", dateText).joinToString(" · "),
                trailing = "Scouting report", onTrailing = { act.go(Screen.GamePlan) },
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    val name = game.rivalry.ifBlank { game.label }.ifBlank { (if (home && !game.neutral) "vs " else if (game.neutral) "vs " else "at ") + opp.club }
                    Text(name, style = FoType.title.copy(fontSize = 15.sp))
                    val where = listOf(com.pocketcoach.engine.season.News.venueName(game.venue), game.city).filter { it.isNotBlank() }.joinToString(", ") +
                        (if (game.neutral) " · neutral site" else if (home) " · home" else " · away")
                    Text(where, style = FoType.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    RivalryBanner(c, c.userTeamId, oppId, "")
                    CoachMatchupLine(c, oppId) { act.go(Screen.RivalCoach(it, Screen.Hub())) }
                }
                val cols = arrayOf("" to 1f, "Rec" to 0.32f, "Rank" to 0.4f, "Ovr" to 0.28f, "Off" to 0.28f, "Def" to 0.28f)
                TableHeader(*cols, end = setOf(1, 2, 3, 4, 5), hPad = 12.dp)
                listOf(c.userTeamId, oppId).forEachIndexed { i, id ->
                    val info = c.info(id)
                    val t = c.ts(id)
                    if (i > 0) Hairline(Fo.LineSoft)
                    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            TeamBadge(info, 20.dp); HGap(8.dp)
                            Text(c.info(id).club, style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val ovr = t?.let { if (it.rating > 0) it.rating else it.strength }
                        listOf((t?.record ?: "–") to 0.32f, (t?.rank?.takeIf { it > 0 }?.toString() ?: "–") to 0.4f, (ovr?.toString() ?: "–") to 0.28f,
                            (t?.offense?.toString() ?: "–") to 0.28f, (t?.defense?.toString() ?: "–") to 0.28f).forEachIndexed { k, (txt, w) ->
                            Text(txt, style = if (k == 2) FoType.bodyStrong.copy(fontWeight = FontWeight.SemiBold) else FoType.body.copy(color = if (k < 2) Fo.Text2 else Fo.Text),
                                modifier = Modifier.weight(w), textAlign = TextAlign.End)
                        }
                    }
                }
            }
            if (report != null) {
                val worst = report.edges.minByOrNull { it.edge }
                Panel("Matchup · model", trailing = "Proj. ${report.projectedFor}–${report.projectedAgainst}") {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        WinProbability(report.winPercent, "win probability")
                        Gap(8.dp)
                        Row {
                            Text("Unit edges", style = FoType.label, modifier = Modifier.weight(1f))
                            Text("${c.userTeam.abbr} ◂  ▸ ${opp.abbr}", style = FoType.label)
                        }
                        Gap(2.dp)
                        report.edges.take(6).forEach { e -> EdgeRow(e.label, e.edge, flagged = e == worst && e.edge <= -5) }
                    }
                }
                val atmo = act.vm?.version ?: 0
                val wx = remember(c.season, c.week, atmo) { com.pocketcoach.engine.season.GameDay.conditions(c, game) }
                val crowd = remember(c.season, c.week, atmo) { com.pocketcoach.engine.season.GameDay.crowd(c, game, wx) }
                val gate = remember(c.season, c.week, atmo) { com.pocketcoach.engine.season.Tickets.forecast(c, game, wx) }
                Gap(4.dp)
                ForecastLine(wx, crowd, userHome = home, neutral = game.neutral, gate = gate)
                BigGameBanner(c, game, act.vm?.version ?: 0, act.vm?.let { vm -> { block: (Career) -> Unit -> vm.update(block) } })
            }
            RestStartersPanel(c, act)
            RestTravelPanel(c, act)
            RivalryCountdownCard(c, version, act)
            PrepPanel(c, act)
            act.vm?.let { SimAheadButtons(it, c) }
        } else if (!com.pocketcoach.engine.season.BigStage.isWeek(c)) {
            Panel("This week") {
                Column(Modifier.padding(12.dp)) {
                    Text(when {
                        c.phase != SeasonPhase.POSTSEASON -> "Bye week"
                        c.userTeamId in c.playoffSeeds && com.pocketcoach.engine.season.Postseason.seed(c, c.userTeamId) == 1 && c.week == c.regularWeeks + 1 -> "First-round bye: you're the top seed"
                        else -> "No game for you this week"
                    }, style = FoType.title)
                    Text("Energy recovers in a week off. A good time to scout the draft class: ${com.pocketcoach.engine.season.Draft.state(c).points} scouting trips left.", style = FoType.small)
                }
                PanelRow("Scouting", status = "Open", onClick = { act.go(Screen.Office(OfficeView.SCOUTING, Screen.Hub())) })
            }
            act.vm?.let { SimAheadButtons(it, c) }
        }
        InboxPanel(c, act)
        act.vm?.let { StorylinesCard(it, c) }
        NewsPanel(c, act)
        FanPanel(c, act)
        HighlightsPanel(c, act)
        Panel("Season", trailing = "Hot seat ${hotSeatLabel(c.hotSeat)}", trailingColor = hotSeatColor(c.hotSeat)) {
            val level = Goals.level(c)
            PanelRow(level.label, detail = level.blurb, first = true)
            c.goals.forEach { g -> PanelRow(g.text, detail = g.note.ifEmpty { null }, status = Goals.progress(c, g)) }
        }
    }
}

private fun hotSeatLabel(h: Int) = when { h >= 70 -> "hot"; h >= 45 -> "warm"; else -> "safe" }
private fun hotSeatColor(h: Int) = when { h >= 70 -> Fo.Bad; h >= 45 -> Fo.Gold; else -> Fo.Good }

/** "2026-10-10" -> "Sat 10 Oct". */
fun prettyDate(iso: String): String = runCatching {
    val d = java.time.LocalDate.parse(iso)
    "${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.US)} ${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.US)}"
}.getOrDefault(iso)

/** The week's jobs as rows (practice, game plan, depth chart and locker room are the four that count), with one link to hand the rest to staff. */
@Composable
private fun PrepPanel(c: Career, act: HubActions) {
    val p = c.prep
    val warn = WeekPlanner.warnings(c)
    val done = listOf(p.practiceSet, p.planSet, p.depthSet && warn.isEmpty(), p.lockerSet || c.event == null).count { it }
    Panel(
        "Preparation · $done of 4 key jobs done",
        trailing = if (done < 4) "Staff do the rest" else null,
        onTrailing = {
            act.update { cc ->
                if (!cc.prep.practiceSet) WeekPlanner.staffPractice(cc)
                if (!cc.prep.planSet) WeekPlanner.staffGamePlan(cc)
                if (!cc.prep.depthSet || WeekPlanner.warnings(cc).isNotEmpty()) WeekPlanner.bestLineup(cc)
                cc.event?.let { WeekPlanner.answerEvent(cc, it.choices.size / 2) }
                cc.prep.lockerSet = true
                com.pocketcoach.engine.season.Injuries.leaveToTrainers(cc)
            }
        },
    ) {
        PanelRow(
            "Practice", "Energy ${WeekPlanner.teamEnergy(c)} · focus on ${p.focus.label.lowercase()}",
            status = if (p.practiceSet) "Done" else "Open", statusColor = if (p.practiceSet) Fo.Good else Fo.Text2, first = true,
        ) { act.go(Screen.Practice) }
        PanelRow(
            "Game plan", if (p.gamePlan.isEmpty()) "No keys picked yet" else "${p.gamePlan.size} keys from the scouting report",
            status = if (p.planSet) "Done" else "Open", statusColor = if (p.planSet) Fo.Good else Fo.Text2,
        ) { act.go(Screen.GamePlan) }
        if (com.pocketcoach.engine.season.OpponentFilm.available(c)) {
            val film = com.pocketcoach.engine.season.OpponentFilm.grade(c)
            PanelRow(
                "Film room", com.pocketcoach.engine.season.OpponentFilm.summary(c) + if (!film.done) " · optional quiz, small edge" else "",
                status = if (film.done) "Done" else "Watch", statusColor = if (film.done) Fo.Good else Fo.Text2,
            ) { act.go(Screen.OpponentFilm) }
        }
        PanelRow(
            "Depth chart", warn.firstOrNull() ?: "No problems",
            status = when { warn.isNotEmpty() -> "Needs you"; p.depthSet -> "Done"; else -> "Open" },
            statusColor = when { warn.isNotEmpty() -> Fo.Gold; p.depthSet -> Fo.Good; else -> Fo.Text2 },
        ) { act.go(Screen.DepthChart) }
        val open = com.pocketcoach.engine.season.Injuries.undecided(c)
        val outCount = c.roster.count { it.injured && !com.pocketcoach.engine.season.Injuries.canPlayHurt(it) }
        PanelRow(
            "Injury report",
            if (open.isNotEmpty()) "Game-time decision: ${open.first().position.label} ${open.first().shortName}" + (if (open.size > 1) " and ${open.size - 1} more" else "")
            else if (outCount == 0) "Everyone is healthy" else "$outCount out this week",
            status = if (open.isNotEmpty()) "Needs you" else "View",
            statusColor = if (open.isNotEmpty()) Fo.Gold else Fo.Text2,
        ) { act.go(Screen.InjuryReport()) }
        PanelRow(
            "Locker room", c.event?.title ?: "Chemistry ${WeekPlanner.chemistryLabel(c.chemistry).lowercase()}",
            status = when { c.event != null -> "Needs you"; else -> "Done" },
            statusColor = if (c.event != null) Fo.Gold else Fo.Good,
        ) { act.go(Screen.LockerRoom) }
        PanelRow(
            "Call sheet", "${c.callSheet.offense.values.sumOf { it.size } + c.callSheet.defense.values.sumOf { it.size }} plays pinned for game day",
            status = "Edit", statusColor = Fo.Text2,
        ) { act.go(Screen.CallSheet(Screen.Hub())) }
        com.pocketcoach.engine.season.WeekTodo.items(c).filter { it.target in extraTodos && !it.done }.forEach { t ->
            PanelRow(
                t.text, if (t.needsYou) null else "Staff will handle it if you skip",
                status = if (t.needsYou) "Needs you" else "Open", statusColor = if (t.needsYou) Fo.Gold else Fo.Text2,
            ) { act.go(todoTarget(t.target)) }
        }
    }
}

/** The national Top 5 plays of the week and the user's saved clips. */
@Composable
private fun HighlightsPanel(c: Career, act: HubActions) {
    val top = c.topPlays.firstOrNull()
    Panel("Highlights", trailing = "${c.savedHighlights.size} saved · Watch", onTrailing = { act.go(Screen.Highlights) }) {
        if (top != null) {
            PanelRow("No. 1: ${top.title}", "Top 5 plays · ${c.topPlaysLabel} · ${top.game}", status = "Watch", first = true) { act.go(Screen.Highlights) }
        } else {
            PanelRow("Top 5 plays of the week", "The first show arrives after this week's games", first = true) { act.go(Screen.Highlights) }
        }
    }
}

/** This week's preview show and the newest headlines, each opening the full news section. */
@Composable
private fun NewsPanel(c: Career, act: HubActions) {
    val stories = c.desk.stories.take(4)
    val show = com.pocketcoach.engine.season.News.hasShow(c)
    if (stories.isEmpty() && !show) return
    val unread = c.desk.unread
    Panel("News", trailing = if (unread > 0) "$unread new · All news" else "All news", onTrailing = { act.go(Screen.News()) }) {
        if (show) {
            PanelRow(
                "Sunday Countdown", "${com.pocketcoach.engine.season.News.weekLabel(c, c.week)} preview show: matchups, upset alert, the panel's picks",
                status = "On air", statusColor = Fo.Gold, first = true,
            ) { act.go(Screen.PreviewShow(Screen.Hub())) }
        }
        stories.forEachIndexed { i, st ->
            if (i > 0 || show) Hairline(Fo.LineSoft)
            Row(Modifier.fillMaxWidth().clickable { act.go(Screen.News()) }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(st.category.label.uppercase(), style = FoType.small.copy(fontSize = 11.sp, color = if (st.big) Fo.Gold else Fo.Muted), modifier = Modifier.width(84.dp), maxLines = 1)
                Text(st.headline, style = FoType.bodyStrong.copy(fontSize = 13.sp), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
    }
}

private val extraTodos = setOf(
    com.pocketcoach.engine.season.TodoTarget.SCOUTING, com.pocketcoach.engine.season.TodoTarget.ROSTER, com.pocketcoach.engine.season.TodoTarget.TRADES, com.pocketcoach.engine.season.TodoTarget.PRESS,
    com.pocketcoach.engine.season.TodoTarget.STORYLINES, com.pocketcoach.engine.season.TodoTarget.RIVALRY, com.pocketcoach.engine.season.TodoTarget.GENERAL_MANAGER,
    com.pocketcoach.engine.season.TodoTarget.WAIVERS,
)

private fun todoTarget(t: com.pocketcoach.engine.season.TodoTarget): Screen = when (t) {
    com.pocketcoach.engine.season.TodoTarget.SCOUTING -> Screen.Office(OfficeView.SCOUTING, Screen.Hub())
    com.pocketcoach.engine.season.TodoTarget.ROSTER -> Screen.Office(OfficeView.ROSTER, Screen.Hub())
    com.pocketcoach.engine.season.TodoTarget.WAIVERS -> Screen.Office(OfficeView.WAIVERS, Screen.Hub())
    com.pocketcoach.engine.season.TodoTarget.TRADES -> Screen.Office(OfficeView.TRADES, Screen.Hub())
    com.pocketcoach.engine.season.TodoTarget.PRESS -> Screen.Press
    com.pocketcoach.engine.season.TodoTarget.STORYLINES -> Screen.Storylines
    com.pocketcoach.engine.season.TodoTarget.GENERAL_MANAGER -> Screen.GeneralManager
    com.pocketcoach.engine.season.TodoTarget.RIVALRY -> Screen.RivalryWeek()
    com.pocketcoach.engine.season.TodoTarget.CALL_SHEET -> Screen.CallSheet(Screen.Hub())
    com.pocketcoach.engine.season.TodoTarget.PRACTICE -> Screen.Practice
    com.pocketcoach.engine.season.TodoTarget.GAME_PLAN -> Screen.GamePlan
    com.pocketcoach.engine.season.TodoTarget.DEPTH_CHART -> Screen.DepthChart
    com.pocketcoach.engine.season.TodoTarget.LOCKER_ROOM -> Screen.LockerRoom
    com.pocketcoach.engine.season.TodoTarget.INJURY_REPORT -> Screen.InjuryReport()
    com.pocketcoach.engine.season.TodoTarget.REST_STARTERS -> Screen.RestStarters
    com.pocketcoach.engine.season.TodoTarget.OPPONENT_FILM -> Screen.OpponentFilm
}

/** Messages from staff and the wire, built from what happened this week. */
@Composable
private fun InboxPanel(c: Career, act: HubActions) {
    val items = buildList {
        c.roster.filter { it.injured }.sortedByDescending { it.overall }.take(2).forEach {
            add(Triple("Head trainer", "${it.name} (${it.position.label}): ${com.pocketcoach.engine.season.Injuries.tag(c, it).lowercase()}, ${com.pocketcoach.engine.season.Injuries.typeLabel(it).lowercase()}", Screen.InjuryReport()))
        }
        c.event?.let { add(Triple("Locker room", it.title, Screen.LockerRoom)) }
        c.discipline.case?.let { add(Triple("Director of operations", "${it.title}. Your call.", Screen.LockerRoom)) }
        c.office.wire.take(2).forEach { add(Triple("League wire", it, Screen.Office(OfficeView.TRADES, Screen.Hub()))) }
        if (c.desk.stories.isEmpty()) (c.lastWeekSummary + c.news).take(3).forEach { add(Triple("Around the league", it, null)) }
    }.take(5)
    if (items.isEmpty()) return
    Panel("Inbox") {
        items.forEachIndexed { i, (from, text, target) ->
            if (i > 0) Hairline(Fo.LineSoft)
            Row(
                Modifier.fillMaxWidth().then(if (target != null) Modifier.clickable { act.go(target) } else Modifier).padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Box(Modifier.padding(top = 6.dp).size(6.dp).background(if (target != null) LocalAccent.current else Fo.Faint, androidx.compose.foundation.shape.CircleShape))
                HGap(10.dp)
                Column(Modifier.weight(1f)) {
                    Text(from, style = FoType.small)
                    Text(text, style = FoType.bodyStrong.copy(fontSize = 13.sp))
                }
            }
        }
    }
}

@Composable
private fun LeagueTabs(tab: HubTab, act: HubActions) {
    SubTabs(listOf(HubTab.SCHEDULE to "Schedule", HubTab.RANKINGS to "Standings & rankings"), tab) { act.go(Screen.Hub(it)) }
}

@Composable
fun ScheduleTab(c: Career, act: HubActions) {
    Column(Modifier.fillMaxSize()) {
        LeagueTabs(HubTab.SCHEDULE, act)
        TableHeader("Wk" to 0.5f, "Opponent" to 3f, "Result" to 1.1f, end = setOf(2))
        val games = c.gamesFor(c.userTeamId)
        val byes = (1..c.regularWeeks).filter { w -> games.none { it.week == w } }.toSet()
        val rows: List<Any> = ((games.map { it.week } + byes).distinct().sorted()).flatMap { w -> if (w in byes) listOf(w) else games.filter { it.week == w } }
        LazyColumn(Modifier.fillMaxSize()) {
            items(rows) { row ->
                if (row is Int) {
                    Row(Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("$row", style = FoType.body.copy(color = Fo.Muted), modifier = Modifier.weight(0.5f))
                        Text("Bye week", style = FoType.body.copy(color = Fo.Muted), modifier = Modifier.weight(4.1f))
                    }
                    Hairline(Fo.LineSoft)
                    return@items
                }
                val g = row as com.pocketcoach.engine.season.ScheduledGame
                val oppId = g.opponentOf(c.userTeamId)
                val opp = c.info(oppId)
                val home = g.homeId == c.userTeamId
                val current = g.week == c.week && !g.played
                Row(
                    Modifier.fillMaxWidth().background(if (current) Fo.CardHi else Color.Transparent).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(when {
                        g.week <= c.regularWeeks -> "${g.week}"
                        com.pocketcoach.engine.season.Postseason.isSuperBowl(g) -> "SB"
                        com.pocketcoach.engine.season.Postseason.isConferenceTitleGame(g) -> "CC"
                        g.label == com.pocketcoach.engine.season.Postseason.DIVISIONAL -> "DIV"
                        else -> "WC"
                    }, style = FoType.body.copy(color = Fo.Text2), modifier = Modifier.weight(0.5f))
                    Row(Modifier.weight(3f), verticalAlignment = Alignment.CenterVertically) {
                        TeamBadge(opp, 22.dp)
                        HGap(8.dp)
                        Column {
                            val r = c.ts(oppId)?.rank ?: 0
                            Text((if (g.neutral) "vs " else if (home) "vs " else "at ") + (if (r in 1..5) "No. $r " else "") + opp.club, style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val tag = listOf(g.rivalry, g.label, bigGameTag(c, g), flexTag(c, g), g.date.takeIf { it.isNotBlank() }?.let { prettyDate(it) } ?: "").filter { it.isNotBlank() }.distinct().joinToString(" · ")
                            if (tag.isNotBlank()) Text(tag, style = FoType.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (g.played) {
                        val us = if (home) g.homeScore!! else g.awayScore!!
                        val them = if (home) g.awayScore!! else g.homeScore!!
                        Text("${if (us > them) "W" else if (us == them) "T" else "L"} $us–$them", style = FoType.bodyStrong.copy(color = if (us > them) Fo.Good else if (us == them) Fo.Text2 else Fo.Bad), modifier = Modifier.weight(1.1f), textAlign = TextAlign.End)
                    } else {
                        Text(if (current) "This week" else "", style = FoType.small.copy(color = LocalAccent.current), modifier = Modifier.weight(1.1f), textAlign = TextAlign.End)
                    }
                }
                Hairline(Fo.LineSoft)
            }
        }
    }
}

private const val POWER = "Power rankings"

@Composable
fun RankingsTab(c: Career, act: HubActions) {
    val conf = c.userTeam.conference
    val other = if (conf == "AFC") "NFC" else "AFC"
    var view by rememberSaveable { mutableStateOf(c.userTeam.division) }
    val divs = c.teamInfo.map { it.division }.distinct().sortedWith(compareBy({ it != c.userTeam.division }, { !it.startsWith(conf) }, { it }))
    Column(Modifier.fillMaxSize()) {
        LeagueTabs(HubTab.RANKINGS, act)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf(divs.first(), conf, other, POWER) + divs.drop(1)).forEach { MiniChip(if (it == conf || it == other) "$it playoff picture" else it, view == it, Modifier) { view = it } }
        }
        PanelRow(
            "League stats & record books",
            detail = "Player leaders and team stats; club, conference and league records",
            status = "Open", statusColor = LocalAccent.current, first = true,
        ) { act.go(Screen.Honors(HonorsTab.LEADERS)) }
        Hairline()
        val picture = view == conf || view == other
        val power = view == POWER
        TableHeader((if (picture) "Seed" else "#") to 0.5f, "Team" to 3f, "Record" to 1f, (if (power) "Off / Def" else if (picture) "Conf" else "Div") to 1.1f, end = setOf(2, 3))
        val list = remember(view, c.season, c.week, c.phase) {
            when {
                picture -> com.pocketcoach.engine.season.Postseason.picture(c, view)
                power -> SeasonEngine.ranked(c)
                else -> TieBreakers.standings(c, view).table
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(list, key = { _, t -> t.id }) { i, t ->
                val info = c.info(t.id)
                val mine = t.id == c.userTeamId
                if (picture && (i == 4 || i == 7)) Text(
                    if (i == 4) "Wild cards" else "Out of the playoffs", style = FoType.label,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Row(
                    Modifier.fillMaxWidth().background(if (mine) Fo.CardHi else Color.Transparent).height(44.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${if (power) t.rank else i + 1}", style = FoType.body.copy(color = if (picture && i >= 7) Fo.Faint else Fo.Text2), modifier = Modifier.weight(0.5f))
                    Row(Modifier.weight(3f), verticalAlignment = Alignment.CenterVertically) {
                        TeamBadge(info, 22.dp); HGap(8.dp)
                        Text(if (picture) info.club else info.fullName, style = FoType.bodyStrong.copy(color = if (mine) LocalAccent.current else Fo.Text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (picture && i == 0) { HGap(6.dp); Text("bye", style = FoType.small.copy(color = Fo.Gold)) }
                        else if (picture && i < 4) { HGap(6.dp); Text(info.division.substringAfter(' '), style = FoType.small.copy(color = Fo.Text2)) }
                    }
                    Text(t.record, style = FoType.body, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                    Text(if (power) "${t.offense} / ${t.defense}" else if (picture) "${TieBreakers.conferenceRecord(c, t.id)}" else t.divRecord,
                        style = FoType.body.copy(color = Fo.Text2), modifier = Modifier.weight(1.1f), textAlign = TextAlign.End)
                }
                Hairline(Fo.LineSoft)
            }
            item {
                Text(
                    if (picture) "The four division winners take seeds 1 to 4, then the three best records left are the wild cards. The top seed skips the first round. Ties use the league's real tiebreaker steps."
                    else if (power) "Every club, best first, from results and how strong the roster is." else "Ties are broken by head-to-head, then division record, common games and the rest of the league's real steps.",
                    style = FoType.small.copy(color = Fo.Muted), modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun TeamTab(vm: AppViewModel, c: Career) {
    var group by rememberSaveable { mutableStateOf(PositionGroup.QB) }
    Column(Modifier.fillMaxSize()) {
        SubTabs(listOf(0 to "Roster", 1 to "Depth chart", 2 to "Locker room"), 0) { if (it == 1) vm.go(Screen.DepthChart) else if (it == 2) vm.go(Screen.LockerRoom) }
        val book = c.customPlays
        Row(
            Modifier.fillMaxWidth().clickable { vm.go(Screen.Playbook) }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("My playbook", style = FoType.bodyStrong)
                Text("Draw your own plays · ${book.offense.size} offense, ${book.defense.size} defense", style = FoType.small)
            }
            Text("Open", style = FoType.bodyStrong.copy(color = LocalAccent.current))
        }
        Hairline(Fo.LineSoft)
        val film = com.pocketcoach.engine.season.FilmGrades.lastGame(c)
        Row(
            Modifier.fillMaxWidth().clickable { vm.go(Screen.FilmRoom()) }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Film grades", style = FoType.bodyStrong)
                Text(film?.let { "0-100 for every player · Week ${it.week}: ${it.label}" } ?: "0-100 for every player after each game", style = FoType.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text("Open", style = FoType.bodyStrong.copy(color = LocalAccent.current))
        }
        Hairline(Fo.LineSoft)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PositionGroup.entries.forEach { g -> MiniChip(g.label, group == g, Modifier) { group = g } }
        }
        Text(
            "Team chemistry ${WeekPlanner.chemistryLabel(c.chemistry).lowercase()} · ${group.label} chemistry ${WeekPlanner.groupChemistry(c, group)}",
            style = FoType.small, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
        )
        Gap(6.dp)
        PlayerTableHeader()
        LazyColumn(Modifier.fillMaxSize()) {
            val positions = Position.entries.filter { it.group == group }
            positions.forEach { pos ->
                items(WeekPlanner.ordered(c, pos), key = { "${pos.name}-${it.id}" }) { p ->
                    PlayerRow(p, c, at = pos) { vm.go(Screen.PlayerDetail(p.id, Screen.Hub(HubTab.TEAM))) }
                }
            }
        }
    }
}

@Composable
fun PlayerTableHeader() = TableHeader("Pos" to 0.5f, "Player" to 3f, "Morale" to 1f, "Ovr" to 0.6f, end = setOf(2, 3))

/** One player as a table row: position, name, class and energy, morale, overall. */
@Composable
fun PlayerRow(p: Player, c: Career, trailing: (@Composable RowScope.() -> Unit)? = null, at: Position? = null, onClick: (() -> Unit)? = null) {
    val energy = WeekPlanner.projectedEnergy(c, p)
    val slot = at ?: p.position
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val out = p.outReason
        Text(slot.label, style = FoType.label.copy(fontSize = 12.sp, color = if (out != null) Fo.Gold else Fo.Muted), modifier = Modifier.weight(0.5f))
        Column(Modifier.weight(3f)) {
            Text(p.name, style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row {
                Text("${p.classLabel}${positionNote(p, slot)} · ", style = FoType.small)
                Text(if (p.injured || p.knock) com.pocketcoach.engine.season.Injuries.tag(c, p) else out ?: "Energy $energy", style = FoType.small.copy(color = if (out != null) Fo.Gold else energyColor(energy)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(moraleFace(p.morale), style = FoType.small.copy(color = moraleColor(p.morale)), modifier = Modifier.weight(1f), textAlign = TextAlign.End)
        Text("${p.overallAt(slot)}", style = FoType.data.copy(fontSize = 15.sp), modifier = Modifier.weight(0.6f), textAlign = TextAlign.End)
        trailing?.invoke(this)
    }
    Hairline(Fo.LineSoft)
}

/** Short tag for a two-way player listed at his second spot, or a player still learning a new one. */
fun positionNote(p: Player, slot: Position): String = when {
    slot != p.position -> " · 2-way (${p.position.label})"
    p.twoWay != null -> " · 2-way (${p.twoWay?.label})"
    p.learning > 0 -> " · new at ${p.position.label}"
    else -> ""
}

/** A page for a player who is no longer there (left the roster, signed elsewhere): header, back button and one line. */
@Composable
internal fun GonePage(title: String, line: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title, onBack = onBack)
        Text(line, style = FoType.body, modifier = Modifier.padding(16.dp))
    }
}

@Composable
fun PlayerDetailScreen(vm: AppViewModel, id: Int, back: Screen) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    val p = c.roster.firstOrNull { it.id == id } ?: run {
        GonePage("Player", "This player is no longer on the roster.") { vm.go(back) }
        return
    }
    val r = p.ratings
    val mates = c.roster.filter { it.position == p.position }.sortedByDescending { it.overall }
    val rank = mates.indexOfFirst { it.id == p.id } + 1
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(p.name, onBack = { vm.go(back) }, subtitle = "${p.position.label} · ${p.classLabel} · ${p.college}")
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                listOf(
                    "Overall" to "${p.overall}", "Potential" to "${p.potential}",
                    "Depth" to "$rank of ${mates.size}", if (p.injured) "Status" to p.injuryStatus.short else if (!p.available) "Status" to "Out" else "Energy" to "${p.energy}",
                ).forEachIndexed { i, (k, v) ->
                    Column(Modifier.weight(1f).background(Fo.Card).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(k.uppercase(), style = FoType.label.copy(fontSize = 10.sp))
                        Text(v, style = FoType.data.copy(fontSize = if (i < 2) 22.sp else 15.sp, color = if (i == 0) LocalAccent.current else Fo.Text))
                    }
                }
            }
            if (p.injured || p.knock) {
                Panel("Head trainer") {
                    Text(com.pocketcoach.engine.season.Injuries.trainerLine(c, p), style = FoType.body, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
            c.media.storylines.filter { it.playerId == p.id && it.season == c.season }.forEach { st ->
                Panel(st.kind.label) {
                    st.chapters.forEachIndexed { i, ch ->
                        if (i > 0) Hairline(Fo.LineSoft)
                        Text(ch, style = FoType.body, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
            FifthYearPanel(c, vm.hubActions(), only = p)
            ContractPanel(c, p, vm.hubActions())
            PlayerFilmPanel(c, p)
            Panel("Profile") {
                KeyValueRow("Morale", moraleFace(p.morale), moraleColor(p.morale))
                Hairline(Fo.LineSoft)
                val personality = com.pocketcoach.engine.model.Personality.of(p)
                KeyValueRow("Personality", personality.label)
                Text(personality.blurb, style = FoType.small.copy(fontSize = 12.sp, color = Fo.Text2), modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 9.dp))
                Hairline(Fo.LineSoft)
                KeyValueRow("Experience", "${p.seasonLabel}, age ${p.age}")
                Hairline(Fo.LineSoft)
                KeyValueRow("Drafted", if (p.draftPick > 0) "No. ${p.draftPick} overall" else "Undrafted")
                if (p.formerClub.isNotEmpty()) {
                    Hairline(Fo.LineSoft)
                    KeyValueRow("Came from", c.info(p.formerClub).club)
                }
                if (!p.injured && p.outReason != null) {
                    Hairline(Fo.LineSoft)
                    KeyValueRow("Status", p.outReason!!, Fo.Gold)
                }
                Hairline(Fo.LineSoft)
                KeyValueRow(
                    "Leadership",
                    "${com.pocketcoach.engine.season.Captains.leadership(p)}" + if (com.pocketcoach.engine.season.Captains.isCaptain(c, p.id)) " · Team captain" else "",
                    if (com.pocketcoach.engine.season.Captains.isCaptain(c, p.id)) Fo.Gold else Fo.Text,
                )
                Hairline(Fo.LineSoft)
                KeyValueRow("Development", if (p.devTraitRevealed) p.devTrait.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() } else "Not known yet")
            }
            PositionPanel(vm, c, p)
            MentorPanel(vm, c, p, back)
            Panel("Position skills") {
                positionSkills(p).forEachIndexed { i, (k, v) -> RatingRow(k, v, first = i == 0) }
            }
            p.twoWay?.let { second ->
                Panel("${second.label} skills (two-way)") {
                    positionSkills(p.copy(position = second)).forEachIndexed { i, (k, v) -> RatingRow(k, v, first = i == 0) }
                }
            }
            Panel("Physical") {
                listOf("Speed" to r.speed, "Acceleration" to r.acceleration, "Strength" to r.strength, "Agility" to r.agility,
                    "Stamina" to r.stamina, "Injury resistance" to r.injury, "Awareness" to r.awareness)
                    .forEachIndexed { i, (k, v) -> RatingRow(k, v, first = i == 0) }
            }
            val legacy = com.pocketcoach.engine.season.Honors.honorsFor(c, c.userTeamId, p)
            if (legacy != null && (legacy.honors.isNotEmpty() || legacy.totals.any { it > 0 })) {
                SectionLabel("Honors and career")
                PcCard(Modifier.fillMaxWidth()) {
                    legacy.honors.filter { h -> Award.entries.none { a -> h == "${c.season} ${a.label}" } || !com.pocketcoach.engine.season.HonorsNight.sealed(c) }.forEach { Text(it, style = FoType.small.copy(color = Fo.Gold)) }
                    com.pocketcoach.engine.season.Stat.RECORDS.filter { legacy.totals[it.ordinal] > 0 }.forEach { s ->
                        KeyValue("Career ${s.label.lowercase()}", "%,d".format(legacy.totals[s.ordinal]))
                    }
                }
            }
        }
    }
}

/** Label on the left, value on the right, inside a panel. */
@Composable
fun KeyValueRow(k: String, v: String, color: Color = Fo.Text) {
    Row(Modifier.fillMaxWidth().heightIn(min = 38.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(k, style = FoType.small.copy(fontSize = 13.sp, color = Fo.Text), modifier = Modifier.weight(1f))
        Text(v, style = FoType.bodyStrong.copy(fontSize = 13.sp, color = color))
    }
}

fun positionSkills(p: Player): List<Pair<String, Int>> {
    val r = p.ratings
    return when (p.position) {
        Position.QB -> listOf("Throw power" to r.throwPower, "Short accuracy" to r.shortAccuracy, "Deep accuracy" to r.deepAccuracy, "Decision making" to r.decisions)
        Position.RB -> listOf("Ball carrying" to r.carrying, "Vision" to r.vision, "Elusiveness" to r.elusiveness, "Catching" to r.catching)
        Position.WR -> listOf("Catching" to r.catching, "Route running" to r.routeRunning, "Release" to r.release)
        Position.TE -> listOf("Catching" to r.catching, "Route running" to r.routeRunning, "Release" to r.release, "Blocking" to r.blocking)
        Position.OL -> listOf("Run block" to r.runBlock, "Pass block" to r.passBlock)
        Position.DL -> listOf("Block shedding" to r.blockShedding, "Tackling" to r.tackling, "Pass rush" to r.passRush, "Run stop" to r.runStop)
        Position.LB -> listOf("Block shedding" to r.blockShedding, "Tackling" to r.tackling, "Pass rush" to r.passRush, "Run stop" to r.runStop, "Coverage" to r.zoneCoverage)
        Position.CB, Position.S -> listOf("Man coverage" to r.manCoverage, "Zone coverage" to r.zoneCoverage, "Tackling" to r.tackling, "Ball skills" to r.ballSkills)
        Position.K, Position.P -> listOf("Kick power" to r.kickPower, "Kick accuracy" to r.kickAccuracy)
    }
}

@Composable
private fun CareerTab(vm: AppViewModel, c: Career) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
        SectionLabel("Coach")
        PcCard(Modifier.fillMaxWidth()) {
            KeyValue("Job", "${c.role.longLabel}, ${c.userTeam.club}")
            KeyValue("Mode", c.mode.label)
            KeyValue("Job security setting", c.difficulty.label)
            KeyValue("Reputation", "${c.reputation} / 100")
            Gap(6.dp)
            Text("Hot seat", style = FoType.small)
            Meter(c.hotSeat, color = if (c.hotSeat >= 70) Fo.Bad else if (c.hotSeat >= 45) Fo.Gold else Fo.Good)
        }
        Gap(8.dp)
        PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.CoachProfile) }) {
            val total = com.pocketcoach.engine.season.CoachProfile.overall(c)
            val (rings, div, _) = com.pocketcoach.engine.season.CoachProfile.titles(c)
            Text("Coach profile: ${total.record} career", style = FoType.bodyStrong)
            Text("Record by season, club, role and opponent; playoffs and wins over top clubs; awards; players you developed." +
                (if (rings + div > 0) " $rings Super Bowl win${if (rings == 1) "" else "s"}, $div division title${if (div == 1) "" else "s"}." else ""),
                style = FoType.small.copy(color = Fo.Muted))
        }
        PcCard(Modifier.fillMaxWidth().padding(top = 8.dp), onClick = { vm.go(Screen.Fans(Screen.Hub(HubTab.CAREER))) }) {
            Text("Fan mood: ${com.pocketcoach.engine.season.Fans.moodLabel(c.fans.mood)} (${c.fans.mood})", style = FoType.bodyStrong)
            Gap(4.dp)
            Meter(c.fans.mood, color = fanMoodColor(c.fans.mood))
            Text("Tap for the fan feed and what moved them.", style = FoType.small.copy(color = Fo.Muted))
        }
        SectionLabel("Contract")
        PcCard(Modifier.fillMaxWidth()) {
            val deal = com.pocketcoach.engine.season.Contracts.state(c)
            val k = deal.current!!
            val money = FrontOffice::money
            KeyValue("Salary", "${money(k.salaryK)} a year")
            KeyValue("Years left", "${k.yearsLeft} of ${k.years}" + if (k.extensions > 0) " (extended ${k.extensions}x)" else "")
            KeyValue("If you're fired", "club owes ${money(com.pocketcoach.engine.season.Contracts.firedPayoutK(k))}")
            KeyValue("To leave early", "you owe ${money(com.pocketcoach.engine.season.Contracts.leaveBuyoutK(k))}")
            KeyValue("Career earnings", money(deal.earningsK))
        }
        GradesEntry(vm, c)
        SectionLabel("Awards & history")
        PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.Honors()) }) {
            val last = com.pocketcoach.engine.season.Honors.state(c).seasons.lastOrNull()
            val mvp = last?.let { com.pocketcoach.engine.season.HonorsNight.public(c, it) }?.firstOrNull { it.award == com.pocketcoach.engine.season.Award.MVP }?.winner
            Text(if (mvp != null && last != null) "${last.season} ${Award.MVP.short}: ${mvp.name}, ${c.info(mvp.teamId).club}" else "${Award.MVP.short} watch, league stats and awards night", style = FoType.bodyStrong)
            Text("Awards, league stats, club, conference and league record books, Ring of Honor and the Hall of Fame.", style = FoType.small.copy(color = Fo.Muted))
        }
        SectionLabel("Yearbook & scrapbook")
        PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.Scrapbook()) }) {
            Text(yearbookTeaser(c), style = FoType.bodyStrong)
            Text("Tap for your career scrapbook: a yearbook page for every season, career firsts and signature plays.", style = FoType.small.copy(color = Fo.Muted))
        }
        if (c.history.isNotEmpty()) {
            SectionLabel("History")
            PcCard(Modifier.fillMaxWidth()) {
                c.history.forEach { h -> KeyValue("${h.season} ${c.info(h.teamId).abbr} (${h.role.label})", "${h.wins}-${h.losses} · ${h.finish}") }
            }
        }
        SectionLabel("Rivalries & history")
        PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.Legacy) }) {
            val st = com.pocketcoach.engine.season.Rivalries.state(c)
            val p = com.pocketcoach.engine.season.Rivalries.club(c, c.userTeamId)
            val held = st.series.count { it.trophy.isNotEmpty() && it.holder == c.userTeamId } + st.groups.count { it.holder == c.userTeamId }
            if (p != null) KeyValue(if (p.allTime) "All-time record" else "Record since ${p.firstSeason}", p.record)
            KeyValue("Trophies in the case", "$held")
            KeyValue("Your career trophy wins", "${st.trophyCase.size}")
            Text("Tap for the trophy case, rivalry series records, streaks and club history.", style = FoType.small.copy(color = Fo.Muted))
        }
        SectionLabel("Rival coaches")
        PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.RivalCoaches) }) {
            val top = com.pocketcoach.engine.season.RivalCoaches.feuds(c).firstOrNull()
            Text(if (top != null && top.heat >= 20) "${com.pocketcoach.engine.season.RivalCoaches.heatLabel(top.heat)}: ${top.name}" else "Every head coach in the league", style = FoType.bodyStrong)
            Text("Tap for your feuds, your division's coaches and the coaching carousel.", style = FoType.small.copy(color = Fo.Muted))
        }
        SectionLabel("Rulebook")
        PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.Rulebook) }) {
            Text(com.pocketcoach.app.ui.rulebookLine(c), style = FoType.bodyStrong)
            Text("The rules your games use, the competition committee's proposals and your veto.", style = FoType.small.copy(color = Fo.Muted))
        }
        SectionLabel("League map")
        PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.LeagueMap) }) {
            Text(com.pocketcoach.engine.season.Expansion.headline(c), style = FoType.bodyStrong)
            Text("Clubs that move, new clubs, and how often it happens.", style = FoType.small.copy(color = Fo.Muted))
        }
        SectionLabel("Retirement")
        RetirementCard(vm, c)
        SectionLabel("Settings")
        PcCard(Modifier.fillMaxWidth()) {
            ToggleRow("Staff advice during games", c.settings.advice) { on -> vm.update { it.settings.advice = on } }
            ToggleRow("Fast play animation", c.settings.playSpeedFast) { on -> vm.update { it.settings.playSpeedFast = on } }
            SimStopSettings(vm, c)
        }
        SectionLabel("Coach's clinic")
        PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.Clinic(Screen.Hub(HubTab.CAREER))) }) {
            Text("${vm.clinic.doneCount} of ${vm.clinic.total} lessons finished", style = FoType.bodyStrong)
            Text("Lessons on every system, plus film-room reps for reading defenses.", style = FoType.small.copy(color = Fo.Muted))
        }
        SectionLabel("Vibration")
        VibrationCard(vm)
        SectionLabel("Daily reminder")
        ReminderCard(vm)
        SectionLabel("Text and colors")
        AccessibilityCard(vm)
        Gap(8.dp)
        AppIconRow(vm, Screen.Hub(HubTab.CAREER))
        Gap(8.dp)
        HomeWidgetRow(vm, Screen.Hub(HubTab.CAREER))
        SectionLabel("Coaching staff")
        PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.Staff) }) {
            c.staff.sortedBy { it.role.ordinal }.forEach { co -> KeyValue("${co.role.label}: ${co.name}", "calling ${co.calling}") }
            Text("Tap to see your staff${if (c.role == com.pocketcoach.engine.model.Role.HC) " and hire coordinators" else ""}.", style = FoType.small.copy(color = Fo.Muted))
        }
        SectionLabel("General manager")
        PcCard(Modifier.fillMaxWidth(), highlight = c.gm?.meeting != null && c.role == com.pocketcoach.engine.model.Role.HC, onClick = { vm.go(Screen.GeneralManager) }) {
            Text(adLine(c), style = FoType.bodyStrong)
            Text(if (c.gm?.meeting != null && c.role == com.pocketcoach.engine.model.Role.HC) "The GM wants to meet. Tap to go in." else "Tap to see your boss's personality, this season's demand and your standing.", style = FoType.small.copy(color = Fo.Muted))
        }
        SectionLabel("Coaching tree")
        PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.CoachingTree(Screen.Hub(HubTab.CAREER))) }) {
            Text(coachingTreeLine(c), style = FoType.bodyStrong)
            Text("Tap to follow the assistants who worked under you, the head coaches they became, and the coaches you worked for.", style = FoType.small.copy(color = Fo.Muted))
        }
        SectionLabel("Facilities")
        PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.Facilities) }) {
            Text(facilitiesLine(c), style = FoType.bodyStrong)
            Text("Tap to see your weight room, training room, indoor facility, football building and stadium${if (c.role == com.pocketcoach.engine.model.Role.HC) ", and fund upgrades" else ""}.", style = FoType.small.copy(color = Fo.Muted))
        }
        SectionLabel("Save")
        if (!confirmDelete) {
            SmallButton("Switch save file (slot ${vm.slot})", Modifier.fillMaxWidth()) { vm.toTitle() }
            Gap(6.dp)
            BackupToFileButton(vm, "PocketCoach-${c.userTeam.abbr}-${c.season}.json")
            Text("Saves are also backed up to your Google account automatically, if backup is on in your phone's settings.",
                style = FoType.small.copy(color = Fo.Muted), modifier = Modifier.padding(vertical = 4.dp))
            Gap(6.dp)
            SmallButton("Delete this career", Modifier.fillMaxWidth()) { confirmDelete = true }
        } else {
            PcCard(Modifier.fillMaxWidth(), highlight = true) {
                Text("Delete this career for good? This can't be undone.", style = FoType.bodyStrong)
                Gap(8.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton("Keep it", Modifier.weight(1f)) { confirmDelete = false }
                    SmallButton("Delete", Modifier.weight(1f)) { vm.deleteSlot(vm.slot) }
                }
            }
        }
        Gap(20.dp)
        Text("Fonts: IBM Plex Sans, JetBrains Mono, Oswald and Inter (SIL Open Font License).", style = FoType.small.copy(color = Fo.Muted))
    }
}

@Composable
fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = FoType.body, modifier = Modifier.weight(1f))
        Switch(
            checked = value,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Fo.NavyDark, checkedTrackColor = Fo.Gold),
        )
    }
}

/** A rookie's veteran mentor (and a choice of others on your side of the ball), or a veteran's rookies. */
@Composable
private fun MentorPanel(vm: AppViewModel, c: Career, p: Player, back: Screen) {
    val M = com.pocketcoach.engine.season.Mentoring
    val here = Screen.PlayerDetail(p.id, back)
    if (M.isMentee(p)) {
        val pair = M.pairFor(c, p.id) ?: return
        var picking by rememberSaveable(p.id) { mutableStateOf(false) }
        val mine = M.canChoose(c, p)
        val options = M.candidates(c.roster, p).sortedByDescending { M.quality(it, p) }
        Panel(
            "Mentor", trailing = if (mine && options.size > 1) (if (picking) "Done" else "Change") else null,
            onTrailing = if (mine && options.size > 1) ({ picking = !picking }) else null,
        ) {
            val m = pair.mentor
            if (m == null) {
                Text("No veteran ${p.position.label} to learn from, so he develops a little slower this year.", style = FoType.small, modifier = Modifier.padding(12.dp))
            } else {
                PanelRow(
                    "${m.year.label} ${m.name}", detail = "Overall ${m.overall} · ${if (pair.chosen) "your pick" else "staff pick"}",
                    status = M.label(pair.quality), statusColor = fitColor(pair.quality), first = true,
                ) { vm.go(Screen.PlayerDetail(m.id, here)) }
            }
            if (picking) {
                options.filter { it.id != m?.id }.forEach { o ->
                    val q = M.quality(o, p)
                    PanelRow("Pair with ${o.year.label} ${o.name}", detail = "Overall ${o.overall} · mentoring ${M.menteesOf(c, o.id).size}", status = M.label(q), statusColor = fitColor(q)) {
                        vm.update { M.choose(it, p.id, o.id) }; picking = false
                    }
                }
                if (pair.chosen) PanelRow("Let the staff pick") { vm.update { M.choose(it, p.id, null) }; picking = false }
            }
            Hairline(Fo.LineSoft)
            Text(
                "Rookies grow faster under a strong, smart, happy veteran at their position, in season and in the offseason.",
                style = FoType.small, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    } else if (M.canMentor(p)) {
        val kids = M.pairs(c).filter { it.mentor?.id == p.id }
        if (kids.isEmpty()) return
        Panel("Mentoring") {
            kids.forEachIndexed { i, k ->
                PanelRow("${k.mentee.name}", detail = "Overall ${k.mentee.overall} · potential ${k.mentee.potential}", status = M.label(k.quality), statusColor = fitColor(k.quality), first = i == 0) {
                    vm.go(Screen.PlayerDetail(k.mentee.id, here))
                }
            }
        }
    }
}

internal fun fitColor(q: Double): Color = when {
    q >= 0.55 -> Fo.Good
    q >= 0.35 -> Fo.Text2
    else -> Fo.Gold
}
