package com.pocketcoach.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketcoach.app.AppViewModel
import com.pocketcoach.app.HubTab
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.season.Award
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.Honoree
import com.pocketcoach.engine.season.Honors
import com.pocketcoach.engine.season.LeagueStats
import com.pocketcoach.engine.season.TeamColumn
import com.pocketcoach.engine.season.TeamStatLine
import com.pocketcoach.engine.season.NationalStats
import com.pocketcoach.engine.season.RecordMark
import com.pocketcoach.engine.season.RecordScope
import com.pocketcoach.engine.season.SeasonHonors
import com.pocketcoach.engine.season.Stat
import com.pocketcoach.engine.season.StatRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class HonorsTab(val label: String) { AWARDS("Awards"), LEADERS("Stats"), RECORDS("Records"), RING("Ring"), HALL("Hall") }

/** Awards, stat leaders, record books, Rings of Honor and the Hall of Fame. */
@Composable
fun HonorsScreen(vm: AppViewModel, tab: HonorsTab) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Awards & history", onBack = { vm.go(Screen.Hub(HubTab.CAREER)) })
        Row(Modifier.fillMaxWidth().background(Fo.NavyDark).padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            HonorsTab.entries.forEach { t -> MiniChip(t.label, t == tab, Modifier.weight(1f)) { vm.go(Screen.Honors(t)) } }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)) {
            when (tab) {
                HonorsTab.AWARDS -> AwardsTab(c)
                HonorsTab.LEADERS -> LeadersTab(vm, c)
                HonorsTab.RECORDS -> RecordsTab(c)
                HonorsTab.RING -> RingTab(c)
                HonorsTab.HALL -> HallTab(c)
            }
            Gap(24.dp)
        }
    }
}

// ---------- shared bits ----------

@Composable
private fun HonoreeRow(c: Career, h: Honoree, lead: String? = null, showLine: Boolean = true) {
    val ours = h.you || h.teamId == c.userTeamId
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) { Text(lead, style = FoType.label, modifier = Modifier.width(36.dp)) }
        TeamBadge(c.info(h.teamId), size = 28.dp)
        HGap(8.dp)
        Column(Modifier.weight(1f)) {
            Text(h.name, style = FoType.bodyStrong.copy(color = if (ours) Fo.Gold else Fo.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOf(h.pos, h.year, c.info(h.teamId).club).filter { it.isNotBlank() }.joinToString(" · ")
            Text(sub, style = FoType.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (showLine && h.line.isNotBlank()) Text(h.line, style = FoType.small.copy(color = Fo.Muted), maxLines = 2)
        }
    }
}

/** ‹ value › stepper for seasons and clubs, big enough for a thumb. */
@Composable
private fun Stepper(label: String, onPrev: (() -> Unit)?, onNext: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SmallButton("‹", enabled = onPrev != null) { onPrev?.invoke() }
        Text(label, style = FoType.title, modifier = Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        SmallButton("›", enabled = onNext != null) { onNext?.invoke() }
    }
}

/** Pick a club: your team, or step through every club. */
@Composable
private fun ClubPicker(c: Career, selected: String, allowLeague: Boolean, onPick: (String) -> Unit) {
    val clubs = remember(c) { c.teams.map { it.id }.sortedBy { c.info(it).club } }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (allowLeague) MiniChip("The whole NFL", selected == RecordMark.NFL, Modifier.weight(1f)) { onPick(RecordMark.NFL) }
        MiniChip("My club", selected == c.userTeamId, Modifier.weight(1f)) { onPick(c.userTeamId) }
    }
    Gap(6.dp)
    if (selected != RecordMark.NFL) {
        val i = clubs.indexOf(selected).coerceAtLeast(0)
        Stepper(c.info(selected).club,
            onPrev = { onPick(clubs[(i - 1 + clubs.size) % clubs.size]) },
            onNext = { onPick(clubs[(i + 1) % clubs.size]) })
    }
}

// ---------- awards ----------

@Composable
private fun AwardsTab(c: Career) {
    val st = Honors.state(c)
    val seasons = st.seasons.map { it.season }.sortedDescending()
    var pick by rememberSaveable { mutableIntStateOf(seasons.firstOrNull() ?: 0) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    if (seasons.isEmpty()) {
        PcCard(Modifier.fillMaxWidth()) {
            Text("NFL Honors comes at the end of the season", style = FoType.title)
            Text("The ${Award.MVP.short}, the other awards, the coaching awards, All-Pros and Pro Bowl rosters are announced before the Super Bowl. Watch the race on the Stats tab.", style = FoType.small)
        }
    } else {
        if (pick !in seasons) pick = seasons.first()
        val i = seasons.indexOf(pick)
        Stepper("${pick} season",
            onPrev = if (i < seasons.size - 1) ({ pick = seasons[i + 1] }) else null,
            onNext = if (i > 0) ({ pick = seasons[i - 1] }) else null)
        Honors.season(c, pick)?.let { SeasonAwards(c, it) }
    }
    SectionLabel("Real ${Award.MVP.short} history")
    PcCard(Modifier.fillMaxWidth(), onClick = { showHistory = !showHistory }) {
        val list = Honors.history.mvp.sortedByDescending { it.year }
        (if (showHistory) list else list.take(5)).forEach { h -> KeyValue("${h.year} ${h.name} (${h.pos})", h.club) }
        Text(if (showHistory) "Tap to collapse" else "Tap to see all ${list.size} winners since ${list.last().year}", style = FoType.small.copy(color = Fo.Muted))
    }
}

@Composable
private fun SeasonAwards(c: Career, s: SeasonHonors) {
    if (s.champion.isNotBlank()) {
        Gap(6.dp)
        PcCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamBadge(c.info(s.champion), size = 36.dp); HGap(10.dp)
                Column { Text("Super Bowl champion", style = FoType.label); Text(c.info(s.champion).club, style = FoType.title) }
            }
        }
    }
    val open = com.pocketcoach.engine.season.HonorsNight.public(c, s)
    val mvp = open.firstOrNull { it.award == com.pocketcoach.engine.season.Award.MVP }
    if (mvp != null) {
        SectionLabel(Award.MVP.label)
        PcCard(Modifier.fillMaxWidth(), highlight = true) {
            HonoreeRow(c, mvp.winner)
            if (s.mvp.isNotEmpty()) {
                Gap(6.dp)
                Row { Text("Voting", style = FoType.label, modifier = Modifier.weight(1f)); Text("1st", style = FoType.label, modifier = Modifier.width(44.dp)); Text("Pts", style = FoType.label, modifier = Modifier.width(52.dp)) }
                s.mvp.forEachIndexed { n, vote ->
                    Row(Modifier.padding(vertical = 2.dp)) {
                        Text("${n + 1}. ${vote.who.name}, ${c.info(vote.who.teamId).abbr}", style = FoType.small.copy(color = if (vote.who.teamId == c.userTeamId) Fo.Gold else Fo.Text2),
                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${vote.first}", style = FoType.small, modifier = Modifier.width(44.dp))
                        Text("${vote.points}", style = FoType.small, modifier = Modifier.width(52.dp))
                    }
                }
            }
        }
    }
    SectionLabel("NFL Honors")
    if (open.size < s.awards.size) PcCard(Modifier.fillMaxWidth()) { Text("The votes are in. The winners are read out at NFL Honors, in Super Bowl week.", style = FoType.small) }
    open.filter { it.award != com.pocketcoach.engine.season.Award.MVP }.forEach { a ->
        PcCard(Modifier.fillMaxWidth().padding(vertical = 3.dp), highlight = a.winner.you || a.winner.teamId == c.userTeamId) {
            Text(a.award.label, style = FoType.bodyStrong)
            Text(a.award.blurb, style = FoType.small.copy(color = Fo.Muted))
            HonoreeRow(c, a.winner)
            if (a.finalists.size > 1) Text("Finalists: " + a.finalists.drop(1).joinToString(", ") { "${it.name} (${c.info(it.teamId).abbr})" }, style = FoType.small)
        }
    }
    var team by rememberSaveable { mutableIntStateOf(1) }
    SectionLabel("All-Pro")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..2).forEach { n -> MiniChip("${Honors.ordinal(n)} team", team == n, Modifier.weight(1f)) { team = n } }
    }
    PcCard(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        s.allPro.filter { it.team == team }.forEach { spot -> HonoreeRow(c, spot.who, lead = spot.slot, showLine = false) }
    }
    var div by rememberSaveable { mutableStateOf(c.userTeam.conference) }
    SectionLabel("Pro Bowl")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        s.conferences.forEach { ch -> MiniChip(ch.conference, ch.conference == div, Modifier) { div = ch.conference } }
    }
    val ch = s.conferences.firstOrNull { it.conference == div } ?: s.conferences.firstOrNull()
    if (ch != null) {
        PcCard(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            ch.offensivePlayer?.let { Text("Offensive Player of the Year", style = FoType.label); HonoreeRow(c, it) }
            ch.defensivePlayer?.let { Text("Defensive Player of the Year", style = FoType.label); HonoreeRow(c, it) }
            ch.rookie?.let { Text("Rookie of the Year", style = FoType.label); HonoreeRow(c, it) }
            ch.coach?.let { Text("Coach of the Year", style = FoType.label); HonoreeRow(c, it) }
            if (ch.team.isNotEmpty()) {
                Text("First team", style = FoType.label, modifier = Modifier.padding(top = 8.dp))
                ch.team.forEach { spot -> HonoreeRow(c, spot.who, lead = spot.slot, showLine = false) }
            }
        }
    }
}

// ---------- league stats ----------

/** The whole league (null) or one division, as a row of chips: your division first. */
@Composable
private fun DivisionChips(c: Career, selected: String?, onPick: (String?) -> Unit) {
    val divs = remember(c, c.season) { LeagueStats.divisions(c) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MiniChip("All NFL", selected == null, Modifier) { onPick(null) }
        divs.forEach { div -> MiniChip(div, div == selected, Modifier) { onPick(div) } }
    }
}

@Composable
private fun LeadersTab(vm: AppViewModel, c: Career) {
    var div by rememberSaveable { mutableStateOf<String?>(null) }
    var teamsView by rememberSaveable { mutableStateOf(false) }
    DivisionChips(c, div) { div = it }
    Gap(8.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MiniChip("Player leaders", !teamsView, Modifier.weight(1f)) { teamsView = false }
        MiniChip("Team stats", teamsView, Modifier.weight(1f)) { teamsView = true }
    }
    Gap(4.dp)
    if (teamsView) TeamStatsView(vm, c, div) else PlayerLeadersView(vm, c, div)
}

@Composable
private fun PlayerLeadersView(vm: AppViewModel, c: Career, div: String?) {
    var stat by rememberSaveable { mutableStateOf(Stat.PASS_YDS) }
    // Building every team's stats takes a moment the first time, so it runs off the main thread.
    val data by produceState<Pair<List<Honoree>, List<StatRow>>?>(null, vm.version, stat, div) {
        value = withContext(Dispatchers.Default) {
            (if (div == null) Honors.mvpWatch(c, 5) else emptyList()) to LeagueStats.playerLeaders(c, stat, div, 25)
        }
    }
    if (div == null) {
        SectionLabel("${Award.MVP.short} watch")
        PcCard(Modifier.fillMaxWidth()) {
            val watch = data?.first
            when {
                watch == null -> Text("Adding up every box score in the league…", style = FoType.small)
                watch.isEmpty() -> Text("The race starts with week 1.", style = FoType.small)
                else -> watch.forEachIndexed { i, h -> HonoreeRow(c, h, lead = "${i + 1}.") }
            }
        }
    }
    SectionLabel("${c.season} ${div ?: "NFL"} leaders")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Stat.RECORDS.forEach { s -> MiniChip(s.short, s == stat, Modifier) { stat = s } }
    }
    PcCard(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row {
            Text(stat.label, style = FoType.label, modifier = Modifier.weight(1f))
            Text("G", style = FoType.label, modifier = Modifier.width(32.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            Text("Total", style = FoType.label, modifier = Modifier.width(64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        if (data == null) Text("Adding up every box score…", style = FoType.small)
        data?.second?.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}.", style = FoType.label, modifier = Modifier.width(32.dp))
                TeamBadge(c.info(r.teamId), size = 24.dp); HGap(8.dp)
                Column(Modifier.weight(1f)) {
                    Text(r.name, style = FoType.body.copy(color = if (r.teamId == c.userTeamId) Fo.Gold else Fo.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${r.pos.label} · ${r.year.label} · ${c.info(r.teamId).abbr}", style = FoType.small.copy(color = Fo.Muted), maxLines = 1)
                }
                Text("${r.games}", style = FoType.small, modifier = Modifier.width(32.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                Text("%,d".format(r[stat]), style = FoType.bodyStrong, modifier = Modifier.width(64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
        if (data?.second?.isEmpty() == true) Text("No games played yet this season.", style = FoType.small)
    }
}

@Composable
private fun TeamStatsView(vm: AppViewModel, c: Career, div: String?) {
    var col by rememberSaveable { mutableStateOf(TeamColumn.WIN_PCT) }
    val lines by produceState<List<TeamStatLine>?>(null, vm.version, col, div) {
        value = withContext(Dispatchers.Default) { LeagueStats.teams(c, col, div) }
    }
    SectionLabel("${c.season} ${div ?: "NFL"} team stats")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TeamColumn.entries.forEach { t -> MiniChip(t.short, t == col, Modifier) { col = t } }
    }
    PcCard(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row {
            Text(col.label, style = FoType.label, modifier = Modifier.weight(1f))
            if (col != TeamColumn.WIN_PCT) Text("W-L", style = FoType.label, modifier = Modifier.width(48.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            Text(col.short, style = FoType.label, modifier = Modifier.width(72.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        val list = lines
        if (list == null) Text("Adding up every box score…", style = FoType.small)
        list?.forEachIndexed { i, t ->
            val info = c.info(t.teamId)
            val mine = t.teamId == c.userTeamId
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}.", style = FoType.label, modifier = Modifier.width(32.dp))
                TeamBadge(info, size = 24.dp); HGap(8.dp)
                Column(Modifier.weight(1f)) {
                    Text(info.club, style = FoType.body.copy(color = if (mine) Fo.Gold else Fo.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (div == null) Text(t.division, style = FoType.small.copy(color = Fo.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (col != TeamColumn.WIN_PCT) Text(t.ts.record, style = FoType.small, modifier = Modifier.width(48.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                Text(if (t.games == 0) "–" else t.shown(col), style = FoType.bodyStrong, modifier = Modifier.width(72.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
        }
    }
    Gap(6.dp)
    Text("Your games use their real box scores; every other game's numbers are built from its final score and the two rosters.", style = FoType.small.copy(color = Fo.Muted))
}

// ---------- records ----------

private enum class BookLevel(val label: String) { LEAGUE("League"), CONFERENCE("Conference"), CLUB("Club") }

@Composable
private fun RecordsTab(c: Career) {
    var level by rememberSaveable { mutableStateOf(BookLevel.CLUB) }
    var club by rememberSaveable { mutableStateOf(c.userTeamId) }
    val confBooks = remember(c, c.season) { Honors.conferenceBooks(c) }
    var div by rememberSaveable { mutableStateOf(confBooks.firstOrNull() ?: "") }
    var scope by rememberSaveable { mutableStateOf(RecordScope.SEASON) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BookLevel.entries.forEach { l -> MiniChip(l.label, l == level, Modifier.weight(1f)) { level = l } }
    }
    Gap(6.dp)
    when (level) {
        BookLevel.CLUB -> ClubPicker(c, club, allowLeague = false) { club = it }
        BookLevel.CONFERENCE -> if (confBooks.isNotEmpty()) {
            if (div !in confBooks) div = confBooks.first()
            val i = confBooks.indexOf(div)
            Stepper(div,
                onPrev = { div = confBooks[(i - 1 + confBooks.size) % confBooks.size] },
                onNext = { div = confBooks[(i + 1) % confBooks.size] })
        }
        BookLevel.LEAGUE -> Text("The whole NFL", style = FoType.title)
    }
    val book = when (level) {
        BookLevel.LEAGUE -> RecordMark.NFL
        BookLevel.CONFERENCE -> RecordMark.conference(div)
        BookLevel.CLUB -> club
    }
    Gap(8.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        RecordScope.entries.forEach { s -> MiniChip(s.label, s == scope, Modifier.weight(1f)) { scope = s } }
    }
    Gap(8.dp)
    val lines = Honors.book(c, book, scope)
    if (lines.isEmpty()) {
        PcCard(Modifier.fillMaxWidth()) { Text("No records here yet. They fill in as seasons are played.", style = FoType.small) }
    }
    lines.forEach { l ->
        PcCard(Modifier.fillMaxWidth().padding(vertical = 3.dp), highlight = l.inCareer && l.team == c.userTeam.club) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(l.label, style = FoType.label)
                    Text(l.holder, style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(l.team, l.years, l.detail).filter { it.isNotBlank() }.joinToString(" · "), style = FoType.small, maxLines = 2)
                    Text(if (l.real) "Real record" else "Set in your career", style = FoType.small.copy(color = if (l.real) Fo.Muted else Fo.Gold))
                }
                Text("%,d".format(l.value), style = FoType.score)
            }
        }
    }
    Gap(8.dp)
    val since = Honors.state(c).seasons.minOfOrNull { it.season } ?: c.season
    Text(
        when (level) {
            BookLevel.LEAGUE -> "Official NFL records stand until someone in your career beats them."
            BookLevel.CONFERENCE -> "Conference books start with your career in $since. Any real NFL record held by a player from a member club is shown."
            BookLevel.CLUB -> "Club books start with your career in $since and include any real NFL record held by a player from this club."
        },
        style = FoType.small.copy(color = Fo.Muted),
    )
}

// ---------- Ring of Honor ----------

@Composable
private fun RingTab(c: Career) {
    var club by rememberSaveable { mutableStateOf(c.userTeamId) }
    ClubPicker(c, club, allowLeague = false) { club = it }
    Gap(8.dp)
    val ring = Honors.ringFor(c, club)
    if (ring.isEmpty()) {
        PcCard(Modifier.fillMaxWidth()) {
            Text("No one in the Ring of Honor yet", style = FoType.bodyStrong)
            Text("Clubs honor ${Award.MVP.short} winners, two-time first-team All-Pros, major award winners and career record holders when their careers end, and head coaches after a title or a long winning run.", style = FoType.small)
        }
    }
    ring.forEach { e ->
        PcCard(Modifier.fillMaxWidth().padding(vertical = 3.dp), highlight = e.pos == "HC") {
            Text(e.name, style = FoType.title)
            Text("${e.pos} · ${e.years}", style = FoType.small)
            Text(e.reason, style = FoType.small.copy(color = Fo.Gold))
            Text(if (e.inducted == 0) "Real history" else "Inducted ${e.inducted}", style = FoType.small.copy(color = Fo.Muted))
        }
    }
}

// ---------- Hall of Fame ----------

@Composable
private fun HallTab(c: Career) {
    val st = Honors.state(c)
    val r = Honors.coachResume(c)
    SectionLabel("Your Hall of Fame résumé")
    PcCard(Modifier.fillMaxWidth(), highlight = r.meets) {
        Text("There is no set bar, but coaches who get in nearly all have 150 wins, or 100 wins and a Super Bowl.", style = FoType.small)
        Gap(6.dp)
        KeyValue("Seasons as head coach", "${r.seasons}")
        KeyValue("Wins as head coach", "${r.wins}")
        KeyValue("Winning percentage", if (r.games == 0) "-" else ".%03d".format((r.pct * 1000).toInt()).replace(".1000", "1.000"))
        KeyValue("Super Bowls", "${r.titles}")
        Text(if (r.meets) "You have a Hall of Fame case." else "Keep building your case.", style = FoType.bodyStrong.copy(color = if (r.meets) Fo.Gold else Fo.Text2))
    }
    SectionLabel("Pro Football Hall of Fame")
    if (st.hall.isEmpty()) {
        PcCard(Modifier.fillMaxWidth()) {
            Text("No classes yet", style = FoType.bodyStrong)
            Text("Like the real Hall, players wait ${st.hallWait} seasons after they retire. Only first-team All-Pros have a real case, and up to six players make each class.", style = FoType.small)
        }
    }
    st.hall.groupBy { it.classOf }.toSortedMap(compareByDescending { it }).forEach { (year, entries) ->
        Text("Class of $year", style = FoType.label, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        entries.forEach { e ->
            PcCard(Modifier.fillMaxWidth().padding(vertical = 3.dp), highlight = e.teamId == c.userTeamId) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamBadge(c.info(e.teamId), size = 32.dp); HGap(10.dp)
                    Column {
                        Text(e.name, style = FoType.title)
                        Text("${e.pos} · ${c.info(e.teamId).club} · ${e.years}", style = FoType.small)
                        Text(e.resume, style = FoType.small.copy(color = Fo.Gold))
                    }
                }
            }
        }
    }
}
