package com.pocketcoach.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pocketcoach.app.AppViewModel
import com.pocketcoach.app.Screen
import com.pocketcoach.engine.season.Career
import com.pocketcoach.engine.season.HallDay
import com.pocketcoach.engine.season.Inductee
import com.pocketcoach.engine.season.IntroTone
import com.pocketcoach.engine.season.Thanks
import com.pocketcoach.engine.season.Yearbook
import com.pocketcoach.engine.season.plural

private val Bronze = listOf(Color(0xFFD9A066), Color(0xFF8A5A2B), Color(0xFF5C3A1A))
private val Jacket = Color(0xFFD9A62E)
private val JacketDark = Color(0xFFA87A17)

/** The bronze bust on its stand. */
@Composable
fun BronzeBust(height: Dp) = Canvas(Modifier.size(height * 0.8f, height)) {
    val w = size.width; val h = size.height
    val metal = Brush.linearGradient(Bronze, Offset(w * 0.2f, 0f), Offset(w * 0.8f, h))
    drawRoundRect(Color(0xFF2B2B2E), Offset(w * 0.2f, h * 0.86f), Size(w * 0.6f, h * 0.14f), CornerRadius(w * 0.02f))
    drawRect(metal, Offset(w * 0.4f, h * 0.5f), Size(w * 0.2f, h * 0.2f))
    val shoulders = Path().apply {
        moveTo(w * 0.08f, h * 0.86f); cubicTo(w * 0.1f, h * 0.66f, w * 0.3f, h * 0.66f, w * 0.42f, h * 0.6f)
        lineTo(w * 0.58f, h * 0.6f); cubicTo(w * 0.7f, h * 0.66f, w * 0.9f, h * 0.66f, w * 0.92f, h * 0.86f); close()
    }
    drawPath(shoulders, metal)
    drawOval(metal, Offset(w * 0.27f, h * 0.06f), Size(w * 0.46f, h * 0.5f))
    drawOval(Bronze[1], Offset(w * 0.23f, h * 0.26f), Size(w * 0.08f, h * 0.13f)); drawOval(Bronze[2], Offset(w * 0.69f, h * 0.26f), Size(w * 0.08f, h * 0.13f))
    // Hair, brow, nose and mouth, just enough to read as a face.
    val hair = Path().apply { moveTo(w * 0.27f, h * 0.27f); cubicTo(w * 0.27f, 0f, w * 0.73f, 0f, w * 0.73f, h * 0.27f); cubicTo(w * 0.64f, h * 0.13f, w * 0.36f, h * 0.13f, w * 0.27f, h * 0.27f); close() }
    drawPath(hair, Bronze[2])
    val s = w * 0.022f
    drawLine(Bronze[2], Offset(w * 0.36f, h * 0.28f), Offset(w * 0.46f, h * 0.285f), s); drawLine(Bronze[2], Offset(w * 0.54f, h * 0.285f), Offset(w * 0.64f, h * 0.28f), s)
    drawLine(Bronze[2], Offset(w * 0.5f, h * 0.29f), Offset(w * 0.515f, h * 0.39f), s); drawLine(Bronze[2], Offset(w * 0.43f, h * 0.46f), Offset(w * 0.57f, h * 0.46f), s)
}

/** The gold jacket. */
@Composable
fun GoldJacket(height: Dp) = Canvas(Modifier.size(height * 0.9f, height)) {
    val w = size.width; val h = size.height
    fun DrawScope.shape(c: Color, vararg p: Pair<Float, Float>) = drawPath(Path().apply { p.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(w * x, h * y) else lineTo(w * x, h * y) }; close() }, c)
    shape(JacketDark, 0.22f to 0.14f, 0.02f to 0.3f, 0.04f to 0.9f, 0.18f to 0.9f, 0.24f to 0.4f)
    shape(JacketDark, 0.78f to 0.14f, 0.98f to 0.3f, 0.96f to 0.9f, 0.82f to 0.9f, 0.76f to 0.4f)
    shape(Jacket, 0.22f to 0.14f, 0.4f to 0.06f, 0.6f to 0.06f, 0.78f to 0.14f, 0.8f to 0.96f, 0.2f to 0.96f)
    shape(Color(0xFFF2F2F2), 0.4f to 0.06f, 0.6f to 0.06f, 0.5f to 0.54f)
    shape(Color(0xFF2A3350), 0.47f to 0.1f, 0.53f to 0.1f, 0.54f to 0.4f, 0.5f to 0.5f, 0.46f to 0.4f)
    shape(JacketDark, 0.4f to 0.06f, 0.5f to 0.56f, 0.28f to 0.3f, 0.35f to 0.26f)
    shape(JacketDark, 0.6f to 0.06f, 0.5f to 0.56f, 0.72f to 0.3f, 0.65f to 0.26f)
    drawLine(JacketDark, Offset(w * 0.5f, h * 0.56f), Offset(w * 0.5f, h * 0.96f), w * 0.012f)
    drawCircle(Color(0xFF5C3A1A), w * 0.018f, Offset(w * 0.53f, h * 0.64f)); drawCircle(Color(0xFF5C3A1A), w * 0.018f, Offset(w * 0.53f, h * 0.76f))
    // The patch on the chest pocket.
    drawRoundRect(Color(0xFF2A3350), Offset(w * 0.62f, h * 0.42f), Size(w * 0.1f, h * 0.1f), CornerRadius(w * 0.02f))
}

@Composable
private fun OnStage(name: String, sub: String, resume: String) {
    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        BronzeBust(92.dp); HGap(8.dp); GoldJacket(76.dp); HGap(12.dp)
        Column(Modifier.weight(1f)) {
            Text(name, style = FoType.title)
            Text(sub, style = FoType.small)
            Text(resume, style = FoType.small.copy(color = Fo.Gold))
        }
    }
}

// ---------- your former players ----------

@Composable
fun HallDayScreen(vm: AppViewModel) {
    val c = vm.career ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    HallDayContent(c, vm.hubActions()) { vm.go(Screen.Offseason) }
}

@Composable
fun HallDayContent(c: Career, act: HubActions, back: () -> Unit) {
    val list = HallDay.inductees(c)
    val asked = HallDay.askedBy(c)
    val tone = HallDay.toneGiven(c)
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Hall of Fame day", onBack = back, subtitle = "Class of ${HallDay.classNow(c)} · Canton, Ohio")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (list.isEmpty()) Text("Nobody goes in this summer.", style = FoType.body)
            if (asked != null) Panel("${asked.entry.name} asks you to introduce him", highlight = tone == null) {
                if (tone != null) PanelRow(HallDay.introduction(asked, tone), "Your introduction", first = true)
                else IntroTone.entries.forEachIndexed { i, t -> PanelRow(t.label, t.effect, first = i == 0, status = "Say it") { act.update { HallDay.introduce(it, t) } } }
            }
            list.forEach { InducteePanel(c, it) }
            Gap(12.dp)
        }
    }
}

@Composable
private fun InducteePanel(c: Career, who: Inductee) {
    val e = who.entry
    Panel(if (who.yours) "Played for you · ${plural(who.years, "season")}" else c.info(e.teamId).club) {
        OnStage(e.name, "${e.pos} · ${c.info(e.teamId).club} · ${e.years}", e.resume)
        // Your players get the microphone; the others are a line on the program.
        if (who.yours) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            who.speech.forEach { Text("\"$it\"", style = FoType.body) }
        }
    }
}

// ---------- you ----------

@Composable
fun InductionScreen(vm: AppViewModel, s: Screen.Induction) {
    val yb = vm.openYearbook ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    InductionContent(yb, { vm.go(Screen.Yearbook(s.id, s.fresh)) }) { who, thanks -> vm.giveHallSpeech(s.id, who, thanks) }
}

@Composable
fun InductionContent(yb: Yearbook, back: () -> Unit, give: (String, List<Thanks>) -> Unit) {
    val h = yb.hall ?: return
    val names = remember(yb) { HallDay.presenters(yb) }
    var presenter by rememberSaveable { mutableStateOf(h.presenter.ifEmpty { names.first() }) }
    val thanks = remember { mutableStateListOf<Thanks>().apply { addAll(h.thanks) } }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Hall of Fame day", onBack = back, subtitle = "Class of ${h.classOf} · Canton, Ohio")
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Panel(if (h.firstBallot) "Elected on the first ballot" else "Elected", highlight = true) { OnStage("You", yb.years, h.resume) }
            if (h.given) {
                Panel("Introduced by ${h.presenter.replaceFirstChar { it.lowercase() }.takeIf { h.presenter == HallDay.FAMILY } ?: h.presenter}") {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { HallDay.coachSpeech(yb, h.presenter, h.thanks).forEach { Text(it, style = FoType.body) } }
                }
            } else {
                Panel("Who introduces you?") {
                    names.forEachIndexed { i, n ->
                        val p = yb.players.firstOrNull { it.name == n }
                        PanelRow(n, p?.let { "${it.pos} · ${yb.info(it.teamId).club}" }, first = i == 0, status = if (presenter == n) "Chosen" else null, statusColor = Fo.Good) { presenter = n }
                    }
                }
                Panel("Who do you thank?", trailing = "${thanks.size} of ${HallDay.MAX_THANKS}") {
                    Thanks.entries.forEachIndexed { i, t ->
                        PanelRow(t.label, first = i == 0, status = if (t in thanks) "Thanked" else null, statusColor = Fo.Good) { if (t in thanks) thanks.remove(t) else if (thanks.size < HallDay.MAX_THANKS) thanks.add(t) }
                    }
                }
                BigButton("Give the speech", Modifier.fillMaxWidth(), gold = true, enabled = thanks.isNotEmpty()) { give(presenter, thanks.toList()) }
            }
            Gap(12.dp)
        }
    }
}
