package com.pocketcoach.engine.season

import com.pocketcoach.engine.data.DataPackLoader
import com.pocketcoach.engine.model.Morale
import com.pocketcoach.engine.model.Personality
import com.pocketcoach.engine.model.Player
import com.pocketcoach.engine.model.Position
import com.pocketcoach.engine.model.Role
import com.pocketcoach.engine.model.personality
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt
import kotlin.random.Random

/** How much the head coach lets the crew see. More access means more fans and more distraction. */
@Serializable
enum class CameraAccess(val label: String, val blurb: String, val buzz: Double, val strain: Double) {
    TIGHT("Keep it tight", "Practice and games only. Less noise, fewer new fans.", 0.6, 0.55),
    STANDARD("The usual", "Meetings and meals too, with your say on what airs.", 1.0, 1.0),
    ALL("All access", "Every door open. Fans love it, and the locker room feels it.", 1.4, 1.45),
}

/** Why the show follows a player. */
@Serializable
enum class CastRole(val label: String) {
    STAR("The star"), ROOKIE("The rookie"), LONG_SHOT("The long shot"), CHARACTER("The character"), VETERAN("The old hand")
}

@Serializable
class CastMember(val playerId: Int, val role: CastRole, val name: String, val position: String)

@Serializable
class CameraChoice(val label: String, val effect: String, val buzz: Int, val strain: Int, /** Steps his morale moves: 1 up, -1 down. */ val morale: Int = 0)

@Serializable
class Episode(
    val number: Int,
    val title: String,
    /** What aired, one scene a line. */
    val scenes: List<String>,
    /** What the crew asks you before the next one. */
    val ask: String,
    val choices: List<CameraChoice>,
    val playerId: Int? = null,
    val key: String = "",
    /** Your answer (-1 = not yet). */
    var answer: Int = -1,
    var staffAnswered: Boolean = false,
)

/** One summer's show. When it follows another club, only [clubId] matters. */
@Serializable
class HardKnocksShow(
    /** The summer it is filmed (the season that follows it). */
    val year: Int,
    val clubId: String,
    var access: CameraAccess = CameraAccess.STANDARD,
    val cast: MutableList<CastMember> = mutableListOf(),
    val episodes: MutableList<Episode> = mutableListOf(),
    /** New fans won so far, and how much the cameras are wearing on the team. */
    var buzz: Double = 0.0,
    var strain: Double = 0.0,
    /** What it all added up to, written on opening day. */
    val finale: MutableList<String> = mutableListOf(),
)

/**
 * The training camp show. It follows one club each summer, so yours only gets it in some years: never in the eight
 * summers after its last turn and never in a new head coach's first camp (the league's real rules). The summers the real league
 * has already announced follow the real clubs. Five episodes are built from your own players: camp, each preseason game
 * and cutdown day. After each the crew asks you for something, and on opening day the fans and the locker room settle up.
 */
object HardKnocks {
    const val TITLE = "Hard Knocks"
    const val EPISODES = 5
    /** Summers a club is left alone after its turn. */
    const val REST_YEARS = 8
    /** Chance the crew picks your club in a summer it is allowed to. */
    const val YOUR_CHANCE = 0.22

    private val realShows: Map<Int, List<String>> by lazy {
        DataPackLoader.text("hard_knocks.json")?.let { t ->
            Json.parseToJsonElement(t).jsonObject.getValue("summers").jsonObject.entries.associate { (y, l) -> y.toInt() to l.jsonArray.map { it.jsonPrimitive.content } }
        }.orEmpty()
    }

    /** This summer's show, whoever it follows. */
    fun show(c: Career): HardKnocksShow? = c.summerCamp.show?.takeIf { it.year == c.season + 1 && c.phase == SeasonPhase.OFFSEASON }

    /** The show, when it follows your club. */
    fun yours(c: Career): HardKnocksShow? = show(c)?.takeIf { it.clubId == c.userTeamId }

    fun pending(c: Career): Episode? = yours(c)?.episodes?.firstOrNull { it.answer < 0 }

    /** Did the show follow [club] in one of the eight summers before [year]? */
    private fun recently(c: Career, club: String, year: Int) = (year - REST_YEARS until year).any { y ->
        c.summerCamp.pastShows[y] == club || club in realShows[y].orEmpty()
    }

    private fun firstYearCoach(c: Career, club: String): Boolean =
        if (club == c.userTeamId && c.role == Role.HC) c.history.lastOrNull().let { it == null || it.teamId != club || it.role != Role.HC }
        else (League.club(c, club)?.coachYears ?: 1) == 0

    /** Can the league pick this club for the summer of [year]? */
    fun eligible(c: Career, club: String, year: Int = c.season + 1): Boolean = !recently(c, club, year) && !firstYearCoach(c, club)

    /** After the draft: the crew picks its club for this summer. */
    fun choose(c: Career) {
        val year = c.season + 1
        if (c.summerCamp.show?.year == year) return
        val known = realShows[year]?.firstOrNull { id -> c.teams.any { it.id == id } }
        val rng = Random(c.worldSeed * 173 + year * 9_973L)
        val roll = rng.nextDouble()
        val club = known ?: if (eligible(c, c.userTeamId) && roll < YOUR_CHANCE) c.userTeamId
            else c.teams.map { it.id }.filter { it != c.userTeamId }.let { all -> all.filter { eligible(c, it) }.ifEmpty { all } }.random(rng)
        c.summerCamp.show = HardKnocksShow(year, club)
        c.summerCamp.pastShows[year] = club
        val name = c.info(club).club
        if (club == c.userTeamId) {
            c.news.add(0, "$TITLE is coming to ${c.userTeam.city}: the cameras follow your training camp this summer.")
            News.yourTeam(c, "$TITLE picks $name", "A camera crew moves in for training camp. Expect more fans, more questions and a lot of microphones.", big = true)
        } else c.news.add(0, "$TITLE will follow $name through training camp this summer.")
    }

    fun setAccess(c: Career, a: CameraAccess) { if (c.role == Role.HC) yours(c)?.access = a }

    // ---------- the cast ----------

    private fun cast(c: Career): List<CastMember> {
        val out = mutableListOf<CastMember>()
        fun add(role: CastRole, p: Player?) { if (p != null && out.none { it.playerId == p.id }) out += CastMember(p.id, role, p.name, p.spotLabel) }
        // Kickers and punters rarely carry an episode.
        val healthy = c.roster.filter { !it.injured && !it.reserve && it.position != Position.K && it.position != Position.P }
        fun free() = healthy.filter { p -> out.none { it.playerId == p.id } }
        add(CastRole.STAR, healthy.maxByOrNull { it.overall })
        add(CastRole.ROOKIE, free().filter { it.exp <= 0 && it.draftPick > 0 }.minByOrNull { it.draftPick })
        val safe = League.bestRoster(FrontOffice.active(c)).map { it.id }.toSet()
        // The one viewers fall for: undrafted or a late pick, not on the 53 yet but close.
        add(CastRole.LONG_SHOT, free().filter { it.id !in safe && it.exp <= 1 && it.draftPick !in 1..150 }.maxByOrNull { League.keepValue(it) }
            ?: free().filter { it.exp <= 1 }.minByOrNull { it.overall })
        add(CastRole.CHARACTER, free().filter { it.personality in setOf(Personality.DIVA, Personality.HOTHEAD, Personality.LEADER) }.maxByOrNull { it.overall })
        add(CastRole.VETERAN, free().filter { it.age >= 30 }.maxByOrNull { it.age * 100 + it.overall })
        return out
    }

    private fun member(c: Career, s: HardKnocksShow, role: CastRole): Player? =
        s.cast.firstOrNull { it.role == role }?.let { m -> c.roster.firstOrNull { it.id == m.playerId } }

    // ---------- the episodes ----------

    /** Camp opens: the crew picks who to follow, and the first episode airs. */
    fun campOpens(c: Career) {
        val s = yours(c) ?: return
        if (s.episodes.isNotEmpty()) return
        s.cast += cast(c)
        val scenes = mutableListOf("The gates open, and there are cameras on every field.")
        member(c, s, CastRole.STAR)?.let { scenes += "${it.position.label} ${it.name} arrives first and heads straight for the weight room." }
        member(c, s, CastRole.ROOKIE)?.let { scenes += "Rookie ${it.lastName}${if (it.college.isNotEmpty()) " (${it.college})" else ""} has to sing in front of the whole team. It does not go well." }
        member(c, s, CastRole.LONG_SHOT)?.let { scenes += "${it.position.label} ${it.name} calls home: \"I just need one good night.\"" }
        air(c, s, "Camp opens", scenes)
    }

    /** After preseason game [index] (0 to 2). */
    fun afterGame(c: Career, index: Int) {
        val s = yours(c) ?: return
        if (s.episodes.size != index + 1) return
        val g = Preseason.state(c)?.games?.getOrNull(index) ?: return
        val opp = c.info(g.opponentId)
        val scenes = mutableListOf("Game night ${if (g.home) "against" else "at"} ${opp.club}: " + when {
            g.us > g.them -> "a win, ${g.us}-${g.them}, and a loud locker room."
            g.us < g.them -> "a loss, ${g.them}-${g.us}, and nobody says much on the way home."
            else -> "a tie, ${g.us}-${g.them}. Nobody is sure how to feel."
        })
        val safe = League.bestRoster(FrontOffice.active(c)).map { it.id }.toSet()
        member(c, s, CastRole.LONG_SHOT)?.let { p ->
            val line = g.lines[p.id]
            scenes += when {
                p.id in g.hurt -> "${p.name} goes down, and the camera stays on his face the whole way to the sideline."
                line != null -> "${p.name} gets his shot: $line."
                (g.snaps[p.id] ?: 0) > 0 -> "${p.name} plays ${plural(g.snaps[p.id]!!, "snap")} and asks a coach how he did."
                else -> "${p.name} never gets in and sits alone at his locker."
            } + if (p.id in safe) " The staff have him on the team today." else " He is still outside the 53."
        }
        s.cast.filter { it.role != CastRole.LONG_SHOT }.mapNotNull { m -> c.roster.firstOrNull { it.id == m.playerId } }.filter { it.id in g.lines }
            .maxByOrNull { g.grades[it.id] ?: 0 }?.let { scenes += "${it.position.label} ${it.name}: ${g.lines[it.id]}." }
        c.roster.filter { it.id in g.hurt }.maxByOrNull { it.overall }?.takeIf { p -> s.cast.none { it.playerId == p.id } }
            ?.let { scenes += "The trainers look at ${it.position.label} ${it.name}. The crew turns the sound off." }
        air(c, s, listOf("First lights", "Dress rehearsal", "Last chance")[index], scenes)
    }

    /** The final cut to 53: the episode everybody watches. */
    fun cutdownDay(c: Career) {
        val s = yours(c) ?: return
        if (s.episodes.isEmpty() || s.episodes.any { it.number == EPISODES }) return
        settle(c)
        val over = FrontOffice.active(c).size - FrontOffice.ROSTER_LIMIT
        val scenes = mutableListOf(if (over > 0) "${plural(over, "player")} will be told to bring their playbooks." else "The roster is set, and the building goes quiet.")
        member(c, s, CastRole.LONG_SHOT)?.let { scenes += "${it.name} hasn't slept. His phone is face down on the table." }
        member(c, s, CastRole.VETERAN)?.let { scenes += "${it.name}, ${it.age}, has been through ${it.exp.coerceAtLeast(1)} of these. \"It never gets easier.\"" }
        s.episodes += Episode(EPISODES, "Cutdown day", scenes, "The crew wants to film the meetings where you let players go.", listOf(
            CameraChoice("Let them film", "Unforgettable TV. Hard on everyone in the room.", 14, 8),
            CameraChoice("Only with his say-so", "A few honest goodbyes.", 7, 2),
            CameraChoice("Close the door", "The players will remember it.", 0, -4),
        ), key = "cuts")
    }

    private fun air(c: Career, s: HardKnocksShow, title: String, scenes: List<String>) {
        settle(c)
        val number = s.episodes.size + 1
        val used = s.episodes.map { it.key }.toSet()
        val rng = Random(c.worldSeed * 179 + s.year * 97L + number)
        val e = asks(c, s).filter { it.key !in used }.let { it.randomOrNull(rng) } ?: return
        s.episodes += Episode(number, title, scenes, e.ask, e.choices, e.playerId, e.key)
        s.buzz += 4 * s.access.buzz
        s.strain += 2 * s.access.strain
    }

    private class Ask(val key: String, val ask: String, val choices: List<CameraChoice>, val playerId: Int? = null)

    private fun asks(c: Career, s: HardKnocksShow): List<Ask> {
        val out = mutableListOf<Ask>()
        member(c, s, CastRole.STAR)?.let { p ->
            out += Ask("mic", "They want ${p.name} to wear a microphone in practice all week.", listOf(
                CameraChoice("Wire him up", "Great TV, and he's a step less focused.", 10, 5),
                CameraChoice("One practice only", "A taste of it.", 5, 1),
                CameraChoice("Leave him alone", "He thanks you for it.", 0, -1, 1),
            ), p.id)
        }
        member(c, s, CastRole.CHARACTER)?.let { p ->
            out += when (p.personality) {
                Personality.LEADER -> Ask("leader", "${p.name} gave a speech in a players-only meeting. The crew has it on tape.", listOf(
                    CameraChoice("Air all of it", "Fans get goosebumps. Some players wanted it kept private.", 10, 4),
                    CameraChoice("Ask him first", "He picks the best minute.", 6, -1, 1),
                    CameraChoice("Keep it private", "What's said in the room stays there.", 0, -4),
                ), p.id)
                Personality.DIVA -> Ask("diva", "${p.name} wants his own segment: his cars, his closet, his chef.", listOf(
                    CameraChoice("Give him the hour", "He loves it. The rest of the room rolls its eyes.", 11, 6, 1),
                    CameraChoice("Two minutes, after practice", "Everyone can live with that.", 5, 2),
                    CameraChoice("Football only", "He sulks. The room respects it.", 0, -2, -1),
                ), p.id)
                else -> Ask("scuffle", "${p.name} and a teammate threw punches in a drill, and the crew filmed it.", listOf(
                    CameraChoice("Let it air", "It's all over the internet by morning.", 13, 7, -1),
                    CameraChoice("Air it with the handshake", "The fight, and how it ended.", 6, 2),
                    CameraChoice("Have it cut", "You use your say on this one.", 0, -1, 1),
                ), p.id)
            }
        }
        member(c, s, CastRole.LONG_SHOT)?.let { p ->
            out += Ask("long_shot", "They want you to tell ${p.name} where he stands, on camera.", listOf(
                CameraChoice("Tell him straight", "Honest, and the whole country is rooting for him now.", 10, 3),
                CameraChoice("Encourage him", "He walks out taller.", 6, 1, 1),
                CameraChoice("Talk to him in private", "Some things aren't for TV.", 0, -2, 1),
            ), p.id)
        }
        member(c, s, CastRole.ROOKIE)?.let { p ->
            out += Ask("rookie_show", "The rookies are putting on their talent show, and ${p.name} does an impression of you.", listOf(
                CameraChoice("Join in on stage", "The clip everyone shares.", 10, 2, 1),
                CameraChoice("Laugh from the back", "A good night for everyone.", 6, 0),
                CameraChoice("Lights out at ten", "Back to work.", 0, -1, -1),
            ), p.id)
        }
        member(c, s, CastRole.VETERAN)?.let { p ->
            out += Ask("veteran", "${p.name} may be in his last camp. They want to film him at home with his family.", listOf(
                CameraChoice("Give him the day off for it", "A beautiful piece, and a missed practice.", 9, 3, 1),
                CameraChoice("After practice", "He makes it work.", 5, 1),
                CameraChoice("Not during camp", "He understands.", 0, -1),
            ), p.id)
        }
        out += Ask("speech", "They want your big team speech, start to finish.", listOf(
            CameraChoice("Give them a show", "Quoted all over the country. Players wonder who it was for.", 11, 5),
            CameraChoice("Just coach", "They film what they film.", 6, 1),
            CameraChoice("No cameras in the meeting", "The team gets the real you.", 0, -3),
        ))
        return out
    }

    /** Your answer to the crew's latest request. */
    fun answer(c: Career, choice: Int, byStaff: Boolean = false) {
        val s = yours(c) ?: return
        val e = pending(c) ?: return
        val pick = e.choices.getOrNull(choice) ?: return
        e.answer = choice
        e.staffAnswered = byStaff
        s.buzz += pick.buzz * s.access.buzz
        // Calming things down works the same however many cameras there are.
        s.strain = (s.strain + if (pick.strain > 0) pick.strain * s.access.strain else pick.strain.toDouble()).coerceAtLeast(0.0)
        if (pick.morale != 0) c.roster.replaceAll { p ->
            if (p.id != e.playerId) p else p.copy(morale = Morale.entries[(p.morale.ordinal - pick.morale).coerceIn(0, 2)])
        }
    }

    /** The public relations staff take the middle road on anything you left open. */
    private fun settle(c: Career) { while (pending(c) != null) answer(c, 1, byStaff = true) }

    /** Fan mood and chemistry the summer is worth if it ended now. */
    fun fanGain(s: HardKnocksShow): Int = (s.buzz / 6).roundToInt().coerceIn(0, 12)
    fun chemistryCost(s: HardKnocksShow): Int = (s.strain / 4).roundToInt().coerceIn(0, 9)
    /** Season tickets sold on top, in percent. */
    fun ticketGain(s: HardKnocksShow): Double = (s.buzz * 0.04).coerceIn(0.0, 4.0)

    /** Opening day: the last episode has aired. The fans, the ticket office and the locker room settle up. */
    fun finale(c: Career) {
        val s = c.summerCamp.show?.takeIf { it.year == c.season && it.clubId == c.userTeamId && it.finale.isEmpty() } ?: return
        if (s.episodes.isEmpty()) return
        s.episodes.filter { it.answer < 0 }.forEach { e ->
            // Cutdown day left open: the staff only film players who agree.
            e.answer = 1; e.staffAnswered = true
            s.buzz += e.choices[1].buzz * s.access.buzz; s.strain += e.choices[1].strain * s.access.strain
        }
        s.cast.firstOrNull { it.role == CastRole.LONG_SHOT }?.let { m ->
            if (c.roster.any { it.id == m.playerId }) {
                s.buzz += 8
                c.roster.replaceAll { if (it.id == m.playerId) it.copy(morale = Morale.HAPPY) else it }
                s.finale += "${m.name} made the team. The call home was the last scene of the summer."
            } else if (FrontOffice.squad(c).any { it.name == m.name }) s.finale += "${m.name} was cut, then brought back on the practice squad. His story isn't over."
            else s.finale += "${m.name} was let go. Fans of the show wanted a different ending."
        }
        val fans = fanGain(s); val cost = chemistryCost(s)
        Fans.cameras(c, fans, "A summer on $TITLE")
        c.chemistry = (c.chemistry - cost).coerceIn(0, 100)
        val t = Tickets.state(c)
        val before = t.seasonTickets
        t.seasonTickets = (before * (1 + ticketGain(s) / 100)).roundToInt().coerceAtMost(maxOf(before, (Tickets.capacityFor(c, c.userTeamId) * 0.95).roundToInt()))
        val sold = t.seasonTickets - before
        s.finale += "The show won you new fans" + (if (sold > 0) " and sold ${"%,d".format(sold)} more season ticket${if (sold == 1) "" else "s"}." else ".")
        s.finale += when { cost >= 6 -> "The cameras wore the locker room down."; cost >= 2 -> "The locker room is glad to have its building back."; else -> "The locker room hardly noticed the cameras." }
        c.news.add(0, "$TITLE wraps: " + s.finale.first())
        News.yourTeam(c, "The cameras leave ${c.userTeam.city}", s.finale.joinToString(" "), big = true)
    }
}
