package com.pocketcoach.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pocketcoach.app.AppViewModel
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.model.Side
import com.pocketcoach.engine.season.AcceptanceSpeech
import com.pocketcoach.engine.season.Award
import com.pocketcoach.engine.season.AwardResult
import com.pocketcoach.engine.season.BigStage
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.ExtraWeek
import com.pocketcoach.engine.season.FlagDefense
import com.pocketcoach.engine.season.FlagOffense
import com.pocketcoach.engine.season.Honoree
import com.pocketcoach.engine.season.HonorsNight
import com.pocketcoach.engine.season.News
import com.pocketcoach.engine.season.ProBowl
import com.pocketcoach.engine.season.ProBowlState
import com.pocketcoach.engine.season.SkillEvent
import com.pocketcoach.engine.season.SuperBowlWeek
import com.pocketcoach.engine.season.TripStyle
import com.pocketcoach.engine.season.plural

@Composable
private fun Page(title: String, subtitle: String?, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title, onBack = back, subtitle = subtitle)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            content()
            Gap(12.dp)
        }
    }
}

/** Week hub card in Super Bowl week, whoever is in the game: the game, the Pro Bowl Games and NFL Honors. */
@Composable
fun SuperBowlWeekCard(c: Career, act: HubActions, @Suppress("UNUSED_PARAMETER") version: Int) {
    val g = BigStage.superBowl(c) ?: return
    val mine = g.involves(c.userTeamId)
    Panel("Super Bowl week", highlight = true) {
        if (mine) {
            val n = SuperBowlWeek.open(c)
            PanelRow("Get ready for ${c.info(g.opponentOf(c.userTeamId)).club}", "The extra week, the trip and media night", first = true,
                status = if (n > 0) "$n to do" else "Ready", statusColor = if (n > 0) Fo.Gold else Fo.Good) { act.go(Screen.SuperBowlWeek) }
        } else {
            PanelRow("${c.info(g.awayId).club} vs ${c.info(g.homeId).club}", listOf(g.label, News.venueName(g.venue), g.city).filter { it.isNotBlank() }.joinToString(" · "), first = true,
                leading = { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { TeamBadge(c.info(g.awayId), 24.dp); TeamBadge(c.info(g.homeId), 24.dp) } })
        }
        val coach = ProBowl.canCoach(c)
        val last = c.bigStage.proBowls.firstOrNull { it.season == c.season }
        PanelRow("Pro Bowl Games", when {
            last != null -> "${last.winner} ${last.score}"
            coach -> "Your staff was picked to coach the ${c.userTeam.conference}"
            else -> ProBowl.yourPlayers(c).size.let { if (it == 0) "Skills contests and flag football" else "${plural(it, "player")} of yours in it" }
        }, status = if (last != null) "Final" else if (coach) "You coach" else "Watch", statusColor = if (coach) Fo.Gold else Fo.Text2) { act.go(Screen.ProBowl) }
        val total = HonorsNight.show(c).size
        val opened = HonorsNight.opened(c)
        val sealed = HonorsNight.sealed(c)
        PanelRow("NFL Honors", when {
            !sealed -> "Every award has been read out"
            HonorsNight.youAreFinalist(c) -> "You're a finalist"
            else -> "Open the envelopes, the ${Award.MVP.short} last"
        }, status = if (!sealed) "Done" else if (opened > 0) "$opened of $total" else "Tonight", statusColor = if (sealed) Fo.Gold else Fo.Text2) { act.go(Screen.HonorsNight) }
        if (!mine) PanelRow("Your season is over", "Tap Next week when you're ready to see who wins it all.")
    }
}

// ---------- Super Bowl week ----------

@Composable
fun SuperBowlWeekScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    SuperBowlWeekContent(c, vm.hubActions()) { vm.go(Screen.Hub()) }
}

@Composable
fun SuperBowlWeekContent(c: Career, act: HubActions, back: () -> Unit) {
    val g = BigStage.superBowl(c)
    Page(g?.label ?: "Super Bowl week", g?.let { listOf(News.venueName(it.venue), it.city).filter { s -> s.isNotBlank() }.joinToString(", ") }, back) {
        if (g == null || !g.involves(c.userTeamId)) { Text("The Super Bowl is over.", style = FoType.body); return@Page }
        val st = SuperBowlWeek.state(c)
        val open = SuperBowlWeek.canChoose(c)
        Panel("The extra week") {
            ExtraWeek.entries.forEachIndexed { i, o ->
                val can = open && st.extraWeek == null
                PanelRow(o.label, o.blurb, first = i == 0, status = if (st.extraWeek == o) "Chosen" else if (can) "Pick" else null, statusColor = if (st.extraWeek == o) Fo.Good else Fo.Text2,
                    onClick = if (can) ({ act.update { SuperBowlWeek.chooseExtraWeek(it, o) } }) else null)
            }
        }
        Panel("The trip") {
            TripStyle.entries.forEachIndexed { i, o ->
                val can = open && st.trip == null
                PanelRow(o.label, o.blurb, first = i == 0, status = if (st.trip == o) "Chosen" else if (can) "Pick" else null, statusColor = if (st.trip == o) Fo.Good else Fo.Text2,
                    onClick = if (can) ({ act.update { SuperBowlWeek.chooseTrip(it, o) } }) else null)
            }
        }
        val qs = SuperBowlWeek.questions(c)
        Panel("Media night", trailing = "${st.answers.size} of ${qs.size}") {
            st.answers.forEachIndexed { i, a ->
                val q = qs.getOrNull(i) ?: return@forEachIndexed
                PanelRow(q.text, "\"${q.answers[a].quote}\"", first = i == 0)
            }
            val i = st.answers.size
            val q = qs.getOrNull(i)
            if (q != null && open) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Text(q.reporter, style = FoType.small.copy(color = Fo.Gold))
                    Text(q.text, style = FoType.title)
                }
                q.answers.forEachIndexed { k, a -> PanelRow(a.label, a.effect, status = "Say it") { act.update { SuperBowlWeek.answer(it, i, k) } } }
            } else if (SuperBowlWeek.opponentFiredUp(c)) PanelRow("They heard you", "${c.info(g.opponentOf(c.userTeamId)).club} will play fired up.", status = "Careful", statusColor = Fo.Bad)
        }
        Panel("The long halftime") {
            PanelRow("Twice the usual break", "Change 4 parts of the game plan instead of 3, and give a speech and still fix one thing. Tired players get more back. Their staff has the same time.", first = true)
        }
    }
}

// ---------- NFL Honors ----------

@Composable
fun HonorsNightScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    HonorsNightContent(c, vm.hubActions()) { vm.go(Screen.Hub()) }
}

@Composable
private fun NomineeRow(c: Career, h: Honoree, first: Boolean, status: String? = null) {
    val name = if (h.you) "You" else h.name
    PanelRow(name, listOf(h.pos, c.info(h.teamId).club, h.line).filter { it.isNotBlank() }.joinToString(" · "), first = first,
        status = status ?: if (h.teamId == c.userTeamId) "Yours" else null, statusColor = Fo.Gold, leading = { TeamBadge(c.info(h.teamId), 28.dp) })
}

@Composable
fun HonorsNightContent(c: Career, act: HubActions, back: () -> Unit) {
    val show = HonorsNight.show(c)
    val n = HonorsNight.opened(c)
    Page("NFL Honors", "$n of ${show.size} awards read out", back) {
        if (HonorsNight.canSpeak(c)) {
            Panel("Your acceptance speech", highlight = true) {
                AcceptanceSpeech.entries.forEachIndexed { i, s -> PanelRow(s.label, s.effect, first = i == 0, status = "Say it") { act.update { HonorsNight.speak(it, s) } } }
            }
        } else c.bigStage.honors.takeIf { it.season == c.season }?.speech?.let { Panel("Your acceptance speech") { PanelRow("\"${it.quote}\"", first = true) } }
        // The latest winner on top, then the next envelope.
        show.getOrNull(n - 1)?.let { WinnerPanel(c, it, highlight = true) }
        val next = show.getOrNull(n)
        if (next != null && HonorsNight.canWatch(c)) {
            Panel(next.award.label) {
                PanelRow("The finalists", next.award.blurb, first = true)
                HonorsNight.finalists(next).forEach { NomineeRow(c, it, first = false) }
            }
            BigButton("Open the envelope", Modifier.fillMaxWidth(), gold = true) { act.update { HonorsNight.openNext(it) } }
            SmallButton("Skip to the end of the show", Modifier.fillMaxWidth()) { act.update { HonorsNight.finish(it) } }
        } else if (!HonorsNight.sealed(c)) {
            c.honors.hall.filter { it.classOf == c.season + 1 && !it.you }.takeIf { it.isNotEmpty() }?.let { hall ->
                Panel("Hall of Fame class of ${c.season + 1}") {
                    hall.forEachIndexed { i, h -> PanelRow(h.name, listOf(h.pos, c.info(h.teamId).club, h.years).joinToString(" · "), first = i == 0, leading = { TeamBadge(c.info(h.teamId), 28.dp) }) }
                }
            }
        }
        if (n > 1) Panel("Earlier tonight") {
            show.take(n - 1).reversed().forEachIndexed { i, a ->
                PanelRow(if (a.winner.you) "You" else a.winner.name, a.award.label, first = i == 0, leading = { TeamBadge(c.info(a.winner.teamId), 28.dp) },
                    status = if (a.winner.teamId == c.userTeamId) "Yours" else null, statusColor = Fo.Gold)
            }
        }
    }
}

@Composable
private fun WinnerPanel(c: Career, a: AwardResult, highlight: Boolean) {
    Panel(a.award.label, highlight = highlight) {
        NomineeRow(c, a.winner, first = true, status = "Winner")
        HonorsNight.finalists(a).filter { it.key != a.winner.key }.takeIf { it.isNotEmpty() }?.let { l -> PanelRow("Also up for it", l.joinToString(", ") { "${if (it.you) "you" else it.name} (${c.info(it.teamId).abbr})" }) }
    }
}

// ---------- Pro Bowl Games ----------

@Composable
fun ProBowlScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    ProBowlContent(c, vm.hubActions()) { vm.go(Screen.Hub()) }
}

@Composable
fun ProBowlContent(c: Career, act: HubActions, back: () -> Unit) {
    val us = c.userTeam.conference
    val st = ProBowl.state(c)
    Page("Pro Bowl Games", if (ProBowl.selected(c)) "You coach the $us" else "AFC against NFC", back) {
        if (st != null && (st.done || st.skills.isNotEmpty())) ScorePanel(c, st)
        if (!ProBowl.canCoach(c)) {
            if (st?.done != true) {
                Panel("Who coaches") {
                    com.pocketcoach.engine.season.Postseason.CONFERENCES.forEachIndexed { i, conf ->
                        val id = ProBowl.staffClub(c, conf)
                        PanelRow("$conf: the ${c.info(id).club} staff", "Best record among the clubs that lost in the divisional round", first = i == 0, leading = { TeamBadge(c.info(id), 28.dp) })
                    }
                }
                YourPlayersPanel(c)
                if (BigStage.isWeek(c)) BigButton("Watch the games", Modifier.fillMaxWidth(), gold = true) { act.update { ProBowl.finishWithoutYou(it) } }
            } else { SkillsPanel(st); LogPanel(st) }
            return@Page
        }
        val event = ProBowl.nextEvent(c)
        when {
            event != null -> {
                Panel(event.label, trailing = "${(st?.skills?.size ?: 0) + 1} of ${SkillEvent.entries.size}") {
                    PanelRow("Who goes?", "${event.blurb} The winner is worth ${ProBowl.SKILL_POINTS} points.", first = true)
                    ProBowl.candidates(c, us, event).forEach { s ->
                        PanelRow(s.name, "${s.pos.label} · ${c.info(s.teamId).club}", status = "${s.rating(event)}", leading = { TeamBadge(c.info(s.teamId), 28.dp) }) { act.update { ProBowl.playSkill(it, s.name) } }
                    }
                }
                if (st != null) SkillsPanel(st)
            }
            st == null || st.plays == 0 && st.log.isEmpty() && ProBowl.yourCall(c) != null && st.featured.isEmpty() && Side.OFFENSE in ProBowl.yourSides(c) -> {
                Panel("Build the offense around") {
                    ProBowl.targets(c, us).forEachIndexed { i, s ->
                        PanelRow(s.name, "${s.pos.label} · ${c.info(s.teamId).club}", first = i == 0, status = "${s.catching}", leading = { TeamBadge(c.info(s.teamId), 28.dp) }) { act.update { ProBowl.feature(it, s.name) } }
                    }
                }
                if (st != null) SkillsPanel(st)
            }
            ProBowl.yourCall(c) == null -> BigButton("Kick off", Modifier.fillMaxWidth(), gold = true) { act.update { ProBowl.kickOff(it) } }
            else -> CallPanel(c, st, act)
        }
        if (st != null && st.log.isNotEmpty()) LogPanel(st)
        SmallButton("Let your staff finish it", Modifier.fillMaxWidth()) { act.update { ProBowl.simRest(it) } }
    }
}

@Composable
private fun ScorePanel(c: Career, st: ProBowlState) {
    Panel(if (st.done) "Final" else if (ProBowl.nextEvent(c) != null) "Skills contests" else "Flag game · drive ${st.drive / 2 + 1}${if (st.drive >= ProBowl.DRIVES) ", extra time" else " of ${ProBowl.DRIVES / 2}"}", highlight = st.done) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(st.conference, style = FoType.title, modifier = Modifier.weight(1f))
            Text("${st.us}  –  ${st.them}", style = FoType.score)
            Text(ProBowl.other(st.conference), style = FoType.title, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        if (st.done) c.bigStage.proBowls.firstOrNull { it.season == st.season }?.takeIf { it.mvp.isNotEmpty() }?.let {
            PanelRow(it.mvp, "Most valuable player · ${c.info(it.mvpTeam).club}", leading = { TeamBadge(c.info(it.mvpTeam), 28.dp) })
        }
    }
}

@Composable
private fun CallPanel(c: Career, st: ProBowlState, act: HubActions) {
    val offense = st.ourBall
    Panel(if (offense) "Your ball" else "Your defense") {
        if (st.tryNext) {
            PanelRow("Touchdown! Now the try", "Pick your spot.", first = true)
            PanelRow("One point from the 5", "Good about 7 times in 10", status = "Call") { act.update { ProBowl.callTry(it, false) } }
            PanelRow("Two points from the 10", "Good a little less than half the time", status = "Call") { act.update { ProBowl.callTry(it, true) } }
            return@Panel
        }
        val goal = if (st.pastMidfield) ProBowl.FIELD - st.yard else ProBowl.FIELD / 2 - st.yard
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text("${com.pocketcoach.engine.season.Honors.ordinal(st.down)} down · $goal yards to ${if (st.pastMidfield) "the end zone" else "midfield"}", style = FoType.title)
            Gap(8.dp)
            Meter(ProBowl.progress(st))
        }
        if (offense) FlagOffense.entries.forEach { o -> PanelRow(o.label, o.blurb, status = "Call") { act.update { ProBowl.callOffense(it, o) } } }
        else FlagDefense.entries.forEach { d -> PanelRow(d.label, d.blurb, status = "Call") { act.update { ProBowl.callDefense(it, d) } } }
    }
}

@Composable
private fun SkillsPanel(st: ProBowlState) {
    if (st.skills.isEmpty()) return
    Panel("Skills contests") {
        st.skills.forEachIndexed { i, s -> PanelRow(s.event.label, "${s.yours} against ${s.theirs}", first = i == 0, status = if (s.won) "Won" else "Lost", statusColor = if (s.won) Fo.Good else Fo.Bad) }
    }
}

@Composable
private fun LogPanel(st: ProBowlState) {
    Panel(if (st.done) "Play by play" else "Last plays") {
        st.log.reversed().let { if (st.done) it else it.take(5) }.forEachIndexed { i, t -> PanelRow(t.substringAfter(": "), t.substringBefore(": "), first = i == 0) }
    }
}

@Composable
private fun YourPlayersPanel(c: Career) {
    val mine = ProBowl.yourPlayers(c)
    if (mine.isEmpty()) return
    Panel("Your players there") { mine.forEachIndexed { i, s -> PanelRow(s.name, s.pos.label, first = i == 0, status = "${s.overall}") } }
}
