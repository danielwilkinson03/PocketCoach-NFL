package com.pocketcoach.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pocketcoach.app.AppViewModel
import com.pocketcoach.app.HubTab
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.season.GeneralManagers
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.FrontOffice
import com.pocketcoach.engine.season.SeasonPhase
import com.pocketcoach.engine.season.Staff

fun adBack(c: Career): Screen = when (c.phase) {
    SeasonPhase.OFFSEASON -> Screen.Offseason
    SeasonPhase.REVIEW -> Screen.Review
    else -> Screen.Hub(HubTab.CAREER)
}

/** Your general manager: who they are, your standing, this season's demand, any meeting, and the owner option. */
@Composable
fun GeneralManagerScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    GeneralManagerContent(c, onBack = { vm.go(adBack(c)) }, update = { vm.update(it) })
}

/** The screen without the view model (for screenshot tests). */
@Composable
fun GeneralManagerContent(c: Career, onBack: () -> Unit, update: ((Career) -> Unit) -> Unit) {
    val s = GeneralManagers.state(c)
    val ad = s.gm
    val hc = c.role == Role.HC
    var msg by remember { mutableStateOf<String?>(null) }
    var confirmOwner by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("General manager", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)) {
            PcCard(Modifier.fillMaxWidth()) {
                Text(ad.name, style = FoType.title)
                Text("${c.userTeam.club} general manager since ${ad.since} · age ${ad.age(c.season)}", style = FoType.small)
                Text(ad.background, style = FoType.small.copy(color = Fo.Muted))
                Gap(8.dp)
                Text(ad.style.label.uppercase(), style = FoType.label.copy(color = Fo.Gold))
                Text(ad.style.blurb, style = FoType.body)
                Gap(4.dp)
                KeyValue("Cares about", ad.style.cares)
                Gap(6.dp)
                Text("Patience", style = FoType.small)
                Meter(ad.patience, color = Fo.Good)
                Text("Spending", style = FoType.small)
                Meter(ad.generosity, color = Fo.Gold)
            }
            msg?.let { Gap(8.dp); Text(it, style = FoType.bodyStrong.copy(color = Fo.Gold)) }
            GmSayCard(c)
            if (!hc) {
                Gap(8.dp)
                PcCard(Modifier.fillMaxWidth()) {
                    Text("As ${c.role.longLabel}, your boss is the head coach. The GM's meetings and demands go to them.", style = FoType.small)
                }
            } else {
                SectionLabel("Your standing")
                PcCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("GM's trust in you", style = FoType.body, modifier = Modifier.weight(1f))
                        Text("${s.confidence}", style = FoType.title.copy(color = trustColor(s.confidence)))
                    }
                    Meter(s.confidence, color = trustColor(s.confidence))
                    Gap(4.dp)
                    Text(trustLine(s.confidence, s.stoodBySeason != 0), style = FoType.small)
                    Gap(6.dp)
                    KeyValue("Staff budget", FrontOffice.money(Staff.budgetK(c)))
                    KeyValue("Hot seat moves", when {
                        GeneralManagers.pressure(c) >= 1.12 -> "faster than normal"
                        GeneralManagers.pressure(c) <= 0.9 -> "slower than normal"
                        else -> "at a normal pace"
                    })
                }
                s.demand?.takeIf { it.season == c.season }?.let { d ->
                    SectionLabel("This season's demand")
                    PcCard(Modifier.fillMaxWidth(), highlight = d.accepted && d.met == null) {
                        Text(d.text, style = FoType.bodyStrong)
                        Text(
                            when {
                                !d.accepted -> "You pushed back, so it doesn't count."
                                d.met == true -> "Delivered."
                                d.met == false -> "Missed."
                                else -> GeneralManagers.demandProgress(c, d)
                            },
                            style = FoType.small.copy(color = if (d.met == false) Fo.Bad else if (d.met == true) Fo.Good else Fo.Text2),
                        )
                    }
                }
                s.meeting?.let { m ->
                    SectionLabel(m.kind.label)
                    PcCard(Modifier.fillMaxWidth(), highlight = true) {
                        Text(m.intro, style = FoType.body)
                    }
                    m.topics.forEachIndexed { ti, t ->
                        Gap(6.dp)
                        PcCard(Modifier.fillMaxWidth(), highlight = t.answered == null) {
                            Text(t.prompt, style = FoType.bodyStrong)
                            Gap(6.dp)
                            val picked = t.answered
                            if (picked != null) {
                                Text("You: ${t.choices[picked].label}", style = FoType.bodyStrong.copy(color = Fo.Gold))
                                Text(t.result, style = FoType.small)
                            } else t.choices.forEachIndexed { ci, ch ->
                                SmallButton(ch.label, Modifier.fillMaxWidth().padding(vertical = 3.dp), enabled = ch.enabled) {
                                    update { msg = GeneralManagers.answer(it, ti, ci) }
                                }
                                Text(if (ch.enabled) ch.effect else ch.why, style = FoType.small.copy(color = if (ch.enabled) Fo.Text2 else Fo.Muted),
                                    modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
                            }
                        }
                    }
                    Gap(8.dp)
                    SmallButton("End the meeting", Modifier.fillMaxWidth()) { update { GeneralManagers.skip(it) } }
                    Text("Anything you leave unanswered changes nothing.", style = FoType.small.copy(color = Fo.Muted), modifier = Modifier.padding(top = 4.dp))
                }
                SectionLabel("Go over the GM's head")
                PcCard(Modifier.fillMaxWidth()) {
                    val why = GeneralManagers.ownerProblem(c)
                    Text("Ask the owner to replace the GM. Once per job, after the season.", style = FoType.small)
                    Gap(6.dp)
                    if (why != null) Text(why + ".", style = FoType.small.copy(color = Fo.Muted))
                    else if (!confirmOwner) {
                        SmallButton("Go to the owner (${GeneralManagers.ownerChance(c)}% chance)", Modifier.fillMaxWidth()) { confirmOwner = true }
                    } else {
                        Text("If the owner sides with the GM, your hot seat jumps 20 and the GM's trust is gone. Go ahead?", style = FoType.bodyStrong)
                        Gap(6.dp)
                        Row {
                            SmallButton("Not now", Modifier.weight(1f)) { confirmOwner = false }
                            HGap()
                            SmallButton("Do it", Modifier.weight(1f)) {
                                confirmOwner = false
                                update { msg = GeneralManagers.goToOwner(it).first() }
                            }
                        }
                    }
                }
            }
            if (s.log.isNotEmpty()) {
                SectionLabel("Recent history")
                PcCard(Modifier.fillMaxWidth()) {
                    s.log.take(8).forEach { Text("• $it", style = FoType.small) }
                }
            }
        }
    }
}

private fun trustColor(v: Int) = if (v >= 60) Fo.Good else if (v >= 30) Fo.Gold else Fo.Bad

private fun trustLine(v: Int, usedSave: Boolean) = when {
    v >= 75 && !usedSave -> "Strong. If the owner ever wants you gone, the GM would stand by you once."
    v >= 60 -> "Good. Budget asks are likely to be heard."
    v >= 30 -> "Steady, but not unconditional."
    v > 10 -> "Shaky. You can't push back on demands, and an extension is off the table."
    else -> "Gone. With a hot seat, this GM will fire you even if your goals alone wouldn't."
}

/** One line for the Career tab card. */
fun adLine(c: Career): String = GeneralManagers.line(c)
