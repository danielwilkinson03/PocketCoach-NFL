package com.pocketcoach.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketcoach.app.AppViewModel
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.model.Side
import com.pocketcoach.engine.season.Analysis
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.FlexSchedule
import com.pocketcoach.engine.season.RestReport
import com.pocketcoach.engine.season.RestStarters
import com.pocketcoach.engine.season.ScheduledGame
import com.pocketcoach.engine.season.TravelRest
import com.pocketcoach.engine.season.WeekPlanner
import kotlin.math.roundToInt

private fun signed(n: Int) = if (n > 0) "+$n" else if (n < 0) "−${-n}" else "0"

private fun energyShift(n: Int) = if (n == 0) "Normal" else "${signed(n)} energy"

/** "Moved to Sunday night" for a flexed game, or "". */
fun flexTag(c: Career, g: ScheduledGame): String =
    FlexSchedule.moveOf(c, g)?.let { "Moved to ${FlexSchedule.whenText(it.toDate, it.toTime)}" } ?: ""

/** Rest and travel for this week's two clubs: what costs or gives back energy, and flying out early for long trips. */
@Composable
fun RestTravelPanel(c: Career, act: HubActions) {
    val game = c.userGameThisWeek() ?: return
    val oppId = game.opponentOf(c.userTeamId)
    val me = TravelRest.report(c, c.userTeamId, game)
    val them = TravelRest.report(c, oppId, game)
    val moved = flexTag(c, game)
    if (me.lines.isEmpty() && them.lines.isEmpty() && moved.isEmpty()) return
    Panel("Rest and travel", trailing = if (moved.isEmpty()) null else "Flexed", trailingColor = Fo.Gold) {
        if (moved.isNotEmpty()) PanelRow(moved, "The league changed this game's time.", first = true)
        RestRow(c, c.userTeamId, me, first = moved.isEmpty())
        RestRow(c, oppId, them, first = false)
        if (TravelRest.canFlyEarly(c)) {
            val early = TravelRest.flyingEarly(c)
            Hairline(Fo.LineSoft)
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text("When do you fly out?", style = FoType.bodyStrong)
                Text("Going two days early halves what the flight costs you, but you lose prep time: ${WeekPlanner.maxPlanPoints(c) - 1} game plan keys instead of ${WeekPlanner.maxPlanPoints(c)}.", style = FoType.small)
                Gap(8.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton("Usual flight", Modifier.weight(1f), selected = !early) { act.tick(); act.update { TravelRest.setFlyEarly(it, false) } }
                    SmallButton("Fly out early", Modifier.weight(1f), selected = early) { act.tick(); act.update { TravelRest.setFlyEarly(it, true) } }
                }
            }
        }
    }
}

@Composable
private fun RestRow(c: Career, id: String, r: RestReport, first: Boolean) {
    PanelRow(
        c.info(id).club,
        r.lines.joinToString("\n") { it.text }.ifEmpty { "A normal week" },
        status = energyShift(r.energy),
        statusColor = if (r.energy < 0) Fo.Bad else if (r.energy > 0) Fo.Good else Fo.Text2,
        first = first,
    )
}

/** One line for the practice screen when the schedule is working against you, or for you. */
@Composable
fun RestTravelNote(c: Career) {
    val n = TravelRest.userEnergy(c)
    val game = c.userGameThisWeek() ?: return
    if (n == 0) return
    val why = TravelRest.report(c, c.userTeamId, game).lines.filter { it.energy != 0 }.joinToString(". ") { it.text }
    Text("$why. ${energyShift(n)}, already counted." + if (n <= -6) " A lighter week of practice gets some of it back." else "",
        style = FoType.small.copy(color = if (n < 0) Fo.Gold else Fo.Good))
}

/** Home screen row while your seed is locked in the last week, and a warning when the other side is resting its starters. */
@Composable
fun RestStartersPanel(c: Career, act: HubActions) {
    val seed = RestStarters.offered(c)
    val theyRest = RestStarters.opponentRests(c)
    if (seed == 0 && !theyRest) return
    Panel("Nothing left to play for?", highlight = seed > 0 && !c.gameWeek.restDecided) {
        if (seed > 0) {
            val n = RestStarters.sitting(c).size
            PanelRow("You're locked in as the No. $seed seed", if (n == 0) "Rest your starters, or play to win" else "$n starters sit this week",
                status = if (c.gameWeek.restDecided) "Done" else "Needs you", statusColor = if (c.gameWeek.restDecided) Fo.Good else Fo.Gold, first = true) { act.go(Screen.RestStarters) }
        }
        if (theyRest) PanelRow("${c.info(c.userGameThisWeek()!!.opponentOf(c.userTeamId)).club} will rest starters", "Their playoff seed is locked too, so expect a lot of backups.", first = seed == 0)
    }
}

@Composable
fun RestStartersScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    RestStartersContent(c, vm.hubActions())
}

@Composable
fun RestStartersContent(c: Career, act: HubActions) {
    val seed = RestStarters.offered(c)
    val game = c.userGameThisWeek()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Rest your starters", onBack = { act.go(Screen.Hub()) }, subtitle = "Week ${c.week}")
        if (seed == 0 || game == null) {
            Text("Only when your playoff seed is locked going into the last week.", style = FoType.body, modifier = Modifier.padding(16.dp))
            return@Column
        }
        val opp = c.info(game.opponentOf(c.userTeamId))
        val sitting = RestStarters.sitting(c)
        val all = RestStarters.candidates(c)
        val mine = all.filter { WeekPlanner.controlsPosition(c.role, it.position) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("You're the No. $seed seed whatever happens against ${opp.club}." + if (seed == 1) " A first-round bye comes next." else "", style = FoType.body)
            Panel("This week", trailing = "${(Analysis.winChance(c, game) * 100).roundToInt()}% to win") {
                PanelRow("Your starters rest", "No hits, no injuries, and full energy for the playoffs", first = true)
                PanelRow("Then they are rusty", if (seed == 1) "A step slow in their next game, more so after the bye" else "A step slow in their next game")
                PanelRow("${opp.club} takes it personally", if (RestStarters.insulted(c)) "You're sitting ${sitting.size}: they'll come out fired up" else "Sit ${RestStarters.INSULT} or more and they come out fired up")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RestStarters.Plan.entries.forEach { p ->
                    SmallButton(p.label, Modifier.weight(1f), selected = c.gameWeek.restDecided && c.gameWeek.sitting.isEmpty() && p == RestStarters.Plan.NOBODY) { act.tick(); act.update { RestStarters.choose(it, p) } }
                }
            }
            for (side in listOf(Side.OFFENSE, Side.DEFENSE)) {
                val list = all.filter { it.position.side == side }
                if (list.isEmpty()) continue
                val yours = list.first() in mine
                Panel(if (side == Side.OFFENSE) "Offense" else "Defense", trailing = if (yours) "Tap to change" else "Head coach decides") {
                    list.forEachIndexed { i, p ->
                        if (i > 0) Hairline(Fo.LineSoft)
                        val sits = p.id in sitting
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = yours) { act.tick(); act.update { RestStarters.toggle(it, p.id) } }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(p.position.label, style = FoType.label.copy(color = Fo.Muted), modifier = Modifier.width(36.dp))
                            Text(p.name, style = FoType.bodyStrong, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${p.overall}", style = FoType.body, modifier = Modifier.width(36.dp), textAlign = TextAlign.End)
                            Text(if (sits) "Sits" else "Plays", style = FoType.small.copy(color = if (sits) Fo.Gold else Fo.Text2), modifier = Modifier.width(56.dp), textAlign = TextAlign.End)
                        }
                    }
                }
            }
            Text("A 53-man roster can't rest everyone, so only these starters have a backup ready.", style = FoType.small.copy(color = Fo.Muted))
        }
        Box(Modifier.padding(14.dp)) {
            BigButton("Done", Modifier.fillMaxWidth(), gold = true) { act.update { it.gameWeek.restDecided = true }; act.go(Screen.Hub()) }
        }
    }
}
