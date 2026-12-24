package com.pocketcoach.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pocketcoach.app.AppViewModel
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.season.CameraAccess
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.Episode
import com.pocketcoach.engine.season.HardKnocks
import com.pocketcoach.engine.season.HardKnocksShow

/** One line on the offseason screens while the cameras are at your camp (nothing in other summers). */
@Composable
internal fun HardKnocksBar(c: Career, open: () -> Unit) {
    val s = HardKnocks.yours(c) ?: return
    val ask = HardKnocks.pending(c)
    PcCard(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), highlight = ask != null, onClick = open) {
        Text("${HardKnocks.TITLE} is at your camp ›", style = FoType.bodyStrong)
        Text(
            when {
                ask != null -> "Episode ${ask.number} is out, and the crew wants an answer."
                s.episodes.isEmpty() -> if (c.role == Role.HC) "Decide how much the cameras see." else "The first episode airs when camp opens."
                else -> "${s.episodes.size} of ${HardKnocks.EPISODES} episodes aired."
            },
            style = FoType.small.copy(color = if (ask != null) Fo.Gold else Fo.Text2),
        )
    }
}

@Composable
fun HardKnocksScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(HardKnocks.TITLE, onBack = { vm.go(Screen.Offseason) }, subtitle = "${c.userTeam.club}, summer ${c.season + 1}")
        HardKnocks.yours(c)?.let { HardKnocksContent(c, it, vm.hubActions()) }
    }
}

/** The show at your camp: the crew's latest request, what it has done to fans and focus, who they follow, and past episodes. */
@Composable
internal fun HardKnocksContent(c: Career, s: HardKnocksShow, act: HubActions) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp)) {
        val latest = s.episodes.lastOrNull()
        if (latest != null) {
            EpisodeCard(latest)
            if (latest.answer < 0) {
                SectionLabel("The crew asks")
                Text(latest.ask, style = FoType.bodyStrong)
                Gap(6.dp)
                latest.choices.forEachIndexed { i, ch ->
                    BigButton(ch.label, Modifier.fillMaxWidth().padding(bottom = 6.dp), sub = ch.effect) { act.update { HardKnocks.answer(it, i) } }
                }
            }
        } else {
            Text("A camera crew follows your training camp this summer. Five episodes: camp, each preseason game and cutdown day.", style = FoType.body)
            Gap(4.dp)
            Text("After each one the crew asks you for something. More cameras win you fans, but they wear on the locker room.", style = FoType.small)
        }
        SectionLabel("So far")
        PcCard(Modifier.fillMaxWidth()) {
            Text("New fans", style = FoType.small)
            Meter((s.buzz).toInt().coerceIn(0, 100), color = Fo.Good)
            Gap(8.dp)
            Text("Distraction", style = FoType.small)
            Meter((s.strain * 2.5).toInt().coerceIn(0, 100), color = Fo.Bad)
            Gap(6.dp)
            Text("On opening day this would add ${HardKnocks.fanGain(s)} to fan mood and cost ${HardKnocks.chemistryCost(s)} chemistry.", style = FoType.small)
        }
        SectionLabel("How much do they see?")
        if (c.role == Role.HC) CameraAccess.entries.forEach { a ->
            PcCard(Modifier.fillMaxWidth().padding(bottom = 6.dp), highlight = s.access == a, onClick = { act.update { HardKnocks.setAccess(it, a) } }) {
                Text(a.label, style = FoType.bodyStrong)
                Text(a.blurb, style = FoType.small)
            }
        } else Text("The head coach decides: ${s.access.label.lowercase()}.", style = FoType.small)
        if (s.cast.isNotEmpty()) Column {
            Gap(8.dp)
            Panel("Who they follow") {
                s.cast.forEachIndexed { i, m ->
                    val p = c.roster.firstOrNull { it.id == m.playerId }
                    PanelRow("${m.position} ${m.name}", detail = m.role.label, status = if (p == null) "No longer here" else if (p.injured) "Hurt" else "${p.overall}", first = i == 0)
                }
            }
        }
        val past = s.episodes.dropLast(1).reversed()
        if (past.isNotEmpty()) {
            SectionLabel("Earlier episodes")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { past.forEach { EpisodeCard(it) } }
        }
        Gap(16.dp)
    }
}

@Composable
private fun EpisodeCard(e: Episode) {
    PcCard(Modifier.fillMaxWidth()) {
        Row { Text("EPISODE ${e.number}", style = FoType.label) }
        Text(e.title, style = FoType.title)
        Gap(4.dp)
        e.scenes.forEach { Text(it, style = FoType.body, modifier = Modifier.padding(vertical = 3.dp)) }
        e.choices.getOrNull(e.answer)?.let {
            Gap(4.dp)
            Text("${if (e.staffAnswered) "Your staff's answer" else "Your answer"}: ${it.label}", style = FoType.small.copy(color = Fo.Gold))
        }
    }
}
