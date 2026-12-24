package com.pocketcoach.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketcoach.app.AppViewModel
import com.pocketcoach.app.HubTab
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.season.CapMoves
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.ContractOffer
import com.pocketcoach.engine.season.Draft
import com.pocketcoach.engine.season.Expansion
import com.pocketcoach.engine.season.FrontOffice
import com.pocketcoach.engine.season.GmSay
import com.pocketcoach.engine.season.Waivers
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.TradeOffer
import kotlin.math.roundToInt

/** The four desks of the front office. */
enum class OfficeView(val label: String) { ROSTER("Roster & cap"), MARKET("Free agents"), WAIVERS("Waiver wire"), TRADES("Trades"), SCOUTING("Scouting") }

/** The front office opened on its own (from the offseason, a to-do or the inbox). */
@Composable
fun OfficeScreen(vm: AppViewModel, view: OfficeView, back: Screen) {
    val c = vm.career ?: return
    val v = vm.version
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Front office", onBack = { vm.go(back) }, subtitle = capLine(c))
        OfficeBody(c, vm.hubActions(), v, view, { vm.go(Screen.Office(it, back)) }, back)
    }
}

/** "Cap room $24.6M · 53 of 53". */
fun capLine(c: Career): String =
    "Cap room ${FrontOffice.money(FrontOffice.spaceK(c, c.userTeamId))} · ${FrontOffice.active(c).size} of ${FrontOffice.rosterLimit(c)} players"

@Composable
fun OfficeBody(c: Career, act: HubActions, version: Int, view: OfficeView, onView: (OfficeView) -> Unit, back: Screen) {
    Column(Modifier.fillMaxSize()) {
        SubTabs(OfficeView.entries.map { it to it.label }, view) { onView(it) }
        when (view) {
            OfficeView.ROSTER -> RosterCapView(c, act, version, back)
            OfficeView.MARKET -> MarketView(c, act, version)
            OfficeView.WAIVERS -> WaiverView(c, act, version)
            OfficeView.TRADES -> TradeView(c, act, version, back)
            OfficeView.SCOUTING -> ScoutingView(c, act, version, back)
        }
    }
}

/** "3 yrs · $12.4M a year". */
fun dealText(c: Career, p: Player): String {
    val left = p.contractEnd - FrontOffice.leagueYear(c) + 1
    return if (left <= 0) "Contract is up" else "${plural(left, "yr")} · ${FrontOffice.money(p.salaryK)} a year"
}

internal fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"

@Composable
internal fun PositionChips(pos: Position?, onPick: (Position?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MiniChip("All", pos == null, Modifier) { onPick(null) }
        Position.entries.forEach { p -> MiniChip(p.label, pos == p, Modifier) { onPick(if (pos == p) null else p) } }
    }
}

/** Two numbers side by side at the top of a front-office page. */
@Composable
internal fun FigureStrip(vararg cells: Triple<String, String, Color>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        cells.forEach { (k, v, col) ->
            Column(Modifier.weight(1f).background(Fo.Card).padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(k.uppercase(), style = FoType.label.copy(fontSize = 10.sp), maxLines = 1)
                Text(v, style = FoType.data.copy(fontSize = 16.sp, color = col), maxLines = 1)
            }
        }
    }
}

@Composable
internal fun MoneyRow(p: Player, line: String, right: String, rightColor: Color = Fo.Text, sub: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(p.spotLabel, style = FoType.label.copy(fontSize = 12.sp), modifier = Modifier.weight(0.55f), maxLines = 1)
        Column(Modifier.weight(3f)) {
            Text(p.name, style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, style = FoType.small, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.weight(1.3f), horizontalAlignment = Alignment.End) {
            Text(right, style = FoType.bodyStrong.copy(color = rightColor), textAlign = TextAlign.End, maxLines = 1)
            if (sub != null) Text(sub, style = FoType.small, textAlign = TextAlign.End, maxLines = 1)
        }
    }
    Hairline(Fo.LineSoft)
}

// ---------- roster and cap ----------

@Composable
private fun RosterCapView(c: Career, act: HubActions, version: Int, back: Screen) {
    var pos by rememberSaveable { mutableStateOf<Position?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    val space = FrontOffice.spaceK(c, c.userTeamId)
    val here = if (back is Screen.Hub) Screen.Hub(HubTab.OFFICE) else Screen.Office(OfficeView.ROSTER, back)
    val list = remember(version, pos) { FrontOffice.active(c).filter { pos == null || it.position == pos }.sortedByDescending { if (it.contractEnd >= FrontOffice.leagueYear(c)) it.capHitK else 0 } }
    val hurt = remember(version) { c.roster.filter { it.reserve } }
    val squad = remember(version) { FrontOffice.squad(c) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HoldoutCards(c, act, here)
                FigureStrip(
                    Triple("Cap room", FrontOffice.money(space), if (space < 0) Fo.Bad else LocalAccent.current),
                    Triple("Dead money", FrontOffice.money(c.office.deadK[c.userTeamId] ?: 0), Fo.Text),
                    Triple("Roster", "${FrontOffice.active(c).size}/${FrontOffice.rosterLimit(c)}", Fo.Text),
                )
                val limit = FrontOffice.capLimitK(c, c.userTeamId)
                Text("${FrontOffice.leagueYear(c)} salary cap ${FrontOffice.money(limit)}" +
                    ((c.office.carryK[c.userTeamId] ?: 0).let { if (it > 0) ", including ${FrontOffice.money(it)} carried over" else "" }) +
                    (if (c.phase == SeasonPhase.OFFSEASON) ". Only your 51 biggest deals count until the season." else "."), style = FoType.small)
                Meter((FrontOffice.payrollK(c, c.userTeamId) * 100L / limit.coerceAtLeast(1)).toInt(), color = if (space < 0) Fo.Bad else Color.Unspecified)
                Text("Tap a player to see his deal, release him or put him on injured reserve." + if (c.role == Role.HC) "" else " You decide on your side of the ball.", style = FoType.small.copy(color = Fo.Muted))
                msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
            }
            PositionChips(pos) { pos = it }
            TableHeader("Pos" to 0.55f, "Player" to 3f, "Cap hit" to 1.3f, end = setOf(2))
        }
        items(list, key = { it.id }) { p ->
            MoneyRow(p, "${p.overall} overall · age ${p.age} · " + dealText(c, p).substringBefore(" · "), if (p.contractEnd >= FrontOffice.leagueYear(c)) FrontOffice.money(p.capHitK) else "–",
                sub = if (p.deadMoneyK > 0) "${FrontOffice.money(p.deadMoneyK)} locked in" else null) { act.go(Screen.PlayerDetail(p.id, here)) }
        }
        if (pos == null && c.office.moves.isNotEmpty()) item { Column(Modifier.padding(16.dp)) { CompPickPanel(c) } }
        if (hurt.isNotEmpty() && pos == null) {
            item { SectionLabel("Reserve list", Modifier.padding(horizontal = 16.dp)) }
            items(hurt, key = { "ir${it.id}" }) { p ->
                MoneyRow(p, p.outReason ?: "", if (p.holdingOut) "Away" else if (p.injured) "${p.injuryWeeks} wk" else "Activate", if (p.injured || p.holdingOut) Fo.Text2 else LocalAccent.current) {
                    if (p.injured || p.holdingOut) act.go(Screen.PlayerDetail(p.id, here)) else act.update { msg = FrontOffice.fromReserve(it, p.id) ?: "${p.name} is back on the 53." }
                }
            }
        }
        if (pos == null && (squad.isNotEmpty() || c.phase != SeasonPhase.OFFSEASON)) {
            item { SectionLabel("Practice squad (${squad.size} of ${FrontOffice.PRACTICE_SQUAD})", Modifier.padding(horizontal = 16.dp)) }
            items(squad, key = { "ps${it.id}" }) { p ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${p.spotLabel} ${p.name}", style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${p.overall} overall · ${p.classLabel}", style = FoType.small)
                    }
                    SmallButton("Drop", enabled = FrontOffice.ownsPosition(c.role, p.position)) { act.update { msg = FrontOffice.dropFromSquad(it, p.id) ?: "${p.name} was released from the practice squad." } }
                    HGap(6.dp)
                    SmallButton("Call up", enabled = FrontOffice.ownsPosition(c.role, p.position)) { act.update { msg = FrontOffice.promote(it, p.id) ?: "${p.name} is on the 53." } }
                }
                Hairline(Fo.LineSoft)
            }
        }
        item { Gap(24.dp) }
    }
}

/** His deal and what you can do about it, on the player page. */
@Composable
fun ContractPanel(c: Career, p: Player, act: HubActions) {
    var confirm by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var restructure by remember { mutableStateOf(false) }
    val dead = p.deadMoneyK
    if (restructure) RestructureDialog(c, p, { restructure = false }) { share -> restructure = false; act.update { msg = CapMoves.restructure(it, p.id, share) ?: "Done. The new cap hit is above." } }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Release ${p.name}?", style = FoType.title) },
        text = { Text((FrontOffice.cutSavingsK(p).let { if (it >= 0) "You save ${FrontOffice.money(it)} of cap room this year." else "This costs you ${FrontOffice.money(-it)} of cap room this year." }) + (if (dead > 0) " ${FrontOffice.money(dead)} of guaranteed and bonus money stays on your cap." else "") + " He becomes a free agent.", style = FoType.body) },
        confirmButton = { TextButton(onClick = { confirm = false; act.update { msg = FrontOffice.release(it, p.id) } }) { Text("YES, RELEASE", style = FoType.label.copy(color = Fo.Bad)) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("CANCEL", style = FoType.label) } },
        containerColor = Fo.Card,
    )
    HoldoutCards(c, act, Screen.Hub(HubTab.OFFICE), only = p.id)
    Panel("Contract") {
        val left = p.contractEnd - FrontOffice.leagueYear(c) + 1
        if (left > 0 && p.capHitK != p.salaryK) {
            KeyValueRow("${FrontOffice.leagueYear(c)} cap hit", FrontOffice.money(p.capHitK))
            Hairline(Fo.LineSoft)
            KeyValueRow("Salary", "${FrontOffice.money(p.salaryK)} a year")
            Hairline(Fo.LineSoft)
            KeyValueRow("Restructured bonus", "${FrontOffice.money(p.prorateK)} a year")
        } else KeyValueRow("Cap hit", if (left > 0) "${FrontOffice.money(p.salaryK)} a year" else "None")
        if (p.optionK > 0) { Hairline(Fo.LineSoft); KeyValueRow("Fifth-year option (${p.contractEnd})", FrontOffice.money(p.optionK)) }
        Hairline(Fo.LineSoft)
        KeyValueRow("Runs through", if (left > 0) "${p.contractEnd} (${plural(left, "season")})" else "His contract is up")
        Hairline(Fo.LineSoft)
        KeyValueRow("Guaranteed money left", FrontOffice.money(p.guaranteedK))
        if (p.bonusLeftK > 0) { Hairline(Fo.LineSoft); KeyValueRow("Bonus not charged yet", FrontOffice.money(p.bonusLeftK)) }
        Hairline(Fo.LineSoft)
        KeyValueRow("Worth on the open market", "${FrontOffice.money(FrontOffice.marketK(p, FrontOffice.leagueYear(c)))} a year")
        if (FrontOffice.ownsPosition(c.role, p.position)) Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton("Release", Modifier.weight(1f)) { confirm = true }
            if (CapMoves.restructureProblem(c, p) == null) SmallButton("Restructure", Modifier.weight(1f)) { restructure = true }
            if (p.reserve && !p.holdingOut) SmallButton("Activate", Modifier.weight(1f), enabled = !p.injured) { act.update { msg = FrontOffice.fromReserve(it, p.id) } }
            else if (p.injured && c.phase != SeasonPhase.OFFSEASON) SmallButton("Injured reserve", Modifier.weight(1f)) { act.update { msg = FrontOffice.toReserve(it, p.id) } }
        }
        msg?.let { Text(it, style = FoType.small.copy(color = Fo.Gold), modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) }
    }
}

// ---------- contract offer ----------

/** Build a contract offer: years, pay and guarantee, starting from what he asks for. */
@Composable
fun OfferDialog(c: Career, p: Player, ask: ContractOffer, onClose: () -> Unit, onSend: (ContractOffer) -> Unit) {
    var years by rememberSaveable(p.id) { mutableIntStateOf(ask.years) }
    var pay by rememberSaveable(p.id) { mutableIntStateOf(ask.salaryK) }
    var share by rememberSaveable(p.id) { mutableIntStateOf((ask.guaranteedK * 100.0 / (ask.salaryK.coerceAtLeast(1) * ask.years)).roundToInt()) }
    val min = FrontOffice.minimumK(p, FrontOffice.leagueYear(c))
    val step = when { ask.salaryK >= 20_000 -> 1_000; ask.salaryK >= 6_000 -> 500; ask.salaryK >= 2_000 -> 100; else -> 50 }
    val fair = kotlin.math.abs(share - (ask.guaranteedK * 100.0 / (ask.salaryK.coerceAtLeast(1) * ask.years)).roundToInt()) < 3
    val gtd = if (fair && years == ask.years && pay == ask.salaryK) ask.guaranteedK else (pay.toLong() * years * share / 100 / 50 * 50).toInt()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Offer ${p.name}", style = FoType.title) },
        text = {
            Column {
                Text("${p.spotLabel} · ${p.overall} overall · age ${p.age}. He asks for ${plural(ask.years, "year")} at ${FrontOffice.money(ask.salaryK)} a year, ${FrontOffice.money(ask.guaranteedK)} guaranteed.", style = FoType.small)
                Gap(8.dp)
                StepRow("Years", "$years", { years = (years - 1).coerceAtLeast(1) }) { years = (years + 1).coerceAtMost(5) }
                StepRow("Pay a year", FrontOffice.money(pay), { pay = (pay - step).coerceAtLeast(min) }) { pay += step }
                StepRow("Guaranteed", FrontOffice.money(gtd), { share = (share - 5).coerceAtLeast(0) }) { share = (share + 5).coerceAtMost(100) }
                Gap(6.dp)
                Text("Your cap room: ${FrontOffice.money(FrontOffice.spaceK(c, c.userTeamId))}. Guaranteed money stays on your cap if you cut him.", style = FoType.small.copy(color = Fo.Muted))
            }
        },
        confirmButton = { TextButton(onClick = { onSend(ContractOffer(years, pay, gtd)) }) { Text("MAKE THE OFFER", style = FoType.label.copy(color = Fo.Accent)) } },
        dismissButton = { TextButton(onClick = onClose) { Text("CANCEL", style = FoType.label) } },
        containerColor = Fo.Card,
    )
}

@Composable
private fun StepRow(label: String, value: String, less: () -> Unit, more: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = FoType.small, modifier = Modifier.weight(1f))
        SmallButton("−") { less() }
        Text(value, style = FoType.bodyStrong, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        SmallButton("+") { more() }
    }
}

// ---------- free agents ----------

@Composable
internal fun MarketView(c: Career, act: HubActions, version: Int, modifier: Modifier = Modifier.fillMaxSize(), header: @Composable () -> Unit = {}) {
    var pos by rememberSaveable { mutableStateOf<Position?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var bid by remember { mutableStateOf<Int?>(null) }
    val wave = c.phase == SeasonPhase.OFFSEASON && c.office.wave > 0
    val list = remember(version, pos) { FrontOffice.freeAgents(c, pos, 80).filter { !Waivers.onWaivers(c, it.id) } }
    bid?.let { id ->
        val p = c.league.freeAgents.firstOrNull { it.id == id }
        if (p == null) bid = null
        else OfferDialog(c, p, FrontOffice.ask(c, p, c.userTeamId, own = false), { bid = null }) { o -> bid = null; act.update { msg = FrontOffice.offerFreeAgent(it, id, o) ?: "Offer sent to ${p.name}. He answers when the wave ends." } }
    }
    LazyColumn(modifier) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                header()
                Text(
                    if (wave) "Tap a player to make an offer. He weighs the money first, then your record and a starting job."
                    else if (c.phase == SeasonPhase.OFFSEASON && c.offseasonStep == com.pocketcoach.engine.season.OffseasonStep.RESIGN) "Free agency opens after you settle your own expiring contracts."
                    else "Unsigned players will take a one-year deal today. Cap room ${FrontOffice.money(FrontOffice.spaceK(c, c.userTeamId))}.",
                    style = FoType.small,
                )
                msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
            }
            PositionChips(pos) { pos = it }
            TableHeader("Pos" to 0.55f, "Player" to 3f, (if (wave) "Asks for" else "Price") to 1.3f, end = setOf(2))
        }
        if (list.isEmpty()) item { Text("Nobody at this position is available.", style = FoType.small, modifier = Modifier.padding(16.dp)) }
        items(list, key = { it.id }) { p ->
            val mine = FrontOffice.ownsPosition(c.role, p.position)
            if (wave) {
                val ask = FrontOffice.ask(c, p, c.userTeamId, own = false)
                val offer = c.office.offers[p.id]
                Column {
                    MoneyRow(p, "${p.overall} overall · age ${p.age}" + (if (p.formerClub.isNotEmpty()) " · from ${c.info(p.formerClub).club}" else ""), FrontOffice.money(ask.salaryK),
                        sub = plural(ask.years, "yr")) { if (mine) bid = p.id else msg = "You sign players on your side of the ball. The head coach handles the rest." }
                    if (offer != null) Row(Modifier.fillMaxWidth().background(Fo.CardHi).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Your offer: ${plural(offer.years, "yr")}, ${FrontOffice.money(offer.salaryK)} a year", style = FoType.small.copy(color = Fo.Gold), modifier = Modifier.weight(1f))
                        SmallButton("Withdraw") { act.update { FrontOffice.withdraw(it, p.id) } }
                    }
                }
            } else Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${p.spotLabel} ${p.name}", style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${p.overall} overall · age ${p.age} · ${FrontOffice.money(FrontOffice.streetPriceK(c, p))}" + (p.outReason?.let { " · ${it.lowercase()}" } ?: ""), style = FoType.small)
                }
                if (c.phase != SeasonPhase.OFFSEASON && p.overall < 72) { SmallButton("Practice sq.", enabled = mine) { act.update { msg = FrontOffice.toSquad(it, p.id) ?: "${p.name} joins the practice squad." } }; HGap(6.dp) }
                if (c.offseasonStep != com.pocketcoach.engine.season.OffseasonStep.RESIGN) SmallButton("Sign", enabled = mine) { act.update { msg = FrontOffice.signStreet(it, p.id) ?: "${p.name} signs for one year." } }
            }
            if (!wave) Hairline(Fo.LineSoft)
        }
        item { Gap(24.dp) }
    }
}

// ---------- trades ----------

/** Another club's offer for one of your players. */
@Composable
fun IncomingTradeCard(c: Career, act: HubActions) {
    val t = c.office.incoming ?: return
    var msg by remember(t) { mutableStateOf<String?>(null) }
    Panel("Phone call", highlight = true) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { TeamBadge(c.info(t.teamId), 28.dp); HGap(); Text(t.pitch, style = FoType.body) }
            val p = c.roster.firstOrNull { it.id in t.sendPlayers }
            if (p != null) Text("${p.position.label} ${p.name}: ${p.overall} overall, age ${p.age}, ${dealText(c, p)}.", style = FoType.small, modifier = Modifier.padding(top = 4.dp))
            msg?.let { Text(it, style = FoType.small.copy(color = Fo.Bad)) }
            GmViewLine(c, GmSay.trade(c, t)) { act.update { val m = FrontOffice.answerCall(it, true, insist = true); if (m != "It's a deal.") msg = m } }
            Gap(8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton("Take the deal", Modifier.weight(1f)) { act.update { val m = FrontOffice.answerCall(it, true); if (m != "It's a deal.") msg = m } }
                SmallButton("No thanks", Modifier.weight(1f)) { act.update { FrontOffice.answerCall(it, false) } }
            }
        }
    }
}

@Composable
private fun TradeView(c: Career, act: HubActions, version: Int, back: Screen) {
    var team by rememberSaveable { mutableStateOf(c.teams.firstOrNull { it.id != c.userTeamId && c.info(it.id).division == c.userTeam.division }?.id ?: c.teams.first { it.id != c.userTeamId }.id) }
    var send by rememberSaveable { mutableStateOf(listOf<Int>()) }
    var get by rememberSaveable { mutableStateOf(listOf<Int>()) }
    var sendPicks by rememberSaveable { mutableStateOf(listOf<String>()) }
    var getPicks by rememberSaveable { mutableStateOf(listOf<String>()) }
    var side by rememberSaveable { mutableIntStateOf(1) }
    var answer by remember { mutableStateOf<String?>(null) }
    val open = FrontOffice.tradesOpen(c)
    fun clear() { send = emptyList(); get = emptyList(); sendPicks = emptyList(); getPicks = emptyList() }
    val year = FrontOffice.leagueYear(c)
    val roster = remember(version, team, side) {
        FrontOffice.rosterOf(c, if (side == 0) c.userTeamId else team).filter { it.contractEnd >= year && FrontOffice.ownsPosition(c.role, it.position) }.sortedByDescending { it.overall }
    }
    val picks = remember(version, team, side) {
        Draft.yourPicks(c)
        c.office.picks.filter { it.owner == (if (side == 0) c.userTeamId else team) && it.season <= FrontOffice.nextDraft(c) + 1 }.sortedWith(compareBy({ it.season }, { it.round }))
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IncomingTradeCard(c, act)
                if (!open) Text("The trade deadline (after Week ${FrontOffice.TRADE_DEADLINE}) has passed. Trades open again after the season.", style = FoType.bodyStrong.copy(color = Fo.Gold))
                else Text("Pick a club, tick what you send and what you want back, then make the call. A silly offer ends the call for the week." +
                    (if (c.role != Role.HC) " You trade players on your side of the ball; the head coach handles picks." else ""), style = FoType.small)
            }
            if (open) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    c.teams.filter { it.id != c.userTeamId }.sortedWith(compareBy({ c.info(it.id).division != c.userTeam.division }, { c.info(it.id).club })).forEach { t ->
                        MiniChip(c.info(t.id).abbr, team == t.id, Modifier) { if (team != t.id) { team = t.id; get = emptyList(); getPicks = emptyList(); answer = null } }
                    }
                }
                val info = c.info(team)
                val mine = send.mapNotNull { id -> c.roster.firstOrNull { it.id == id } }
                val theirs = FrontOffice.rosterOf(c, team).filter { it.id in get }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PcCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TeamBadge(info, 26.dp); HGap(8.dp)
                            Column(Modifier.weight(1f)) {
                                Text("${info.club} ${info.nickname}", style = FoType.bodyStrong)
                                Text("${c.ts(team)?.record ?: ""} · cap room ${FrontOffice.money(FrontOffice.spaceK(c, team))}", style = FoType.small)
                            }
                        }
                        val needs = remember(version, team) { Position.entries.filter { FrontOffice.need(FrontOffice.rosterOf(c, team), it) >= 5 } }
                        if (needs.isNotEmpty()) Text("They need: ${needs.joinToString { it.label }}", style = FoType.small.copy(color = Fo.Gold))
                        Gap(6.dp)
                        Text("You send", style = FoType.label)
                        Text((mine.map { "${it.position.label} ${it.name}" } + sendPicks.map { FrontOffice.pickLabel(c, it) }).ifEmpty { listOf("Nothing yet") }.joinToString(", "), style = FoType.body)
                        Gap(4.dp)
                        Text("You get", style = FoType.label)
                        Text((theirs.map { "${it.position.label} ${it.name}" } + getPicks.map { FrontOffice.pickLabel(c, it) }).ifEmpty { listOf("Nothing yet") }.joinToString(", "), style = FoType.body)
                        val give = mine.sumOf { FrontOffice.playerValue(c, it) } + sendPicks.sumOf { k -> c.office.picks.firstOrNull { it.key == k }?.let { FrontOffice.pickValue(c, it) } ?: 0.0 }
                        val want = theirs.sumOf { FrontOffice.playerValue(c, it) } + getPicks.sumOf { k -> c.office.picks.firstOrNull { it.key == k }?.let { FrontOffice.pickValue(c, it) } ?: 0.0 }
                        if (give > 0 || want > 0) {
                            Gap(6.dp)
                            Meter((give * 50 / (want.coerceAtLeast(1.0))).toInt().coerceIn(0, 100), color = if (give >= want * 1.05) Fo.Good else if (give >= want * 0.85) Fo.Gold else Fo.Bad)
                            Text("Your staff: " + when {
                                want <= 0 -> "you're giving something away"
                                give >= want * 1.6 -> "you're overpaying"
                                give >= want * 1.05 -> "they should like this"
                                give >= want * 0.85 -> "close, add a little"
                                give >= want * 0.55 -> "not enough yet"
                                else -> "they'd hang up on you"
                            }, style = FoType.small)
                        }
                    }
                    answer?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
                    val deal = TradeOffer(team, send, get, sendPicks, getPicks)
                    GmViewLine(c, GmSay.trade(c, deal)) { act.update { cc -> val a = FrontOffice.trade(cc, deal, insist = true); answer = a.message; if (a.accepted) clear() } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallButton("Clear", Modifier.weight(1f)) { clear(); answer = null }
                        BigButton("Offer the trade", Modifier.weight(2f), gold = true, enabled = (send.size + get.size + sendPicks.size + getPicks.size) > 0) {
                            act.update { cc -> val a = FrontOffice.trade(cc, deal); answer = a.message; if (a.accepted) clear() }
                        }
                    }
                }
                SubTabs(listOf(1 to "${info.abbr} has", 0 to "You have"), side) { side = it }
            }
        }
        if (open) {
            if (c.role == Role.HC) items(picks, key = { "p${it.key}" }) { pk ->
                val on = pk.key in (if (side == 0) sendPicks else getPicks)
                TickRow(FrontOffice.pickLabel(c, pk.key), "Draft pick", on) {
                    if (side == 0) sendPicks = if (on) sendPicks - pk.key else sendPicks + pk.key else getPicks = if (on) getPicks - pk.key else getPicks + pk.key
                }
            }
            items(roster, key = { "${side}-${it.id}" }) { p ->
                val on = p.id in (if (side == 0) send else get)
                TickRow("${p.spotLabel} ${p.name}", "${p.overall} overall · age ${p.age} · ${dealText(c, p)}", on) {
                    if (side == 0) send = if (on) send - p.id else send + p.id else get = if (on) get - p.id else get + p.id
                }
            }
        }
        if (c.office.wire.isNotEmpty()) {
            item { SectionLabel("Around the league", Modifier.padding(horizontal = 16.dp)) }
            items(c.office.wire.take(15)) { Text("• $it", style = FoType.small, modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp)) }
        }
        item { Gap(24.dp) }
    }
}

@Composable
private fun TickRow(title: String, detail: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(if (on) Fo.CardHi else Color.Transparent).clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = FoType.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(if (on) "✓ In" else "Add", style = FoType.bodyStrong.copy(color = if (on) Fo.Good else LocalAccent.current))
    }
    Hairline(Fo.LineSoft)
}

// ---------- scouting ----------

/** One prospect in a list: media rank, name, position, college, and what your scouts think. */
@Composable
fun ProspectLine(c: Career, p: Player, note: String? = null, onClick: () -> Unit) {
    val r = Draft.report(c, p.id)
    val starred = p.id in c.draft.board
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${p.id + 1}", style = FoType.body.copy(color = Fo.Muted), modifier = Modifier.weight(0.5f))
        Column(Modifier.weight(3f)) {
            Text("${p.spotLabel} ${p.name}" + if (starred) " ★" else "", style = FoType.bodyStrong.copy(color = if (starred) Fo.Gold else Fo.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(note ?: "${p.college} · ${Draft.projection(c, p.id)}", style = FoType.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.weight(1.4f), horizontalAlignment = Alignment.End) {
            Text(r.now, style = FoType.bodyStrong, maxLines = 1)
            Text("could be ${r.ceiling}", style = FoType.small, maxLines = 1)
        }
    }
    Hairline(Fo.LineSoft)
}

@Composable
private fun ScoutingView(c: Career, act: HubActions, version: Int, back: Screen) {
    var pos by rememberSaveable { mutableStateOf<Position?>(null) }
    var board by rememberSaveable { mutableStateOf(false) }
    val s = Draft.state(c)
    val here = if (back is Screen.Hub) Screen.Office(OfficeView.SCOUTING, Screen.Hub(HubTab.OFFICE)) else Screen.Office(OfficeView.SCOUTING, back)
    val list = remember(version, pos, board) {
        val open = Draft.available(c, pos)
        if (board) s.board.mapNotNull { id -> open.firstOrNull { it.id == id } } else open
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (Draft.isDone(c)) Text("The ${c.season + 1} draft is over. Next year's class is ready when the season starts.", style = FoType.bodyStrong)
                else {
                    FigureStrip(
                        Triple("Trips left", "${s.points}", LocalAccent.current),
                        Triple("Your board", "${s.board.size}", Fo.Text),
                        Triple("Your picks", "${Draft.yourPicks(c).count { it.season == c.season + 1 }}", Fo.Text),
                    )
                    Text("The ${c.season + 1} draft class. The first number is how good your scouts think he is now, the second what he could become. Each trip narrows the range.", style = FoType.small)
                    Text(yourPicksLine(c), style = FoType.small.copy(color = Fo.Gold))
                }
                CompPickPanel(c)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallButton("Whole class", Modifier.weight(1f), selected = !board) { board = false }
                    SmallButton("Your board", Modifier.weight(1f), selected = board) { board = true }
                    if (s.points > 0) SmallButton("Staff scout", Modifier.weight(1f)) { act.update { Draft.staffScout(it) } }
                }
                DraftRoadButton(c, act, here, Modifier.fillMaxWidth())
            }
            PositionChips(pos) { pos = it }
            TableHeader("Rank" to 0.5f, "Prospect" to 3f, "Scouts say" to 1.4f, end = setOf(2))
        }
        if (list.isEmpty()) item { Text(if (board) "Star prospects on their page to build your board. Your staff lean toward them on draft night." else "Nobody left here.", style = FoType.small, modifier = Modifier.padding(16.dp)) }
        items(list, key = { it.id }) { p -> ProspectLine(c, p) { act.go(Screen.Prospect(p.id, here)) } }
        item { Gap(24.dp) }
    }
}

/** "Your picks: No. 14, No. 46, No. 78 (from CHI)". */
fun yourPicksLine(c: Career): String {
    val mine = Draft.yourPicks(c).filter { it.season == c.season + 1 }
    if (mine.isEmpty()) return "You have no picks in the ${c.season + 1} draft."
    val about = if (c.phase == SeasonPhase.OFFSEASON) "" else "about "
    return "Your picks: " + mine.joinToString { "$about" + "No. ${Draft.slotOf(c, it)}" + (if (it.comp == Expansion.EXTRA_PICK) " (extra)" else if (it.comp > 0) " (comp)" else if (it.from != c.userTeamId) " (from ${c.info(it.from).abbr})" else "") }.replace(", about ", ", ")
}

/** One draft prospect: the scouting report and what to do about him. */
@Composable
fun ProspectScreen(vm: AppViewModel, id: Int, back: Screen) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    val p = Draft.prospect(c, id) ?: run { GonePage("Prospect", "He's no longer in this draft class.") { vm.go(back) }; return }
    ProspectPage(c, p, vm.hubActions(), back)
}

@Composable
internal fun ProspectPage(c: Career, p: Player, act: HubActions, back: Screen) {
    val s = Draft.state(c)
    val r = Draft.report(c, p.id)
    val gone = s.selections.firstOrNull { it.prospect == p.id }
    var msg by remember(p.id) { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(p.name, onBack = { act.go(back) }, subtitle = "${p.spotLabel} · ${p.college} · age ${p.age}")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            FigureStrip(
                Triple("Media rank", "${p.id + 1}", Fo.Text),
                Triple("Now", r.now, LocalAccent.current),
                Triple("Could be", r.ceiling, Fo.Text),
            )
            Panel("Scouting report", trailing = listOf("Tape only", "One trip", "Two trips", "Fully scouted")[r.level]) {
                KeyValueRow("Projection", Draft.projection(c, p.id))
                Hairline(Fo.LineSoft)
                KeyValueRow("Size", "${p.height / 12}'${p.height % 12}\", ${p.weight} lb")
                Hairline(Fo.LineSoft)
                KeyValueRow("40-yard dash", if (s.combine || r.level >= 1) "${Draft.fortyTime(p)} s" else "Known after a scouting trip")
                val (best, worst) = Draft.strengths(p)
                Hairline(Fo.LineSoft)
                KeyValueRow("Best trait", if (r.level >= 1) best.replaceFirstChar { it.uppercase() } else "Not known yet")
                Hairline(Fo.LineSoft)
                KeyValueRow("Needs work", if (r.level >= 2) worst.replaceFirstChar { it.uppercase() } else "Not known yet")
                if (r.level >= 2 || com.pocketcoach.engine.season.PreDraft.metHim(c, p.id)) {
                    Hairline(Fo.LineSoft)
                    KeyValueRow("Personality", com.pocketcoach.engine.model.Personality.of(p).label)
                }
            }
            if (gone == null) ProspectRoadPanel(c, p)
            val mates = c.roster.filter { it.position == p.position }.sortedByDescending { it.overall }.take(3)
            Panel("Your ${p.position.label} room") {
                mates.forEachIndexed { i, m -> if (i > 0) Hairline(Fo.LineSoft); KeyValueRow("${m.name}, age ${m.age}", "${m.overall}") }
                if (mates.isEmpty()) KeyValueRow("Nobody", "–")
            }
            if (gone != null) Text("Drafted No. ${gone.overall} by ${c.info(gone.teamId).club}.", style = FoType.bodyStrong.copy(color = Fo.Gold))
            msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
        }
        if (gone == null) Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val on = p.id in s.board
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton(if (on) "★ On your board" else "Add to your board", Modifier.weight(1f), selected = on) { act.update { Draft.toggleBoard(it, p.id) } }
                if (on && s.board.indexOf(p.id) > 0) SmallButton("Move up (No. ${s.board.indexOf(p.id) + 1})", Modifier.weight(1f)) { act.update { Draft.moveUp(it, p.id) } }
            }
            ProspectRoadButtons(c, p, act) { msg = it }
            val gmView = if (Draft.yourTurn(c) && s.started) GmSay.pick(c, p.id) else null
            if (gmView != null) GmViewLine(c, gmView) { act.update { msg = Draft.pick(it, p.id, insist = true) }; if (msg == null) act.go(Screen.Offseason) }
            if (gmView != null) BigButton("Draft him with No. ${Draft.currentPick(c)}", Modifier.fillMaxWidth(), gold = true, enabled = !gmView.blocked) {
                act.update { msg = Draft.pick(it, p.id) }
                act.go(Screen.Offseason)
            } else BigButton(if (r.level >= Draft.MAX_LEVEL) "Fully scouted" else "Send a scout (${plural(s.points, "trip")} left)", Modifier.fillMaxWidth(), gold = true, enabled = r.level < Draft.MAX_LEVEL && s.points > 0) {
                act.update { msg = Draft.scout(it, p.id) }
            }
        }
    }
}
