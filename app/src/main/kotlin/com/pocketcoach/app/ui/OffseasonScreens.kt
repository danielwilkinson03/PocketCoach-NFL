package com.pocketcoach.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.unit.dp
import com.pocketcoach.app.AppViewModel
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.PositionGroup
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.season.Expansion
import com.pocketcoach.engine.season.Ask
import com.pocketcoach.engine.season.Coach
import com.pocketcoach.engine.season.Conditioning
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.Contracts
import com.pocketcoach.engine.season.Draft
import com.pocketcoach.engine.season.DraftSelection
import com.pocketcoach.engine.season.FrontOffice
import com.pocketcoach.engine.season.ReSign
import com.pocketcoach.engine.model.Player
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.pocketcoach.engine.season.Focus
import com.pocketcoach.engine.season.Interviews
import com.pocketcoach.engine.season.OfferStatus
import com.pocketcoach.engine.season.OffseasonStep
import com.pocketcoach.engine.season.PositionCoach
import com.pocketcoach.engine.season.PositionCoaches
import androidx.compose.foundation.horizontalScroll
import com.pocketcoach.engine.season.SeasonEngine
import com.pocketcoach.engine.season.Staff
import com.pocketcoach.engine.season.CampBattle
import com.pocketcoach.engine.season.CampGame
import com.pocketcoach.engine.sim.PlayMode
import com.pocketcoach.engine.season.SummerFocus
import com.pocketcoach.engine.season.SummerLoad
import com.pocketcoach.engine.data.RosterGen

/** After the review: stay or take a job (with its contract), negotiate, or sign your club's extension. Then the offseason calendar begins. */
@Composable
fun CarouselScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    var pick by rememberSaveable { mutableIntStateOf(-1) }
    var signExt by rememberSaveable { mutableStateOf(true) }
    val mustLeave = c.fired
    val deal = Contracts.state(c)
    val mine = Contracts.contract(c)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Coaching carousel", onBack = { vm.go(Screen.Review) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PcCard(Modifier.fillMaxWidth()) {
                Text("Your contract", style = FoType.small)
                Text(if (mustLeave) "Ended at ${c.userTeam.club}" else Contracts.line(mine), style = FoType.bodyStrong)
                if (!mustLeave && mine.yearsLeft > 0) Text("Buyout to leave: ${FrontOffice.money(Contracts.leaveBuyoutK(mine))}", style = FoType.small.copy(color = Fo.Muted))
                if (deal.lastPayoutK > 0) Text("${c.userTeam.club} pays you ${FrontOffice.money(deal.lastPayoutK)} in buyout money.", style = FoType.small.copy(color = Fo.Good))
            }
            if (c.offers.isEmpty()) PcCard(Modifier.fillMaxWidth()) {
                Text(if (c.farewellSeason > c.season) "No job offers: everyone knows ${c.farewellSeason} is your last season." else "No clubs called this year.", style = FoType.body)
            }
            if (!mustLeave) {
                PcCard(Modifier.fillMaxWidth(), highlight = pick == -1, onClick = { pick = -1 }) {
                    Text("Stay at ${c.userTeam.club}", style = FoType.bodyStrong)
                    Text("Keep building your club.", style = FoType.small)
                    val ext = deal.extension
                    if (ext != null) {
                        Gap(4.dp)
                        Text("Extension offered ${deal.extensionNote}:", style = FoType.small.copy(color = Fo.Gold))
                        Text(Contracts.termsLine(ext), style = FoType.bodyStrong)
                        if (mine.yearsLeft == 0) {
                            Text("Your deal has run out, so staying means signing it.", style = FoType.small.copy(color = Fo.Muted))
                        } else if (pick == -1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                MiniChip("Sign it", signExt, Modifier.weight(1f)) { signExt = true }
                                MiniChip("Keep my deal", !signExt, Modifier.weight(1f)) { signExt = false }
                            }
                        }
                    } else if (mine.yearsLeft == 0) {
                        Text("Your deal has run out. Staying means a one-year deal at the same pay.", style = FoType.small.copy(color = Fo.Muted))
                    }
                }
            } else {
                Text(
                    if (deal.notRenewed) "Your contract ran out and ${c.userTeam.club} chose not to renew it. Pick a new job to keep your career going."
                    else "You were fired. Pick a new job to keep your career going.",
                    style = FoType.bodyStrong.copy(color = Fo.Bad),
                )
                Text("Or walk away from coaching instead:", style = FoType.small)
                RetirementCard(vm, c)
            }
            c.offers.toList().forEachIndexed { i, o ->
                val t = c.info(o.teamId)
                val terms = Contracts.terms(c, o)
                PcCard(Modifier.fillMaxWidth(), highlight = pick == i, onClick = { pick = i; vm.haptics.tick() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TeamBadge(t)
                        HGap()
                        Column(Modifier.weight(1f)) {
                            Text("${o.role.longLabel}, ${t.club}", style = FoType.bodyStrong)
                            Text(o.pitch, style = FoType.small)
                            val offerAd = com.pocketcoach.engine.season.GeneralManagers.forClub(c, o.teamId, c.season)
                            Text("GM: ${offerAd.name} (${offerAd.style.label.lowercase()})", style = FoType.small.copy(color = Fo.Text2))
                            Text("${t.division} · team rating ${c.ts(o.teamId)?.rating ?: t.overall}", style = FoType.small.copy(color = Fo.Muted))
                        }
                    }
                    Gap(4.dp)
                    when (o.status) {
                        OfferStatus.INTERVIEW -> {
                            val style = Interviews.style(c, o)
                            Text("Interview first · ${Interviews.interviewer(o)}: ${style.label}", style = FoType.bodyStrong.copy(color = Fo.Gold))
                            Text(style.blurb, style = FoType.small)
                            Text("Your chances: ${Interviews.outlook(c, o)} · pays about ${FrontOffice.money(terms.salaryK)} a year", style = FoType.small.copy(color = Fo.Muted))
                            Gap(4.dp)
                            SmallButton("Go to the interview", Modifier.fillMaxWidth()) { vm.go(Screen.Interview(o.teamId)) }
                        }
                        OfferStatus.PASSED -> {
                            Text("Not hired", style = FoType.bodyStrong.copy(color = Fo.Bad))
                            o.interview?.let { Text(it.feedback, style = FoType.small) }
                        }
                        OfferStatus.OFFERED -> {
                            o.interview?.let { Text("Interview: ${Interviews.grade(it.score - Interviews.resume(c, o))} · ${it.feedback}", style = FoType.small.copy(color = Fo.Good)) }
                            Text(Contracts.termsLine(terms), style = FoType.bodyStrong.copy(color = Fo.Gold))
                            if (!mustLeave && mine.yearsLeft > 0) {
                                val buyout = FrontOffice.money(Contracts.leaveBuyoutK(mine))
                                Text(if (Contracts.newClubPaysBuyout(c, o)) "They'll pay your $buyout buyout." else "You'd pay your own $buyout buyout.", style = FoType.small)
                            }
                            if (o.talks.isNotEmpty()) {
                                Text(o.talks, style = FoType.small.copy(color = Fo.Text2))
                            } else if (pick == i) {
                                Gap(4.dp)
                                Text("Negotiate (one try). Leverage: ${leverageWord(Contracts.leverage(c, o))}", style = FoType.small)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    Ask.entries.forEach { ask ->
                                        SmallButton(ask.label, Modifier.weight(1f)) {
                                            vm.update { Contracts.negotiate(it, o, ask) }
                                            if (o !in c.offers) pick = -1
                                            vm.haptics.tick()
                                        }
                                    }
                                }
                                Text(Ask.entries.joinToString(" ") { it.blurb }, style = FoType.small.copy(color = Fo.Muted))
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.padding(14.dp)) {
            val picked = c.offers.getOrNull(pick)?.takeIf { it.status == OfferStatus.OFFERED }
            val canGo = !mustLeave || picked != null || Interviews.takeable(c).isEmpty()
            BigButton(if (picked != null) "Take the job" else "Start the offseason", Modifier.fillMaxWidth(), gold = true, enabled = canGo) {
                vm.beginOffseason(picked, signExt)
            }
        }
    }
}

private fun leverageWord(l: Double) = when {
    l >= 0.6 -> "strong"
    l >= 0.35 -> "fair"
    else -> "weak"
}

/** The offseason calendar: your own free agents, free agency, the draft, summer work, training camp and the cut to 53. */
@Composable
fun OffseasonScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    val v = vm.version
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("${c.season + 1} offseason: ${c.offseasonStep.label}", onBack = null, subtitle = capLine(c), right = { SmallButton("News") { vm.go(Screen.News(Screen.Offseason)) } })
        OffseasonStrip(c.offseasonStep)
        if (c.offseasonStep != OffseasonStep.NONE) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (com.pocketcoach.engine.season.HallDay.isDay(c)) {
                    val asked = com.pocketcoach.engine.season.HallDay.askedBy(c) != null && com.pocketcoach.engine.season.HallDay.toneGiven(c) == null
                    SmallButton("Hall of Fame day" + if (asked) " (you're asked to speak)" else "", selected = asked) { vm.go(Screen.HallDay) }
                }
                SmallButton("Front office" + if (c.office.incoming != null) " (trade offer)" else "", selected = c.office.incoming != null) {
                    vm.go(Screen.Office(if (c.office.incoming != null) OfficeView.TRADES else OfficeView.ROSTER, Screen.Offseason))
                }
                DraftRoadButton(c, vm.hubActions(), Screen.Offseason)
                if (com.pocketcoach.engine.season.PositionChanges.windowOpen(c)) {
                    val n = c.positionMoves.count { it.season == c.season }
                    SmallButton("Position changes" + if (n > 0) " ($n)" else "") { vm.go(Screen.Positions()) }
                }
                SmallButton("Coaching staff") { vm.go(Screen.Staff) }
                SmallButton("Facilities") { vm.go(Screen.Facilities) }
                SmallButton("General manager" + if (c.role == Role.HC && c.gm?.meeting != null) " (wants to meet)" else "", selected = c.role == Role.HC && c.gm?.meeting != null) { vm.go(Screen.GeneralManager) }
                SmallButton("Competition committee") { vm.go(Screen.Rulebook) }
                SmallButton("League map" + if (Expansion.talk(c) != null) " (your owner is asking)" else "", selected = Expansion.talk(c) != null) { vm.go(Screen.LeagueMap) }
            }
        }
        HardKnocksBar(c) { vm.go(Screen.HardKnocks) }
        val act = vm.hubActions()
        when (c.offseasonStep) {
            OffseasonStep.RESIGN -> ReSignStep(c, act, v, toDraft = { vm.simToDraft() }) { vm.offseasonNext() }
            OffseasonStep.FREE_AGENCY -> FreeAgencyStep(c, act, v, nextWave = { vm.nextWave() }) { vm.offseasonNext() }
            OffseasonStep.DRAFT -> DraftStep(c, act, v) { vm.offseasonNext() }
            OffseasonStep.SUMMER -> SummerStep(vm, c)
            OffseasonStep.CAMP -> CampStep(vm, c)
            OffseasonStep.PRESEASON -> PreseasonStep(vm, c)
            OffseasonStep.CUTS -> CutsStep(c, act, v) { vm.offseasonNext() }
            OffseasonStep.NONE -> Box(Modifier.weight(1f)) { BigButton("Back to the season", Modifier.fillMaxWidth().padding(14.dp)) { vm.go(Screen.Hub()) } }
        }
    }
}

/** Your expiring contracts: offer a deal, use the franchise tag, or let him go to market. */
@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.ReSignStep(c: Career, act: HubActions, version: Int, toDraft: () -> Unit, next: () -> Unit) {
    var msg by remember { mutableStateOf<String?>(null) }
    var offer by remember { mutableStateOf<Int?>(null) }
    var tag by remember { mutableStateOf<Int?>(null) }
    val list = remember(version) { c.roster.filter { c.office.talks.containsKey(it.id) || it.contractEnd < c.season + 1 }.sortedByDescending { it.overall } }
    offer?.let { id ->
        val p = c.roster.firstOrNull { it.id == id }
        if (p == null) offer = null
        else OfferDialog(c, p, FrontOffice.ask(c, p, c.userTeamId, own = true), { offer = null }) { o -> offer = null; act.update { msg = "${p.name}: " + FrontOffice.offerReSign(it, id, o) } }
    }
    tag?.let { id ->
        val p = c.roster.firstOrNull { it.id == id }
        if (p == null) tag = null
        else AlertDialog(
            onDismissRequest = { tag = null },
            title = { Text("Tag ${p.name}?", style = FoType.title) },
            text = { Text("The franchise tag keeps him for one year at ${FrontOffice.money(FrontOffice.tagPriceK(c, p))}, fully guaranteed. You can use it on one player a year.", style = FoType.body) },
            confirmButton = { TextButton(onClick = { tag = null; act.update { msg = FrontOffice.tag(it, id) ?: "${p.name} is on the franchise tag." } }) { Text("USE THE TAG", style = FoType.label.copy(color = Fo.Accent)) } },
            dismissButton = { TextButton(onClick = { tag = null }) { Text("CANCEL", style = FoType.label) } },
            containerColor = Fo.Card,
        )
    }
    LazyColumn(Modifier.weight(1f)) {
        item {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FigureStrip(
                    Triple("Cap room", FrontOffice.money(FrontOffice.spaceK(c, c.userTeamId)), if (FrontOffice.spaceK(c, c.userTeamId) < 0) Fo.Bad else LocalAccent.current),
                    Triple("Expiring", "${list.size}", Fo.Text),
                    Triple("Franchise tag", if (c.office.tagUsed) "Used" else "Ready", Fo.Text),
                )
                c.news.take(3).forEach { Text("• $it", style = FoType.small) }
                Text("These contracts are up. You get three tries at a deal with each player before he waits for the open market. Anyone you skip, the staff decide." +
                    (if (c.role == Role.HC) "" else " You handle your side of the ball."), style = FoType.small)
                msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
            }
        }
        item { Column(Modifier.padding(horizontal = 14.dp)) { FifthYearPanel(c, act) } }
        leagueChangeCards(c, act)
        if (list.isEmpty()) item { Text("Nobody's contract is up this year.", style = FoType.body, modifier = Modifier.padding(14.dp)) }
        items(list, key = { it.id }) { p ->
            val talk = c.office.talks[p.id] ?: ReSign.OPEN
            val ask = FrontOffice.ask(c, p, c.userTeamId, own = true)
            val mine = FrontOffice.ownsPosition(c.role, p.position)
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${p.spotLabel} ${p.name}", style = FoType.bodyStrong)
                        Text("${p.overall} overall · age ${p.age} · ${moraleFace(p.morale).lowercase()}", style = FoType.small)
                    }
                    when (talk) {
                        ReSign.OPEN, ReSign.REFUSED -> Column(horizontalAlignment = Alignment.End) {
                            Text("${FrontOffice.money(ask.salaryK)} a year", style = FoType.bodyStrong)
                            Text(if (talk == ReSign.REFUSED) "Testing the market" else "wants ${plural(ask.years, "year")}", style = FoType.small.copy(color = if (talk == ReSign.REFUSED) Fo.Bad else Fo.Text2))
                        }
                        ReSign.SIGNED -> Text("Signed", style = FoType.bodyStrong.copy(color = Fo.Good))
                        ReSign.TAGGED -> Text("Tagged", style = FoType.bodyStrong.copy(color = Fo.Good))
                        ReSign.LET_GO -> Text("Leaving", style = FoType.bodyStrong.copy(color = Fo.Muted))
                    }
                }
                if (mine && (talk == ReSign.OPEN || talk == ReSign.REFUSED && !c.office.tagUsed)) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (talk == ReSign.OPEN) SmallButton("Offer" + (c.office.tries[p.id]?.let { " (${3 - it} left)" } ?: ""), Modifier.weight(1f)) { offer = p.id }
                    if (!c.office.tagUsed) SmallButton("Tag", Modifier.weight(0.7f)) { tag = p.id }
                    if (talk == ReSign.OPEN) SmallButton("Let him go", Modifier.weight(1f)) { act.update { FrontOffice.letWalk(it, p.id) } }
                }
            }
            Hairline(Fo.LineSoft)
        }
        if (c.farewellSeason == 0) act.vm?.let { vm ->
            item { Column(Modifier.padding(14.dp)) { SectionLabel("Retirement"); RetirementCard(vm, c) } }
        }
    }
    Column(Modifier.padding(14.dp)) {
        BigButton("Open free agency", Modifier.fillMaxWidth(), gold = true) { next() }
        Gap(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton("Staff decide the rest", Modifier.weight(1f)) { act.update { FrontOffice.staffReSign(it) } }
            SmallButton("Sim to the draft", Modifier.weight(1f)) { toDraft() }
        }
    }
}

/** Three waves of free agency: make offers, then see who says yes. */
@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.FreeAgencyStep(c: Career, act: HubActions, version: Int, nextWave: () -> Unit, next: () -> Unit) {
    val open = c.office.wave > 0
    MarketView(c, act, version, Modifier.weight(1f)) {
        val out = c.office.offers.values.sumOf { it.salaryK }
        FigureStrip(
            Triple("Cap room", FrontOffice.money(FrontOffice.spaceK(c, c.userTeamId)), LocalAccent.current),
            Triple("Offers out", if (c.office.offers.isEmpty()) "0" else "${c.office.offers.size} · ${FrontOffice.money(out)}", Fo.Text),
            Triple("Wave", if (open) "${c.office.wave} of ${FrontOffice.WAVES}" else "Over", Fo.Text),
        )
        c.news.take(4).forEach { Text("• $it", style = FoType.small) }
        val needs = Position.entries.filter { SeasonEngine.needAt(c, it) > 0 }
        if (needs.isNotEmpty()) Text("Thin at: ${needs.joinToString { it.label }}", style = FoType.small.copy(color = Fo.Gold))
        CompPickPanel(c)
        if (open) SmallButton("Let the staff make offers", Modifier.fillMaxWidth()) { act.update { FrontOffice.staffOffers(it, everywhere = true) } }
    }
    Box(Modifier.padding(14.dp)) {
        if (open) BigButton("End wave ${c.office.wave}", Modifier.fillMaxWidth(), gold = true, sub = "Players choose between their offers") { nextWave() }
        else BigButton("On to the NFL Draft", Modifier.fillMaxWidth(), gold = true) { next() }
    }
}

/** Draft night: picks come in until you're on the clock. */
@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.DraftStep(c: Career, act: HubActions, version: Int, next: () -> Unit) {
    val s = Draft.state(c)
    var msg by remember { mutableStateOf<String?>(null) }
    val here = Screen.Offseason
    if (s.done) {
        val mine = s.selections.filter { it.teamId == c.userTeamId }
        val left = remember(version) { Draft.undrafted(c).take(40) }
        LazyColumn(Modifier.weight(1f)) {
            item {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Your class · media grade ${Draft.grade(c)}", style = FoType.title)
                    if (mine.isEmpty()) Text("You had no picks this year.", style = FoType.body)
                    mine.forEach { sel -> Draft.prospect(c, sel.prospect)?.let { PickLine(c, sel, it) } }
                    FifthYearPanel(c, act)
                    SectionLabel("Undrafted")
                    Text("Sign undrafted rookies to fill out camp. You have ${FrontOffice.CAMP_LIMIT - c.roster.size} of ${FrontOffice.CAMP_LIMIT} spots open. The staff sign a few when you move on.", style = FoType.small)
                    msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
                }
            }
            items(left, key = { it.id }) { p ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${p.spotLabel} ${p.name}", style = FoType.bodyStrong)
                        Text("${p.college} · about ${p.overall} now, ${p.potential} at his best", style = FoType.small)
                    }
                    SmallButton("Sign", enabled = FrontOffice.ownsPosition(c.role, p.position)) { act.update { msg = Draft.signUndrafted(it, p.id) ?: "${p.name} signs." } }
                }
                Hairline(Fo.LineSoft)
            }
        }
        Box(Modifier.padding(14.dp)) { BigButton("On to the summer", Modifier.fillMaxWidth(), gold = true) { next() } }
        return
    }
    val clock = Draft.onClock(c)
    val yours = Draft.yourTurn(c)
    var pos by rememberSaveable { mutableStateOf<Position?>(null) }
    val best = remember(version, yours, pos) {
        val open = Draft.available(c, pos)
        val board = s.board.mapNotNull { id -> open.firstOrNull { it.id == id } }
        board + open.filter { it.id !in s.board }.take(60)
    }
    LazyColumn(Modifier.weight(1f)) {
        item {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (clock != null) PcCard(Modifier.fillMaxWidth(), highlight = yours) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TeamBadge(c.info(clock.owner), 34.dp)
                        HGap()
                        Column(Modifier.weight(1f)) {
                            Text(if (yours) "You're on the clock" else "On the clock: ${c.info(clock.owner).club}", style = FoType.bodyStrong)
                            Text("Round ${clock.round} · pick No. ${Draft.currentPick(c)}", style = FoType.small)
                        }
                    }
                }
                DraftCallsPanel(c, act, version) { msg = it }
                Text(yourPicksLine(c), style = FoType.small.copy(color = Fo.Gold))
                if (c.role != Role.HC) Text("The head coach and general manager make the picks. Players you put on your board get a closer look.", style = FoType.small)
                val recent = s.selections.takeLast(if (yours) 3 else 8).reversed()
                if (recent.isNotEmpty()) {
                    SectionLabel("Latest picks")
                    recent.forEach { sel -> Draft.prospect(c, sel.prospect)?.let { PickLine(c, sel, it) } }
                }
                msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
                SectionLabel(if (s.board.isEmpty()) "Best available" else "Your board, then best available")
            }
            PositionChips(pos) { pos = it }
        }
        items(best, key = { it.id }) { p -> ProspectLine(c, p) { act.go(Screen.Prospect(p.id, here)) } }
    }
    Column(Modifier.padding(14.dp)) {
        if (yours) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton("Trade the pick", Modifier.weight(1f)) { act.go(Screen.Office(OfficeView.TRADES, here)) }
            SmallButton("Let the staff pick", Modifier.weight(1f)) { act.update { cc -> Draft.autoPick(cc)?.let { id -> msg = Draft.prospect(cc, id)?.let { p -> "The staff took ${p.position.label} ${p.name}, ${p.college}." } } } }
        } else {
            BigButton(if (c.role == Role.HC && s.selections.isEmpty().not() || c.role == Role.HC) "To your next pick" else "Next round", Modifier.fillMaxWidth(), gold = true) {
                act.update { if (it.role == Role.HC) Draft.runToYou(it) else Draft.runRound(it) }
            }
            Gap(8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton("One pick", Modifier.weight(1f)) { act.update { Draft.runToYou(it, 1) } }
                SmallButton("Finish the draft", Modifier.weight(1f)) { act.update { Draft.finishAll(it) } }
            }
        }
    }
}

@Composable
private fun PickLine(c: Career, sel: DraftSelection, p: Player) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${sel.overall}", style = FoType.body.copy(color = Fo.Muted), modifier = Modifier.weight(0.4f))
        TeamBadge(c.info(sel.teamId), 20.dp)
        HGap(8.dp)
        Text("${p.spotLabel} ${p.name}", style = FoType.bodyStrong.copy(color = if (sel.teamId == c.userTeamId) Fo.Gold else Fo.Text), modifier = Modifier.weight(2.4f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(p.college, style = FoType.small, modifier = Modifier.weight(1.4f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Final cuts: get from the camp roster to 53 and set up the practice squad. */
@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.CutsStep(c: Career, act: HubActions, version: Int, next: () -> Unit) {
    var msg by remember { mutableStateOf<String?>(null) }
    val active = FrontOffice.active(c)
    val over = active.size - FrontOffice.ROSTER_LIMIT
    val list = remember(version) { Position.entries.flatMap { pos -> active.filter { it.position == pos }.sortedByDescending { it.overall } } }
    LazyColumn(Modifier.weight(1f)) {
        item {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FigureStrip(
                    Triple("Roster", "${active.size}", Fo.Text),
                    Triple("Still to cut", "${over.coerceAtLeast(0)}", if (over > 0) Fo.Bad else Fo.Good),
                    Triple("Cap room", FrontOffice.money(FrontOffice.spaceK(c, c.userTeamId)), LocalAccent.current),
                )
                HoldoutCards(c, act, Screen.Offseason)
                Text("Every club must be down to 53 players for week 1. Cut who you like; the staff finish the job, bring back young players for the practice squad, and keep you under the cap. Other clubs can claim players with under four seasons before you bring them back.", style = FoType.small)
                msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
            }
        }
        items(list, key = { it.id }) { p ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.spotLabel, style = FoType.label.copy(fontSize = 12.sp), modifier = Modifier.weight(0.5f))
                Column(Modifier.weight(2.6f)) {
                    Text(p.name, style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${p.overall} now, ${p.potential} at his best · ${p.classLabel.lowercase()} · ${FrontOffice.cutSavingsK(p).let { k -> if (k < 0) "costs ${FrontOffice.money(-k)}" else "saves ${FrontOffice.money(k)}" }}", style = FoType.small, maxLines = 2)
                    com.pocketcoach.engine.season.Preseason.cutLine(c, p.id)?.let { Text(it, style = FoType.small.copy(color = Fo.Muted)) }
                }
                SmallButton("Cut", enabled = FrontOffice.ownsPosition(c.role, p.position)) { act.update { msg = FrontOffice.release(it, p.id) ?: "${p.name} was released." } }
            }
            Hairline(Fo.LineSoft)
        }
    }
    Box(Modifier.padding(14.dp)) {
        BigButton("Start the ${c.season + 1} season", Modifier.fillMaxWidth(), gold = true, sub = if (over > 0) "The staff make the last ${plural(over, "cut")}" else null) { next() }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.CampStep(vm: AppViewModel, c: Career) {
    var focus by rememberSaveable { mutableStateOf(Focus.FUNDAMENTALS) }
    val camp = CampGame.state(c)
    var squad by rememberSaveable { mutableIntStateOf(camp.userSquad) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)) {
        c.news.take(2).forEach { Text("• $it", style = FoType.small.copy(color = Fo.Gold)) }
        HoldoutCards(c, vm.hubActions(), Screen.Offseason)
        SectionLabel("Training camp focus")
        Text("Players in the focus groups grow extra (Fundamentals: a little for everyone).", style = FoType.small)
        Gap(6.dp)
        Focus.entries.forEach { f -> SmallButton(f.label, Modifier.fillMaxWidth().padding(vertical = 3.dp), selected = focus == f) { focus = f } }
        SectionLabel("Camp scrimmage: Team ${camp.nameA} vs Team ${camp.nameB}")
        if (camp.played) {
            PcCard(Modifier.fillMaxWidth()) {
                val a = "Team ${camp.nameA}"; val b = "Team ${camp.nameB}"
                Text(if (camp.scoreA >= camp.scoreB) "$a ${camp.scoreA}, $b ${camp.scoreB}" else "$b ${camp.scoreB}, $a ${camp.scoreA}", style = FoType.bodyStrong)
                if (camp.staffRan) Text("Your staff ran it.", style = FoType.small.copy(color = Fo.Muted))
                camp.standouts.forEach { Text(it, style = FoType.small) }
            }
            Gap(6.dp)
            CampBattlesCard(c, camp.battles, decided = true)
        } else {
            Text("Veterans and rookies split into two squads. The players in each position battle start for opposite squads, and the job goes to whoever plays better.", style = FoType.small)
            Gap(6.dp)
            CampBattlesCard(c, camp.battles, decided = false)
            Gap(6.dp)
            Text("Coach which squad?", style = FoType.small)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallButton("Team ${camp.nameA}", Modifier.weight(1f), selected = squad == 0) { squad = 0 }
                SmallButton("Team ${camp.nameB}", Modifier.weight(1f), selected = squad == 1) { squad = 1 }
            }
            Gap(6.dp)
            val chair = when (c.role) { Role.OC -> "the offense"; Role.DC -> "the defense"; Role.HC -> "your usual side" }
            BigButton("Call the plays", Modifier.fillMaxWidth(), sub = "Full game. You call $chair for your squad.") { vm.startCampGame(PlayMode.FULL, watch = false, squad = squad) }
            Gap(6.dp)
            BigButton("Key moments", Modifier.fillMaxWidth(), sub = "The sim plays routine drives; you take over when it matters.") { vm.startCampGame(PlayMode.KEY_MOMENTS, watch = false, squad = squad) }
            Gap(6.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BigButton("Watch it", Modifier.weight(1f), sub = "Staff call both sides") { vm.startCampGame(PlayMode.FULL, watch = true, squad = squad) }
                BigButton("Quick sim", Modifier.weight(1f), sub = "Final and box score") { vm.startCampGame(PlayMode.QUICK_SIM, watch = true, squad = squad) }
            }
        }
        if (com.pocketcoach.engine.season.RulesCommittee.pending(c) != null) {
            SectionLabel("Last call on the rules")
            BigButton("Competition committee", Modifier.fillMaxWidth(), sub = rulebookLine(c)) { vm.go(Screen.Rulebook) }
        }
        SectionLabel("Retirement")
        RetirementCard(vm, c)
        SectionLabel("Next")
        Text("After camp come three preseason games, then the cut to 53. Battle winners start ahead of the player they beat.", style = FoType.small.copy(color = Fo.Muted))
    }
    Box(Modifier.padding(14.dp)) {
        BigButton(if (camp.played) "Break camp" else "Let the staff run the scrimmage and break camp", Modifier.fillMaxWidth(), gold = true) { vm.offseasonNext(focus) }
    }
}

/** The training camp position battles: who is in each, and (once played) who won and why. */
@Composable
fun CampBattlesCard(c: com.pocketcoach.engine.season.Career, battles: List<CampBattle>, decided: Boolean) {
    val byId = c.roster.associateBy { it.id }
    val s = c.camp
    PcCard(Modifier.fillMaxWidth()) {
        Text("Position battles", style = FoType.bodyStrong)
        if (battles.isEmpty()) Text("No close battles in camp: every starting job is clear.", style = FoType.small)
        battles.forEach { b ->
            val inc = byId[b.incumbentId] ?: return@forEach
            val ch = byId[b.challengerId] ?: return@forEach
            Gap(4.dp)
            if (decided && b.winnerId != null) {
                val w = if (b.winnerId == inc.id) inc else ch
                val l = if (w == inc) ch else inc
                val verb = if (w == ch) "wins the job over" else "holds off"
                Text("${b.position.label}: ${w.name} $verb ${l.lastName}", style = FoType.small.copy(color = Fo.Good))
                if (b.note.isNotEmpty()) Text(b.note, style = FoType.small.copy(color = Fo.Muted))
            } else {
                Text("${b.position.label}: ${inc.lastName} (${inc.overall}, ${s?.nameA ?: "A"}) vs ${ch.lastName} (${ch.overall}, ${s?.nameB ?: "B"})", style = FoType.small)
            }
        }
    }
}

/** Coaching staff: your coordinators (or head coach), the budget, and the hiring pool. */
@Composable
fun StaffScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    var msg by remember { mutableStateOf<String?>(null) }
    var confirmFire by remember { mutableStateOf<Coach?>(null) }
    confirmFire?.let { co ->
        AlertDialog(
            onDismissRequest = { confirmFire = null },
            title = { Text("Fire ${co.name}?", style = FoType.title) },
            text = { Text("${co.name} (${co.role.longLabel}) will be let go. This can't be undone.", style = FoType.body) },
            confirmButton = { TextButton(onClick = { confirmFire = null; vm.update { Staff.fire(it, co) } }) { Text("YES, FIRE", style = FoType.label.copy(color = Fo.Bad)) } },
            dismissButton = { TextButton(onClick = { confirmFire = null }) { Text("CANCEL", style = FoType.label) } },
            containerColor = Fo.Card,
        )
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Coaching staff", onBack = { vm.go(if (c.phase == com.pocketcoach.engine.season.SeasonPhase.OFFSEASON) Screen.Offseason else Screen.Hub(com.pocketcoach.app.HubTab.CAREER)) })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)) {
            PcCard(Modifier.fillMaxWidth()) {
                KeyValue("Coordinator budget", FrontOffice.money(Staff.budgetK(c)))
                KeyValue("Payroll", FrontOffice.money(Staff.payrollK(c)))
                KeyValue("Extra scouting trips from staff", "+${Staff.scoutingTrips(c)} / week")
            }
            SectionLabel("Your staff")
            c.staff.sortedBy { it.role.ordinal }.forEach { co ->
                CoachCard(co) {
                    if (c.role == Role.HC && co.role != Role.HC) SmallButton("Fire", Modifier.fillMaxWidth()) { confirmFire = co }
                }
            }
            if (c.role != Role.HC) Text("The head coach hires and fires coordinators.", style = FoType.small.copy(color = Fo.Muted))
            SectionLabel("Coaching tree")
            PcCard(Modifier.fillMaxWidth(), onClick = { vm.go(Screen.CoachingTree(Screen.Staff)) }) {
                Text(coachingTreeLine(c), style = FoType.bodyStrong)
                Text("Coaches marked \"Your coaching tree\" in the hiring pool worked under you before. They know your system and cost about 10% less.", style = FoType.small.copy(color = Fo.Muted))
            }
            if (c.role == Role.HC && c.coachPool.isNotEmpty()) {
                SectionLabel("Available coaches")
                msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Bad)) }
                c.coachPool.sortedWith(compareBy<Coach> { it.role.ordinal }.thenByDescending { it.overall }).forEach { co ->
                    CoachCard(co) { SmallButton("Hire as ${co.role.label}", Modifier.fillMaxWidth()) { vm.update { msg = Staff.hire(it, co) } } }
                }
            } else if (c.role == Role.HC) {
                Text("New coaches become available after the season.", style = FoType.small.copy(color = Fo.Muted))
            }
            PositionStaffSection(vm, c)
        }
    }
}

/** Position coaches: one per group, with each one's edge in growth and scouting, plus candidates to replace him. */
@Composable
private fun PositionStaffSection(vm: AppViewModel, c: com.pocketcoach.engine.season.Career) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var confirmFire by remember { mutableStateOf<PositionCoach?>(null) }
    confirmFire?.let { co ->
        AlertDialog(
            onDismissRequest = { confirmFire = null },
            title = { Text("Fire ${co.name}?", style = FoType.title) },
            text = { Text("An assistant will coach the ${co.group.label} group until you hire someone or the next season starts.", style = FoType.body) },
            confirmButton = { TextButton(onClick = { confirmFire = null; vm.update { PositionCoaches.fire(it, co) } }) { Text("YES, FIRE", style = FoType.label.copy(color = Fo.Bad)) } },
            dismissButton = { TextButton(onClick = { confirmFire = null }) { Text("CANCEL", style = FoType.label) } },
            containerColor = Fo.Card,
        )
    }
    SectionLabel("Position coaches")
    PcCard(Modifier.fillMaxWidth()) {
        KeyValue("Position coach budget", FrontOffice.money(PositionCoaches.budgetK(c)))
        KeyValue("Payroll", FrontOffice.money(PositionCoaches.payrollK(c)))
        Text("Each one helps his own players grow and helps scout his position, compared with the staff a club like yours usually has.", style = FoType.small.copy(color = Fo.Muted))
        Text(when (c.role) {
            Role.HC -> "You hire all of them."
            Role.OC -> "You run the offensive position coaches. The head coach picks the rest."
            Role.DC -> "You run the defensive position coaches. The head coach picks the rest."
        }, style = FoType.small.copy(color = Fo.Muted))
    }
    msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Bad)) }
    PositionGroup.entries.forEach { g ->
        val co = PositionCoaches.coach(c, g)
        val manage = PositionCoaches.canManage(c, g)
        val pool = PositionCoaches.candidates(c, g)
        PcCard(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Text("${PositionCoaches.title(g)}: ${co?.name ?: "Open (an assistant fills in)"}", style = FoType.bodyStrong)
            if (co != null) {
                Text("Age ${co.age} · ${FrontOffice.money(co.salaryK)}/yr" + (if (co.years > 0) " · ${co.years} yr on staff" else ""), style = FoType.small)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Scouting ${co.scouting}", style = FoType.small)
                    Text("Development ${co.development}", style = FoType.small)
                }
            }
            val rec = PositionCoaches.scoutingFactor(c, g.samplePosition())
            Text("Growth ${PositionCoaches.edgeText(PositionCoaches.developmentFactor(c, g))} · scouting ${PositionCoaches.edgeText(rec)}" +
                (if (PositionCoaches.offseasonBonus(c, g) > 0) " · +1 offseason growth" else ""), style = FoType.small.copy(color = Fo.Gold))
            if (manage) {
                Gap(4.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pool.isNotEmpty()) SmallButton(if (open == g.name) "Hide candidates" else "Candidates (${pool.size})", Modifier.weight(1f)) { open = if (open == g.name) null else g.name }
                    if (co != null) SmallButton("Fire", Modifier.weight(1f)) { confirmFire = co }
                }
            }
            if (open == g.name) pool.forEach { cand ->
                Gap(6.dp)
                Text(cand.name, style = FoType.bodyStrong)
                Text("Scouting ${cand.scouting} · Development ${cand.development} · age ${cand.age} · ${FrontOffice.money(cand.salaryK)}/yr", style = FoType.small)
                SmallButton("Hire ${cand.name.substringAfterLast(' ')}", Modifier.fillMaxWidth()) { vm.update { msg = PositionCoaches.hire(it, cand) } }
            }
        }
    }
}

/** A position in the group, for the scouting edge (every position in a group shares its coach). */
private fun PositionGroup.samplePosition(): Position = Position.entries.first { it.group == this }

@Composable
private fun CoachCard(co: Coach, actions: @Composable () -> Unit) {
    PcCard(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text("${co.role.longLabel}: ${co.name}", style = FoType.bodyStrong)
        if (co.note.isNotBlank()) Text(co.note, style = FoType.small.copy(color = Fo.Gold))
        Text("${co.scheme.label} · age ${co.age} · ${if (co.salaryK > 0) FrontOffice.money(co.salaryK) + "/yr" else ""}", style = FoType.small)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Play calling ${co.calling}", style = FoType.small.copy(color = Fo.Gold))
            Text("Scouting ${co.scouting}", style = FoType.small)
            Text("Development ${co.development}", style = FoType.small)
        }
        Gap(4.dp)
        actions()
    }
}

/** Summer strength and conditioning: a focus and a load per position group, then the new season. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SummerStep(vm: AppViewModel, c: com.pocketcoach.engine.season.Career) {
    SummerContent(c, vm.version, { block -> vm.update(block) }, vm.hubActions()) { vm.offseasonNext() }
}

/** The summer screen's content, split from the view model so screenshot tests can draw it. */
@Composable
internal fun androidx.compose.foundation.layout.ColumnScope.SummerContent(
    c: com.pocketcoach.engine.season.Career,
    version: Int,
    update: ((com.pocketcoach.engine.season.Career) -> Unit) -> Unit,
    act: HubActions? = null,
    next: () -> Unit,
) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)) {
        c.news.take(2).forEach { Text("• $it", style = FoType.small.copy(color = Fo.Gold)) }
        if (act != null) HoldoutCards(c, act, Screen.Offseason)
        SectionLabel("Summer strength and conditioning")
        Text("Pick what each position group works on in June and July. Most choices trade one thing for another. Rookies change the most.", style = FoType.small)
        Text("Weight room: ${com.pocketcoach.engine.season.Facilities.level(c, com.pocketcoach.engine.season.FacilityArea.WEIGHT_ROOM).level} of 5 stars (better rooms mean bigger changes).", style = FoType.small.copy(color = Fo.Muted))
        Gap(6.dp)
        Conditioning.groupsInOrder.forEach { g ->
            if (c.roster.none { it.position.group == g }) return@forEach
            val mine = Conditioning.userSets(c.role, g)
            val choice = Conditioning.choiceFor(c, g)
            val preview = remember(version, choice) { Conditioning.preview(c, g, choice) }
            PcCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.label, style = FoType.bodyStrong, modifier = Modifier.weight(1f))
                    Text(if (mine) preview else "Strength staff: ${choice.focus.label}", style = FoType.small.copy(color = Fo.Muted))
                }
                if (mine) {
                    Gap(4.dp)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SummerFocus.entries.forEach { f ->
                            MiniChip(f.label, choice.focus == f, Modifier) { update { Conditioning.setChoice(it, g, choice.copy(focus = f)) } }
                        }
                    }
                    Gap(4.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SummerLoad.entries.forEach { l ->
                            MiniChip(l.label, choice.load == l, Modifier.weight(1f)) { update { Conditioning.setChoice(it, g, choice.copy(load = l)) } }
                        }
                    }
                    Gap(4.dp)
                    Text(choice.focus.blurb + if (choice.load == SummerLoad.PUSH) " " + choice.load.blurb else "", style = FoType.small)
                }
            }
        }
        if (c.summer.plan.isNotEmpty()) SmallButton("Let the strength staff pick", Modifier.fillMaxWidth().padding(vertical = 4.dp)) { update { it.summer.plan.clear() } }
        if (c.summer.report.isNotEmpty()) {
            SectionLabel("Last summer (${c.summer.reportSeason})")
            PcCard(Modifier.fillMaxWidth()) { c.summer.report.forEach { Text("• $it", style = FoType.small) } }
        }
    }
    Box(Modifier.padding(14.dp)) { BigButton("Finish summer, open training camp", Modifier.fillMaxWidth(), gold = true) { next() } }
}
