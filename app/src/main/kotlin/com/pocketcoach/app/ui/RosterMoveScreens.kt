package com.pocketcoach.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.FrontOffice
import com.pocketcoach.engine.season.GeneralManagers
import com.pocketcoach.engine.season.GmSay
import com.pocketcoach.engine.season.GmView
import com.pocketcoach.engine.season.Holdout
import com.pocketcoach.engine.season.HoldoutStage
import com.pocketcoach.engine.season.Holdouts
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.WaiverEntry
import com.pocketcoach.engine.season.Waivers
import com.pocketcoach.engine.sim.GameRules

// ---------- waiver wire ----------

/** Players other clubs let go: claim them, then settle the claims (worst record first). */
@Composable
internal fun WaiverView(c: Career, act: HubActions, version: Int) {
    var msg by remember { mutableStateOf<String?>(null) }
    var dropFor by remember { mutableStateOf<Int?>(null) }
    val wire = remember(version) { Waivers.wire(c) }
    val order = remember(version) { Waivers.order(c) }
    val settled = Waivers.settled(c)
    val claims = c.moves.waivers.claims
    val open = c.phase == SeasonPhase.REGULAR
    dropFor?.let { id -> DropDialog(c, id, onClose = { dropFor = null }) { drop -> dropFor = null; act.update { msg = Waivers.claim(it, id, drop) ?: "Claim is in." } } }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FigureStrip(
                    Triple("Your turn", GameRules.ordinal(Waivers.yourPlace(c, order)), LocalAccent.current),
                    Triple("Claims in", "${claims.size}", Fo.Text),
                    Triple("Roster", "${FrontOffice.active(c).size}/${FrontOffice.rosterLimit(c)}", Fo.Text),
                )
                Text(
                    when {
                        !open -> "The waiver wire opens in week 1, after every club has cut down to 53."
                        settled -> "This week's claims are settled. Players let go since then wait for next week."
                        else -> "Clubs with worse records choose first" + (if (c.week <= Waivers.OLD_ORDER_WEEKS) " (last season's, through week ${Waivers.OLD_ORDER_WEEKS})" else "") + ". Win a claim and you take over the player's contract."
                    },
                    style = FoType.small,
                )
                if (open && !settled && wire.isNotEmpty()) BigButton("Settle the claims", Modifier.fillMaxWidth(), gold = true, sub = "Or play your game and it happens before kickoff") {
                    act.update { cc -> val out = Waivers.settle(cc); msg = if (out.isEmpty()) "Settled. You made no claims this week." else null }
                }
                msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
                if (settled && c.moves.waivers.results.isNotEmpty()) Panel("This week's results") {
                    Column(Modifier.padding(12.dp)) { c.moves.waivers.results.forEach { Text("• $it", style = FoType.body) } }
                }
            }
            if (wire.isNotEmpty()) TableHeader("Player" to 3f, (if (settled) "Next week" else "Claim") to 1.3f, end = setOf(1))
        }
        if (open && wire.isEmpty()) item { Text("Nobody is on waivers right now.", style = FoType.body, modifier = Modifier.padding(16.dp)) }
        items(wire, key = { it.first.id }) { (p, e) ->
            WaiverRow(c, p, e, claimed = p.id in claims, canClaim = open && !settled, rivals = remember(version, p.id) { Waivers.rivalsAhead(c, p, order) }) {
                if (p.id in claims) act.update { Waivers.cancel(it, p.id); msg = null }
                else if (FrontOffice.active(c).size + claims.values.count { it == 0 } >= FrontOffice.ROSTER_LIMIT) dropFor = p.id
                else act.update { msg = Waivers.claim(it, p.id) ?: "Claim is in." }
            }
        }
        item { Gap(24.dp) }
    }
}

@Composable
private fun WaiverRow(c: Career, p: Player, e: WaiverEntry, claimed: Boolean, canClaim: Boolean, rivals: Int, onTap: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(if (claimed) Fo.CardHi else Fo.Navy).heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${p.spotLabel} ${p.name}", style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${p.overall} now, ${p.potential} at his best · age ${p.age} · from ${c.info(e.from).abbr}", style = FoType.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val years = e.contractEnd - FrontOffice.leagueYear(c) + 1
            val mine = e.from == c.userTeamId
            Text("${plural(years, "yr")} · ${FrontOffice.money(e.salaryK)} a year" + if (mine) " · you let him go" else if (rivals > 0) " · ${plural(rivals, "club")} ahead of you need${if (rivals == 1) "s" else ""} one" else "",
                style = FoType.small.copy(color = Fo.Muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            c.moves.waivers.claims[p.id]?.takeIf { it != 0 }?.let { d -> c.roster.firstOrNull { it.id == d }?.let { Text("You'd release ${it.spotLabel} ${it.name}", style = FoType.small.copy(color = Fo.Gold), maxLines = 1) } }
        }
        HGap(8.dp)
        SmallButton(if (claimed) "Cancel" else "Claim", selected = claimed, enabled = canClaim && e.from != c.userTeamId && FrontOffice.ownsPosition(c.role, p.position), onClick = onTap)
    }
    Hairline(Fo.LineSoft)
}

/** Your roster is full: who goes if you win the claim? */
@Composable
private fun DropDialog(c: Career, id: Int, onClose: () -> Unit, onPick: (Int) -> Unit) {
    val p = c.league.freeAgents.firstOrNull { it.id == id } ?: return
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Make room for ${p.name}", style = FoType.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Your roster is full. Who would you release for him (${p.spotLabel}, ${p.overall})? He only goes if you win the claim.", style = FoType.small)
                DropChoices(c, id, onPick)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onClose) { Text("CANCEL", style = FoType.label) } },
        containerColor = Fo.Card,
    )
}

@Composable
internal fun DropChoices(c: Career, id: Int, onPick: (Int) -> Unit) {
    val options = Waivers.dropOptions(c, id)
    if (options.isEmpty()) Text("There's nobody you can spare. Open a roster spot first.", style = FoType.body)
    options.forEach { d ->
        val dead = if (d.guaranteedK > 0) ", ${FrontOffice.money(d.guaranteedK)} stays on your cap" else ""
        SmallButton("${d.spotLabel} ${d.name} · ${d.overall}$dead", Modifier.fillMaxWidth()) { onPick(d.id) }
    }
}

// ---------- holdouts ----------

/** Every holdout going on, with what you can do about it. Draws nothing when everyone's here. */
@Composable
fun HoldoutCards(c: Career, act: HubActions, back: Screen, only: Int? = null) {
    // Kept above the list, so the answer that ends a holdout can still be read.
    var msg by remember { mutableStateOf<String?>(null) }
    val open = Holdouts.open(c).filter { only == null || it.playerId == only }
    if (open.isNotEmpty() || msg != null) Gap(8.dp)
    msg?.let { if (open.isEmpty()) Panel("Holdout over", highlight = true) { Text(it, style = FoType.body, modifier = Modifier.padding(12.dp)) } }
    open.forEach { h -> HoldoutCard(c, h, act, back, msg) { msg = it } }
}

@Composable
private fun HoldoutCard(c: Career, h: Holdout, act: HubActions, back: Screen, msg: String?, onMsg: (String?) -> Unit) {
    val p = c.roster.firstOrNull { it.id == h.playerId } ?: return
    var offer by remember(h.playerId) { mutableStateOf(false) }
    if (offer) OfferDialog(c, p, h.ask, { offer = false }) { o -> offer = false; act.update { onMsg(Holdouts.pay(it, p.id, o)) } }
    val out = h.stage == HoldoutStage.OUT
    Panel(if (out) "Holdout" else "Contract trouble", trailing = Holdouts.mood(h), highlight = true) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${p.spotLabel} ${p.name}, ${p.overall} overall", style = FoType.bodyStrong)
            Text(
                when {
                    !out -> "He says he won't come to training camp without a new contract."
                    h.games > 0 -> "He's staying home and has missed ${plural(h.games, "game")}."
                    else -> "He's staying home until he gets a new contract."
                } + " He earns ${FrontOffice.money(p.salaryK)} a year and wants ${plural(h.ask.years, "year")} at ${FrontOffice.money(h.ask.salaryK)}.",
                style = FoType.body,
            )
            Meter(h.resolve, color = if (h.resolve > 35) Fo.Bad else Fo.Gold)
            Text("How dug in he is. It drops the longer he's away without pay." + if (out && c.phase == SeasonPhase.OFFSEASON) " Until then he misses camp and doesn't improve." else "", style = FoType.small.copy(color = Fo.Muted))
            msg?.let { Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
            if (FrontOffice.ownsPosition(c.role, p.position)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton("New contract", Modifier.weight(1f)) { offer = true }
                    SmallButton("Raise to ${FrontOffice.money(Holdouts.raiseK(c, h))}", Modifier.weight(1f), enabled = !h.raiseRefused) { act.update { onMsg(Holdouts.raise(it, p.id)) } }
                }
                if (FrontOffice.tradesOpen(c)) SmallButton("Look for a trade", Modifier.fillMaxWidth()) { act.go(Screen.Office(OfficeView.TRADES, back)) }
                Text("Or do nothing and wait him out.", style = FoType.small.copy(color = Fo.Muted))
            }
        }
    }
}

// ---------- your say with the GM ----------

/** What the GM thinks of a move you're about to make, with the button to insist when he'd block it. Draws nothing when he's fine with it. */
@Composable
fun GmViewLine(c: Career, view: GmView, onInsist: (() -> Unit)?) {
    if (!view.blocked && !view.uneasy) return
    var sure by remember { mutableStateOf(false) }
    val gm = GeneralManagers.state(c).gm
    Column(Modifier.fillMaxWidth().background(Fo.CardHi).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (view.blocked) "GM ${gm.name} will overrule this" else "GM ${gm.name} doesn't love this", style = FoType.bodyStrong.copy(color = if (view.blocked) Fo.Bad else Fo.Gold))
        Text("\"${view.reason}\"", style = FoType.body)
        if (!view.blocked) { if (c.role == Role.HC) Text("He'll allow it, but it costs 2 trust.", style = FoType.small) }
        else {
            val why = GmSay.footDownProblem(c)
            if (why != null) Text("$why.", style = FoType.small)
            else if (onInsist != null) {
                Text("You can insist once a year. It costs ${GmSay.FOOT_DOWN_COST} trust.", style = FoType.small)
                if (!sure) SmallButton("Put your foot down", Modifier.fillMaxWidth()) { sure = true }
                else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton("Never mind", Modifier.weight(1f)) { sure = false }
                    SmallButton("I insist", Modifier.weight(1f)) { sure = false; onInsist() }
                }
            }
        }
    }
}

/** How much of the roster is yours to decide, on the GM page. */
@Composable
fun GmSayCard(c: Career) {
    val level = GmSay.level(c)
    SectionLabel("Your say over the roster")
    PcCard(Modifier.fillMaxWidth()) {
        Text(level.label, style = FoType.title)
        Text(if (c.role == Role.HC) level.blurb else "The GM can overrule your trades. Only a head coach can earn more say.", style = FoType.body)
        if (c.role == Role.HC) {
            Gap(6.dp)
            Meter(GmSay.state(c).points)
            Gap(4.dp)
            Text(GmSay.nextStep(c).replaceFirstChar { it.uppercase() } + ". Good seasons, playoff runs and the GM's trust add to it every year.", style = FoType.small)
            KeyValue("Put your foot down", GmSay.footDownProblem(c) ?: "Ready, once a year")
        }
    }
}
