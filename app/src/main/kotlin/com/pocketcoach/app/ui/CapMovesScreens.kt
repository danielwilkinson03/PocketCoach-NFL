package com.pocketcoach.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.season.CapMoves
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.FrontOffice
import com.pocketcoach.engine.sim.GameRules

/** Pick how much of this year's salary becomes a bonus, and see what it does to every year left on the deal. */
@Composable
fun RestructureDialog(c: Career, p: Player, onClose: () -> Unit, onDo: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Restructure ${p.name}?", style = FoType.title) },
        text = { RestructureBody(c, p, onDo, onClose) },
        confirmButton = {},
        containerColor = Fo.Card,
    )
}

@Composable
internal fun RestructureBody(c: Career, p: Player, onDo: (Int) -> Unit, onClose: () -> Unit) {
    var share by rememberSaveable(p.id) { mutableIntStateOf(100) }
    val plan = CapMoves.plan(c, p, share)
    val year = FrontOffice.leagueYear(c)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Part of this year's salary becomes a bonus he gets today. On the cap, the bonus is spread over ${plural(plan.years, "year")}.", style = FoType.small)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(33 to "A third", 66 to "Two thirds", 100 to "All of it").forEach { (s, label) -> MiniChip(label, share == s, Modifier.weight(1f)) { share = s } }
        }
        KeyValueRow("Cap room you gain now", FrontOffice.money(plan.savesK))
        Hairline(Fo.LineSoft)
        KeyValueRow("$year cap hit", "${FrontOffice.money(p.capHitK)} → ${FrontOffice.money(p.capHitK - plan.savesK)}")
        Hairline(Fo.LineSoft)
        KeyValueRow("Every year after that", "+${FrontOffice.money(plan.laterK)}")
        Text("If you cut or trade him, every bonus dollar not charged yet lands on your cap at once.", style = FoType.small.copy(color = Fo.Gold))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onClose) { Text("CANCEL", style = FoType.label) }
            TextButton(onClick = { onDo(share) }) { Text("RESTRUCTURE", style = FoType.label.copy(color = Fo.Accent)) }
        }
    }
}

/** First-round picks whose fifth-year option has to be answered before draft weekend ends. */
@Composable
fun FifthYearPanel(c: Career, act: HubActions, only: Player? = null) {
    val list = CapMoves.yourOptions(c).filter { only == null || it.id == only.id }
    if (list.isEmpty()) return
    var msg by remember { mutableStateOf<String?>(null) }
    Panel(if (only == null) "Fifth-year options" else "Fifth-year option", highlight = true) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("A first-round pick's club can add a fifth season, fully guaranteed. The answer is due by the end of the draft. If you don't decide, the staff will.", style = FoType.small)
            list.forEach { p ->
                val price = CapMoves.optionPriceK(c, p)
                Text("${p.spotLabel} ${p.name} · ${p.overall} overall · age ${p.age}", style = FoType.bodyStrong)
                Text("${c.season + 2} would cost ${FrontOffice.money(price)}. He'd be worth about ${FrontOffice.money(FrontOffice.marketK(p, c.season + 2))}. " +
                    (if (CapMoves.staffWouldExercise(c, p, price)) "The staff would pick it up." else "The staff would pass."), style = FoType.small)
                if (FrontOffice.ownsPosition(c.role, p.position)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton("Pick it up", Modifier.weight(1f)) { act.update { msg = CapMoves.answerOption(it, p.id, true) } }
                    SmallButton("Decline", Modifier.weight(1f)) { act.update { msg = CapMoves.answerOption(it, p.id, false) } }
                }
            }
            msg?.let { Text(it, style = FoType.small.copy(color = Fo.Gold)) }
        }
    }
}

/** Compensatory picks you have coming for free agents who left this spring. */
@Composable
fun CompPickPanel(c: Career) {
    val mine = CapMoves.compPicks(c).filter { it.teamId == c.userTeamId }.sortedBy { it.round }
    val lost = c.office.moves.any { it.from == c.userTeamId && CapMoves.compRound(it.salaryK, it.season) > 0 }
    if (mine.isEmpty() && !lost) return
    Panel("Compensatory picks on the way") {
        mine.forEachIndexed { i, p ->
            if (i > 0) Hairline(Fo.LineSoft)
            KeyValueRow("Lost ${p.lost.position} ${p.lost.name} to ${c.info(p.lost.to).club}", "${GameRules.ordinal(p.round)} round")
        }
        Text(
            if (mine.isEmpty()) "The free agents you signed cancel out the ones you lost, so nothing is coming."
            else "They'd be added to your ${FrontOffice.leagueYear(c) + 1} draft. Signing other clubs' free agents before the draft can cancel them.",
            style = FoType.small, modifier = Modifier.padding(12.dp),
        )
    }
}
