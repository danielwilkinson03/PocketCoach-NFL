package com.pocketcoach.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.pocketcoach.engine.season.Expansion
import com.pocketcoach.engine.season.FrontOffice
import com.pocketcoach.engine.season.GrowthPace

/** Cards at the top of the re-signing step: the expansion draft, and an owner who wants to move. */
internal fun LazyListScope.leagueChangeCards(c: Career, act: HubActions) {
    val draft = Expansion.draftOpen(c)
    val talk = Expansion.talk(c) != null
    if (draft || talk) item {
        Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (talk) PcCard(Modifier.fillMaxWidth(), highlight = true, onClick = { act.go(Screen.LeagueMap) }) {
                Text("Your owner wants to move the club", style = FoType.bodyStrong)
                Text("Tap to see the cities and say where you stand. Without an answer before the season, the club stays.", style = FoType.small)
            }
            if (draft) PcCard(Modifier.fillMaxWidth(), highlight = true, onClick = { act.go(Screen.ExpansionDraft) }) {
                Text(if (Expansion.youPick(c)) "Expansion draft: pick your team" else "Expansion draft", style = FoType.bodyStrong)
                Text(when {
                    Expansion.youPick(c) -> "Take ${Expansion.ROUNDS} players from around the league. Your staff make any picks you skip."
                    Expansion.youProtect(c) -> "Choose who to protect. You can lose up to ${Expansion.MAX_LOST} players. Your staff have a list ready."
                    else -> "The new clubs can take up to ${Expansion.MAX_LOST} of your players. The head coach decides who's protected."
                }, style = FoType.small)
            }
        }
    }
}

/** Clubs that moved or joined, what's coming, your owner's question, and how often the map changes. */
@Composable
fun LeagueMapScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    LeagueMapContent(c, onBack = { vm.go(rulebookBack(c)) }, update = { vm.update(it) }, toDraft = { vm.go(Screen.ExpansionDraft) })
}

@Composable
fun LeagueMapContent(c: Career, onBack: () -> Unit, update: ((Career) -> Unit) -> Unit, toDraft: () -> Unit) {
    val g = c.growth
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("League map", onBack = onBack, subtitle = "${c.teams.size} clubs")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)) {
            if (Expansion.talk(c) != null) MoveTalkCard(c, update)
            if (Expansion.draftOpen(c)) {
                SectionLabel("This offseason")
                PcCard(Modifier.fillMaxWidth(), highlight = true, onClick = toDraft) {
                    Text(Expansion.headline(c), style = FoType.bodyStrong)
                    Text("Tap to open the expansion draft.", style = FoType.small)
                }
            }
            g.plan?.let { plan ->
                SectionLabel("Joining in ${plan.firstSeason}")
                PcCard(Modifier.fillMaxWidth()) {
                    plan.clubs.forEach { ClubLine(it.info, "${it.info.division} · ${it.info.stadium}") }
                    Gap(4.dp)
                    Text("In the ${plan.firstSeason} offseason they stock their rosters in an expansion draft. Every club can lose up to ${Expansion.MAX_LOST} players.", style = FoType.small)
                }
            }
            if (g.clubs.isNotEmpty()) {
                SectionLabel("New clubs")
                PcCard(Modifier.fillMaxWidth()) {
                    g.clubs.forEach { n -> ClubLine(c.info(n.teamId), "${c.info(n.teamId).division} · first season ${n.firstSeason}" + if (Expansion.isNew(c, n.teamId)) "" else " · ${c.ts(n.teamId)?.record} this season") }
                }
            }
            if (g.moves.isNotEmpty()) {
                SectionLabel("Clubs that moved")
                PcCard(Modifier.fillMaxWidth()) {
                    g.moves.asReversed().forEach { m -> ClubLine(c.info(m.teamId), "${m.season}: were the ${m.from}") }
                }
            }
            if (g.plan == null && g.clubs.isEmpty() && g.moves.isEmpty()) {
                SectionLabel("Changes")
                PcCard(Modifier.fillMaxWidth()) {
                    Text("Nobody has moved or joined yet.", style = FoType.bodyStrong)
                    Text("The owners meet every March, as the offseason begins.", style = FoType.small.copy(color = Fo.Muted))
                }
            }
            SectionLabel("How often it happens")
            PcCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GrowthPace.entries.forEach { p -> MiniChip(p.label, g.pace == p, Modifier.weight(1f)) { update { it.growth.pace = p } } }
                }
                Gap(6.dp)
                Text(if (g.pace == GrowthPace.SOON && g.clubs.isNotEmpty()) "Clubs move more often. New clubs join only once a career." else g.pace.blurb, style = FoType.small)
            }
        }
    }
}

@Composable
private fun ClubLine(info: com.pocketcoach.engine.model.TeamInfo, detail: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        TeamBadge(info, 34.dp); HGap(10.dp)
        Column(Modifier.weight(1f)) {
            Text(info.fullName, style = FoType.bodyStrong)
            Text(detail, style = FoType.small.copy(color = Fo.Text2))
        }
    }
}

/** The owner's question: pick a city and a name, or fight to stay. */
@Composable
private fun MoveTalkCard(c: Career, update: ((Career) -> Unit) -> Unit) {
    val talk = Expansion.talk(c) ?: return
    var city by rememberSaveable { mutableStateOf("") }
    // -1 = keep the name and colors.
    var look by rememberSaveable { mutableIntStateOf(-1) }
    var sure by remember { mutableStateOf(false) }
    val market = Expansion.market(city)
    if (sure && market != null) AlertDialog(
        onDismissRequest = { sure = false },
        title = { Text("Move to ${market.city}?", style = FoType.title) },
        text = { Text("You'll be the ${market.club} ${market.looks.getOrNull(look)?.nickname ?: c.userTeam.nickname} from now on. This can't be undone.", style = FoType.body) },
        confirmButton = { TextButton(onClick = { sure = false; update { Expansion.answerMove(it, city, look.takeIf { l -> l >= 0 }) } }) { Text("MOVE THE CLUB", style = FoType.label.copy(color = Fo.Accent)) } },
        dismissButton = { TextButton(onClick = { sure = false }) { Text("CANCEL", style = FoType.label) } },
        containerColor = Fo.Card,
    )
    SectionLabel("Your owner wants to move")
    PcCard(Modifier.fillMaxWidth(), highlight = true) {
        Text("\"This town isn't filling the stadium. I have three cities on the phone, and I want my head coach with me.\"", style = FoType.body)
        Gap(8.dp)
        talk.options.mapNotNull { Expansion.market(it) }.forEach { m ->
            Choice(city == m.id, onClick = { city = m.id; look = -1 }) {
                Text("${m.city}, ${m.state}", style = FoType.bodyStrong)
                Text("${m.stadium.name}, ${"%,d".format(m.stadium.capacity)} seats, ${if (m.stadium.indoor) "indoors" else "outdoors"}", style = FoType.small.copy(color = Fo.Text2))
            }
        }
        if (market != null) {
            Gap(4.dp)
            Text("Name and colors", style = FoType.small)
            Choice(look == -1, onClick = { look = -1 }) { Text("${market.club} ${c.userTeam.nickname}", style = FoType.bodyStrong) }
            market.looks.forEachIndexed { i, l ->
                Choice(look == i, onClick = { look = i }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${market.club} ${l.nickname}", style = FoType.bodyStrong, modifier = Modifier.weight(1f))
                        listOf(l.primaryColor, l.secondaryColor).forEach { Box(Modifier.padding(start = 4.dp).size(18.dp).background(teamColor(it), PanelShape).border(1.dp, Fo.Line, PanelShape)) }
                    }
                }
            }
        }
        Gap(8.dp)
        Text("Moving: a new top-level stadium, ${FrontOffice.money(Expansion.MOVE_FUND_K)} for your facilities, team chemistry down 5 and fans starting from scratch.", style = FoType.small)
        Text("Staying: happier fans, but the general manager trusts you less.", style = FoType.small)
        Gap(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton("Fight to stay", Modifier.weight(1f)) { update { Expansion.answerMove(it, null, null) } }
            SmallButton(if (market == null) "Pick a city" else "Move to ${market.city}", Modifier.weight(1f), selected = market != null, enabled = market != null) { sure = true }
        }
    }
}

@Composable
private fun Choice(selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 3.dp).background(if (selected) Fo.CardHi else Fo.Card, PanelShape)
            .border(1.dp, if (selected) LocalAccent.current else Fo.Line, PanelShape).clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) { content() }
}

/** The expansion draft: protect your players, or pick a whole team if you coach a new club. Afterwards, who went where. */
@Composable
fun ExpansionDraftScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    ExpansionDraftContent(c, vm.version, onBack = { vm.go(Screen.Offseason) }, update = { vm.update(it) })
}

@Composable
fun ExpansionDraftContent(c: Career, version: Int, onBack: () -> Unit, update: ((Career) -> Unit) -> Unit) {
    val open = Expansion.draftOpen(c)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Expansion draft", onBack = onBack, subtitle = Expansion.newClubs(c).joinToString(" and ") { c.info(it).club })
        when {
            !open -> Results(c)
            Expansion.youPick(c) -> PickView(c, version, update)
            else -> ProtectView(c, version, update)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.ProtectView(c: Career, version: Int, update: ((Career) -> Unit) -> Unit) {
    var msg by remember { mutableStateOf<String?>(null) }
    val mine = Expansion.youProtect(c)
    val safe = remember(version) { Expansion.yourList(c) }
    val limit = remember(version) { Expansion.protectLimit(c, c.userTeamId) }
    val players = remember(version) { c.roster.filter { Expansion.eligible(c, it) }.sortedByDescending { it.overall } }
    LazyColumn(Modifier.weight(1f)) {
        item {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FigureStrip(
                    Triple("Protected", "${safe.size} of $limit", if (safe.size > limit) Fo.Bad else LocalAccent.current),
                    Triple("Left open", "${players.size - safe.size}", Fo.Text),
                    Triple("Can lose", "${Expansion.MAX_LOST}", Fo.Text),
                )
                Text((if (mine) "Tap a player to protect him or leave him open." else "This is the head coach's list.") +
                    " A player who's picked takes his contract with him. Expiring deals and players coming off their first season can't be picked, so they aren't listed.", style = FoType.small)
            }
        }
        items(players, key = { it.id }) { p ->
            val on = p.id in safe
            PlayerLine(p, p.spotLabel, FrontOffice.money(p.salaryK) + " through ${p.contractEnd}", if (on) "Protected" else "Open", if (on) Fo.Good else Fo.Gold,
                onClick = if (mine) ({ update { msg = Expansion.toggleSafe(it, p.id) } }) else null)
        }
    }
    Column(Modifier.padding(14.dp)) {
        msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)); Gap(6.dp) }
        if (mine && safe.size < limit) { Text("${limit - safe.size} places left. Your staff fill any you leave empty.", style = FoType.small); Gap(6.dp) }
        BigButton("Hold the expansion draft", Modifier.fillMaxWidth(), gold = true) { update { Expansion.finishDraft(it) } }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.PickView(c: Career, version: Int, update: ((Career) -> Unit) -> Unit) {
    var msg by remember { mutableStateOf<String?>(null) }
    var pos by rememberSaveable { mutableStateOf<Position?>(null) }
    val yours = Expansion.yourTurn(c)
    val picks = c.growth.picks.count { it.teamId == c.userTeamId }
    val pool = remember(version) { Expansion.exposed(c).sortedByDescending { it.second.overall } }
    LazyColumn(Modifier.weight(1f)) {
        item {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FigureStrip(
                    Triple("Your picks", "$picks of ${Expansion.ROUNDS}", LocalAccent.current),
                    Triple("Cap room", FrontOffice.money(FrontOffice.spaceK(c, c.userTeamId)), Fo.Text),
                    Triple("Players", "${c.roster.size}", Fo.Text),
                )
                c.growth.picks.takeLast(3).asReversed().forEach { Text("${it.overall}. ${c.info(it.teamId).club}: ${it.pos.label} ${it.name} (${it.rating}) from ${c.info(it.from).club}", style = FoType.small) }
                if (c.growth.picks.isEmpty()) Text("Each pick comes with his contract and replaces one of the players you signed off the street. Leave cap room for free agency, which comes next.", style = FoType.small)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniChip("All", pos == null, Modifier) { pos = null }
                    Position.entries.forEach { p -> MiniChip(p.label, pos == p, Modifier) { pos = p } }
                }
            }
        }
        val list = pool.filter { pos == null || it.second.position == pos }.take(80)
        if (list.isEmpty()) item { Text("Nobody left open here.", style = FoType.body, modifier = Modifier.padding(14.dp)) }
        items(list, key = { "${it.first}-${it.second.id}" }) { (from, p) ->
            PlayerLine(p, "${p.spotLabel} · ${c.info(from).abbr}", FrontOffice.money(p.salaryK) + " through ${p.contractEnd}", if (yours) "Pick" else "", LocalAccent.current,
                onClick = if (yours) ({ update { msg = Expansion.pick(it, from, p.id) ?: "${p.position.label} ${p.name} is yours." } }) else null)
        }
    }
    Column(Modifier.padding(14.dp)) {
        msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)); Gap(6.dp) }
        if (yours) BigButton("Let the staff make this pick", Modifier.fillMaxWidth(), gold = true) { update { Expansion.autoPick(it) }; msg = null }
        else BigButton("Start the draft", Modifier.fillMaxWidth(), gold = true, sub = "${c.info(Expansion.onClock(c) ?: "").club} picks first") { update { Expansion.runToYou(it) } }
        Gap(8.dp)
        SmallButton("Staff finish the draft", Modifier.fillMaxWidth()) { update { Expansion.finishDraft(it) } }
    }
}

@Composable
private fun PlayerLine(p: Player, tag: String, deal: String, action: String, color: androidx.compose.ui.graphics.Color, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${p.overall}", style = FoType.data, modifier = Modifier.weight(0.5f))
        Column(Modifier.weight(3.2f)) {
            Text(p.name, style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$tag · age ${p.age} · $deal", style = FoType.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(action, style = FoType.bodyStrong.copy(color = color), textAlign = TextAlign.End, modifier = Modifier.weight(1.1f))
    }
    Hairline(Fo.LineSoft)
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Results(c: Career) {
    val picks = c.growth.picks
    LazyColumn(Modifier.weight(1f)) {
        item {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val lost = picks.filter { it.from == c.userTeamId }
                Text(when {
                    picks.isEmpty() -> "There is no expansion draft now."
                    picks.any { it.teamId == c.userTeamId } -> "You picked ${picks.count { it.teamId == c.userTeamId }} players."
                    lost.isEmpty() -> "You didn't lose anyone."
                    else -> "You lost " + lost.joinToString(" and ") { "${it.pos.label} ${it.name} to ${c.info(it.teamId).club}" } + "."
                }, style = FoType.bodyStrong)
            }
        }
        items(picks, key = { it.overall }) { p ->
            Row(Modifier.fillMaxWidth().background(if (p.teamId == c.userTeamId || p.from == c.userTeamId) Fo.CardHi else Fo.Navy).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${p.overall}", style = FoType.data.copy(color = Fo.Muted), modifier = Modifier.weight(0.5f))
                TeamBadge(c.info(p.teamId), 26.dp); HGap(10.dp)
                Column(Modifier.weight(3f)) {
                    Text("${p.pos.label} ${p.name}", style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("from ${c.info(p.from).club}", style = FoType.small)
                }
                Text("${p.rating}", style = FoType.data)
            }
            Hairline(Fo.LineSoft)
        }
    }
}
