package com.pocketcoach.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketcoach.app.AppViewModel
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.OffseasonStep
import com.pocketcoach.engine.season.Preseason
import com.pocketcoach.engine.season.PreseasonGame
import com.pocketcoach.engine.season.PreseasonLook
import com.pocketcoach.engine.season.plural
import com.pocketcoach.engine.sim.GameSim
import com.pocketcoach.engine.sim.PlayMode
import com.pocketcoach.engine.sim.StarterPlan

/** The offseason calendar strip: every step in order, scrolled to the one you're on. */
@Composable
internal fun OffseasonStrip(current: OffseasonStep) {
    val steps = listOf(
        OffseasonStep.RESIGN to "Re-sign", OffseasonStep.FREE_AGENCY to "Market", OffseasonStep.DRAFT to "Draft",
        OffseasonStep.SUMMER to "Summer", OffseasonStep.CAMP to "Camp", OffseasonStep.PRESEASON to "Preseason", OffseasonStep.CUTS to "Cuts",
    )
    val scroll = rememberScrollState()
    LaunchedEffect(current, scroll.maxValue) {
        if (scroll.maxValue in 1 until Int.MAX_VALUE) scroll.scrollTo(scroll.maxValue * steps.indexOfFirst { it.first == current }.coerceAtLeast(0) / (steps.size - 1))
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.forEach { (s, label) -> MiniChip((if (s.ordinal < current.ordinal) "✓ " else "") + label, s == current, Modifier) {} }
    }
}

@Composable
internal fun ColumnScope.PreseasonStep(vm: AppViewModel, c: Career) {
    PreseasonContent(c, vm.hubActions(), { mode, watch -> vm.startPreseasonGame(mode, watch) }) { vm.offseasonNext() }
}

/** The three preseason games: the next one with your choices for it, and how the players on the bubble are doing. */
@Composable
internal fun ColumnScope.PreseasonContent(c: Career, act: HubActions, play: (PlayMode, Boolean) -> Unit, next: () -> Unit) {
    val s = Preseason.state(c)
    val g = Preseason.nextGame(c)
    val played = s?.games?.count { it.played } ?: 0
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp)) {
        HoldoutCards(c, act, Screen.Offseason)
        if (s != null) Panel("Preseason", trailing = if (played > 0) Preseason.record(s) else "Results don't count") {
            s.games.forEachIndexed { i, game -> GameRow(c, i, game, game === g) }
        }
        if (g != null) NextGame(c, g, act, play)
        val bubble = Preseason.bubble(c)
        if (bubble.isNotEmpty()) {
            SectionLabel(if (g != null) "On the bubble: longer look" else "On the bubble")
            Text(
                if (g != null) "The last players in and the first ones out. Give one a longer look and he goes in first when the starters come out."
                else "Where the last spots stand. You make the cuts next.",
                style = FoType.small,
            )
            Gap(6.dp)
            PcCard(Modifier.fillMaxWidth()) {
                bubble.forEachIndexed { i, (p, safe) ->
                    if (i > 0) Hairline(Fo.LineSoft)
                    PlayerChoice(p, if (safe) "in" else "out", if (safe) Fo.Good else Fo.Bad, lookText(Preseason.look(c, p.id), p)) {
                        if (g != null) (p.id in g.longLook).let { on ->
                            SmallButton(if (on) "Longer look ✓" else "Longer look", selected = on) { act.update { Preseason.toggleLongLook(it, p.id) } }
                        }
                    }
                }
            }
        }
        Gap(10.dp)
    }
    Box(Modifier.padding(14.dp)) {
        val left = (s?.games?.size ?: 0) - played
        BigButton("Go to the final cuts", Modifier.fillMaxWidth(), gold = left == 0, sub = if (left > 0) "Your staff coach the ${if (left == 1) "last game" else "$left games left"}" else null) { next() }
    }
}

private fun lookText(l: PreseasonLook?, p: Player): String {
    val rating = "${p.overall} now, ${p.potential} at his best"
    if (l == null) return rating
    if (l.snaps == 0) return "$rating · hasn't played"
    return "$rating · ${plural(l.snaps, "snap")}" + (l.grade?.let { ", grade $it" } ?: "") + " · ${l.label}" + if (l.line.isNotEmpty()) "\n${l.line}" else ""
}

@Composable
private fun GameRow(c: Career, i: Int, g: PreseasonGame, next: Boolean) {
    val opp = c.info(g.opponentId)
    PanelRow(
        "${if (g.home) "vs" else "at"} ${opp.club}",
        detail = if (g.played) (if (g.hurt.isEmpty()) "No injuries" else "Hurt: " + g.hurt.mapNotNull { id -> c.roster.firstOrNull { it.id == id }?.let { "${it.position.label} ${it.lastName}" } }.joinToString(", ").ifEmpty { "players since released" })
            else "Preseason week ${i + 1}",
        status = if (g.played) Preseason.result(g) else if (next) "Next" else null,
        statusColor = if (g.played && g.us > g.them) Fo.Good else if (g.played && g.us < g.them) Fo.Bad else Fo.Text2,
        first = i == 0,
        leading = { TeamBadge(opp, 28.dp) },
    )
}

@Composable
private fun PlayerChoice(p: Player, tag: String, tagColor: androidx.compose.ui.graphics.Color, detail: String, action: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${p.spotLabel} ${p.name}", style = FoType.bodyStrong, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (tag.isNotEmpty()) { HGap(6.dp); Text(tag.uppercase(), style = FoType.label.copy(color = tagColor)) }
            }
            Text(detail, style = FoType.small)
        }
        HGap(8.dp)
        action()
    }
}

@Composable
private fun NextGame(c: Career, g: PreseasonGame, act: HubActions, play: (PlayMode, Boolean) -> Unit) {
    val opp = c.info(g.opponentId)
    SectionLabel("Next: ${if (g.home) "vs" else "at"} ${opp.club}")
    Text("How long do your starters play?", style = FoType.bodyStrong)
    val hc = Preseason.setsPlan(c)
    if (hc) {
        Gap(6.dp)
        StarterPlan.entries.chunked(2).forEach { row ->
            Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { p -> SmallButton(p.label, Modifier.weight(1f), selected = g.plan == p) { act.update { Preseason.setPlan(it, p) } } }
            }
        }
    } else Text("The head coach's plan: ${g.plan.label.lowercase()}.", style = FoType.body)
    Text("Injuries are real and carry into the season. Starters who hardly play all summer open week 1 a little rusty.", style = FoType.small)
    if (g.plan != StarterPlan.SIT) {
        SectionLabel("Your stars tonight")
        PcCard(Modifier.fillMaxWidth()) {
            Preseason.stars(c).forEachIndexed { i, p ->
                if (i > 0) Hairline(Fo.LineSoft)
                val out = p.id in g.heldOut
                PlayerChoice(p, "", Fo.Text2, "${p.overall} overall" + (Preseason.look(c, p.id)?.let { " · ${plural(it.snaps, "snap")} so far" } ?: "")) {
                    SmallButton(if (out) "Held out" else "Plays", selected = out) { act.update { Preseason.toggleHoldOut(it, p.id) } }
                }
            }
        }
    }
    SectionLabel("Play it")
    val chair = when (c.role) { Role.OC -> "the offense"; Role.DC -> "the defense"; Role.HC -> "your usual side" }
    BigButton("Call the plays", Modifier.fillMaxWidth(), gold = true, sub = "Full game. You call $chair.") { play(PlayMode.FULL, false) }
    Gap(6.dp)
    BigButton("Key moments", Modifier.fillMaxWidth(), sub = "The sim plays routine drives; you take over when it matters.") { play(PlayMode.KEY_MOMENTS, false) }
    Gap(6.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BigButton("Watch it", Modifier.weight(1f), sub = "Staff call both sides") { play(PlayMode.FULL, true) }
        BigButton("Quick sim", Modifier.weight(1f), sub = "Final and box score") { play(PlayMode.QUICK_SIM, true) }
    }
}

/** After a preseason game: who among the players fighting for a job helped himself. */
@Composable
internal fun PreseasonGradesCard(c: Career, sim: GameSim) {
    val team = sim.team(sim.userSide)
    val grades = sim.filmGrades()
    val young = c.roster.filter { it.exp <= 2 && team.snaps(it.id) >= Preseason.MIN_SNAPS && it.id in grades }.sortedByDescending { grades[it.id]!!.grade }
    PcCard(Modifier.fillMaxWidth()) {
        Text("Young players tonight", style = FoType.bodyStrong)
        if (young.isEmpty()) Text("Nobody played enough to tell.", style = FoType.small)
        young.take(5).forEach { p -> KeyValue("${p.spotLabel} ${p.name}", "grade ${grades[p.id]!!.grade}, ${plural(team.snaps(p.id), "snap")}") }
        val low = young.drop(5).lastOrNull()
        if (low != null && grades[low.id]!!.grade < 52) Text("Rough night: ${low.spotLabel} ${low.name} (${grades[low.id]!!.grade}).", style = FoType.small.copy(color = Fo.Bad))
    }
}
