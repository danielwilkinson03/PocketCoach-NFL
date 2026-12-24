package com.pocketcoach.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketcoach.app.AppViewModel
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.Draft
import com.pocketcoach.engine.season.DraftCall
import com.pocketcoach.engine.season.DraftCalls
import com.pocketcoach.engine.season.FrontOffice
import com.pocketcoach.engine.season.MockDrafts
import com.pocketcoach.engine.season.OffseasonStep
import com.pocketcoach.engine.season.PreDraft

/** The four pages of the road to the draft. */
enum class RoadView(val label: String) { PRO_DAYS("Pro days"), VISITS("Visits"), RUMORS("Rumors"), MOCKS("Mock drafts") }

/** The way in, shown from the combine until the draft is over. */
@Composable
internal fun DraftRoadButton(c: Career, act: HubActions, back: Screen, modifier: Modifier = Modifier) {
    if (!PreDraft.started(c) || c.offseasonStep.ordinal > OffseasonStep.DRAFT.ordinal) return
    SmallButton("Road to the draft", modifier) { act.go(Screen.DraftRoad(if (PreDraft.isOpen(c)) RoadView.PRO_DAYS else RoadView.MOCKS, back)) }
}

@Composable
fun DraftRoadScreen(vm: AppViewModel, view: RoadView, back: Screen) {
    val c = vm.career ?: return
    val v = vm.version
    DraftRoadPage(c, vm.hubActions(), v, view, back)
}

@Composable
internal fun DraftRoadPage(c: Career, act: HubActions, version: Int, view: RoadView, back: Screen) {
    val road = PreDraft.state(c)
    val here = Screen.DraftRoad(view, back)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Road to the draft", onBack = { act.go(back) }, subtitle = when {
            PreDraft.isOpen(c) -> "${plural(road.flights, "trip")} and ${plural(road.visits, "visit")} left"
            c.draft.done -> "The ${c.season + 1} draft is over"
            else -> "Travel season is over"
        })
        SubTabs(RoadView.entries.map { it to it.label }, view) { act.go(Screen.DraftRoad(it, back)) }
        when (view) {
            RoadView.PRO_DAYS -> ProDaysView(c, act, version, here)
            RoadView.VISITS -> VisitsView(c, act, version, here)
            RoadView.RUMORS -> RumorsView(c, act, version, here)
            RoadView.MOCKS -> MocksView(c, act, version, here)
        }
    }
}

private fun short(p: Player) = "${p.spotLabel} ${p.name} (No. ${p.id + 1})"

private fun showingText(n: Int) = when (n) { 1 -> "Better than his ranking"; -1 -> "Worse than his ranking"; else -> "About as ranked" }

@Composable
private fun ProDaysView(c: Career, act: HubActions, version: Int, here: Screen) {
    val open = PreDraft.isOpen(c)
    val road = c.road
    var msg by remember { mutableStateOf<String?>(null) }
    // Where you've been first, then the colleges with the most to see.
    val days = remember(version) { PreDraft.proDays(c).let { all -> all.filter { it.attended } + all.filter { !it.attended }.take(40) } }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("A trip to a pro day gives you a closer look at every prospect from that college. A private workout, on a prospect's own page, uses a trip to learn everything about one man.", style = FoType.small)
                if (!open) Text("Pro days are over for this year.", style = FoType.bodyStrong)
                msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
            }
            Hairline()
        }
        items(days, key = { it.college }) { d ->
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = if (d.attended) Alignment.Top else Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${d.college} · ${plural(d.prospects.size, "prospect")}", style = FoType.bodyStrong)
                    if (d.attended) d.prospects.take(4).forEach { p ->
                        Row(Modifier.fillMaxWidth().clickable { act.go(Screen.Prospect(p.id, here)) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${short(p)}: ${showingText(PreDraft.showing(c, p.id) ?: 0).lowercase()}", style = FoType.small, modifier = Modifier.weight(1f))
                            Text("›", style = FoType.body.copy(color = Fo.Muted))
                        }
                    }
                    else Text(d.prospects.take(3).joinToString { short(it) }, style = FoType.small, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                HGap(8.dp)
                if (d.attended) Text("You went", style = FoType.small.copy(color = Fo.Good))
                else if (open) SmallButton("Go", enabled = road.flights > 0) { act.update { msg = PreDraft.attend(it, d.college) ?: "You flew to ${d.college}. Your scouts know ${if (d.prospects.size == 1) "its prospect" else "all ${d.prospects.size} prospects"} better now." } }
            }
            Hairline(Fo.LineSoft)
        }
        item { Gap(24.dp) }
    }
}

@Composable
private fun VisitsView(c: Career, act: HubActions, version: Int, here: Screen) {
    val open = PreDraft.isOpen(c)
    val road = c.road
    var pos by rememberSaveable { mutableStateOf<Position?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    val list = remember(version, pos) {
        val all = Draft.prospects(c).filter { FrontOffice.ownsPosition(c.role, it.position) && (pos == null || it.position == pos) }
        val board = c.draft.board.mapNotNull { id -> all.firstOrNull { it.id == id && it.id !in road.visited } }
        if (open) board + all.filter { it.id !in c.draft.board && it.id !in road.visited }.take(120) + all.filter { it.id in road.visited } else all.filter { it.id in road.visited }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Bring a prospect in to learn more about him, his personality and which clubs keep calling him. If you draft him, he arrives happy. Word can get out that you like him.", style = FoType.small)
                if (!open) Text(if (list.isEmpty()) "Nobody visited this year." else "${plural(road.visited.size, "prospect")} came in this year.", style = FoType.bodyStrong)
                msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
            }
            PositionChips(pos) { pos = it }
            Gap(6.dp)
            Hairline()
        }
        items(list, key = { it.id }) { p ->
            val r = Draft.report(c, p.id)
            val came = p.id in road.visited
            Row(Modifier.fillMaxWidth().clickable { act.go(Screen.Prospect(p.id, here)) }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${p.id + 1}", style = FoType.body.copy(color = Fo.Muted), modifier = Modifier.weight(0.5f))
                Column(Modifier.weight(3f)) {
                    Text("${p.spotLabel} ${p.name}", style = FoType.bodyStrong.copy(color = if (p.id in c.draft.board) Fo.Gold else Fo.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${p.college} · ${r.now} now, could be ${r.ceiling}", style = FoType.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                HGap(8.dp)
                if (came) Text("Visited", style = FoType.small.copy(color = Fo.Good))
                else SmallButton("Invite", enabled = road.visits > 0) { act.update { msg = inviteResult(it, p) } }
            }
            Hairline(Fo.LineSoft)
        }
        item { Gap(24.dp) }
    }
}

/** Host him and say what you learned in a line or two. */
private fun inviteResult(c: Career, p: Player): String {
    val before = p.id in c.road.leaked
    PreDraft.visit(c, p.id)?.let { return it }
    val said = PreDraft.rumorsAbout(c, p.id).filter { it.source.sure }.map { c.info(it.teamId).club }
    return "${p.name} came in" + (if (said.isEmpty()) ". Nobody else is pushing hard for him." else " and says ${said.joinToString(" and ")} ${if (said.size == 1) "keeps" else "keep"} calling him.") +
        if (!before && p.id in c.road.leaked) " Word got out that you like him." else ""
}

@Composable
private fun RumorsView(c: Career, act: HubActions, version: Int, here: Screen) {
    val list = remember(version) { c.road.rumors.toList() }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp)) { Text("League talk is right about three times in four; the rest is planted to fool you. What you see and hear in person is always true. New talk comes in as the draft gets closer.", style = FoType.small) }
            Hairline()
        }
        if (list.isEmpty()) item { Text("Nothing heard yet.", style = FoType.body, modifier = Modifier.padding(16.dp)) }
        items(list) { r ->
            val gone = c.draft.selections.firstOrNull { it.prospect == r.prospect }
            Row(Modifier.fillMaxWidth().clickable { act.go(Screen.Prospect(r.prospect, here)) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TeamBadge(c.info(r.teamId), 28.dp)
                HGap(10.dp)
                Column(Modifier.weight(1f)) {
                    Text(PreDraft.line(c, r), style = FoType.bodyStrong)
                    Text(r.source.label + " · media No. ${r.prospect + 1}" + (gone?.let { " · went to ${c.info(it.teamId).club}" } ?: ""), style = FoType.small.copy(color = if (r.source.sure) Fo.Good else Fo.Text2))
                }
            }
            Hairline(Fo.LineSoft)
        }
        item { Gap(24.dp) }
    }
}

@Composable
private fun MocksView(c: Career, act: HubActions, version: Int, here: Screen) {
    val mocks = c.road.mocks
    var pick by rememberSaveable { mutableStateOf<Int?>(null) }
    val m = mocks.getOrNull(pick ?: mocks.lastIndex)
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("How the media think round 1 will go. A prospect's own page shows the odds that he lasts until your next pick.", style = FoType.small)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    mocks.forEachIndexed { i, d -> MiniChip(d.label, d === m, Modifier) { pick = i } }
                }
                if (m != null && c.draft.done) {
                    val (club, round) = remember(version, m) { MockDrafts.score(c, m) }
                    Text("$round of its ${m.picks.size} players went in round 1, and $club went to the club it said.", style = FoType.bodyStrong)
                }
                if (m == null) Text("No mock drafts this year.", style = FoType.body)
            }
            if (m != null) TableHeader("Pick" to 0.5f, "Club and player" to 3.4f, "Why" to 1.5f, end = setOf(2))
        }
        if (m != null) itemsIndexed(m.picks) { i, x ->
            val p = Draft.prospect(c, x.prospect) ?: return@itemsIndexed
            val you = x.teamId == c.userTeamId
            Row(Modifier.fillMaxWidth().clickable { act.go(Screen.Prospect(p.id, here)) }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", style = FoType.body.copy(color = Fo.Muted), modifier = Modifier.weight(0.5f))
                Row(Modifier.weight(3.4f), verticalAlignment = Alignment.CenterVertically) {
                    TeamBadge(c.info(x.teamId), 26.dp)
                    HGap(8.dp)
                    Column {
                        Text("${p.spotLabel} ${p.name}", style = FoType.bodyStrong.copy(color = if (you) Fo.Gold else Fo.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${c.info(x.teamId).club} · ${p.college}", style = FoType.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(x.reason.label.replaceFirstChar { it.uppercase() }, style = FoType.small, modifier = Modifier.weight(1.5f), textAlign = TextAlign.End, maxLines = 2)
            }
            Hairline(Fo.LineSoft)
        }
        item { Gap(24.dp) }
    }
}

/** On a prospect's page after the combine: how he looked, who likes him and whether he'll last. */
@Composable
internal fun ProspectRoadPanel(c: Career, p: Player) {
    if (!PreDraft.started(c) || c.draft.done) return
    val rumors = PreDraft.rumorsAbout(c, p.id)
    val showing = PreDraft.showing(c, p.id)
    val next = MockDrafts.yourNext(c)
    val odds = remember(p.id, c.draft.selections.size, next?.key, c.road.rumors.size) { next?.let { MockDrafts.odds(c, it)[p.id] ?: 100 } }
    val mock = c.road.mocks.lastOrNull()?.picks?.withIndex()?.firstOrNull { it.value.prospect == p.id }
    Panel("Road to the draft") {
        if (next != null && odds != null) {
            KeyValueRow("Odds he lasts to your No. ${Draft.slotOf(c, next)}", if (odds >= 100) "Almost sure" else "$odds%", if (odds >= 60) Fo.Good else if (odds <= 25) Fo.Bad else Fo.Text)
            Hairline(Fo.LineSoft)
        }
        KeyValueRow("Latest mock draft", mock?.let { "No. ${it.index + 1}, ${c.info(it.value.teamId).club}" } ?: "Not in round 1")
        if (showing != null) {
            Hairline(Fo.LineSoft)
            KeyValueRow("In person", showingText(showing), if (showing > 0) Fo.Good else if (showing < 0) Fo.Bad else Fo.Text)
        }
        if (p.id in c.road.leaked) { Hairline(Fo.LineSoft); KeyValueRow("Word is out", "Clubs know you like him", Fo.Gold) }
        rumors.take(4).forEach { r -> PanelRow(PreDraft.line(c, r), r.source.label, leading = { TeamBadge(c.info(r.teamId), 24.dp) }) }
    }
}

/** Invite him in, or fly out for a private workout. */
@Composable
internal fun ProspectRoadButtons(c: Career, p: Player, act: HubActions, say: (String) -> Unit) {
    if (!PreDraft.isOpen(c) || !FrontOffice.ownsPosition(c.role, p.position)) return
    val road = PreDraft.state(c)
    val came = p.id in road.visited
    val worked = p.id in road.workouts
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallButton(if (came) "Visited" else "Invite him in (${road.visits} left)", Modifier.weight(1f), enabled = !came && road.visits > 0) { act.update { say(inviteResult(it, p)) } }
        SmallButton(if (worked) "Worked out" else "Private workout (${plural(road.flights, "trip")})", Modifier.weight(1f), enabled = !worked && road.flights > 0) {
            act.update { say(PreDraft.workout(it, p.id) ?: ("You worked out ${p.name} and know exactly what he is." + if (p.id in it.road.leaked) " Word got out that you like him." else "")) }
        }
    }
}

/** Draft night: clubs on the phone for the pick you're about to make. */
@Composable
internal fun DraftCallsPanel(c: Career, act: HubActions, version: Int, say: (String) -> Unit) {
    val calls = DraftCalls.waiting(c)
    if (calls.isEmpty()) return
    Panel("Phone's ringing", trailing = if (calls.size == 1) "1 club" else "${calls.size} clubs", highlight = true) {
        calls.forEachIndexed { i, call -> if (i > 0) Hairline(); CallCard(c, call, act, version, say) }
    }
}

@Composable
private fun CallCard(c: Career, call: DraftCall, act: HubActions, version: Int, say: (String) -> Unit) {
    val club = c.info(call.teamId)
    val to = DraftCalls.dropsTo(c, call) ?: return
    val wants = c.draft.prospects[call.target].position.label
    // Your favorite still on the board: the top of your own list, or the media's top man.
    val star = remember(version) { Draft.available(c).let { open -> c.draft.board.firstNotNullOfOrNull { id -> open.firstOrNull { it.id == id } } ?: open.firstOrNull() } }
    val odds = remember(version, call) { star?.let { MockDrafts.odds(c, to, clockOwner = call.teamId)[it.id] ?: 100 } }
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TeamBadge(club, 30.dp)
            HGap(10.dp)
            Column(Modifier.weight(1f)) {
                Text("${club.club} wants to move up to No. ${Draft.currentPick(c)}", style = FoType.bodyStrong)
                Text("Your staff think they want help at $wants", style = FoType.small)
            }
        }
        Text("You get", style = FoType.label)
        call.gets.forEach { Text(DraftCalls.label(c, it), style = FoType.bodyStrong) }
        Text(DraftCalls.verdict(c, call) + ". You'd drop to No. ${Draft.slotOf(c, to)}.", style = FoType.small.copy(color = Fo.Good))
        if (star != null && odds != null) Text("${star.name} still there at No. ${Draft.slotOf(c, to)}: ${if (odds >= 100) "almost sure" else "$odds%"}", style = FoType.small)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton("Take it", Modifier.weight(1f), selected = true) { act.update { say(DraftCalls.accept(it, call)) } }
            SmallButton(if (call.pushed) "Final offer" else "Ask for more", Modifier.weight(1.2f), enabled = !call.pushed) { act.update { say(DraftCalls.askForMore(it, call)) } }
            SmallButton("Pass", Modifier.weight(0.8f)) { act.update { DraftCalls.decline(it, call); say("You told ${club.club} no.") } }
        }
    }
}
