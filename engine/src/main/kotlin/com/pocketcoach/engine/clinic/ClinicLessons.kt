package com.pocketcoach.engine.clinic

import com.pocketcoach.engine.season.GmStyle
import com.pocketcoach.engine.season.Award
import com.pocketcoach.engine.season.FacilityArea
import com.pocketcoach.engine.sim.DefCall
import com.pocketcoach.engine.sim.DefTendency
import com.pocketcoach.engine.sim.Formation
import com.pocketcoach.engine.clinic.ClinicField.look
import com.pocketcoach.engine.clinic.ClinicVisual.DefArt
import com.pocketcoach.engine.clinic.ClinicVisual.Field
import com.pocketcoach.engine.clinic.ClinicVisual.OffArt
import com.pocketcoach.engine.clinic.ClinicVisual.Table

/**
 * Every lesson in the coach's clinic, in teaching order.
 *
 * HOW TO ADD A LESSON when a feature lands: append a [ClinicLesson] to the right chapter below with a
 * new, never-reused id. Keep pages short (2 to 4 sentences each, plain English) and end with one or two
 * quiz questions. Players who already finished the clinic see the new lesson tagged NEW.
 *
 * Never rename an id: finished lessons are saved by id.
 */
object ClinicLessons {
    /** Every lesson in order. Player personalities sit right after the week's shortcuts. */
    val all: List<ClinicLesson> by lazy {
        lessons.toMutableList().apply {
            add(indexOf(shortcuts) + 1, personalities)
            addAll(indexOf(reSigning) + 1, ContractLessons.all)
            addAll(indexOf(trades) + 1, RosterLessons.all)
            addAll(indexOf(nflDraft) + 1, DraftLessons.all)
            addAll(indexOf(summerConditioning) + 1, SummerLessons.all)
            addAll(indexOf(rulesCommittee) + 1, ExpansionLessons.all)
            addAll(indexOf(titleRace) + 1, SeasonLessons.all)
            addAll(indexOf(honors) + 1, BigStageLessons.all)
        }
    }

    private val lessons: List<ClinicLesson> by lazy {
        listOf(
            welcome, savesSettings, gameDay, callingPlays, atTheLine, personnel, formations, clockManagement, hardCount, callSheet, gameSubs, gameRotation, weather, replayChallenges, createPlay, replayAndStats,
            safeties, tells, disguises, beatingLooks, watchTheDots, trickPlays, selfScout,
            callingDefense, bigDecisions, specialTeams, halftimeLockerRoom, otherSideline, reportCard, quickPlay, historicMoments,
            week, captains, filmRoom, injuries, matchups, mentors, filmGrades, newsDesk, shortcuts, rivalries, rivalryWeek, bigGames, uniforms, titleRace, discipline, salaryCap, rosterRules, reSigning, freeAgency, trades, nflDraft, programsRiseAndFall, positionChanges, springGame, summerConditioning, facilities, tickets, media, fanPulse, athleticDirector, career, contracts, interviews, positionCoaches, coachingTree, rivalCoaches, rulesCommittee, honors, yearbook, coachProfile, retirement,
        )
    }

    fun byId(id: String): ClinicLesson? = all.firstOrNull { it.id == id }

    fun next(id: String): ClinicLesson? {
        val i = all.indexOfFirst { it.id == id }
        return if (i >= 0) all.getOrNull(i + 1) else null
    }

    // ---------------- The basics ----------------

    private val welcome = ClinicLesson(
        id = "welcome", chapter = ClinicChapter.BASICS, title = "Welcome to the staff",
        summary = "Your job, your boss, and how a season flows.",
        pages = listOf(
            ClinicPage(
                "Pick your chair",
                listOf(
                    "You coach a real NFL team as the offensive coordinator (OC), defensive coordinator (DC) or head coach (HC).",
                    "The OC calls the offense, the DC calls the defense, and the head coach runs everything: both sides, 4th downs, the staff, the roster and the draft.",
                    "Career mode starts you as a coordinator with a struggling club. Pick any job lets you start anywhere.",
                ),
                Table(listOf(
                    "OC" to "Calls offense. Judged on points and offense ranking.",
                    "DC" to "Calls defense. Judged on points allowed and turnovers.",
                    "HC" to "Calls what you want, makes the big decisions, hires the staff. Judged on wins.",
                )),
            ),
            ClinicPage(
                "The season loop",
                listOf(
                    "Each week you prepare on the Week screen (practice, game plan, depth chart, locker room), then play the game.",
                    "After the season come job offers, your expiring contracts, free agency, the draft, training camp and final cuts, then a new season.",
                    "Every tile has a \"Let staff handle it\" button, so you can spend your time on the parts you enjoy.",
                    "Your first career starts a short first-week tour: one tip on each screen as you reach it, through your first drive. Skip it any time, or replay it from the top of the clinic.",
                ),
            ),
            ClinicPage(
                "Keep your job",
                listOf(
                    "Your boss sets 2 or 3 goals each season, sized to your roster: a game-by-game projection of your schedule, plus what the job demands.",
                    "Big jobs expect more than the projection: a Super Bowl favorite must make the playoffs, a contender must beat its projection. Rebuilding jobs ask for less and give you time.",
                    "Head coaches are also judged on the rivalry game. Coordinators are judged on wins and their own unit's points.",
                    "Results move the hot seat meter on the Week screen. Losing as a big favorite hurts most, an upset win helps most, and big jobs react harder.",
                    "Miss your goals two years running and you can be fired (three at a rebuilding job on Normal). Your first season at a new job is a honeymoon unless firing is set to Ruthless.",
                    "If you're fired you must move on: at least three clubs call. One offers outright, the rest want an interview first, and if you don't pick a job you take the first offer.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "As the offensive coordinator, who makes the 4th-down decision?",
                listOf("You do", "The head coach, but you can suggest", "The defensive coordinator"),
                1, "The head coach decides 4th downs. As OC you suggest go, punt or kick, and he listens more as your reputation grows.",
            ),
        ),
    )

    // ---------------- Game day ----------------

    private val savesSettings = ClinicLesson(
        id = "saves_settings", chapter = ClinicChapter.BASICS, title = "Saves, backups and settings",
        summary = "Keep your careers safe and make the screen easy to read.",
        pages = listOf(
            ClinicPage(
                "Your saves are safe",
                listOf(
                    "The game saves after every change, even in the middle of a game. You have five save slots on the title screen.",
                    "Every slot is also copied to your Google account by your phone's own backup, so a reinstall or a new phone brings your careers back. Backup has to be turned on in your phone's settings.",
                    "Want your own copy? Career tab, Save, \"Back up this career to a file\". Restore it from the title screen into any empty slot.",
                ),
            ),
            ClinicPage(
                "Text size and colors",
                listOf(
                    "Under \"Text and colors\" on the title screen or the Career tab, pick Normal, Large or Largest text. It adds to your phone's own font size.",
                    "Colorblind-friendly colors swap red and green for colors every common type of colorblindness can tell apart, and add shapes to the play art.",
                ),
                Table(listOf(
                    "First read" to "Yellow, filled circle",
                    "Runs and rushers" to "Orange",
                    "Deep zone" to "Blue, solid outline",
                    "Hook zone" to "Green, dashed outline",
                    "Flat zone" to "Pink, dotted outline",
                    "Good / bad results" to "Blue / orange",
                )),
            ),
            ClinicPage(
                "Vibration",
                listOf(
                    "Under \"Vibration\" on the title screen or the Career tab, turn the phone's vibration on or off. It buzzes on the snap, on big plays and when a loud road crowd shakes the stadium.",
                    "This belongs to your phone, not to one career, so it applies to every career, exhibition, scenario and Historic Moment.",
                    "The game has no crowd sound or announcer: games are silent so you can focus on the call. Crowd noise still matters on the field, through false starts and the silent count.",
                ),
            ),
            ClinicPage(
                "Your club's colors and the app icon",
                listOf(
                    "Once you take a job, every screen away from the field wears your club's colors: the top bar, the stripe under it, buttons, tabs and charts. Change clubs and the colors follow you.",
                    "Some club colors are too pale or too dark to read on screen, so the game swaps them around: a pale gold goes on buttons and charts while the darker club color takes the top bar, and a deep crimson is brightened for text.",
                    "Menus outside a career, like the title screen and exhibitions, use the game's own black and metallic gold.",
                    "Under \"App icon\" on the title screen or the Career tab, pick any club and the coach-headset icon on your home screen takes its colors. Your phone can take a few seconds to show it, and some home screens move the shortcut when it changes.",
                ),
            ),
            ClinicPage(
                "The home screen widget",
                listOf(
                    "Put a PocketCoach card on your phone's home screen: \"Home screen widget\" on the title screen or the Career tab has an Add to home screen button. Or touch and hold an empty spot on the home screen, tap Widgets, and drag PocketCoach NFL out.",
                    "When you place it, pick which career save it follows (or \"Last played\"), up to five lines in the order you tap them, and the look: black and metallic gold, or your club's colors.",
                    "To change it later, touch and hold the widget and tap the pencil (or Customize). Stretch it taller and it has more room for its lines. Tap it to open the game.",
                ),
                Table(listOf(
                    "Season and career" to "Record and ranking, next game, last result, division place, career record",
                    "Club" to "Trophy case, job security, top player, cap room",
                    "Historic Moments" to "Today's Daily Moment, your daily streak, moments won, scenarios beaten",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your club's main color is a pale gold. Where does it show up?",
                listOf("Behind the white text in the top bar", "On buttons, tabs and charts", "Nowhere, pale colors are dropped"), 1,
                "White text can't be read on pale gold, so the darker club color takes the top bar and the gold marks buttons, tabs and charts.",
            ),
            ClinicQuestion(
                "In colorblind mode, how do you spot a hook zone in the play art?",
                listOf("A solid blue bubble", "A dashed green bubble", "A dotted pink bubble"), 1,
                "Hook zones have a dashed outline. Deep zones are solid and flat zones are dotted, so the shape tells you even without the color.",
            ),
            ClinicQuestion(
                "You won the Daily Moment on Monday and Tuesday, then skipped Wednesday. What does the widget's daily streak say on Thursday?",
                listOf("2 days", "0 days, best 2", "3 days"), 1,
                "A streak needs a win every day. Miss one and it starts over, but your best streak is kept.",
            ),
        ),
    )

    private val gameDay = ClinicLesson(
        id = "game_day", chapter = ClinicChapter.GAME_DAY, title = "Game day basics",
        summary = "Play modes, the clocks, pausing and simming.",
        pages = listOf(
            ClinicPage(
                "How much do you want to play?",
                listOf(
                    "Before kickoff pick Full game (you call every snap), Key moments (you take the big drives, the sim plays the rest) or Quick sim (instant result).",
                    "As head coach you also choose who calls the offense and the defense: you or your coordinators.",
                ),
                Table(listOf(
                    "Full game" to "Every snap. 20 to 30 minutes.",
                    "Key moments" to "Opening drive, red zone, close 3rd/4th downs, end of halves, overtime.",
                    "Quick sim" to "Box score in seconds.",
                )),
            ),
            ClinicPage(
                "The clock never waits",
                listOf(
                    "Both clocks run in real time. The play clock ticks while you choose, and the game clock keeps running when NFL rules say it would.",
                    "If the play clock hits zero it's a delay of game. Your phone pulses like a heartbeat in the last 5 seconds.",
                    "Pick fast to save clock when you're behind. Use Snap at :03 to burn it when you're ahead.",
                ),
            ),
            ClinicPage(
                "Blowouts and comebacks",
                listOf(
                    "Talent matters, but like a real Sunday: a great team beats a bad one by two or three touchdowns, not by 60.",
                    "Every team has good days and bad days. Each side's form is set at kickoff and stays the same all game: it never looks at the score, so nothing is scripted. So upsets happen about as often as in the real NFL: a touchdown underdog wins roughly 1 game in 4.",
                    "Once a game is out of reach (about 28 up in the 3rd quarter or 21 up in the 4th) coaches send in the backups. If it gets close again, the starters come back.",
                    "A team way ahead runs the ball and milks the clock. A team behind late goes to a two-minute drill: quick throws to the sideline so receivers can step out of bounds.",
                ),
            ),
            ClinicPage(
                "Reading the dots",
                listOf(
                    "Every play is drawn like a real tracking-data replay. Receivers run through their breaks and catch the ball in stride; only hitches, curls and sit routes stop and turn back to the ball.",
                    "Watch where an incompletion goes. A ball that sails past him, lands behind him or goes too wide was off target. A defender on his hip knocking it away is a breakup. A drop pops off his hands, and it's almost always with a defender close or arriving.",
                ),
            ),
            ClinicPage(
                "Pausing",
                listOf(
                    "The pause button stops both clocks but hides the field and the play menus, so you can't study the defense for free.",
                    "From the pause menu you can switch to Full game or sim the rest of the game, or open the box score, play-by-play and drive chart. Closing the app mid-game is safe: it picks up on the same snap.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You're up 4 with three minutes left. Which tempo helps most?",
                listOf("No-huddle", "Huddle", "Snap at :03"),
                2, "Snap at :03 lets the play clock run down to 3 seconds before the snap, so the game clock burns while you hold the lead.",
            ),
        ),
    )

    private val clockManagement = ClinicLesson(
        id = "clock_management", chapter = ClinicChapter.GAME_DAY, title = "Managing the clock",
        summary = "The clock menu: spikes, timeouts, snap at :03, sideline plans, delays and the NFL clock rules.",
        pages = listOf(
            ClinicPage(
                "The clock menu",
                listOf(
                    "Tap Clock above the plays: the clock tray opens in place of the play cards. Only the tools that are legal right now show up. Tap one and the tray closes, or tap ✕ Close.",
                    "Kneel: the quarterback takes a knee and loses a yard. With the clock running, the play clock runs all the way down first, and the clock keeps running after it.",
                    "Spike: a quick snap thrown into the ground. It stops the clock but costs you a down, so it's never offered on 4th down.",
                    "Timeout is the first button in the tray (on defense it's in the tool row). A head coach calls it. A coordinator asks the head coach for one, like over a real headset: he says yes unless he's saving his last second-half timeout for the final two minutes, or you're ahead late and stopping the clock would only help the other team.",
                ),
                Table(listOf(
                    "Spike" to "A few seconds, clock stops, lose a down",
                    "Fake spike" to "Look like a spike, then throw. Works best the first time",
                    "Timeout" to "Head coach: stop the clock now (also saves a delay of game)",
                    "Ask HC for TO" to "Coordinator: ask the head coach to stop the clock",
                    "Play clock :03 + TO" to "Head coach: burn the play clock, then timeout",
                    "Run to :03 + TO" to "Head coach: burn the game clock to 0:03, then timeout",
                    "Kneel" to "About 40 seconds off a running clock, clock keeps running",
                    "Take delay (−5)" to "Burn the whole play clock on purpose for 5 yards",
                    "Kick field goal" to "Head coach: any down, last 40 seconds of a half or overtime",
                    "Hard count + TO" to "Head coach: try to draw them offside, timeout if nobody bites",
                    "Hard count + delay" to "Try to draw them offside, take the delay if nobody bites",
                )),
            ),
            ClinicPage(
                "When to snap",
                listOf(
                    "The SNAP row in the clock tray sets your tempo (the Clock button shows the one you're on), and it sticks from play to play until you change it.",
                    "No-huddle: hurry to the line and snap, so little clock runs. Huddle: the normal pace. Snap at :03: huddle, then let the play clock run down to 3 seconds before the snap. That burns about 37 seconds of a running clock.",
                    "Snapping at :03 instead of :00 leaves room for a late substitution or a quick timeout without risking a delay of game.",
                ),
            ),
            ClinicPage(
                "Get out or stay in bounds",
                listOf(
                    "The BALL CARRIER row in the clock tray tells runners and receivers what to do at the sideline. Auto does what a smart player would: get out when you're behind late, stay in when you're ahead late.",
                    "Get out: step out of bounds whenever it's close. In the last two minutes of the first half and the last five of the game that stops the clock until the snap. Earlier, the clock starts again when the ball is ready, so it saves only a few seconds.",
                    "Stay in: cut back inside so the clock keeps running. It usually costs a yard.",
                    "Your choice lasts for the drive and goes back to Auto when your offense next takes the field. Computer coaches make the same choices.",
                ),
            ),
            ClinicPage(
                "Delay of game on purpose",
                listOf(
                    "Ahead late, a coach sometimes lets the play clock run out on purpose. The whole play clock comes off the game clock and you back up 5 yards.",
                    "Before the two-minute warning the clock starts again when the ball is ready. On 4th down in punt formation it starts on the snap, so there it's mostly about giving your punter room so the ball doesn't bounce into the end zone.",
                    "After the two-minute warning it rarely helps: the defense can take a 10-second runoff, or a 10-second runoff can end the half.",
                    "As head coach, you'll find Take a delay first on the 4th-down card. You can take one delay a down.",
                ),
            ),
            ClinicPage(
                "One last play",
                listOf(
                    "Tied or down by 1 or 2 late, and already in easy range? Don't risk a fumble. Run the ball, keep the clock moving, then tap Run to :03 + TO when the play clock can get you there.",
                    "With the clock stopped at 0:03, kick right away with the Kick field goal button. You don't have to wait for 4th down.",
                    "No timeouts left? You can still send the field goal team out with the clock running, but they need about 8 seconds to get set.",
                ),
            ),
            ClinicPage(
                "Victory formation",
                listOf(
                    "When you have the lead and kneeling on every down left runs out the clock, the Kneel button lights up. The other team can stop the clock only with its timeouts.",
                    "Computer coaches do this too, and they also kneel out the end of the first half when they're backed up with nothing to gain.",
                ),
            ),
            ClinicPage(
                "No-huddle stays on",
                listOf(
                    "The tempo you pick sticks from snap to snap, even after a change of possession, until you change it. Turn on No-huddle for a two-minute drill and it stays on.",
                    "No-huddle gets you to the line fast, so less clock runs before the snap. Snap at :03 lets the play clock run down to burn time.",
                ),
            ),
            ClinicPage(
                "NFL clock rules",
                listOf(
                    "The clock stops at 2:00 of each half for the two-minute warning, even when a kick or a play that stopped the clock anyway runs across it. After a kickoff the clock starts on the snap, not on the return.",
                    "A first down never stops the clock in the NFL, not even at the end of a half. That's why teams hurry up and spike it.",
                    "Incompletions stop the clock until the next snap. Running out of bounds does too in the last two minutes of the first half and the last five of the game; earlier, the clock starts again when the ball is ready.",
                    "10-second runoff: if the offense jumps early or runs out the play clock with the clock running after the two-minute warning, 10 seconds come off the clock (unless the defense is behind and turns it down). A computer offense may burn a timeout to save the time.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Down 2 with 40 seconds left, ball at their 15, one timeout, clock running. What's the smart call?",
                listOf("Throw to the end zone", "Run to :03 + TO, then kick", "Spike it right away"), 1,
                "A short field goal wins it. Burn the clock to 0:03, stop it with your timeout, and kick so they never get the ball back.",
            ),
            ClinicQuestion(
                "You just got a first down with 45 seconds left and no timeouts. How do you stop the clock?",
                listOf("Kneel", "Spike it", "Call Snap at :03"), 1,
                "A spike stops the clock for the cost of a down. A first down doesn't stop the clock in the NFL, so you have to stop it yourself.",
            ),
            ClinicQuestion(
                "Up 6 with 4 minutes left, you call a quick out. What should the ball carrier do at the sideline?",
                listOf("Get out of bounds", "Stay in bounds", "It doesn't matter"), 1,
                "Ahead late, you want the clock running. Staying in bounds costs about a yard but keeps the clock moving.",
            ),
        ),
    )

    private val hardCount = ClinicLesson(
        id = "hard_count", chapter = ClinicChapter.GAME_DAY, title = "The hard count",
        summary = "Draw the defense offside: a hard count on a snap, or a 4th-down bluff with a timeout or a delay.",
        pages = listOf(
            ClinicPage(
                "What it is",
                listOf(
                    "A hard count is the quarterback barking the snap count louder, or with a hitch, to get a defender to jump before the ball is snapped. If one does, it's 5 free yards: offside, encroachment or a neutral zone infraction.",
                    "It works best with a smart, experienced quarterback, against a young or undisciplined defensive front, and at home. On the road the crowd drowns out the cadence, so the defense just watches the ball.",
                    "Defenses catch on. Every hard count you use in a game makes the next one less likely to work.",
                ),
            ),
            ClinicPage(
                "On a play",
                listOf(
                    "Tap Hard count above the play picker, or at the line before you tap SNAP. It lasts for that one snap.",
                    "The defense jumps a few times in a hundred, and even when it doesn't, the pass rush has to wait for the ball instead of timing the snap.",
                    "The risk is your own line flinching: a false start. That's rare at home and real on the road. A hard count can't go with the silent count, so it replaces it for that snap.",
                ),
            ),
            ClinicPage(
                "The 4th-down bluff",
                listOf(
                    "On 4th and short, offenses line up as if going for it with no plan to snap. If the defense jumps and the 5 yards get the first down, the drive goes on.",
                    "If nobody bites, you stop it before the play clock runs out. Hard count + TO uses a timeout (head coach only) and keeps your yards, so it's the one before a field goal. Hard count + delay takes the delay of game on purpose and backs you up 5 yards, which is a fine price before a punt.",
                    "Real defenses rarely fall for it: about 1 time in 10 at home with an average quarterback, more with a great one, and hardly ever in a loud road stadium. The 4th-down card shows the odds. You get one bluff a down.",
                    "Computer coaches use it too, before punts and field goals on 4th and short, and their quarterbacks use hard counts on snaps, mostly on 3rd and short.",
                ),
                Table(listOf(
                    "Defense jumps" to "5 yards, first down if that's enough",
                    "Nobody bites, + TO" to "Timeout used, same spot",
                    "Nobody bites, + delay" to "Back 5 yards, play clock gone",
                    "Your line flinches" to "False start, back 5 yards",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "4th and 1 at midfield and you plan to punt. Which bluff fits?",
                listOf("Hard count + delay", "Hard count + TO", "Neither: just punt"), 0,
                "Backing the punter up 5 yards barely hurts a punt from midfield, and you keep your timeout.",
            ),
            ClinicQuestion(
                "Where does a hard count work worst?",
                listOf("At home with a veteran quarterback", "On the road in a deafening stadium", "Against a rookie defensive line"), 1,
                "The defense can't hear the cadence over the crowd, so it just watches the ball. Your own line is more likely to flinch, too.",
            ),
        ),
    )

    private val replayAndStats = ClinicLesson(
        id = "replay_stats", chapter = ClinicChapter.GAME_DAY, title = "Replays, highlights and the box score",
        summary = "Watch any play again, keep your best ones, and read the stats and your live win chance mid-game.",
        pages = listOf(
            ClinicPage(
                "Instant replay",
                listOf(
                    "After a play, tap REPLAY on the field to watch it again. Big plays open in slow motion.",
                    "Use the ¼× and ½× buttons and the slider to study how a route got open or where a blitz came from. Both clocks stop while you watch.",
                    "In the pause menu's Plays tab, any play with a ▶ can be replayed, even ones the sim ran for you.",
                ),
            ),
            ClinicPage(
                "Keep your best plays",
                listOf(
                    "Tap Save to my highlights in any replay. Up to 40 plays stay in your save; the oldest drop off.",
                    "Every week the Highlights card on the week screen shows the national Top 5 plays from the biggest games. Your own best plays can make the list.",
                ),
            ),
            ClinicPage(
                "Box score and drive chart",
                listOf(
                    "Pause any time and open the tabs. The same tabs are on the final screen.",
                    "Like a real NFL box score, sack yards come off the team's passing yards, not a runner's total. A flag that wipes out a snap isn't counted as a play.",
                ),
                Table(listOf(
                    "Box score" to "Score by quarter, team stats, 3rd and 4th downs, penalties, time of possession, player stats.",
                    "Plays" to "Every snap, newest first, grouped by drive.",
                    "Drives" to "Each possession on a mini field: where it started, where it ended and how.",
                )),
            ),
            ClinicPage(
                "Live win chance",
                listOf(
                    "The Win % tab charts your chance of winning before every snap, like a TV broadcast. Above the middle line you're favored; below it, the other team is.",
                    "It comes from the score, the time left, who has the ball and where (a 1st down at their 20 is worth far more than 3rd and long at your own 10), and how the teams matched up before kickoff. A lead counts for more as the clock runs down.",
                    "Biggest swings lists the plays that moved your chance the most, with how far. Tap one with a ▶ to watch it again. The same tab is on the final screen.",
                ),
            ),
            ClinicPage(
                "Flags",
                listOf(
                    "Teams draw about 6 accepted penalties a game, like real NFL teams. A foul that would only help the team that committed it (holding on a run that lost yards) is declined.",
                    "A loud road crowd causes extra false starts unless you use the silent count.",
                ),
                Table(listOf(
                    "False start, illegal formation or shift" to "5 yards on the offense, before the snap.",
                    "Offside, encroachment, neutral zone" to "5 yards on the defense, before the snap.",
                    "Offensive holding" to "10 yards, the gain is wiped out.",
                    "Defensive pass interference" to "Up to 15 yards and a first down.",
                    "Offensive pass interference" to "15 yards, the catch is wiped out.",
                    "Defensive holding" to "5 yards and a first down.",
                    "Roughing the passer, face mask, unnecessary roughness" to "15 yards and a first down.",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "What happens to the clocks while you watch a replay mid-game?",
                listOf("They keep running", "They stop", "Only the play clock runs"), 1,
                "Both clocks stop during a replay, just like pausing.",
            ),
            ClinicQuestion(
                "You lead by 3. Where is a lead worth the most on the win chart?",
                listOf("Early in the 1st quarter", "At halftime", "Late in the 4th quarter"), 2,
                "The less time the other team has to answer, the more a lead is worth.",
            ),
        ),
    )

    private val callingPlays = ClinicLesson(
        id = "calling_plays", chapter = ClinicChapter.GAME_DAY, title = "Calling a play",
        summary = "Filter the plays, pick one, flip, tempo.", forRole = "OC / HC",
        pages = listOf(
            ClinicPage(
                "Find the play",
                listOf(
                    "Three filter buttons sit on top of the plays: Concept (inside run, outside run, quick pass, medium pass, deep shot, screen, play action, QB run or trick play), Formation and Personnel. Tap one and pick a choice; Any clears it. Plays you drew sit under ★ Mine.",
                    "Every play that matches all three shows below as cards with their diagrams, a page at a time with no scrolling: swipe sideways or tap the arrows for the next page. Tap a card to select it (gold border).",
                    "The row of buttons above the plays holds everything else: Clock opens the clock tray, Hard count, Energy (your most tired group; tap for the rotation) and Read (show or hide the pre-snap read).",
                ),
            ),
            ClinicPage(
                "Read the art",
                listOf(
                    "Each card shows the real play diagram. The gold route is the quarterback's first read, white routes are the other receivers, red is the run path, and a T is a block.",
                    "The faint X's are a typical defense, so you can see where the routes attack.",
                ),
                OffArt("smash"),
            ),
            ClinicPage(
                "Flip, tempo, call",
                listOf(
                    "⇆ Flip, the small button beside CALL, mirrors the plays to the other side (every card on the screen at once), for example to attack a corner who cheats inside.",
                    "Set the tempo in the clock tray if you want to change it, then tap the gold CALL button, which names the play you selected. Both teams line up, and you snap the ball from the line (see At the line). The dots you watch are the real result, player by player.",
                    "Watch them to learn: how close the cover man is when the ball arrives shows how open your receiver really was, and the defender who makes the tackle took his angle from wherever he really was on the field.",
                ),
                OffArt("smash", flipped = true),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "How do you find a play-action pass on game day?",
                listOf("Swipe through every play one by one", "Set the Concept filter to Play action, then pick from its plays", "Ask the head coach"),
                1, "Set the Concept filter and only those plays are left. Tap the one you want, then CALL.",
            ),
            ClinicQuestion(
                "On a play card, which route is the quarterback's first read?",
                listOf("The red one", "The gold one", "The dashed one"),
                1, "Gold is the first read. Red is a run path; dashed lines on defense are man coverage.",
                OffArt("stick"),
            ),
        ),
    )

    private val atTheLine = ClinicLesson(
        id = "at_the_line", chapter = ClinicChapter.GAME_DAY, title = "At the line: audibles and hot routes",
        summary = "Change the play before the snap, on offense and defense.", forRole = "Everyone",
        pages = listOf(
            ClinicPage(
                "Line up, then snap",
                listOf(
                    "When you call a play, both teams line up in formation on the field and your routes are drawn on the grass. Nothing has happened yet: the play clock keeps running until you tap SNAP.",
                    "Read the defense one more time. Defenses shift after they see your formation, especially once they've learned what you like to run from it.",
                ),
            ),
            ClinicPage(
                "Audibles and flips",
                listOf(
                    "Audible changes the play but keeps the formation, because everyone is already lined up. Check to a pass when they load the box, or to a run when they show two deep safeties.",
                    "Flip sends the play to the other side, for example away from a blitzing linebacker or toward a corner who cheats inside.",
                ),
                Table(listOf(
                    "8 in the box" to "Audible to a quick pass or play action",
                    "Two deep safeties" to "Audible to a run",
                    "Blitz look" to "Hot route, screen or quick pass",
                )),
            ),
            ClinicPage(
                "Hot routes",
                listOf(
                    "Tap a receiver, then a new route. A quick hot route (slant, hitch, quick out, drag, flat) becomes your quarterback's first read and is thrown on time, before a blitz gets home.",
                    "Stay in and block keeps a back or tight end in to protect. Fade / go attacks a corner pressing with no safety help.",
                ),
                OffArt("four_verts"),
            ),
            ClinicPage(
                "Checks on defense",
                listOf(
                    "On defense you line up too, and the offense sees your look. A smart quarterback may check out of his play when he sees it. Then you can check to another coverage, send a linebacker or the safety, back out of a blitz, or flip the pressure. Tap SET and they snap.",
                    "Showing one thing and checking to another is a disguise, but a quarterback can spot a late shift.",
                ),
                DefArt("fire_zone"),
            ),
            ClinicPage(
                "Not everyone hears it",
                listOf(
                    "Every change at the line can be missed by a player or two, and the play suffers. It happens more in a loud road stadium and with a young quarterback. Two or three changes are riskier than one.",
                    "The play clock keeps running while you change things, so don't wait too long.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "They show Cover 0: everyone blitzing, no safety. What helps most at the line?",
                listOf("A deep drop-back pass as called", "A quick hot route like a slant", "Calling a timeout every time"),
                1, "A quick hot route is thrown before the extra rushers get home, and with no safety the receiver has room to run.",
            ),
            ClinicQuestion(
                "When is an audible most likely to be missed?",
                listOf("At home with a veteran QB", "On the road in a deafening stadium", "In the first quarter"),
                1, "Crowd noise makes calls at the line hard to hear, so audibles and hot routes get missed more on the road.",
            ),
        ),
    )

    private val createPlay = ClinicLesson(
        id = "create_play", chapter = ClinicChapter.GAME_DAY, title = "Draw your own plays",
        summary = "My Playbook: routes, motion, runs, tricks and your own defenses.", forRole = "Everyone",
        pages = listOf(
            ClinicPage(
                "Open My Playbook",
                listOf(
                    "On the Team tab, tap MY PLAYBOOK, then NEW PLAY. Start from a formation (everyone blocks) or copy a playbook play and change it.",
                    "Your plays live in your save. On game day they sit under the ★ My plays tab and in their normal tab.",
                    "To name a play, tap its name at the top of the editor and build one from football words: a first word, an optional second word and a number (\"Trips Flood 3\", \"Storm Robber\"), or tap Random name. No typing needed; if another play already has that name, a number in brackets is added.",
                ),
                OffArt("curl_flat"),
            ),
            ClinicPage(
                "Give everyone a job",
                listOf(
                    "Drag a player to move him (everyone stays behind the line). Tap a receiver or back, then tap ✎ Draw and trace his route with your thumb, or pick one from the route tree.",
                    "Block, Carry ball and Make 1st read finish the job. Gold numbers show the quarterback's progression.",
                    "Motion: pick 〰 Motion and drag the player to where he should be at the snap. The zigzag is his motion; it plays out before the snap.",
                ),
            ),
            ClinicPage(
                "Runs, fakes and tricks",
                listOf(
                    "Give a back the ball, then aim the run lane and pick the blocking: zone, gap, outside, option or draw.",
                    "Passes can add a play action fake. Trick plays (flea flicker, halfback pass, Philly Special, reverses...) sit in their own row. A trick pass needs a route for someone other than the player throwing it.",
                    "Call type sets the quarterback's drop and timing. It is worked out from your drawing, and you can change it.",
                ),
            ),
            ClinicPage(
                "Design a defense",
                listOf(
                    "Start from any defense, tap a defender and choose Rush, Zone or Man. Drag a zone bubble, or tap deep third, hook, flat and the rest. At least one defender has to cover.",
                    "Your defenders still line up by rule against the offense, so the pre-snap look and disguises work like always.",
                ),
                DefArt("fire_zone"),
            ),
            ClinicPage(
                "Your design is judged for real",
                listOf(
                    "Every route is run against the real coverage. The classic answers count: crossing routes beat man, three or four verticals stress Cover 3 but stall against quarters, quick throws beat the blitz, a corner over a flat beats Cover 2.",
                    "A route drawn into the teeth of a zone stays covered, so test your plays and keep the ones that work.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You drew a play with two receivers crossing underneath. Which coverage does it hurt most?",
                listOf("Man coverage", "Prevent", "Cover 4 quarters"),
                0, "Crossers run away from defenders in man, and the bodies crossing get in their way.",
            ),
            ClinicQuestion(
                "Where do your drawn plays show up on game day?",
                listOf("Only in practice", "Under ★ My plays (and their normal tab)", "Nowhere until you buy them"),
                1, "Saved plays go straight into your play-call screen.",
            ),
        ),
    )

    // ---------------- Reading the defense ----------------

    private val callSheet = ClinicLesson(
        id = "call_sheet", chapter = ClinicChapter.GAME_DAY, title = "Your call sheet",
        summary = "Pin your best calls for each situation and call them in one tap.",
        pages = listOf(
            ClinicPage(
                "Like the laminated sheet on the sideline",
                listOf(
                    "Real coordinators don't flip through the whole playbook between snaps. They plan calls for each situation during the week and print them on a call sheet.",
                    "Yours has 8 boxes: 1st and 2nd down, 3rd and short, medium and long, backed up, red zone, goal line and the two-minute drill. Each box holds up to 5 plays, on offense and on defense.",
                ),
                OffArt("power_o"),
            ),
            ClinicPage(
                "Using it in a game",
                listOf(
                    "Above the play picker, the 📋 Sheet row shows the plays you pinned in the box that fits the snap (3rd & short, red zone...). Tap one to call it straight away. Two-minute calls go at hurry-up tempo.",
                    "Select a play and tap 📌 Pin, beside the CALL button, to add it to the current box, or tap again to remove it.",
                    "To build the whole sheet, open Call sheet on the Week screen. \"Staff suggestions\" fills every box with standard calls you can change.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "It's 3rd and 2 at midfield in the 1st quarter. Which box of the sheet does the game show?",
                listOf("1st and 2nd down", "3rd and short", "Two-minute drill"), 1,
                "3rd (or 4th) down with 1 to 3 yards to go is 3rd and short. The two-minute box only shows in the last two minutes of each half.",
            ),
        ),
    )

    private val personnel = ClinicLesson(
        id = "personnel_packages", chapter = ClinicChapter.GAME_DAY, title = "Personnel packages",
        summary = "Who you send on the field: four receivers, two tight ends, a fullback, and how the defense answers.",
        pages = listOf(
            ClinicPage(
                "Reading the numbers",
                listOf(
                    "Coaches name a group of players with two digits: running backs first, then tight ends. Whoever is left of the five eligible players is a receiver.",
                    "Every play you call comes with its personnel, so picking a play also picks who runs onto the field.",
                ),
                Table(listOf(
                    "10" to "1 back, 4 receivers. Spread them out.",
                    "11" to "1 back, 1 tight end, 3 receivers. The everyday package.",
                    "12" to "1 back, 2 tight ends. Run or throw from the same look.",
                    "21" to "Fullback and tailback. Downhill runs and play action.",
                    "22" to "2 backs, 2 tight ends. Goal line and short yardage.",
                )),
            ),
            ClinicPage(
                "The defense subs to match",
                listOf(
                    "Defenses answer with their own groups: Base (3 linebackers) against tight ends and fullbacks, Nickel (a fifth DB) against 3 receivers, Dime (a sixth DB) against 4, Goal line (a fifth lineman) in tight, and a third-down rush package that puts the best pass rushers up front on passing downs.",
                    "Win the matchup: four receivers against base personnel leaves a linebacker covering a receiver in space. Power runs and play action against dime run at smaller defenders.",
                    "No-huddle: if you snap again right away with the same players (Hurry tempo), the defense has no time to sub and stays in what it had. The same works against you when you call defense.",
                ),
            ),
            ClinicPage(
                "Picking plays by personnel",
                listOf(
                    "Tap the Personnel filter on top of the play picker and pick a package to see every play you can call from it, then narrow it down with the Concept and Formation filters.",
                    "On defense, By personnel lets you choose the package yourself (Base, Nickel, Dime, 3rd-down rush or Goal line) and shows only the defenses that work from it. By concept leaves the subs to your staff, who match the offense.",
                    "Your depth chart decides who plays: the fourth receiver, the second and third tight ends, the nickel and dime backs, and your fifth lineman come from it. In the play editor you can pick the personnel for any play you draw.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "The offense comes out with 1 back, 1 tight end and 3 receivers. What personnel is that?",
                listOf("10", "11", "21"), 1,
                "Backs first, then tight ends: 1 back and 1 tight end is 11 personnel, and 3 receivers fill the rest.",
            ),
            ClinicQuestion(
                "You're the DC and the offense sends out 22 personnel at the 2-yard line. Which package fits best?",
                listOf("Dime", "Nickel", "Goal line"), 2,
                "Two backs and two tight ends means they want to run it in. Goal line adds a fifth lineman. Dime would put small defenders against big blockers.",
            ),
            ClinicQuestion(
                "You keep 10 personnel on the field and snap on Hurry tempo. What can the defense do?",
                listOf("Sub to dime", "Nothing: no time to sub", "Call a timeout to sub for free"), 1,
                "When the offense goes no-huddle with the same players, the defense has to stay with the players it has out there.",
            ),
        ),
    )

    private val formations = ClinicLesson(
        id = "formations_playbook", chapter = ClinicChapter.GAME_DAY, title = "Formations and the big playbook",
        summary = "Sixteen formations and over 200 plays: how to find the one you want fast.",
        pages = listOf(
            ClinicPage(
                "Same play, different look",
                listOf(
                    "Real offenses run their favorite plays from many formations. Mesh from Gun Doubles, from Gun Trips and from under center is the same play, but the defense sees a different picture before the snap.",
                    "A play keeps its design in every formation: Mesh still beats man coverage and Smash still beats Cover 2, whichever formation you call it from.",
                    "Formations come in families the defense can read: shotgun (QB 5 yards back), pistol (4 yards back, back behind him) and under center. Under center sells the run fake better; the gun gives the QB a quicker look at the coverage.",
                ),
                Field(look(DefCall.BASE_ZONE), Formation.GUN_TREY),
            ),
            ClinicPage(
                "The new formations",
                listOf(
                    "Gun Trey puts two tight ends and a receiver to one side: a power run that way, or a flood. Gun Split Backs gives the QB a blocker on each side and a back who can leak out.",
                    "Pistol Wing sets a tight end just off the tackle to seal the backside on split zone and counter. Singleback Doubles and Singleback Trips spread receivers out with the QB under center.",
                    "I-Form Twins puts both receivers on one side. Strong I and Weak I offset the fullback toward or away from the tight end, telling the defense where the lead block is going, or pretending to.",
                ),
                Field(look(DefCall.RUN_STUFF), Formation.STRONG_I),
            ),
            ClinicPage(
                "Finding a play",
                listOf(
                    "Three filters sit on top of the play picker all the time: Concept (quick pass, inside run...), Formation, and Personnel (10, 11, 12...). They work together: set any or all of them.",
                    "Tap a filter to see its choices; the number on each tells you how many plays it would leave. Pick Any to clear it.",
                    "The plays that match go on pages, sized so the cards fit without scrolling. Swipe the cards sideways or tap the arrows. The CALL button always names the selected play.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You call Smash from Singleback Doubles instead of Gun Doubles. What changes?",
                listOf("Smash no longer beats Cover 2", "The look the defense sees before the snap", "The play becomes a run"), 1,
                "The design is the same in every formation, so it still beats Cover 2. Only the picture before the snap changes.",
            ),
            ClinicQuestion(
                "You want a play action pass with two tight ends on the field. Fastest way to find it?",
                listOf("Set Personnel to 12 and Concept to Play action", "Page through every play", "Set Concept to Screen"), 0,
                "Set both filters: every card left is play action with two tight ends.",
            ),
        ),
    )

    private val replayChallenges = ClinicLesson(
        id = "replay_challenges", chapter = ClinicChapter.GAME_DAY, title = "Replay review and challenges",
        summary = "The booth checks close calls, and the head coach can throw the challenge flag.", forRole = "HC",
        pages = listOf(
            ClinicPage(
                "The replay booth",
                listOf(
                    "Officials miss the odd bang-bang call: a catch on the sideline, a runner down at the 1, a fumble or down by contact, a spot right at the sticks.",
                    "The dots always show what really happened. The words on screen are what the officials ruled on the field.",
                    "Like the real NFL, the replay booth watches every play. It always checks touchdowns and turnovers ruled on the field, and stops the game for other close calls when it sees a likely mistake.",
                    "A call is overturned only when the video clearly shows it was wrong. If the angles can't settle it, the ruling on the field is upheld.",
                ),
            ),
            ClinicPage(
                "Throwing the flag",
                listOf(
                    "When a close call goes against you and the booth doesn't stop the game, a CLOSE CALL card shows under the field. Your booth coaches say what they saw; they're usually right, not always.",
                    "Tap Watch replay to study it (the clocks stop), then Challenge or Let it go. You have until the next snap.",
                    "Only the head coach can challenge. As OC or DC, your head coach decides for you.",
                ),
                Table(listOf(
                    "Challenges" to "Two a game. Win either of your first two and you earn a third (2026 rule).",
                    "Cost" to "You need a timeout left. Lose the challenge and that timeout is gone; win it and you keep it.",
                    "Not allowed" to "A play the booth already reviewed, penalties, kicks.",
                )),
            ),
            ClinicPage(
                "When to challenge",
                listOf(
                    "A late-game timeout can be worth more than a few yards. Save the flag for turnovers, touchdowns and 3rd or 4th down spots.",
                    "On a call the booth coaches call a toss-up, think about how much the timeout matters before you risk it.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You challenge a catch and the call is overturned. What happens to your timeout?",
                listOf("You lose it", "You keep it", "You lose a challenge and a timeout"), 1,
                "A won challenge costs nothing. Only a lost challenge uses up the timeout.",
            ),
            ClinicQuestion(
                "The replay angles can't show if the ball hit the ground. What is the ruling?",
                listOf("Overturned", "The call on the field is upheld", "Replay the down"), 1,
                "Overturning a call needs clear video evidence. Without it, the ruling on the field is upheld.",
            ),
            ClinicQuestion(
                "You lost both of your challenges. Can you challenge a third time?",
                listOf("Yes, if you have a timeout", "No"), 1,
                "You only earn a third challenge by winning one of your first two.",
            ),
        ),
    )

    private val gameSubs = ClinicLesson(
        id = "game_subs", chapter = ClinicChapter.GAME_DAY, title = "Subs and the depth chart in a game",
        summary = "Bench a struggling starter or rest everyone in a blowout, without touching your weekly depth chart.",
        pages = listOf(
            ClinicPage(
                "Change the lineup mid-game",
                listOf(
                    "Pause the game and tap \"Depth chart & subs\". Pick a position, tap a player, then tap the one he swaps with. The change starts with the next snap.",
                    "It lasts for this game only. Your weekly depth chart stays as you set it, so next week starts from there again.",
                    "This works in career games, exhibitions, scenarios and Historic Moments.",
                ),
            ),
            ClinicPage(
                "Who runs which lineup",
                listOf(
                    "Same as during the week: the head coach runs the whole lineup, kickers included. The OC runs only the offense and the DC only the defense. The computer staff handles the rest.",
                ),
            ),
            ClinicPage(
                "Blowouts: sub in the backups",
                listOf(
                    "By default your staff rests the starters once a game is out of reach (35+ in the 3rd quarter, 24+ in the 4th) and sends them back if it gets close.",
                    "Once you're up or down by 21 or more in the second half, a \"Sub in backups\" button shows above the play picker. One tap rests your starters now; tap \"Starters back in\" to undo it.",
                    "In the pause menu you can pick for offense and defense on their own: Backups in, Starters in (they stay in, whatever the score), or Coaches decide. Kickers always stay in. Resting starters keeps them away from late hits and gives your young players snaps.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You're the OC. Which part of the lineup can you change during a game?",
                listOf("Everything, kickers included", "Only the offense", "Nothing, only the head coach can"), 1,
                "Coordinators run their own side, the same as on the weekly depth chart. The head coach runs all of it.",
            ),
            ClinicQuestion(
                "You bench your starting QB in the 2nd quarter. Who starts next week?",
                listOf("The backup", "Whoever your weekly depth chart lists"), 1,
                "In-game changes last for that game only. Change the weekly depth chart if you want the switch to stick.",
            ),
        ),
    )

    private val gameRotation = ClinicLesson(
        id = "game_rotation", chapter = ClinicChapter.GAME_DAY, title = "Energy and rotation",
        summary = "Players tire during a game. Choose how hard each position group rotates, and use tempo to wear out a defense.",
        pages = listOf(
            ClinicPage(
                "Live energy bars",
                listOf(
                    "Every player starts the game full and loses energy on each snap he plays. Linemen on defense and running backs tire fastest, quarterbacks slowest. Long plays, carrying the ball, heat and thin air cost more, and a high stamina rating means he tires slower. A running back's carries wear him down fastest of all, so even a star back usually shares the load with his backup, as in real games.",
                    "Tired players play worse: a player at half a tank is about 14% worse than when he's fresh. Players get their wind back on the sideline, a little between snaps, at timeouts, quarter breaks and most of it at halftime.",
                    "The Energy button above the play picker shows your most tired position group on the field, in green, gold or red. Tap it to open the depth chart and rotation, with a bar for every group.",
                ),
            ),
            ClinicPage(
                "Rotation by position group",
                listOf(
                    "For each group pick Ride starters, Light, Normal or Heavy. A player comes out when his energy drops below the line for that setting and goes back in once he's rested. The next fresh player on the depth chart takes his spot.",
                    "Real staffs ride their quarterback and offensive line, rotate running backs and receivers some, and roll the defensive line in waves. That's the staff default (marked \"staff\").",
                    "The trade-off: a fresh backup can beat a gassed starter, but every snap he plays is one your best player sits. Your settings carry into your next game.",
                ),
            ),
            ClinicPage(
                "Tempo wears them out",
                listOf(
                    "The defense only gets time to substitute when the offense does. When the offense snaps at hurry-up tempo in the middle of a drive, nobody subs and nobody gets a breather in the huddle.",
                    "So a long hurry-up drive leaves the same tired defenders on the field. Watch their energy and go up-tempo when they're gassed. Your own players tire too, so don't overdo it.",
                    "A timeout, a quarter break or a change of possession lets both teams sub again.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your offense goes hurry-up in the middle of a drive. What can the defense do?",
                listOf("Sub in fresh players as usual", "Nothing: the same players stay on the field", "Call a free timeout"), 1,
                "The defense only subs when the offense does. A hurry-up offense keeps tired defenders out there.",
            ),
            ClinicQuestion(
                "Which group rotates the most under the staff's default?",
                listOf("Quarterbacks", "Offensive line", "Defensive line"), 2,
                "Defensive linemen tire fastest, so real staffs roll them in waves. Quarterbacks and the offensive line play nearly every snap.",
            ),
        ),
    )

    private val weather = ClinicLesson(
        id = "weather_changes", chapter = ClinicChapter.GAME_DAY, title = "Weather and how it changes",
        summary = "Rain, wind, cold and heat change how plays go, and the weather can turn during the game.",
        pages = listOf(
            ClinicPage(
                "What the weather does",
                listOf(
                    "Every outdoor game gets weather from that stadium's real local climate for the month, and the kickoff time sets how warm it is.",
                    "Rain and snow make the ball slick (more fumbles and drops) and the footing bad (fewer long runs). Wind knocks down deep balls and pushes kicks: it helps whoever has it at their back, and teams switch ends each quarter. Cold shortens kicks. Heat and altitude tire players faster.",
                    "Domes have no weather at all.",
                ),
            ),
            ClinicPage(
                "It can change mid-game",
                listOf(
                    "Like a real Sunday, the sky doesn't stay put for three and a half hours. Rain can move in, a shower can pass, a downpour can ease, rain can turn to snow, the wind can pick up, die down or switch directions, and it cools off as the sun goes down.",
                    "The odds follow the local climate: a wet November in the Northwest turns far more often than October in the desert. The pre-game card gives a forecast, such as \"about 30% chance of rain moving in\", but never says what will happen.",
                    "When it changes, a WEATHER note shows at the bottom of the field and in the play-by-play, and the strip under the score always shows the weather right now. The new weather counts from the next snap.",
                ),
            ),
            ClinicPage(
                "Adjust your plan",
                listOf(
                    "When the rain starts, lean on the run and short, safe throws, and protect the ball. When the wind picks up, take your deep shots and long kicks with it at your back.",
                    "The computer coaches see the same weather and adjust too.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "A dry game turns rainy in the 3rd quarter. What changes?",
                listOf("Nothing until next week", "From the next snap: a slicker ball and worse footing", "Only the kickers notice"), 1,
                "The new weather counts from the next snap: more fumbles and drops, shorter runs after contact and catch.",
            ),
            ClinicQuestion(
                "The forecast says about 30% chance of rain moving in. What does that mean?",
                listOf("It will rain in the 2nd half", "It might rain, about 3 games in 10 like this", "It won't rain"), 1,
                "The forecast is odds, not a promise. Watch the field and adjust when it turns.",
            ),
        ),
    )

    private val safeties = ClinicLesson(
        id = "read_safeties", chapter = ClinicChapter.READING, title = "Count the safeties",
        summary = "The first thing to look at before every snap.", forRole = "OC / HC",
        pages = listOf(
            ClinicPage(
                "Look deep first",
                listOf(
                    "Before every snap, find the safeties: the two defenders deepest down the field. How many stay deep tells you most of the coverage.",
                    "One deep in the middle means a single-high defense, usually base zone (Cover 3) or man with help over the top.",
                ),
                Field(look(DefCall.BASE_ZONE)),
            ),
            ClinicPage(
                "Two high",
                listOf(
                    "Two safeties splitting the field means a two-deep shell. Deep shots are hard against it, but there are only six in the box, so the run opens up.",
                ),
                Field(look(DefCall.TWO_DEEP)),
            ),
            ClinicPage(
                "Nobody home",
                listOf(
                    "No deep safety means they're sending pressure. Six rush and everyone else is in man with no help over the top.",
                    "That's the moment for a deep shot or a screen behind the rush.",
                ),
                Field(look(DefCall.BLITZ)),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "How many deep safeties does this defense show?",
                listOf("None", "One", "Two"), 2,
                "Two high safeties: a two-deep shell. Deep balls are covered; the run game has room.",
                Field(look(DefCall.TWO_DEEP), Formation.SHOTGUN),
            ),
            ClinicQuestion(
                "No safety deep, a linebacker walked up. What's coming?",
                listOf("Prevent", "Blitz", "Two-deep shell"), 1,
                "Zero deep plus a walked-up linebacker is the classic blitz look.",
                Field(look(DefCall.BLITZ), Formation.SINGLEBACK),
            ),
        ),
    )

    private val tells = ClinicLesson(
        id = "read_tells", chapter = ClinicChapter.READING, title = "Box, press and tells",
        summary = "Box count, pressed corners, creeping safeties, shading corners.", forRole = "OC / HC",
        pages = listOf(
            ClinicPage(
                "Count the box",
                listOf(
                    "The box is the area near the line between the tackles. Seven defenders there is normal. Eight means they're selling out to stop the run.",
                    "When a safety creeps down into the box, expect run stuff. Play action punishes it.",
                ),
                Field(look(DefCall.RUN_STUFF), Formation.SINGLEBACK),
            ),
            ClinicPage(
                "Press or off",
                listOf(
                    "Corners right on the receivers' noses are pressing: usually man coverage. Quick passes struggle; a deep shot or a QB run can beat it.",
                    "Corners seven yards off are playing zone or protecting deep.",
                ),
                Field(look(DefCall.MAN_PRESS), Formation.DOUBLES),
            ),
            ClinicPage(
                "Individual habits",
                listOf(
                    "Some defenders have habits that repeat all game. A corner who shades inside leaves the sideline open: flip the play to his side and throw outside.",
                    "The pre-snap read sits under the button row on the play-call screen (the Read button shows or hides it): your staff calls out everything they see.",
                ),
                Field(look(DefCall.BASE_ZONE, DefTendency.LEFT_CB_SHADES_INSIDE), Formation.DOUBLES),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Eight in the box and a safety creeping down. Best answer?",
                listOf("Inside run", "Play action", "HB screen"), 1,
                "They're selling out for the run, so play action fakes it and throws behind them. An inside run is the worst call here.",
                Field(look(DefCall.RUN_STUFF), Formation.I_FORM),
            ),
        ),
    )

    private val disguises = ClinicLesson(
        id = "read_disguise", chapter = ClinicChapter.READING, title = "Disguises and late tells",
        summary = "Why the look can lie, and how to catch it.", forRole = "OC / HC",
        pages = listOf(
            ClinicPage(
                "The look can lie",
                listOf(
                    "Defenses fake. A blitz look can drop into two-deep at the snap, and a safety can rotate late.",
                    "Better coordinators disguise more: roughly 1 snap in 7 against a weak one, close to 1 in 3 against the best.",
                ),
                Field(look(DefCall.BLITZ)),
            ),
            ClinicPage(
                "Watch for the late tell",
                listOf(
                    "When a look is fake, there's often a late hint at the end of the pre-snap read, like \"A safety is drifting back as the count goes\".",
                    "A late hint beats the shell: trust it. Sometimes there's no hint at all, and that's football.",
                ),
                Field(look(DefCall.BLITZ, hint = "A safety is drifting back as the count goes")),
            ),
            ClinicPage(
                "Read the scouting report",
                listOf(
                    "The weekly game plan scouting report tells you about their coordinator. Against a great one, lean on calls that are safe against several looks.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "It shows blitz, but your read says \"A safety is drifting back as the count goes\". What is it?",
                listOf("A real blitz", "Probably a two-deep shell", "Prevent"), 1,
                "That late hint means a safety is bailing to deep half: they're faking the blitz and playing two-deep.",
                Field(look(DefCall.BLITZ, hint = "A safety is drifting back as the count goes")),
            ),
        ),
    )

    private val beatingLooks = ClinicLesson(
        id = "beat_looks", chapter = ClinicChapter.READING, title = "What beats what",
        summary = "The cheat sheet behind every snap.", forRole = "OC / HC",
        pages = listOf(
            ClinicPage(
                "The call matchup",
                listOf(
                    "Your call against theirs decides where everyone starts and what job he has. This chart shows who that usually favors: green the offense, red the defense.",
                    "Talent still matters: an elite receiver can win against a perfect call, and a mismatch up front shows up whatever you call.",
                ),
                ClinicVisual.MatchupChart,
            ),
            ClinicPage(
                "Rules of thumb",
                listOf(
                    "Blitz: throw deep or screen behind it. Run stuff: play action. Two-deep: run the ball. Man press: go deep or run the QB. Prevent: take the free yards underneath.",
                    "Matching what you prepared in the weekly game plan adds a small bonus on top.",
                ),
            ),
            ClinicPage(
                "The red zone",
                listOf(
                    "Inside the 20 the field shrinks. Deep zones can't drop past the end line, so every defender sits closer to every route, windows get tight and throws get contested. Near the goal line the box fills up and runs get stuffed.",
                    "Routes shrink too: a go or post stops a yard short of the end line and works along it, so a fade near the goal line ends in the back corner of the end zone.",
                    "Expect it to get harder the closer you get: real NFL offenses score a touchdown on a little over half their trips inside the 20 and kick a field goal on most of the rest. Take the points when 4th and goal is long.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "They're in a two-deep shell. Which concept is usually best?",
                listOf("Deep shot", "Inside run", "Screen"), 1,
                "Two-deep takes away the deep ball but leaves only six in the box. Run it.",
            ),
            ClinicQuestion(
                "Prevent defense late in the half. Worst call?",
                listOf("Deep shot", "Quick pass", "Inside run"), 0,
                "Prevent puts everyone deep. Take the short stuff; deep shots run into a crowd.",
            ),
            ClinicQuestion(
                "4th and goal from the 9 in the first quarter. Usual smart call?",
                listOf("Go for it", "Kick the field goal", "Fake the kick"), 1,
                "The red zone squeezes the field, so 9 yards on one snap is a long shot. Take the three points early.",
            ),
        ),
    )

    private val watchTheDots = ClinicLesson(
        id = "watch_the_dots", chapter = ClinicChapter.READING, title = "Watch the dots, pick the next call",
        summary = "The play is decided by how all 22 players move.", forRole = "Everyone",
        pages = listOf(
            ClinicPage(
                "Nothing is decided at the snap",
                listOf(
                    "All 22 players move on their own once the ball is snapped. The yardage is whatever happens out there: who gets open, who holds his block, who takes a good angle.",
                    "Speed, strength and skill ratings show up as real movement. A faster receiver pulls away, and a better lineman stays on his man longer.",
                ),
            ),
            ClinicPage(
                "On a pass, watch the defenders",
                listOf(
                    "A man defender reacts a beat late to a sharp break, so slants, outs and double moves open a window. Crossing routes make him run around traffic.",
                    "Zone defenders drop to a spot and wait. Send two receivers at one of them, or sit a route down between them.",
                    "Deep routes need time. If the pocket caves in before the receiver gets there, call something quicker.",
                    "With nobody open and grass in front of him, a mobile quarterback takes off and runs. A spy on defense takes most of that away.",
                ),
            ),
            ClinicPage(
                "On a run, watch the edge",
                listOf(
                    "One defender keeps the edge on every wide run. If he gets walled off, the corner comes up to replace him.",
                    "On option plays one end is left unblocked. If he crashes on the back, the quarterback keeps it. If he stays home, the back gets it.",
                    "Use Replay to see who was free. The same look next time is your chance.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your deep routes keep coming open just after the quarterback is hit. Best answer?",
                listOf("A quicker pass or a screen", "The same deep shot again", "A longer play fake"), 0,
                "The routes are fine but there's no time for them. Get the ball out sooner, or make the rush pay with a screen.",
            ),
            ClinicQuestion(
                "On your zone read, the unblocked end crashes hard on the running back. Who should have the ball?",
                listOf("The running back", "The quarterback"), 1,
                "The end left his side open. A quarterback who reads it right pulls the ball and runs there.",
            ),
        ),
    )

    private val trickPlays = ClinicLesson(
        id = "trick_plays", chapter = ClinicChapter.READING, title = "Trick plays and fakes",
        summary = "Flea flickers, reverses, fake punts and onside kicks.", forRole = "OC / HC",
        pages = listOf(
            ClinicPage(
                "When tricks work",
                listOf(
                    "The Trick play tab has ten tricks: flea flicker, halfback pass, WR pass, double pass, Philly Special, hook and ladder, reverse, double reverse, end-around and Statue of Liberty.",
                    "A trick works when the defense over-commits. Call it against a loaded box, a blitz or press man. Against prevent or a two-deep shell it usually goes nowhere.",
                ),
                OffArt("flea_flicker"),
            ),
            ClinicPage(
                "The risks",
                listOf(
                    "Smart defenders and good coordinators sniff tricks out, and every time you run the same trick in a game it gets easier to read. A sniffed-out trick loses yards or gets picked off.",
                    "Every extra handoff or lateral is a fumble chance, and a back or receiver throwing is less accurate than your quarterback.",
                ),
                OffArt("reverse"),
            ),
            ClinicPage(
                "Fakes and onside kicks",
                listOf(
                    "On 4th down the head coach can fake a punt or field goal. It works best on short yardage when the return team isn't expecting it.",
                    "On kickoffs you can kick deep, squib or onside. Onside kicks work about half the time as a surprise, but only about 1 in 8 when they know it's coming.",
                    "They know it's coming when you trail late and can't get the ball back otherwise: about two minutes left with three timeouts (a little more for each one used), or two scores down inside five minutes. Earlier than that, coaches kick deep and trust the defense. What matters is whether the hands team is out there: then it's about 1 in 8.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "They show a run blitz with eight in the box. Best trick?",
                listOf("Flea flicker", "Hook and ladder", "None, tricks never work"), 0,
                "Eight in the box means the safeties are coming up for the run. The flea flicker throws it right over them.",
            ),
            ClinicQuestion(
                "You already ran the reverse twice this game. What happens if you call it again?",
                listOf("It's more likely to work", "The defense is more likely to sniff it out", "Nothing changes"), 1,
                "Defenses catch on. Each repeat makes the same trick easier to read.",
            ),
        ),
    )

    private val selfScout = ClinicLesson(
        id = "self_scout", chapter = ClinicChapter.READING, title = "They scout you too",
        summary = "Habits get punished. The halftime self-scout shows yours.",
        pages = listOf(
            ClinicPage(
                "The other sideline is watching",
                listOf(
                    "The computer coordinator tracks what you call on each down and distance, from each formation, and which plays you repeat.",
                    "It leans its calls toward whatever beats your habits. Better coordinators lean harder, and they bring film from your last few games.",
                    "It never sees the play you picked, only your history. Mix it up and it has nothing to go on.",
                ),
            ),
            ClinicPage(
                "How habits cost you",
                listOf(
                    "Run every 1st down and they load the box on 1st down. Throw every 3rd and long and they drop into two-deep.",
                    "If a formation always means run (or always pass), a sharp defense can check out of its call after you line up.",
                    "Call the same play over and over and defenders start jumping it. On defense, repeat a coverage and their quarterback reads it.",
                    "Feed one receiver all day and the defense keys on him: after his first couple of catches a safety rolls his way and a linebacker walls his routes, so each extra catch gets harder. Your quarterback spreads the ball around, and his better receivers still get the most looks. Spread it around too, and the keyed-on man opens up the others.",
                ),
            ),
            ClinicPage(
                "Self-scout at halftime",
                listOf(
                    "At halftime you get a predictability meter: green is hard to read, red means they know what's coming.",
                    "It lists your tells, what's working, what they've changed, and how to break the habit. Your coordinator also warns you during the game.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You've run from the Pistol every time today. What might the defense do?",
                listOf("Nothing, it can't see formations", "Check to a run defense after you line up", "Call prevent"), 1,
                "A formation that always means run is a tell. Throw from it now and then to keep them honest.",
            ),
            ClinicQuestion(
                "Your top receiver has eight catches by halftime. What happens next?",
                listOf("He keeps getting open just as easily", "The defense keys on him, so the others open up", "He's taken out of the game"), 1,
                "Defenses adjust to the man hurting them. Each extra catch gets harder, so work the receivers they leave alone.",
            ),
            ClinicQuestion(
                "What's the best way to keep the computer from reading you?",
                listOf("Call the same play until it stops working", "Mix your calls by down and formation", "Always run on 1st down"), 1,
                "It only learns from your history. A balanced caller gives it nothing to lean on.",
            ),
        ),
    )

    private val halftimeLockerRoom = ClinicLesson(
        id = "halftime_locker_room", chapter = ClinicChapter.GAME_DAY, title = "The halftime locker room",
        summary = "Speeches, second-half styles and adjustments.",
        pages = listOf(
            ClinicPage(
                "The speech",
                listOf(
                    "At halftime you talk to the team. A head coach talks to everyone; a coordinator talks to his own side of the ball.",
                    "Stay calm: a small lift that never backfires. It does the most when the game is close or you lead.",
                    "Light a fire: a bigger lift when you trail, but it's a gamble. A close-knit locker room rallies; a fractured one may play tight.",
                    "Fix one thing: no team-wide lift, but a solid boost on one problem, like stopping the run or holding onto the ball.",
                    "Speeches are modest and wear off: full strength in the 3rd quarter, half in the 4th, gone in overtime. The other sideline gives one too.",
                ),
                ClinicVisual.Table(listOf(
                    "Stay calm" to "Small lift, no risk",
                    "Light a fire" to "Big lift or a small drop",
                    "Fix one thing" to "Boost on one problem",
                )),
            ),
            ClinicPage(
                "Second-half styles",
                listOf(
                    "Pick how your staff calls each side you control: run first, pass first, ball control or aggressive on offense; bring pressure, bend don't break, stop the run or take away the pass on defense.",
                    "Styles steer the calls your staff makes whenever you aren't calling that side, and the quiet snaps in Key moments. Aggressive and ball control also change how bold the staff is on 4th down.",
                    "Your staff suggests styles from the first half, and computer coaches adjust too: a team getting run on loads the box, a team down big throws more.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You're down 14 and the locker room is fractured. Which speech is the safe choice?",
                listOf("Light a fire", "Stay calm or fix one thing", "It doesn't matter"), 1,
                "A fiery speech to a fractured room often falls flat. Calm never backfires, and fixing one thing always helps that one thing.",
            ),
            ClinicQuestion(
                "When does a halftime speech wear off?",
                listOf("Never", "Half strength in the 4th quarter, gone in overtime", "After one drive"), 1,
                "The lift is strongest right out of the locker room and fades as the game goes on.",
            ),
        ),
    )

    // ---------------- Calling the defense ----------------

    private val callingDefense = ClinicLesson(
        id = "calling_defense", chapter = ClinicChapter.DEFENSE, title = "Calling the defense",
        summary = "Reading formations and picking coverages.", forRole = "DC / HC",
        pages = listOf(
            ClinicPage(
                "Read the formation",
                listOf(
                    "As DC you see the offense line up first. Heavy sets like the I-formation lean run; empty and trips lean pass. Your staff tells you what they usually do from it.",
                    "Offenses have habits too, like running from the I-formation almost every time. The scouting report hints at them.",
                ),
            ),
            ClinicPage(
                "Read the art",
                listOf(
                    "Tap a call type first (base zone, two-deep, man press, blitz, run stuff, prevent, goal line or ★ My plays), then pick from all its defenses at once.",
                    "Red lines rush the passer. Blue bubbles are deep zones, yellow are hook zones, purple are flats, and dashed lines are man coverage.",
                ),
                DefArt("c3_sky"),
            ),
            ClinicPage(
                "Pressure costs coverage",
                listOf(
                    "Every extra rusher is one less defender in coverage. Cover 0 sends six with nobody deep: a sack or a touchdown.",
                    "Blitz on obvious passing downs, sit in two-deep against deep threats, and load the box against teams that pound the run.",
                ),
                DefArt("c0_blitz"),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "The offense lines up in the I-formation on 2nd and 2. Best call?",
                listOf("Prevent", "Run stuff", "Two-deep shell"), 1,
                "Short yardage from a heavy set: load the box with run stuff. Watch for play action.",
            ),
        ),
    )

    private val bigDecisions = ClinicLesson(
        id = "big_decisions", chapter = ClinicChapter.DEFENSE, title = "Big decisions",
        summary = "4th downs, two-point tries, timeouts, halftime.", forRole = "HC",
        pages = listOf(
            ClinicPage(
                "4th down",
                listOf(
                    "Go for it, punt or kick. Your staff gives advice, but it's your call.",
                    "Kicks work like real NFL kicking: almost automatic inside 40 yards, about 8 in 10 from the 40s and about 7 in 10 from the 50s. A strong, accurate kicker adds a few yards of range, and wind, cold and rain take some away. The extra point is a 33-yard kick that goes in about 95% of the time. A missed field goal gives the other team the ball where it was kicked from, or at their own 20 if that's closer to the goal line.",
                    "Short yardage near midfield is often worth going for, especially when you're behind late. Computer coaches go for it between once and twice a game, like real ones: 4th and short past midfield, and 4th and a few in the no-man's-land between punting and field goal range.",
                ),
            ),
            ClinicPage(
                "Timeouts and halftime",
                listOf(
                    "You get 3 timeouts a half. Save them to stop the clock late. The other sideline uses theirs too, even while you're calling plays.",
                    "With one play left in a half and the ball in range, computer head coaches kick the field goal on any down: they run the clock down to 0:03 and call timeout first.",
                    "You can too. When you call your own offense as head coach, a \"Kick field goal\" button shows on the play-call screen on 1st to 3rd down when you're in range with 40 seconds or less left in a half, or in overtime. With the clock running the kick team has to hurry on, which takes about 8 seconds, so call a timeout first if time is short.",
                    "At halftime the head coach can change who calls each side, adjust the game plan, give a speech and set the second-half styles (see \"The halftime locker room\").",
                ),
            ),
            ClinicPage(
                "Overtime",
                listOf(
                    "In the regular season overtime is one 10-minute period with two timeouts each. Both teams get the ball, even if the first one scores a touchdown. After that the next score wins, and if nobody has won when time runs out, it's a tie.",
                    "In the playoffs there are no ties: both teams still get the ball, and they play 15-minute periods until somebody wins. If the team that kicks off scores on a safety or a turnover return, the game is over.",
                    "Going for two in regulation works the same way: you call the snap from the 2. A defensive foul on the try moves the ball half the distance and the try is run again. An offensive foul is walked off the other way (5 yards for a false start, 10 for holding) and the try is run again from there.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "4th and 1 at their 45, down 6 with four minutes left. What do most good coaches do?",
                listOf("Punt", "Go for it", "Try a 62-yard field goal"), 1,
                "One yard, midfield, trailing late: go for it. A punt gives the ball back with little time to get it again.",
            ),
        ),
    )

    private val specialTeams = ClinicLesson(
        id = "special_teams_calls", chapter = ClinicChapter.DEFENSE, title = "Special teams calls",
        summary = "Return side, fair catch, punt block, pooch punts, icing the kicker.", forRole = "HC",
        pages = listOf(
            ClinicPage(
                "Setting the return",
                listOf(
                    "When the other team punts or kicks off, the head coach sets the return. Return left, middle or right builds a wall of blockers on that side.",
                    "Guess the side the ball goes and your returner runs behind the wall for a bigger gain, and a much better shot at a long one. Guess wrong and he's cut off. Middle is the steady call.",
                    "Every punter and kicker has a favourite side, and your staff has seen it on film: listen to the advice line.",
                ),
                Table(listOf(
                    "Return left / right" to "Big gain if they kick it that way, short one if not",
                    "Return middle" to "Steady whatever side they kick to",
                    "Fair catch" to "No return, no fumble. On a kickoff the ball comes out to the touchback spot (the 35 today)",
                )),
            ),
            ClinicPage(
                "Punt block and punt safe",
                listOf(
                    "Punt block sends ten after the punter. Blocks are rare in the real NFL (about 1 punt in 150), but an all-out rush gets several times as many, and some are scooped for touchdowns.",
                    "The price: nobody stays back to block for a return, a fake punt goes for big yards, and hitting the punter is a penalty. Running into him is 5 yards; roughing him is 15 yards and a first down.",
                    "Fair catch is also punt safe: your regular defense stays on the field, which stops most fake punts. Use it on short yardage near midfield or when they're behind late.",
                ),
            ),
            ClinicPage(
                "Pooch and coffin-corner punts",
                listOf(
                    "Past midfield a full punt usually goes into the end zone for a touchback, and they start at the 20. Two punts pin them deeper.",
                    "A pooch punt is high and short, aimed at about their 8. Most are fair caught or downed, though some still bounce into the end zone.",
                    "A coffin-corner punt is aimed out of bounds near their 6. There's no return, but a miss can go out early or into the end zone.",
                ),
            ),
            ClinicPage(
                "Icing the kicker",
                listOf(
                    "When the other team lines up a kick to tie or win late in the 4th quarter, or any overtime kick, you're asked if you want to ice the kicker: a timeout right before the snap.",
                    "In real football icing barely works. Studies find it takes a couple of points off the make rate at most, and it costs you the timeout. Computer coaches ice your kicker in big moments too.",
                    "If they line up the kick before 4th down on the last play of a half, your timeout comes once the kick team is set, and they kick right after it.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "They punt on 4th and 2 from midfield, trailing late. What return call?",
                listOf("Punt block", "Fair catch (punt safe)", "Return left"), 1,
                "Short yardage, trailing late: a fake is likely. Punt safe keeps your defense on the field.",
            ),
            ClinicQuestion(
                "4th and 9 at their 38. What punt keeps them out of a touchback?",
                listOf("A full punt", "A pooch punt", "A squib kick"), 1,
                "From their 38 a full punt usually reaches the end zone. A pooch is aimed to land around their 8.",
            ),
        ),
    )

    private val otherSideline = ClinicLesson(
        id = "other_sideline", chapter = ClinicChapter.DEFENSE, title = "How the other sideline thinks",
        summary = "Computer coaches decide 4th downs, two-point tries and timeouts like real ones.",
        pages = listOf(
            ClinicPage(
                "4th downs",
                listOf(
                    "Computer head coaches weigh what each choice is worth in points: the distance, the field position, their kicker and how their offense matches up with your defense.",
                    "Like real coaches they are a bit more careful than the math says, most of all deep in their own end. Every club's coach has his own style, so some gamble far more than others.",
                    "Late in the game the scoreboard takes over: a team that's behind with little time stops punting, a team that's ahead plays it safe and takes points that make it a two-score game.",
                ),
            ),
            ClinicPage(
                "Two-point tries",
                listOf(
                    "In the second half they follow the real two-point chart. Down 2: tie it. Down 5: make it a field goal game. Down 10, 13 or 16: save a possession. Up 1, 5, 12 or 15: stretch the lead to 3, 7, 14 or 17.",
                    "Down 8 they go for two too, the modern analytics call: make it and the next touchdown and kick wins; miss it and a touchdown plus two still ties.",
                    "In the first half most kick. The boldest coaches go for two down 2 or 5 or up 1 even then. Real NFL teams try about one two-pointer every four games.",
                ),
            ),
            ClinicPage(
                "The clock",
                listOf(
                    "A trailing defense burns its timeouts late so it gets the ball back with time left. Before halftime, a defense may call timeouts to make a backed-up offense punt.",
                    "On offense they save the last timeout for the field goal team when a kick is all they need. Backed up with the half running out, they just run the ball.",
                    "Facing a Hail Mary, defenses drop everybody deep. Behind late while you run the clock, they load the box to stop the run.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You lead by 4 with 2:30 left and run the ball. The other team has all 3 timeouts. What will they do?",
                listOf("Save them for overtime", "Call timeouts after your plays to stop the clock", "Nothing, the game is over"), 1,
                "A trailing defense stops the clock after your runs so it can get the ball back with time to score.",
            ),
            ClinicQuestion(
                "A computer team scores a 4th-quarter touchdown and now trails by 2. What does the chart say?",
                listOf("Kick the extra point", "Go for two to tie it"), 1,
                "Down 2 after the touchdown, a successful two-point try ties the game.",
            ),
        ),
    )

    // ---------------- Your week ----------------

    private val quickPlay = ClinicLesson(
        id = "quick_play", chapter = ClinicChapter.DEFENSE, title = "Exhibitions and scenarios",
        summary = "Play any matchup or win from a tough spot, outside your career.",
        pages = listOf(
            ClinicPage(
                "Exhibition games",
                listOf(
                    "Tap Exhibition on the title screen to play one game between any two teams, with their real ratings and rosters.",
                    "Pick home, away or a neutral site, which side you call, and the game length. You're always the head coach, so 4th downs, two-point tries and timeouts are yours.",
                    "Exhibitions never touch your career saves. Leave one mid-game and a Resume card brings you back to the same snap.",
                ),
            ),
            ClinicPage(
                "Scenarios",
                listOf(
                    "Each scenario drops you into a late-game spot: the real score, clock, ball, down and timeouts. You call every snap.",
                    "Win the game to beat it. The list remembers what you've beaten. Watch the clock: timeouts, hurry-up tempo and passes to the sideline stop or save time.",
                    "Hold the lead is an All-Pro test: up 3 against a better team with no timeouts of your own. Keep everything in front of you; a field goal only sends it to overtime.",
                ),
                Table(listOf(
                    "Rookie / Pro" to "Fair fights you should win with smart calls.",
                    "All-Pro" to "You'll need a gamble to pay off.",
                    Award.MVP.short to "One play, everything on it.",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Does an exhibition game change your career?",
                listOf("Yes, it counts as a game", "No, it's saved separately", "Only if you win"), 1,
                "Exhibitions and scenarios live in their own save, apart from your career slots.",
            ),
        ),
    )

    private val reportCard = ClinicLesson(
        id = "report_card", chapter = ClinicChapter.DEFENSE, title = "Your report card",
        summary = "Grades for every coach after every game, and how your key calls are judged.",
        pages = listOf(
            ClinicPage(
                "Coach grades",
                listOf(
                    "After every game, the head coach and both coordinators on each sideline get a grade from 0 to 100, on the same scale as player film grades.",
                    "Coordinators are graded on their unit against what both teams' talent projected: points, the share of snaps it won, 3rd downs and turnovers. A defense's grade is the mirror of the offense it faced.",
                    "The head coach is graded on the result against the odds before kickoff, both units, the big decisions and penalties. Beating a favorite grades well; losing as a big favorite doesn't.",
                ),
                Table(listOf(
                    "90+" to "Elite",
                    "80-89" to "Very good",
                    "70-79" to "Good",
                    "60-69" to "Average day",
                    "50-59" to "Below average",
                    "Under 50" to "Poor",
                )),
            ),
            ClinicPage(
                "Key calls",
                listOf(
                    "Up to eight of your team's biggest calls are graded: 4th-down decisions, two-point decisions, 3rd downs in a close second half or in the red zone, and two-minute drives. Garbage time doesn't count.",
                    "Each one is replayed from that exact snap many times with every other choice, and the rest of the game is simulated. Your win chance with your call is compared with the others, on the same dice, so luck on the play itself doesn't decide the grade.",
                    "A call as good as any choice grades 70 or better; one clearly better than most grades in the 80s or 90s; giving up real win chance grades lower.",
                    "Calls made by your computer coordinators count too, and go into their grades. On the post-game screen, tap a key call to watch that snap again.",
                ),
            ),
            ClinicPage(
                "Grades over a season",
                listOf("The Career tab's Coaching grades page keeps every report card for two seasons, with season averages for you and your staff. Use it to spot a coordinator who keeps losing the big moments."),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You punt on 4th and 1 near midfield and the defense holds. Why could the punt still grade low?",
                listOf("Going for it won more often when the rest of the game was replayed", "The punt was short", "Punts always grade low"), 0,
                "Key calls are graded by win chance over many replays of the rest of the game, not by how that one game went.",
            ),
            ClinicQuestion(
                "Your offense scores 24 against a defense it was projected to score 35 on. What happens to the OC's grade?",
                listOf("It drops: the unit fell short of what the matchup projected", "It rises: 24 points is a lot", "Nothing: only wins count"), 0,
                "Coordinator grades compare the day with what both teams' talent projected.",
            ),
        ),
    )

    private val historicMoments = ClinicLesson(
        id = "historic_moments", chapter = ClinicChapter.DEFENSE, title = "Historic moments and call grades",
        summary = "Famous finishes with the real players, and how your calls are graded.",
        pages = listOf(
            ClinicPage(
                "Relive the finish",
                listOf(
                    "Historic moments drop you into famous NFL games at the exact real spot: score, clock, ball, down and timeouts, taken from the real play-by-play.",
                    "The players who played that day are on the field. Linemen and others the box score doesn't list are filled in around them.",
                    "After the final whistle you'll see what really happened on that drive, play by play.",
                    "There are 41 moments, from the Super Bowl of January 2000 to a 2024 Hail Mary, listed oldest first. In some you need a score; in others you're on defense and must stop the real drive, or you're ahead and must run out the clock.",
                ),
            ),
            ClinicPage(
                "Call grades",
                listOf(
                    "In the last six minutes, each call is graded the moment you make it: the game plays out the rest of the way dozens of times for your call and for every other kind of call.",
                    "The grade compares your win chance with the best option, so a smart call that gets unlucky still grades well.",
                    "Every option plays out on the same dice, and a gap smaller than the what-if games' own luck doesn't count against you.",
                ),
                Table(listOf(
                    "Great call" to "Within 3% of the best option (after luck).",
                    "Good call" to "Within 8%.",
                    "Risky call" to "Clearly gave up 9 to 15%.",
                    "Costly call" to "Clearly gave up more than 15%.",
                )),
            ),
            ClinicPage(
                "Today's moment",
                listOf(
                    "Every day there's one featured moment on the title screen. Only your first try of the day counts: win on back-to-back days to build a streak.",
                    "Want a nudge? Turn on the daily reminder (title screen or Career tab settings) and pick a time. Your phone gets one notification that day only if you haven't played yet. Tap it to jump straight to today's moment.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your deep shot falls incomplete but was graded a Great call. Why?",
                listOf("Grades ignore the result and compare win chances", "It was a lucky guess", "Incompletions stop the clock"), 0,
                "The grade is worked out before the play runs, from how often each call wins from that spot.",
            ),
        ),
    )

    private val week = ClinicLesson(
        id = "the_week", chapter = ClinicChapter.WEEK, title = "Practice, plan, depth chart",
        summary = "The 2-to-4-minute week between games.",
        pages = listOf(
            ClinicPage(
                "Practice",
                listOf(
                    "Set Light, Normal, Hard or Rest for each position group, Monday to Thursday. Hard grows players faster but tires them and risks injuries.",
                    "Watch the energy bar: tired players play worse on Sunday. Pick a weekly focus to aim the growth, and rest individual players who need it.",
                    "Bye weeks count too: your practice plan still runs (growth and injury risk), and players get extra rest. Use the \"Bye week development\" plan to make the most of it.",
                    "An injury \"out 2 weeks\" means he misses your next 2 games. The Injury report lesson covers the rest.",
                ),
            ),
            ClinicPage(
                "Player growth during the season",
                listOf(
                    "Like real players, yours do most of their growing in the offseason. During the season a typical player gains only 1 or 2 overall, rookies and fast developers a bit more, veterans less.",
                    "Every team in the league grows by the same rules, so your opponents get better as the year goes on too.",
                    "Your practice plan is a modest edge, not a shortcut: heavier weeks or a focus on a group grow players up to about 40% faster than the staff's normal week, at the cost of energy and injuries. A rested player still learns from game reps.",
                ),
            ),
            ClinicPage(
                "Game plan",
                listOf(
                    "The scouting report lists the opponent's habits. Prepare up to 3 points, like \"Beat their blitz\". Calls that match get a small bonus in the game.",
                ),
            ),
            ClinicPage(
                "Depth chart and locker room",
                listOf(
                    "Drag players by the handle to set starters. Auto-fill sorts by rating and moves players who are out to the bottom. A questionable starter keeps his spot: if he doesn't suit up, the next man plays.",
                    "Starting the same group week after week builds chemistry. Benching a star or ignoring playing time hurts morale, and upset players want more money to stay. How much a player minds depends on his personality (see Player personalities).",
                    "The locker room has at most one situation a week, answered in one tap.",
                    "Team chemistry rises with wins and good locker-room calls and falls with losses. Every week it drifts a little back toward the middle, and a new season starts it halfway back, so staying high takes steady winning.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your starters are exhausted before a big game. What helps most?",
                listOf("Hard practice all week", "Light days or rest for tired groups", "Shuffle the whole depth chart"), 1,
                "Light and rest days restore energy. Shuffling the depth chart costs group chemistry.",
            ),
            ClinicQuestion(
                "You practice Hard every day all season. How much faster do your players grow than a rival's?",
                listOf("Twice as fast or more", "Up to about 40% faster", "No faster at all"), 1,
                "Practice gives a modest edge. Every team grows during the season, and most growth comes in the offseason.",
            ),
        ),
    )

    private val captains = ClinicLesson(
        id = "captains", chapter = ClinicChapter.WEEK, title = "Captains and leaders",
        summary = "Who your players follow, and how they keep the locker room steady.",
        pages = listOf(
            ClinicPage(
                "The captain vote",
                listOf(
                    "Before every season your players vote for 4 captains: 2 on offense and 2 on defense. You'll see the vote in the Locker room.",
                    "Players vote for leaders they respect: veterans, long-time starters, smart (high awareness) players and natural leaders. Each player's Leadership number is on his player page.",
                    "As head coach, once a season you may replace one captain with your own pick. It costs a little team chemistry, because some players wanted their vote to stand.",
                    "As OC or DC you can't change captains: the head coach owns that call, like on real clubs.",
                ),
            ),
            ClinicPage(
                "What captains do",
                listOf(
                    "Captains steady the room. After a loss, or when stars are unhappy, team chemistry drops less. When chemistry is low, they pull it back up a little each week.",
                    "Steady captains also talk to one unhappy teammate a week. He plays without the upset penalty that week, but bench him again and he'll be upset again.",
                    "Captains call the players-only meetings, too.",
                    "Losing a captain to injury costs you nothing: he still leads from the sideline. Nothing about captains is left to chance.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your best captain is hurt for 4 weeks. What happens to the locker room?",
                listOf("Chemistry crashes", "Nothing: he still leads from the sideline", "The team votes a new captain"), 1,
                "An injured captain keeps leading. Only a new season brings a new vote.",
            ),
            ClinicQuestion(
                "Who do players usually vote for?",
                listOf("The rookie with the best stats", "Respected veterans and long-time starters", "Whoever the coach likes"), 1,
                "Experience, starting week after week, awareness and natural leadership earn votes.",
            ),
        ),
    )

    private val injuries = ClinicLesson(
        id = "injury_report", chapter = ClinicChapter.WEEK, title = "Injuries and the injury report",
        summary = "Who is hurt, for how long, and whether to play him.",
        pages = listOf(
            ClinicPage(
                "Injuries on the field",
                listOf(
                    "Players get hurt during games, on both teams: two or three a game leave the field, most often the ball carrier or a player in a big hit or a sack.",
                    "About half are knocks (a stinger, cramps, getting shaken up). He sits a few plays and jogs back on, then is listed probable next week.",
                    "Others are questionable to return: the trainers look at him on the sideline and he comes back or is ruled out. Your next man up plays meanwhile; the in-game depth chart shows who is out.",
                    "Real injuries have real timelines: an ankle sprain is 1 to 3 weeks, a high ankle sprain 3 to 6, an MCL sprain 2 to 6, a broken collarbone 6 to 10, a torn ACL ends the season.",
                ),
            ),
            ClinicPage(
                "Concussion protocol",
                listOf(
                    "A player with a possible concussion leaves the game and cannot come back that day. That's the rule in the NFL.",
                    "Then he goes through the five-step return-to-play protocol: rest until symptom-free, light exercise, football drills, non-contact practice, then full contact. Usually 1 to 2 weeks.",
                    "Only the doctors can clear him: you can't put a player in the protocol on the field. A second concussion in the same season takes longer, a third much longer.",
                ),
            ),
            ClinicPage(
                "The availability report",
                listOf(
                    "Every club lists its hurt players before each game as questionable, doubtful or out. The staff also mark players who practiced in full with a knock as probable. Yours and your opponent's are on the Injury report screen.",
                    "The head trainer gives a range of weeks for each injury. A better training room (Facilities) makes the estimate sharper and heals players faster.",
                    "Questionable (one week from healthy) and doubtful (two weeks) players can play hurt. Pick Play him, Sit him, or Trainers decide (they lean toward playing questionable players and sitting doubtful ones).",
                ),
            ),
            ClinicPage(
                "Play him or sit him?",
                listOf(
                    "Playing hurt, a questionable player is at about 91% and has roughly a 15% chance of a setback; doubtful is about 82% and a 1 in 3 chance. Sturdy players (high injury resistance) risk less.",
                    "A setback adds a week or two out. Sitting him is free: he is healthy next week.",
                    "Rule of thumb: play a hurt star in a game that decides your season, sit him against a team you should beat comfortably.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your QB took a hit and is in the concussion protocol. Can you play him if the game is close?",
                listOf("Yes, if you mark him Play him", "No, only the doctors can clear him", "Only in the second half"), 1,
                "A concussed player never returns the same day, and only the doctors clear him after the five-step protocol.",
            ),
            ClinicQuestion(
                "Your star corner is questionable against a team you should beat easily. What's the safer call?",
                listOf("Play him", "Sit him", "It makes no difference"), 1,
                "Playing hurt risks a setback for a small gain. Against a weaker team, resting him keeps him healthy for the games that matter.",
            ),
        ),
    )

    private val filmGrades = ClinicLesson(
        id = "film_grades", chapter = ClinicChapter.WEEK, title = "Film grades",
        summary = "Every player gets a 0-100 grade from the game film. Use it to set your depth chart.",
        pages = listOf(
            ClinicPage(
                "Grading the tape",
                listOf(
                    "After every game your staff grade the film snap by snap, like a real NFL staff. Each player gets credit or blame for his own job on each play: a block that held or got beaten, a route won, a throw on target, a tackle made, a pass broken up, a penalty.",
                    "A player who barely played (fewer than 6 snaps) isn't graded that week. Kickers and punters are graded on every kick.",
                ),
                Table(listOf(
                    "90+" to "Elite game",
                    "80s" to "Very good",
                    "70s" to "Good",
                    "60s" to "An average day's work",
                    "50s" to "Below average",
                    "Under 50" to "A rough day",
                )),
            ),
            ClinicPage(
                "Season grade and trend",
                listOf(
                    "The season grade averages every game, counting each by how many snaps he played. The trend arrow compares his last two games with the rest of the season.",
                    "Ratings say what a player can do. Film grades say what he actually did. A higher-rated starter can still lose his spot to a backup who keeps winning on tape.",
                ),
            ),
            ClinicPage(
                "Using it on the depth chart",
                listOf(
                    "Open Film grades from the Team tab, or the Film button on the depth chart. The depth chart shows each player's season grade, and the starter-versus-backup comparison adds a Film grade row.",
                    "Once a backup has been graded in two games and beats a starter by 8 or more, the staff flag it. They also flag a starter in a slump. The call is still yours.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your starting linebacker is rated 78 and grades 58 on the season. His backup is rated 74 and grades 69 over three games. What does the film say?",
                listOf("Ratings win, keep the starter", "The backup is outplaying him on tape", "Grades only matter for quarterbacks"), 1,
                "The backup is beating him by 11 on film. Ratings are what a player can do; grades are what he did. You decide whether to make the switch.",
            ),
        ),
    )

    private val filmRoom = ClinicLesson(
        id = "film_room", chapter = ClinicChapter.WEEK, title = "The film room",
        summary = "Study the opponent's favorite calls before the game.",
        pages = listOf(
            ClinicPage(
                "Watch their film",
                listOf(
                    "Every game week the Film room (on the Week screen and in the Game plan, not to be confused with Film grades) has six clips of your next opponent: the calls they really like on 1st down, 3rd and long, short yardage and more.",
                    "Each clip asks one easy question: name the formation, the kind of play, the coverage, or count the deep safeties. After you answer, it shows what they ran, the tell, and what beats it.",
                    "A head coach sees three clips of their offense and three of their defense. An offensive coordinator studies their defense, a defensive coordinator their offense.",
                ),
                Field(look(DefCall.TWO_DEEP), Formation.I_FORM),
            ),
            ClinicPage(
                "Why it matters",
                listOf(
                    "Every call you identify is one your players recognize on game day. When the opponent runs it, your side reacts a beat sooner: a small edge on those snaps.",
                    "It's smaller than a game plan point and it never wins a game by itself. Miss a clip and nothing bad happens, you just don't get that edge.",
                    "The film room is optional and closes at kickoff. Answers are final, so look before you tap.",
                ),
            ),
            ClinicPage(
                "Quick guide to formations",
                listOf(
                    "Under center with a fullback and tailback stacked behind: I-Form, a running formation.",
                    "QB 5 yards back (the gun) with three receivers to one side: Gun Trips. Two on each side: Gun Doubles. Nobody next to the QB: Empty, almost always a pass.",
                    "Pistol puts the QB 4 yards back with the back right behind him, good for both runs and passes.",
                ),
                OffArt("power_o"),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You named their 3rd-and-long blitz on film. What happens in the game?",
                listOf("They can't blitz anymore", "Your offense gets a small edge when they blitz", "You win automatically on 3rd down"), 1,
                "Film study gives a small edge on snaps where they use a call you recognized. They still call it, and it still has to be beaten.",
            ),
            ClinicQuestion(
                "The QB is under center with a fullback and tailback lined up behind him. What formation is it?",
                listOf("Gun Empty", "I-Form", "Gun Trips"), 1,
                "Two backs stacked behind a QB under center is the I-formation, a running look.",
                Field(look(DefCall.BASE_ZONE), Formation.I_FORM),
            ),
        ),
    )

    private val matchups = ClinicLesson(
        id = "matchup_adjustments", chapter = ClinicChapter.WEEK, title = "Matchup adjustments",
        summary = "Game-plan against one great player, and pay for it somewhere else.",
        pages = listOf(
            ClinicPage(
                "Plan for their best player",
                listOf(
                    "The game plan screen lists the key players on film: their top target, their quarterback's legs and their best pass rusher. Under them, pick up to 2 matchup adjustments for each side of the ball you run.",
                    "Leave them alone and your staff picks for you, only against a player good enough to worry about. The other team's staff does the same against you, and the report warns you what to expect.",
                ),
            ),
            ClinicPage(
                "On defense",
                listOf(
                    "Shadow: your best cover corner lines up over their best receiver wherever he goes. Great when your corner can run with him, but your other corners now face their other receivers.",
                    "Double: a safety rolls over the top of their best receiver. He is blanketed, but there is less help deep elsewhere and one fewer man against the run.",
                    "Spy: a linebacker mirrors the quarterback. Scrambles and keepers are cut short, but you rush one fewer man or leave a hole in the zone. Wasted on a pocket passer.",
                ),
            ),
            ClinicPage(
                "On offense",
                listOf(
                    "Slide and chip: the line slides toward their best pass rusher and your back or tight end hits him on the way out. He gets home far less, but those players release late on their routes.",
                    "Feed your best receiver: the quarterback looks to him first. He gets more chances, but the defense sees it coming.",
                    "At halftime you can change your matchup adjustments for the second half.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Their quarterback has a speed of 62 and never runs. Should you spy him?",
                listOf("Yes, always spy", "No, the spy is wasted and costs you a rusher or a zone defender", "Only on 3rd down"), 1,
                "A spy only pays off against a quarterback who can hurt you with his legs.",
            ),
            ClinicQuestion(
                "You double their star receiver with a safety. Where are you weaker?",
                listOf("Deep elsewhere and against the run", "Nowhere", "Only on special teams"), 0,
                "The safety over the top is no longer helping deep on the other side or filling against the run.",
            ),
        ),
    )

    private val shortcuts = ClinicLesson(
        id = "week_shortcuts", chapter = ClinicChapter.WEEK, title = "To-do list, plans and sim ahead",
        summary = "Spend your time on what matters and skip ahead safely.",
        pages = listOf(
            ClinicPage(
                "The week's to-do list",
                listOf(
                    "The Week screen tells you how many things need you: an injured or suspended starter, a locker room situation, a discipline case, a player story decision, a group that will be worn down, or a trade offer.",
                    "Below those are reminders your staff will cover if you skip them, like practice and the game plan. Tap any line to go there.",
                ),
            ),
            ClinicPage(
                "Saved practice plans",
                listOf(
                    "Practice has ready-made plans (Standard, Recovery, Physical, Bye week development). Set up a week you like and save it under a name like \"Rivalry week\" to load it later in one tap.",
                    "As OC or DC the head coach sets intensity, so a plan only changes your focus and who rests.",
                ),
            ),
            ClinicPage(
                "Sim ahead",
                listOf(
                    "Sim ahead lets your staff run the week and quick-sims the games: next week, until you're needed, or to the end of the regular season.",
                    "It stops early when a starter gets hurt, a trade offer comes in, a locker room situation, a discipline decision or a player story decision comes up, or a big game is next (rivalry, top-10 opponent or a playoff game), so you can play that one yourself.",
                    "Choose which of these stop it in Career, Settings. In the offseason, \"Sim to the draft\" lets the staff handle your free agents and free agency.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You press \"Until I'm needed\" and next week is your rivalry game. What happens?",
                listOf("The rivalry game is quick-simmed", "It stops before the rivalry game so you can play it", "It skips the rest of the season"), 1,
                "With the big-game stop on, sim ahead stops before rivalry, ranked and postseason games.",
            ),
        ),
    )

    private val personalities = ClinicLesson(
        id = "personalities", chapter = ClinicChapter.WEEK, title = "Player personalities",
        summary = "Film junkies, hotheads, divas and leaders: who they are and how to handle them.",
        pages = listOf(
            ClinicPage(
                "Every player has a personality",
                listOf(
                    "Tap any player to see his personality on his profile. It never changes. You learn a draft prospect's once he is scouted twice.",
                    "Most players are Steady. The effects of the rest are small on purpose: they color your locker room, they don't decide games.",
                ),
            ),
            ClinicPage(
                "What each one does",
                listOf(
                    "Film junkie: grows about 15% faster in practice. Coaster: about 15% slower. Across a whole roster these even out, so no team gets a free boost.",
                    "Team first: only upset about playing time if he is clearly better (10+ overall) than the starter, shrugs off criticism at the podium, and takes a little less to stay.",
                    "Leader: a natural leader gets +10 leadership, so his teammates are much more likely to vote him a captain, and captains steady the locker room.",
                    "Hothead: upset sooner when benched (3+ overall better than the starter), and if you criticize him in a press conference he fires back, costing a little team chemistry.",
                    "Diva: upset if he sits behind anyone rated lower, praise in public pulls the room a little toward himself, and he is the most likely to hit free agency.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your backup receiver is 2 overall better than the starter. Who is most likely to be upset about sitting?",
                listOf("A team-first player", "A diva", "A steady player"), 1,
                "A diva is upset by any benching behind a lower-rated starter. Steady players need a 5-point gap, team-first players 10.",
            ),
            ClinicQuestion(
                "Which personality is most likely to be voted a captain?",
                listOf("Leader", "Diva", "Coaster"), 0,
                "Leaders get extra leadership, so teammates are much more likely to vote them captain.",
            ),
        ),
    )

    // ---------------- Building a club ----------------

    private val salaryCap = ClinicLesson(
        id = "salary_cap", chapter = ClinicChapter.CLUB, title = "The salary cap",
        summary = "One number every club has to live under.",
        pages = listOf(
            ClinicPage(
                "How the cap works",
                listOf(
                    "Every club may spend the same amount on players: about \$301 million in 2026, and a bit more every year. Each player's yearly cost, plus dead money, has to fit under it.",
                    "Room you don't use this season carries over to the next one (up to \$25 million). The Roster & cap screen shows what you have.",
                    "A coordinator only signs and cuts players on their own side of the ball. The front office handles the rest.",
                ),
                Table(listOf(
                    "Cap cost" to "What a player counts this season",
                    "Guaranteed money" to "Stays on your cap even if you cut him",
                    "Dead money" to "Charges for players who are gone",
                    "Carryover" to "Last season's unused room",
                )),
            ),
            ClinicPage(
                "Cutting players",
                listOf(
                    "Release a player and you save his cap cost minus whatever is still guaranteed. A bad contract with a big guarantee can be more expensive to cut than to keep.",
                    "Dead money comes off your books when the next league year opens, so a rebuilding club can take the pain all at once.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You cut a player with a \$12M salary and \$9M still guaranteed. How much cap room do you gain?",
                listOf("\$12M", "\$3M", "\$21M"), 1,
                "The \$9M guarantee stays on your cap as dead money, so you save only the difference.",
            ),
        ),
    )

    private val reSigning = ClinicLesson(
        id = "re_signing", chapter = ClinicChapter.CLUB, title = "Keeping your own players",
        summary = "Expiring contracts, the franchise tag and when to let go.",
        pages = listOf(
            ClinicPage(
                "Before the market opens",
                listOf(
                    "When the season ends, some of your contracts run out. Your free agents is the first step of the offseason, and only you can talk to them.",
                    "Each player names a price: length, yearly pay and guarantee. Offer close to it and he signs. You get three tries, then he waits to see what the market says.",
                    "A happy player takes a little less to stay. An upset one wants more, and so does a diva.",
                ),
            ),
            ClinicPage(
                "The franchise tag",
                listOf(
                    "Once a year you can tag one player. He stays for one season at the average of the five biggest deals at his position, all of it guaranteed.",
                    "The tag buys time with a star. It eats a lot of cap room in one bite, so use it when losing him would hurt most.",
                ),
            ),
            ClinicPage(
                "Letting go",
                listOf(
                    "You can't pay everyone. Older players fall off fast, and a younger, cheaper player is often the better bet.",
                    "Players you don't settle with become free agents, and any club can sign them.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your star cornerback turned down three offers. What can still keep him?",
                listOf("Nothing", "The franchise tag", "A trade with yourself"), 1,
                "The tag keeps him for one more season at a top price, if you haven't used it this year.",
            ),
        ),
    )

    private val freeAgency = ClinicLesson(
        id = "free_agency", chapter = ClinicChapter.CLUB, title = "Free agency",
        summary = "Three waves of signings, and every club is bidding.",
        pages = listOf(
            ClinicPage(
                "The waves",
                listOf(
                    "Free agency runs in three waves. The best players sign in the first one and get top dollar. Prices drop in the second, and bargains are left in the third.",
                    "Make as many offers as your cap room allows, then move to the next wave to see who signs. You can raise or pull an offer between waves.",
                ),
            ),
            ClinicPage(
                "What players weigh",
                listOf(
                    "Money comes first: yearly pay, then guarantees and length. After that a player likes a good team and a clear path to a starting job.",
                    "Better facilities, a winning club and what you say at press conferences make your offers go a little further. A coach in his farewell season has to pay a bit more.",
                ),
            ),
            ClinicPage(
                "During the season",
                listOf(
                    "Someone always gets hurt. The street has free agents all year who sign for one year, close to the minimum.",
                    "If you run short at a position, the staff will call someone up or sign a body before kickoff, so you can always field a team.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You want a solid starter on a budget. When should you shop?",
                listOf("The first wave", "The second or third wave", "Only after the draft"), 1,
                "Prices fall after the first wave, when the clubs with the most room have already spent it.",
            ),
        ),
    )

    private val trades = ClinicLesson(
        id = "trades", chapter = ClinicChapter.CLUB, title = "Trades",
        summary = "Swap players and draft picks with the other clubs.",
        pages = listOf(
            ClinicPage(
                "Making a deal",
                listOf(
                    "Pick a club, choose players and picks to send and to get, and make the offer. Every club values players by talent, age, position and contract, and picks by where they should land.",
                    "A club won't take a deal it thinks it loses. It also needs cap room for the players coming in, and so do you.",
                    "Insult a club with a bad offer and it won't pick up the phone again until next week.",
                ),
                Table(listOf(
                    "Your picks" to "The next three drafts can be traded",
                    "Trade deadline" to "After week 9",
                    "Offseason" to "Trades are open the whole time",
                    "Dead money" to "Guarantees stay with the club that trades him away",
                )),
            ),
            ClinicPage(
                "When they call you",
                listOf(
                    "Now and then another club calls with an offer. Look at the whole price before you answer: it waits on the Trades screen.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "When is the last chance to trade during the season?",
                listOf("After week 9", "The day before the playoffs", "Any time"), 0,
                "The deadline comes after week 9. After that, you go with the roster you have, plus free agents.",
            ),
        ),
    )

    private val rosterRules = ClinicLesson(
        id = "roster_rules", chapter = ClinicChapter.CLUB, title = "The 53, the practice squad and injured reserve",
        summary = "Who counts, who waits, and who can come back.",
        pages = listOf(
            ClinicPage(
                "53 players",
                listOf(
                    "In the offseason you can carry 90 players. Before week 1 you have to cut down to 53. If you don't, the staff make the cuts for you.",
                    "A young player with room to grow is often worth a spot over a veteran who will never play.",
                ),
            ),
            ClinicPage(
                "The practice squad",
                listOf(
                    "Up to 16 more players practice with you but don't count toward the 53. Call one up any time you have a roster spot and cap room.",
                    "It's the best place to stash a late-round pick for a year. Players who are already too good won't accept it.",
                ),
            ),
            ClinicPage(
                "Injured reserve",
                listOf(
                    "Put a hurt player on injured reserve and his roster spot opens up. He must miss at least four games before he can come back.",
                    "Use it for injuries of a month or more. A two-week ankle isn't worth losing him for four games.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your left tackle is out two weeks. Should he go on injured reserve?",
                listOf("Yes, always", "No, he'd miss at least four games", "Only in the playoffs"), 1,
                "Injured reserve costs at least four games, so it's for longer injuries.",
            ),
        ),
    )

    private val programsRiseAndFall = ClinicLesson(
        id = "clubs_rise_fall", chapter = ClinicChapter.CLUB, title = "How other clubs rise and fall",
        summary = "Every club plays by the same cap, draft and market.",
        pages = listOf(
            ClinicPage(
                "Real rosters everywhere",
                listOf(
                    "Every other club keeps its actual players from year to year. They re-sign, sign free agents, make picks, cut to 53 and get older, just like yours.",
                    "A free agent you miss out on joins the club that signed him, and you may have to face him.",
                ),
            ),
            ClinicPage(
                "Why nobody stays on top",
                listOf(
                    "The cap makes winners pay for their stars, and the worst club picks first. That's why the league changes so much from year to year.",
                    "A great quarterback on a rookie deal opens a window. When his second contract comes, the rest of the roster gets thinner.",
                    "Clubs fall when stars age and coaches are fired. Look at a rival's age and quarterback to see where it's headed.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Which club is most likely to jump up next season?",
                listOf("An old team with no cap room", "A young team with a good rookie quarterback", "It's always random"), 1,
                "A cheap young quarterback leaves cap room to build everything around him.",
            ),
        ),
    )

    private val newsDesk = ClinicLesson(
        id = "news_desk", chapter = ClinicChapter.WEEK, title = "News and the preview show",
        summary = "Keep up with the rest of the NFL.",
        pages = listOf(
            ClinicPage(
                "The news section",
                listOf(
                    "After every week the game writes stories about what really happened: scores, upsets, power ranking movers, streaks, hot seats, division races, trades and big signings.",
                    "Open it from \"News around the league\" on the Week screen. Use the filters to see only your team, scores, rankings, coaching or signings and trades. Tap a story to read all of it.",
                ),
            ),
            ClinicPage(
                "Sunday Countdown",
                listOf(
                    "Each week has a preview show you read page by page: the game of the week, a spotlight on your game, an upset alert, the ${Award.MVP.short} watch and the playoff picture.",
                    "The ${Award.MVP.short} watch and the player stat lines use the same real season stats as the awards. Once the ${Award.MVP.short} is handed out, the show celebrates the winner.",
                    "The panel's picks come from each team's real strength, and once a pick airs it is locked in: the show keeps score of exactly what each analyst picked. Your game's spotlight ends with a coach's key to winning it.",
                ),
                Table(listOf(
                    "Tre Whitfield" to "Former QB. Trusts star players.",
                    "Rachel Ortiz" to "Analytics. Picks by the numbers.",
                    "Lou Brannigan" to "Former head coach. Loves an upset.",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Where do you open this week's preview show?",
                listOf("The ON AIR card on the Week screen", "The pause menu", "The depth chart"), 0,
                "Tap the gold ON AIR card on the Week screen (or Preview show at the top of the news section).",
            ),
        ),
    )

    private val rivalries = ClinicLesson(
        id = "rivalries", chapter = ClinicChapter.WEEK, title = "Rivalries and streaks",
        summary = "Some games count for more.",
        pages = listOf(
            ClinicPage(
                "Rivalry week",
                listOf(
                    "The league's best-known rivalries get their own week: Bears and Packers, Ravens and Steelers, Cowboys and Eagles, the Battle of Ohio and more. The week card and game day show the series and the current streak.",
                    "Every division series starts from its real record since 1999, and every game you play is added to it.",
                    "Division rivals play twice a year, home and away. A playoff rematch counts in the series too.",
                ),
            ),
            ClinicPage(
                "Why they matter",
                listOf(
                    "Beating a rival cools your hot seat and lifts team chemistry. Losing to one heats the seat more than a normal loss and hurts the locker room.",
                    "Your own record against each rival is on the Career tab under Rivalries & history, and it follows you from job to job.",
                ),
            ),
            ClinicPage(
                "Streaks and club history",
                listOf(
                    "Every club starts on its real win streak and keeps its record, Super Bowls, division titles and playoff record as your career goes on.",
                    "Long streaks and snapped streaks make the news.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "What happens to your hot seat when you lose a rivalry game?",
                listOf("Nothing extra", "It heats up more than a normal loss", "It cools down"), 1,
                "Fans and the owner care most about the rival. A rivalry loss adds extra heat; a win takes some off.",
            ),
        ),
    )

    private val rivalryWeek = ClinicLesson(
        id = "rivalry_week", chapter = ClinicChapter.WEEK, title = "Rivalry week: the countdown and hate week",
        summary = "The buildup to the game your fans care about most.",
        pages = listOf(
            ClinicPage(
                "The countdown",
                listOf(
                    "All season the Week screen counts down the days to your next rivalry game. Tap it for the series: first meeting, current and longest streaks, the biggest win, your own record against them, and the past meetings.",
                    "The past meetings are real: the last few seasons of each series before 2026, then every game you play.",
                ),
            ),
            ClinicPage(
                "Hate week",
                listOf(
                    "The week of the game the news runs a hate-week story, the preview show does a rivalry segment with the recent results, and the press conference after your last game always asks about the rival.",
                    "The talk is built from the real series and this season: who is on a streak, the last meeting's score, the power rankings and the division race.",
                ),
            ),
            ClinicPage(
                "How you handle the week",
                listOf(
                    "Pick one approach before kickoff on the hate-week card. Once the game starts the choice is locked. If you skip it, it's business as usual.",
                ),
                Table(listOf(
                    "Embrace the hate" to "Your team plays with extra fire. A win cools your seat more; a loss heats it more",
                    "Business as usual" to "No edge. A loss stings less with fans and the owner",
                    "Bring back the legends" to "Team chemistry up now, and the fans enjoy it",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You chose \"Embrace the hate\" and lost. What happens?",
                listOf("Nothing extra", "Your hot seat heats up more than after a normal rivalry loss", "You lose a draft pick"), 1,
                "Embracing the hate raises the stakes both ways: more fire on Sunday, more heat if you lose.",
            ),
            ClinicQuestion(
                "When can you change your hate-week approach?",
                listOf("Any time during the game", "Never; one pick before kickoff", "After the game"), 1,
                "You pick once during rivalry week, and kickoff locks it in.",
            ),
        ),
    )

    private val bigGames = ClinicLesson(
        id = "big_game_atmosphere", chapter = ClinicChapter.WEEK, title = "Big games: the show, prime time, blackouts, legends day",
        summary = "Some Sundays the whole stadium shows up early.",
        pages = listOf(
            ClinicPage(
                "Sunday Countdown comes to town",
                listOf(
                    "Every week the Sunday Countdown show broadcasts live from the stadium of the biggest game: two top teams, a rivalry, a playoff game. The pick is announced in the news at the start of the week and never changes.",
                    "When the show is in town, the home crowd is louder. Sunday, Monday and Thursday night games are louder still.",
                    "Win on the show's stage and your hot seat cools a little and the locker room gets a lift.",
                ),
            ),
            ClinicPage(
                "Blackouts and color-outs",
                listOf(
                    "Each club asks its fans to wear one color for one home game a season: a Blackout, a Whiteout, an Orange-out, depending on the club's colors. It's usually the biggest home game on the schedule.",
                    "As head coach you can move your club's color-out to a different home game once a season, from the week card.",
                    "A color-out makes the home crowd louder, so on the road expect more false starts and use the silent count.",
                ),
            ),
            ClinicPage(
                "Legends day",
                listOf(
                    "Every club honors its former greats at one home game a year.",
                    "The crowd is a little louder. Win it and the old-timers help raise money for the facilities fund; lose in front of them and your hot seat warms a little.",
                ),
            ),
            ClinicPage(
                "It all adds up",
                listOf(
                    "A loud stadium means false starts and rattled quarterbacks for the visitors.",
                    "Stadium upgrades from the Facilities screen make your home crowd louder every week, on top of all of this.",
                ),
                Table(listOf(
                    "Show in town" to "Louder crowd",
                    "Color-out" to "Louder crowd",
                    "Prime time" to "Night-game crowd",
                    "Legends day" to "A bit louder, a fund-raiser after a win",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You're the head coach. How often can you move your club's blackout to another home game?",
                listOf("Every week", "Once a season", "Never"), 1,
                "The front office lets the head coach move the color-out once a season.",
            ),
            ClinicQuestion(
                "What does a louder home crowd do for you?",
                listOf("Nothing", "More false starts for the visitors", "Extra timeouts"), 1,
                "The visitors have trouble hearing the snap count, so they jump early and waste timeouts.",
            ),
        ),
    )

    private val uniforms = ClinicLesson(
        id = "uniforms", chapter = ClinicChapter.WEEK, title = "Uniforms",
        summary = "Pick your look before every game.",
        pages = listOf(
            ClinicPage(
                "Your club's real looks",
                listOf(
                    "Every club has its real uniform sets: the usual home and road looks plus real alternates like throwbacks, Color Rush sets and alternate helmets.",
                    "Choose your set on the Game day screen before kickoff. The players on the field wear it: each dot is filled with the jersey color, ringed in the helmet color, with the numbers in the jersey's number color.",
                ),
            ),
            ClinicPage(
                "Who picks first",
                listOf(
                    "The home team always picks first. Most wear their dark jerseys at home, but some, like Dallas, usually wear white.",
                    "On the road you see what the home team is wearing, and any set of yours that is too close to their jerseys is off limits. In Dallas, where the Cowboys wear white, you usually wear color.",
                    "At home you pick anything, and the visitors change to fit you.",
                    "Computer teams break out alternates now and then, more often for night games, rivalries and big games, and usually dress in black for their fans' Blackout.",
                ),
            ),
            ClinicPage(
                "Fans notice",
                listOf(
                    "Fans love a fresh look. Wearing an alternate at home gives their mood a small lift.",
                    "Wear the same alternate week after week and it stops being news: it only counts if you haven't worn it in your last three games that season. Looks never change how a play goes.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You're the visitor and the home team is in dark jerseys. Which of your sets can you wear?",
                listOf("Anything you like", "Only sets that contrast with their jerseys", "Only your home set"), 1,
                "The home team picks first. Visitors must wear jerseys that clearly contrast, usually white.",
            ),
            ClinicQuestion(
                "When does a uniform lift your fans' mood?",
                listOf("Every game", "A fresh alternate worn at home", "Only in the playoffs"), 1,
                "Fans notice an alternate at home that you haven't worn in your last three games.",
            ),
        ),
    )

    private val titleRace = ClinicLesson(
        id = "title_race_tiebreakers", chapter = ClinicChapter.WEEK, title = "Standings, tiebreakers and the playoffs",
        summary = "How the seven seeds in each conference are decided.",
        pages = listOf(
            ClinicPage(
                "Who gets in",
                listOf(
                    "Each conference has four divisions of four clubs. The four division winners are seeds 1 to 4 and the three best of the rest are wild cards, seeds 5 to 7.",
                    "The No. 1 seed gets the only week off. Everyone else plays on Wild Card weekend at the better seed's stadium.",
                    "After every round the best seed left plays the worst seed left. The two conference champions meet in the Super Bowl at a neutral site.",
                ),
                Table(listOf(
                    "Wild Card" to "2 hosts 7, 3 hosts 6, 4 hosts 5",
                    "Divisional Round" to "1 hosts the lowest seed left",
                    "Conference championship" to "Higher seed hosts",
                    "Super Bowl" to "Neutral site, two weeks later",
                )),
            ),
            ClinicPage(
                "Your 17 games",
                listOf(
                    "Six games against your division, home and away. Four against another division in your conference and four against one from the other conference, both on a rotation.",
                    "The last three are against clubs that finished in the same place as you last season. Finish first and your schedule gets harder.",
                ),
            ),
            ClinicPage(
                "How ties are broken",
                listOf(
                    "Two clubs level in a division: head-to-head first, then division record, common games, conference record, strength of victory and strength of schedule.",
                    "For a wild card the order is head-to-head (if they played), conference record, common games, strength of victory, strength of schedule. Only the best club left in each division is compared at a time.",
                    "A tie game counts as half a win and half a loss. The Rankings tab always sorts by these rules and says which one decided it.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You finish 11-6 but second in your division. Can you still host a playoff game?",
                listOf("Yes, with the best record among wild cards", "Only if a worse seed is left when you play", "No, never"), 1,
                "Wild cards start on the road. You'd host only against a lower seed later on, like a 5 seed against a 6 in the conference championship.",
            ),
            ClinicQuestion(
                "You split two games with a division rival and finish tied. What's next?",
                listOf("Points scored", "Division record", "A coin toss"), 1,
                "After head-to-head comes the record against the whole division.",
            ),
        ),
    )

    private val summerConditioning = ClinicLesson(
        id = "summer_conditioning", chapter = ClinicChapter.CLUB, title = "Summer conditioning",
        summary = "Speed, size, endurance or recovery for each position group.",
        pages = listOf(
            ClinicPage(
                "After the draft, before fall camp",
                listOf(
                    "In June and July players lift and run with the strength staff. Every club does it, and normal summer growth is already part of each player's yearly development.",
                    "On the Summer conditioning screen you pick a focus for each position group. Each focus moves real ratings, and most of them cost something too.",
                    "As head coach you set every group. As OC you set the offense, as DC the defense; the strength staff pick for the rest.",
                ),
                Table(com.pocketcoach.engine.season.SummerFocus.entries.map { it.label to it.blurb }),
            ),
            ClinicPage(
                "How big the changes are",
                listOf(
                    "Small on purpose: a focus that fits the position adds about 1 overall on average. Speed work for receivers and corners, strength work for linemen. Speed work for linemen can cost overall.",
                    "Rookies change the most in their first summer in a pro weight room, veterans the least. A better weight room makes every change a bit bigger.",
                    "Summer work never lifts a player past his potential, but stamina and durability can still go up.",
                    "Stamina matters late in games: tired players lose a step. Durability (the injury rating) lowers the chance of getting hurt in practice and games all season.",
                    "Push it makes the changes about 50% bigger, but some players get hurt in workouts and miss the first weeks of the season. Recovery never causes injuries.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your offensive line is a step slow but strong. You need them to win at the point of attack. What fits best?",
                listOf("Speed and agility", "Strength and size", "Recovery and mobility"), 1,
                "Offensive line ratings lean on blocking and strength. Speed work costs strength, so it can lower a lineman's overall.",
            ),
            ClinicQuestion(
                "What does Push it add?",
                listOf("Bigger changes with a chance of summer injuries", "Bigger changes with no downside", "Nothing for rookies"), 0,
                "Pushing makes changes about 50% bigger, but some players get hurt and miss early-season games.",
            ),
        ),
    )

    private val positionChanges = ClinicLesson(
        id = "position_changes", chapter = ClinicChapter.CLUB, title = "Position changes and two-way players",
        summary = "Move players to a new spot in the offseason, and the rare star who plays both ways.",
        pages = listOf(
            ClinicPage(
                "Moving a player",
                listOf(
                    "In the offseason (from Your free agents through training camp), open Position changes and tap a player to see where he could move.",
                    "Moves follow real football: a safety can bulk up into a linebacker, a corner can slide to safety, a big receiver can become a tight end, a tight end can kick inside to the line.",
                    "He keeps his body (speed, strength, size). His new techniques start from his football talent, minus a gap for how different the spot is.",
                ),
                Table(listOf(
                    "Natural move" to "Corner to safety, kicker to punter. Learned in camp.",
                    "Good fit" to "Safety to linebacker, receiver to corner. A couple of weeks into the season.",
                    "Big change" to "Running back to linebacker. About five or six weeks.",
                )),
            ),
            ClinicPage(
                "The learning curve",
                listOf(
                    "A moved player starts below what he will become. Training camp teaches most of the new spot (more if your camp focus covers his new group), and every practice week in the season teaches the rest.",
                    "His potential moves with him: a slow quarterback makes a poor receiver, a fast one can become a good one.",
                    "Players care about playing time. A backup who wins a starting job at his new spot is happy. A starter moved to a backup role is upset.",
                    "You can undo a move until training camp ends. As OC or DC you can only move players within your side of the ball.",
                ),
            ),
            ClinicPage(
                "Two-way players",
                listOf(
                    "A few real stars have played both offense and defense, but it's rare. Only the head coach can make a player go both ways, only one per roster, and only a true star and rare athlete qualifies.",
                    "He appears on both depth charts. Starting on both sides means about twice the snaps, so he comes back from games more tired and gets hurt more often. His second position grows at half speed.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "When can you move a player to a new position?",
                listOf("Any week of the season", "In the offseason, until training camp ends", "Only on draft night"), 1,
                "Position changes happen in the offseason so the player has training camp to learn the new spot.",
            ),
            ClinicQuestion(
                "Your best backup safety would start at linebacker. What happens if you move him?",
                listOf("He's happy to start", "He refuses to move", "He gets worse forever"), 0,
                "Winning a starting job keeps a player happy. He starts a little below his best and learns the spot in camp.",
            ),
        ),
    )

    private val facilities = ClinicLesson(
        id = "facilities", chapter = ClinicChapter.CLUB, title = "Facilities",
        summary = "Five buildings that quietly win games.", forRole = "HC",
        pages = listOf(
            ClinicPage(
                "What each one does",
                listOf(
                    "Your club has five facility areas, each 1 to 5 stars with a condition meter. Open them from the Career tab.",
                    "Condition wears down every year because rivals keep building. An area under 40% works like one level lower.",
                ),
                Table(FacilityArea.entries.map { it.label to it.effect }),
            ),
            ClinicPage(
                "Paying for it",
                listOf(
                    "Upgrades come out of a facilities fund fed by the owner every year and one big request a year. Winning makes the owner more generous.",
                    "Projects open when the next season starts; stadium upgrades take two offseasons. Renovating is a cheap way to restore condition.",
                    "Only the head coach spends. As a coordinator, the general manager handles it, and facilities belong to the club, not to you.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Which building matters most to free agents judging your facilities?",
                listOf("Training room", "Football building", "Indoor practice facility"), 1,
                "The football building weighs most in the facilities grade players see, and a better grade makes them a little cheaper to sign.",
            ),
        ),
    )

    private val tickets = ClinicLesson(
        id = "tickets_attendance", chapter = ClinicChapter.CLUB, title = "Ticket sales and crowds",
        summary = "Fill the stadium and it fights for you.",
        pages = listOf(
            ClinicPage(
                "Who shows up",
                listOf(
                    "Every stadium is its real size. Before the season fans buy season tickets: more for a big-name club, after a winning year, and with a good stadium.",
                    "Each home game then sells walk-up tickets. Winning, rivalries, top visitors and night games fill seats. Rain, bitter cold, a losing streak and a weak opponent empty them.",
                    "The week hub and the game-day card show the expected crowd before kickoff.",
                ),
            ),
            ClinicPage(
                "Why it matters",
                listOf(
                    "A sellout makes your stadium louder, which means more false starts and rattled quarterbacks for the visitors. A half-empty stadium is much quieter.",
                    "Ticket money goes to the front office, and ${(com.pocketcoach.engine.season.Tickets.FUND_SHARE * 100).toInt()}% of it goes into your facilities fund after every home game.",
                    "As head coach you set ticket prices in the Ticket office on the Facilities screen. Fan friendly prices fill the stadium; Premium prices make more money per seat but leave seats empty. As a coordinator the general manager sets them.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "What does a half-empty stadium do on game day?",
                listOf("Nothing", "Makes your home crowd quieter", "Makes the visitors play better on defense"), 1,
                "Empty seats take noise out of the stadium, so the visitors' offense has an easier time hearing the snap count.",
            ),
        ),
    )

    private val media = ClinicLesson(
        id = "press-storylines", chapter = ClinicChapter.CLUB, title = "Press conferences and storylines",
        summary = "What you say at the podium matters.",
        pages = listOf(
            ClinicPage(
                "At the podium",
                listOf(
                    "Before each season and after every game, reporters wait for you on the Week tab. It's one or two questions, one tap each, or walk off and nothing changes.",
                    "Answers move team chemistry (which changes how your team plays), player morale (upset players play tired and cost more to keep), how free agents see your club, your reputation and the hot seat. Each answer says what it will do.",
                ),
                Table(listOf(
                    "Take the blame" to "Players rally, fans grumble",
                    "Blame the players" to "Less heat on you, locker room sours",
                    "Guarantee a win" to "Win next game: big boost. Lose: hot seat jumps",
                    "Trash talk an opponent" to "Your team is fired up, and so are they",
                )),
            ),
            ClinicPage(
                "Storylines",
                listOf(
                    "Up to three player stories run at once: a breakout, a ${Award.MVP.short} run, a comeback from injury, a player facing his old team, trade rumors or a veteran's last ride.",
                    "Some ask you to decide (start an old backup in the home finale, how to handle an unhappy player). Leave it a week and the hands-off choice is made for you.",
                    "Promise a player the start and he gets it: the automatic lineup won't bench him again. A player you give a bigger role stays a starter for the rest of the season (you can still move him on the depth chart).",
                    "Stories pay off: a breakout adds ratings, a ${Award.MVP.short} front-runner makes free agents notice your club, and beating an old team fires up the locker room.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You guaranteed a win, then lost. What happens?",
                listOf("Nothing", "Your hot seat jumps and reputation drops", "The opponent gets a penalty"), 1,
                "A broken promise heats up your seat and costs reputation. Keep it and you get the opposite.",
            ),
        ),
    )

    private val springGame = ClinicLesson(
        id = "spring_game", chapter = ClinicChapter.CLUB, title = "The camp scrimmage",
        summary = "Two squads from your own roster, and starting jobs on the line.",
        pages = listOf(
            ClinicPage(
                "Your team against itself",
                listOf(
                    "In August your whole camp roster, rookies included, splits into two squads named for the club colors.",
                    "You can call the plays for one squad (the same side you call in the season), play key moments, watch the staff call it, or take a quick result. Skip it and the staff run it for you.",
                ),
            ),
            ClinicPage(
                "Position battles",
                listOf(
                    "When two players are close for the last starting spot at a position, they start for opposite squads. The job goes mostly to whoever plays better, with a little weight on what the staff saw all camp.",
                    "Winners get a small confidence boost and start ahead of the player they beat when the season opens, as long as they stay healthy and don't fall clearly behind.",
                ),
                Table(listOf(
                    "QB" to "Passing yards, touchdowns, completions; interceptions hurt",
                    "Runners and receivers" to "Yards, catches and touchdowns",
                    "Defenders" to "Tackles, sacks and interceptions",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your backup quarterback outplays the starter in the camp scrimmage. What happens?",
                listOf("Nothing, camp scrimmages don't count", "He likely wins the job and starts ahead of him", "Both lose playing time"), 1,
                "The camp scrimmage settles close battles. The winner starts ahead of the player he beat.",
            ),
        ),
    )

    private val fanPulse = ClinicLesson(
        id = "fan_pulse", chapter = ClinicChapter.CLUB, title = "Fan pulse",
        summary = "Your fans' mood, and what they're posting about you.",
        pages = listOf(
            ClinicPage(
                "The mood meter",
                listOf(
                    "Your club's fans have a mood from 0 to 100, shown in Fan pulse on the Week screen. Tap it for the full fan feed.",
                    "Fans judge results against what they expected: an upset win sends them over the moon, a loss as a big favorite stings, and rivalry games count half again as much. Bigger jobs have tougher fans.",
                    "The power rankings, your podium quotes, coordinator hires, big signings and players who leave move them too. Under the meter you can see exactly what moved it lately. Feelings cool off a little each week.",
                ),
                Table(listOf(
                    "Upset a top team" to "Big jump",
                    "Lose as a big favorite" to "Big drop",
                    "Sign a star" to "Small lift",
                    "Blame the players at the podium" to "Fans like it (less heat on you)",
                )),
            ),
            ClinicPage(
                "Fans and your job",
                listOf(
                    "Very unhappy fans (below 35) add a little to your hot seat every week; below 25 they add a bit more. Thrilled fans (80 and up) take a little off. At season end their verdict nudges it once more.",
                    "It's a small push, never the deciding vote: your goals and results still decide whether you keep the job.",
                    "The feed itself is for fun: regular fans with their own personalities, rival fans after big games, and new players saying hello.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your team was 85% to win and lost. How do the fans react?",
                listOf("Barely at all", "A big drop in mood", "They're happy you kept it close"), 1,
                "Fans judge results against expectations, so losing a game you should win hurts the most.",
            ),
        ),
    )

    private val athleticDirector = ClinicLesson(
        id = "athletic_director", chapter = ClinicChapter.CLUB, title = "Your general manager",
        summary = "The boss who sets your budget and decides your future.", forRole = "HC",
        pages = listOf(
            ClinicPage(
                "Who you work for",
                listOf(
                    "Every club has a general manager (GM) with a personality. Open the GM from the Career tab to see what they care about, how patient they are and how freely they spend.",
                    "As a coordinator your boss is the head coach, so you only see the GM's profile. As head coach, the GM is your boss.",
                ),
                Table(GmStyle.entries.map { it.label to it.cares }),
            ),
            ClinicPage(
                "Meetings and demands",
                listOf(
                    "The GM meets with you before the season, at midseason and after the season. Each answer says what it will do: ask for a bigger staff budget, push back on a demand, ask for facilities money, take the blame.",
                    "Each season the GM makes one demand on top of your goals, like winning the division or playing the young guys. Agree and deliver for a big boost; agree and miss it and your seat gets hotter. Pushing back costs some trust.",
                    "Skip a meeting and nothing changes, but a demand you didn't push back on still stands.",
                ),
            ),
            ClinicPage(
                "Trust and your job",
                listOf(
                    "The GM's trust (0 to 100) rises with met goals, kept promises and the wins this GM cares about. An impatient GM also makes the hot seat move faster.",
                    "Very low trust and a hot seat can get you fired even when your goals alone would not. Very high trust can save your job once.",
                    "GMs retire, leave and get let go. A new GM starts fresh with you, but if your seat is already warm, a new boss may want their own coach. After the season, a big-name coach with a bad GM relationship can go to the owner: win and the GM is replaced, lose and your seat gets much hotter.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You agreed to the GM's demand and missed it. What happens?",
                listOf("Nothing", "Trust drops and your seat gets hotter", "You're fired on the spot"), 1,
                "A kept promise earns trust and cools the hot seat. A broken one does the opposite.",
            ),
            ClinicQuestion(
                "What does a generous GM do for you?",
                listOf("Bigger staff budget and more facilities money", "Easier games", "More draft picks"), 0,
                "Generosity sets how big your coordinator budget is and how much money flows into the facilities fund.",
            ),
        ),
    )

    private val discipline = ClinicLesson(
        id = "discipline", chapter = ClinicChapter.WEEK, title = "Discipline and suspensions",
        summary = "Team rules, league bans and how you handle them.",
        pages = listOf(
            ClinicPage(
                "When a player gets in trouble",
                listOf(
                    "A couple of times a season a player breaks team rules, like missing meetings or curfew. Every few seasons someone gets arrested. Decisions show up in the Locker room and on your to-do list.",
                    "As head coach it's your call: handle it in-house, sit him, or release a repeat offender. Letting an arrested player keep playing heats up your seat. As a coordinator, the head coach decides.",
                    "The club itself can suspend a player for four games at most.",
                ),
                Table(listOf(
                    "Handle it in-house" to "He plays; a repeat pass hurts chemistry",
                    "Suspend him" to "He sits; the team sees the rules apply",
                    "Release him" to "Gone, and his guaranteed money is void",
                )),
            ),
            ClinicPage(
                "When the league steps in",
                listOf(
                    "Some bans aren't yours to give. The league suspends players for performance-enhancing drugs, for betting on games, and sometimes for a fight or a dirty hit.",
                    "Suspended players don't dress on game day. Suspensions count games, not weeks, so a bye doesn't shorten one, and what's left carries into the playoffs and next season.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Does a bye week count toward a one-game suspension?",
                listOf("Yes", "No, suspensions count games"), 1,
                "A suspension is served in games your team actually plays.",
            ),
            ClinicQuestion(
                "What's the longest a club itself can suspend a player?",
                listOf("One game", "Four games", "The whole season"), 1,
                "Four games. Anything longer comes from the league.",
            ),
        ),
    )

    private val career = ClinicLesson(
        id = "career", chapter = ClinicChapter.CLUB, title = "The offseason and your career",
        summary = "Job offers, the calendar and hiring staff.",
        pages = listOf(
            ClinicPage(
                "The offseason calendar",
                listOf(
                    "Each phase is its own screen with real choices. Skip one and the staff handle it.",
                ),
                Table(listOf(
                    "Coaching carousel" to "Firings and job offers. Stay or move.",
                    "Your free agents" to "Re-sign, tag or let go.",
                    "Free agency" to "Three waves of signings.",
                    "NFL Draft" to "Seven rounds, then undrafted players.",
                    "Summer conditioning" to "Pick a strength focus for each position group.",
                    "Training camp" to "Pick a growth focus and settle position battles.",
                    "Preseason" to "Three games that decide the last roster spots.",
                    "Cut to 53" to "The final roster and the practice squad.",
                )),
            ),
            ClinicPage(
                "Climbing the ladder",
                listOf(
                    "Your reputation (0 to 100) is what the league thinks of you. Good coordinators get head coaching offers, and the best head coaching jobs only call coaches with big names.",
                    "As head coach you hire coordinators within a budget. Their ratings drive their play calling, advice and eye for talent. Great ones get hired away after big seasons. A cheaper replacement can always be hired.",
                ),
            ),
            ClinicPage(
                "Reputation and standing",
                listOf(
                    "Each season gets a grade out of 100: the size of the job, how far you beat what the club should win, and what you won. 9-8 with a rebuilding club is a good year; 9-8 with a contender is a bad one. Coordinators get a bit less of the credit.",
                    "Reputation moves part of the way toward your last four grades (the newest count most), plus a little for every title. Gains slow down near the top, and only titles keep you in the 90s. A bad year costs more than a good year gains, but rings soften the fall.",
                    "A club's standing drifts toward where it finished and its long-term name. It decides what free agents think of it and what the owner expects.",
                ),
                Table(listOf(
                    "40s" to "Unknown coordinator",
                    "60s" to "Solid head coach",
                    "80s" to "Big-time winner",
                    "90s" to "Titles on the resume",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You've had four good seasons in a row but no title. Where does your reputation settle?",
                listOf("It keeps climbing to 100", "Around your season grades, short of the top", "It resets every year"), 1,
                "Reputation follows your recent resume. Gains slow near the top, and the 90s take titles.",
            ),
            ClinicQuestion(
                "What makes job offers better?",
                listOf("Reputation", "Simming every game", "More cap room"), 0,
                "Clubs make offers based on your reputation compared to how good the job is.",
            ),
        ),
    )

    private val mentors = ClinicLesson(
        id = "freshman_mentors", chapter = ClinicChapter.WEEK, title = "Rookie mentors",
        summary = "Veterans help rookies at their position grow up faster.",
        pages = listOf(
            ClinicPage(
                "How it works",
                listOf(
                    "Every rookie is paired with a veteran at his own position. A rookie quarterback learns from a veteran quarterback, a rookie corner from a veteran corner.",
                    "The staff makes the pairs for you. The only thing you can do is swap a rookie to a different veteran: open the rookie's player page and tap Change under Mentor. As a coordinator you pair players on your side of the ball.",
                    "See every pair in the Locker room. Pairs start over each year, when last year's rookies become second-year players.",
                ),
                Table(listOf(
                    "Great mentor" to "Strong, experienced (a veteran), smart and happy. Grows a rookie a little faster.",
                    "Poor mentor" to "Low rated, unhappy, or no better than the rookie. A bit slower than normal.",
                    "No veteran" to "Nobody at his position to learn from. A bit slower than normal.",
                )),
            ),
            ClinicPage(
                "How much it matters",
                listOf(
                    "In season, a rookie's weekly growth runs from about 15% slower under a poor mentor to 20% faster under a great one. An average pairing is about normal.",
                    "In the offseason, a rookie with a good mentor can add an extra point or two of overall, never past his potential.",
                    "Personalities matter too: leaders and film junkies make the best mentors, divas and coasters the worst, and film-junkie or team-first rookies learn the most.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Which veteran makes the best mentor for a rookie quarterback?",
                listOf("An unhappy veteran linebacker", "A happy, high-rated veteran quarterback", "A second-year quarterback rated lower than the rookie"), 1,
                "Mentors work at the same position, and strong, smart, happy, experienced veterans help most.",
            ),
            ClinicQuestion(
                "What do you have to do each week to keep mentoring working?",
                listOf("Nothing: it happens on its own", "Schedule mentoring practices", "Pay the veterans extra"), 0,
                "The staff pairs everyone and mentoring runs on its own. You can only swap a rookie's mentor.",
            ),
        ),
    )


    private val contracts = ClinicLesson(
        id = "contracts", chapter = ClinicChapter.CLUB, title = "Contracts and buyouts",
        summary = "Salary, years, extensions, negotiating and buyouts.",
        pages = listOf(
            ClinicPage(
                "Your deal",
                listOf(
                    "Every job comes with a contract: a yearly salary, a number of years and two buyouts. Pay follows the real market: a top head coach makes \$15 million a year or more, a typical one \$6 to 9 million. Coordinators make \$1 to 5 million.",
                    "Your reputation raises what clubs will pay. See your deal and career earnings on the Career tab.",
                ),
                Table(listOf(
                    "If you're fired" to "The club pays the guaranteed share of what's left on your deal.",
                    "If you leave" to "You owe your club a buyout. It shrinks as the years run down.",
                    "Contract runs out" to "The club renews it or lets you go. A hot seat means you go.",
                )),
            ),
            ClinicPage(
                "Extensions and leverage",
                listOf(
                    "After a strong season, or with a deal about to run out, your club may offer an extension with a raise. You choose on the Coaching carousel whether to sign it when you stay.",
                    "When a bigger club calls, your club may come close to matching the offer to keep you.",
                    "Years of guaranteed money also buy a little patience: firing a coach with a big buyout is expensive, so the boss waits a bit longer.",
                ),
            ),
            ClinicPage(
                "Negotiating a new job",
                listOf(
                    "You get one try at talks on each job offer: ask for more money, more security (an extra year, more guaranteed) or both.",
                    "Your leverage is your reputation compared to the job, plus other offers in hand. The club may say yes, meet you halfway or hold firm. Ask for everything with little leverage and it may pull the offer.",
                    "A club stepping up to hire you pays your old buyout. Take a smaller job and you pay it yourself.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You leave for a bigger club with three years left on your deal. Who usually pays your buyout?",
                listOf("You do", "The club hiring you", "Nobody"), 1,
                "A club stepping up to hire you pays the buyout. Only when you take a smaller job do you pay it yourself.",
            ),
            ClinicQuestion(
                "When does asking for everything carry the most risk?",
                listOf("With several other offers in hand", "When you have little leverage", "Never"), 1,
                "With little leverage the club may decide you're asking too much and pull the offer.",
            ),
        ),
    )

    private val interviews = ClinicLesson(
        id = "job_interviews", chapter = ClinicChapter.CLUB, title = "Job interviews",
        summary = "Read the boss, sell your plan and beat the other finalist.",
        pages = listOf(
            ClinicPage(
                "Interview first, offer second",
                listOf(
                    "When a club wants you, it brings you in for an interview before it offers. The general manager runs head coaching interviews; for a coordinator job you sit down with the head coach.",
                    "Each club has one other finalist. Beat that candidate and the club offers you the job, and contract talks open. Lose and the club hires someone else. There is one interview per club and no retakes.",
                    "Sometimes a club above your usual range brings you in as a long shot. Only a great interview wins one of those.",
                    "If you're fired, the weakest club that calls offers outright, so you always have a job to go to.",
                ),
            ),
            ClinicPage(
                "Your resume and your answers",
                listOf(
                    "Before you say a word, your resume counts: your reputation against the job, how your last season went, a firing, and (for a coordinator going for a head job) whether you've ever run a club. The carousel shows where that leaves you, from Front-runner to Long shot.",
                    "Then you answer four questions: your first year, your staff, the roster and one more. Each answer sells something: winning now, building for the long run, finding talent, running a tight budget, or discipline and character.",
                ),
                Table(listOf(
                    "Win-now boss" to "Wants results this year. Hates rebuilding talk.",
                    "Long-term builder" to "Wants a lasting plan. Hates big promises.",
                    "Talent first" to "Wants a plan for the draft and the roster. Hates talk of money.",
                    "Business-minded" to "Wants a healthy cap and full seats. Hates careless spending.",
                    "Old school" to "Wants discipline and character. Hates talk of money.",
                )),
            ),
            ClinicPage(
                "Promises follow you",
                listOf(
                    "What you promise comes with you. Promise quick wins and you start the new job on a warmer seat. Ask for patience and the boss gives you a little more of it.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "The general manager is a long-term builder. Which answer helps most?",
                listOf("\"We win the division this year.\"", "\"Give me three years and we'll be built to last.\"", "\"I'll spend every dollar in March.\""), 1,
                "A builder wants a lasting plan and dislikes promises of instant wins.",
            ),
            ClinicQuestion(
                "What happens if you lose an interview?",
                listOf("You can retake it", "The club hires the other finalist", "You get the job anyway"), 1,
                "One interview per club: lose it and the club goes with the other finalist.",
            ),
        ),
    )

    private val rulesCommittee = ClinicLesson(
        id = "rules_committee", chapter = ClinicChapter.CLUB, title = "The competition committee",
        summary = "How the rulebook changes over a long career, and your say in it.",
        pages = listOf(
            ClinicPage(
                "Rules change over time",
                listOf(
                    "Your career starts with the real 2026 NFL rules. Like the real league, a competition committee brings proposals to the owners' meeting in March, and three out of four clubs have to vote yes.",
                    "Expect something that changes the game every few seasons, not every year.",
                ),
            ),
            ClinicPage(
                "What can change",
                listOf(
                    "Every proposal is a change the league is really talking about.",
                ),
                Table(listOf(
                    "Kickoffs" to "Where a touchback comes out: the 35 or the 30",
                    "Extra point" to "Snapped from the 20: a 38-yard kick, more misses",
                    "Two-point try" to "From the 1 instead of the 2",
                    "Overtime" to "15 minutes in the regular season instead of 10",
                    "Tush push" to "Banned, so sneaks lose their extra shove",
                    "Pass interference" to "15 yards at most instead of the spot of the foul",
                    "Onside kick" to "Replaced by a 4th and 20 from your own 20",
                )),
            ),
            ClinicPage(
                "Your say",
                listOf(
                    "When there's a proposal, it shows up in the news and on the offseason screen. Tap Competition committee to read what changes and why.",
                    "Don't like it? Have your club lobby against it before the season and it falls short of the votes. Otherwise it becomes the rule for every game from the next season on. The Rulebook (Career tab) shows the rules you play by and every past proposal.",
                    "Computer coaches know the rules too: a new touchback spot changes their 4th-down math, and a longer extra point makes them go for two more.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "A proposal comes up that you don't like. What can you do?",
                listOf("Nothing", "Lobby against it before the season starts", "Only change it in exhibition games"), 1,
                "Your club's lobbying keeps the old rule in your career.",
            ),
        ),
    )

    private val retirement = ClinicLesson(
        id = "retirement", chapter = ClinicChapter.CLUB, title = "Retirement and your yearbook",
        summary = "A farewell season, retiring on the spot, and the career yearbook.",
        pages = listOf(
            ClinicPage(
                "Going out on your terms",
                listOf(
                    "You decide when your career ends. On the Career tab (also at the season review and in the offseason) you can announce a farewell season or retire on the spot.",
                    "Retiring is for good: there is no second career. The save leaves your five slots and moves to the Retired section on the title screen.",
                ),
                Table(listOf(
                    "Farewell season" to "Announce during the season (this one is your last) or between seasons (next one is).",
                    "Retire now" to "Only between seasons: at the season review or in the offseason.",
                    "Fired" to "Take a new job, or retire instead.",
                )),
            ),
            ClinicPage(
                "The farewell tour",
                listOf(
                    "Your players rally around you: team chemistry goes up when you announce it.",
                    "Free agents are wary of a coach on his way out. They ask for about 6% more to sign with you as head coach, 2% more as a coordinator.",
                    "Nobody fires you and nobody offers you a job. Road crowds salute you and your last home game gets a send-off. After the season review, you retire.",
                ),
            ),
            ClinicPage(
                "Your yearbook",
                listOf(
                    "Retiring writes a yearbook: every season and stop, titles, your coaching awards, the players you drafted, records set on your watch, trophies, rivals and your starred plays.",
                    "It also gives the Pro Football Hall of Fame verdict. There's no official bar, but voters usually look for 100 wins and a Super Bowl, or 150 wins as a head coach.",
                    "Save it as a web page to keep or print, or back up the retired career to a file. Restoring that file puts it back in the Retired section.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "What happens in free agency when you announce a farewell season?",
                listOf("Nothing changes", "Players ask for a bit more money", "Players sign for less"), 1,
                "Players want a coach who'll be there, so they ask for a little more.",
            ),
            ClinicQuestion(
                "What does a Hall of Fame coach's record usually look like?",
                listOf("Any coordinator with a title", "Head coaches with 100 wins and a Super Bowl, or 150 wins", "Anyone with a winning record"), 1,
                "Those are the marks voters usually look for. Coordinators make it only through their players.",
            ),
        ),
    )

    private val rivalCoaches = ClinicLesson(
        id = "rival_coaches", chapter = ClinicChapter.CLUB, title = "Rival coaches and feuds",
        summary = "Every club's head coach, his style, the carousel and the feud meter.",
        pages = listOf(
            ClinicPage(
                "Know the man across the field",
                listOf(
                    "Every other club has a head coach with a name, an age, a career record and a personality. His personality shapes how he calls a game.",
                    "Read his scouting line before kickoff (opponent card and the coach's page under Career, Rival coaches): does he go for it on 4th down, does he love trick plays?",
                ),
                Table(listOf(
                    "Professor" to "Trusts the numbers: goes for it on 4th down. Rarely takes things personally.",
                    "Old school" to "Punts, kicks and plays field position.",
                    "Showman" to "Trick plays and fakes on a big stage.",
                    "Fiery and Grinder" to "Remember every slight. Feuds start fast and cool slowly.",
                    "CEO and Players' coach" to "Calm and hard to make an enemy of.",
                )),
            ),
            ClinicPage(
                "The feud meter",
                listOf(
                    "Your games with a coach move a feud meter: Friendly, Cool, Heated, Bitter feud. It rises when you keep scoring up big late, pull an upset, beat him at the gun, give him bulletin-board quotes at your press conference or take his job. It rises when he runs it up on you too.",
                    "Calling off the dogs in a blowout (no late scores or 4th-down tries up 21 in the 4th quarter) cools it. Feuds also cool a little every offseason, slowest with coaches who hold grudges.",
                ),
            ),
            ClinicPage(
                "The extra edge",
                listOf(
                    "Heated or worse: his team plays fired up the next time you meet. If he won the last meeting, your players are fired up too.",
                    "A bitter feud: he goes for it more, runs more trick plays, and a fiery coach keeps his starters in and keeps scoring when he's ahead.",
                    "Feuds follow the coach, not the club. When he moves jobs, the grudge moves with him.",
                ),
            ),
            ClinicPage(
                "The coaching carousel",
                listOf(
                    "After every season, coaches who miss their club's expectations get fired and older coaches retire. Winners at smaller clubs get hired away by bigger clubs, and their personality and grudges go with them.",
                    "Your own coordinators can leave to become head coaches. If you take a job with a coach still in it, he's pushed out and won't forget it.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You're up 31 in the 4th quarter. What keeps the other coach from turning into a rival?",
                listOf("Go for it on 4th down", "Kneel it out and stop scoring", "Throw deep"), 1,
                "Calling off the dogs cools the feud meter. Late scores and 4th-down tries up big heat it up.",
            ),
            ClinicQuestion(
                "You have a bitter feud with a coach who just moved to a new club. What happens?",
                listOf("The feud is over", "The feud follows him to his new club", "His old school keeps it"), 1,
                "Feuds belong to the coach, so his new team will be fired up to play you too.",
            ),
        ),
    )

    private val coachingTree = ClinicLesson(
        id = "coaching_tree", chapter = ClinicChapter.CLUB, title = "Your coaching tree",
        summary = "Assistants who worked for you, the head coaches they become, and hiring them back.",
        pages = listOf(
            ClinicPage(
                "How the tree grows",
                listOf(
                    "Real head coaches are judged partly by their coaching tree: the assistants who worked under them and went on to run clubs of their own.",
                    "Any coordinator who coaches at least part of a season on your staff joins your tree when he leaves: hired away as a head coach, fired, or left behind when you take a new job. A coach you hire and let go before he coaches a game doesn't count.",
                    "As a coordinator, the head coach you work for goes at the top of your tree as a coach you worked under.",
                ),
            ),
            ClinicPage(
                "Their careers keep going",
                listOf(
                    "Every offseason, your former assistants move on like real coaches: good coordinators get head coaching jobs at rebuilding clubs, winning head coaches move up, and losing ones get fired. Older coaches retire.",
                    "Head coaches in your tree send their own assistants out to run clubs, so the tree branches into a second and third generation.",
                    "Follow it all on the Career tab: each coach's current job, head coaching record, titles and full resume.",
                ),
                Table(listOf(
                    "Gold border" to "A head coach right now",
                    "Line on the left" to "Came from another tree coach's staff",
                    "Tap a coach" to "Every stop on his resume",
                )),
            ),
            ClinicPage(
                "Hiring from your tree",
                listOf(
                    "As head coach, after the season your hiring pool includes coaches from your tree who aren't head coaches right now and would take the job, marked \"Your coaching tree\".",
                    "They know your system, so they ask about 10% less than the market. A coach with a stronger club than yours won't come back for the same job.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your OC is hired away as a head coach after a 10-win season. What happens?",
                listOf("He's gone for good", "He joins your coaching tree and you can follow his career", "He comes back next year automatically"), 1,
                "Coordinators who leave join your tree. You can follow his record, and if he's ever not a head coach, hire him back.",
            ),
            ClinicQuestion(
                "Who from your tree can show up in your hiring pool?",
                listOf("Only current head coaches", "Coaches in your tree who aren't head coaches right now", "Anyone in the league"), 1,
                "Head coaches won't leave their clubs to be your coordinator, but your other former assistants might.",
            ),
        ),
    )

    private val coachProfile = ClinicLesson(
        id = "coach_profile", chapter = ClinicChapter.CLUB, title = "Your coach profile",
        summary = "Your whole career record, cut every way, and the players you produced.",
        pages = listOf(
            ClinicPage(
                "Your resume in one place",
                listOf(
                    "Open Career > Coach profile to see your record the way general managers read it: overall, by role (head coach, OC, DC) and by every club you've worked at, with titles and playoff trips.",
                    "The Seasons tab lists every year: club, role, record, how it ended, your final ranking and your season grade.",
                ),
            ),
            ClinicPage(
                "Records that matter",
                listOf(
                    "Every game you coach is kept, so the profile can show your record at home and away, in division play, in rivalry games, in one-score games, and against top 10 and top 5 teams.",
                    "Rankings are the ones going into each game, so a win over a No. 3 team counts as a top-5 win even if they fall later.",
                    "Playoff games, conference championships and Super Bowls each get their own record, along with your signature wins and toughest losses.",
                ),
                Table(listOf(
                    "Opponents" to "Your record, current streak and last result against every team you've faced.",
                    "Produced" to "Your coaching tree, plus ${Award.MVP.short} winners, All-Pros, draft picks, Pro Bowls and Super Bowl rings from your players.",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "You beat the No. 4 team, and they finish the year near the bottom. How does your profile count it?",
                listOf("As a win over a bad team", "As a top-5 win", "It isn't counted"), 1,
                "The profile uses each team's ranking going into the game.",
            ),
        ),
    )

    private val positionCoaches = ClinicLesson(
        id = "position_coaches", chapter = ClinicChapter.CLUB, title = "Position coaches",
        summary = "The QB coach, the O-line coach and the rest: who they help and who hires them.",
        pages = listOf(
            ClinicPage(
                "Nine coaches, nine groups",
                listOf(
                    "Under the coordinators, every group has its own coach: quarterbacks, running backs, receivers, tight ends, offensive line, defensive line, linebackers, defensive backs, and a special teams coordinator for the kickers and punters.",
                    "Each one has two ratings. Development speeds up how fast his players grow. Scouting gives you a clearer read on draft prospects at his positions.",
                ),
            ),
            ClinicPage(
                "How much they matter",
                listOf(
                    "The edge is measured against the staff a club like yours usually has. A coach at that level is even; better is a plus, worse is a minus. The staff screen shows each coach's edge.",
                    "It is a modest edge, like a good practice plan: at most about 15% faster in-season growth for his group, plus 1 extra point in the offseason for a coach well above the usual level, and a scouting range up to 20% narrower at his positions.",
                ),
                Table(listOf(
                    "Development" to "Growth for his group",
                    "Scouting" to "A clearer read on prospects at his positions",
                    "Open spot" to "A quality control coach fills in (weak)",
                )),
            ),
            ClinicPage(
                "Hiring and firing",
                listOf(
                    "The head coach hires all of them. As OC you run the offensive position coaches; as DC the defensive ones. The special teams coordinator answers to the head coach.",
                    "Position coaches have their own budget. You can always hire someone cheaper than the coach he replaces. Fire a coach and a quality control coach fills in until you hire someone or the next season starts.",
                    "Good position coaches get hired away as coordinators after the season, more often after a winning year, and older ones retire. A fresh set of candidates shows up every offseason.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Your WR coach has a high scouting rating. What does it help?",
                listOf("Every prospect", "Reading receiver prospects", "Only free agents"), 1,
                "A position coach scouts his own position. Your WR coach helps with receivers.",
            ),
            ClinicQuestion(
                "As DC, which coach can you hire?",
                listOf("The quarterbacks coach", "The linebackers coach", "The special teams coordinator"), 1,
                "Coordinators run their own side's position coaches. The head coach picks the rest.",
            ),
        ),
    )

    private val nflDraft = ClinicLesson(
        id = "nfl_draft", chapter = ClinicChapter.CLUB, title = "Scouting and the NFL Draft",
        summary = "Seven rounds to build the next five years.",
        pages = listOf(
            ClinicPage(
                "Scouting all year",
                listOf(
                    "Next spring's draft class is on the Scouting screen all season. You get a handful of scouting trips a week, more as head coach and with a staff that has an eye for talent.",
                    "An unscouted prospect shows a wide range for how good he is now and how good he could be. Each trip narrows it, and the third tells you exactly. Trips you don't use go to your scouts.",
                    "The combine in the offseason gives everyone invited one free look, and you get a batch of extra trips before the draft.",
                ),
            ),
            ClinicPage(
                "Your board",
                listOf(
                    "Add players you like to your board and put them in order. If you hand the pick to the staff, they follow your board and your needs.",
                    "The media's ranking is only an opinion. Steals and busts are the prospects the media got wrong, and scouting is how you find them.",
                ),
            ),
            ClinicPage(
                "Draft night",
                listOf(
                    "The club with the worst record picks first and the Super Bowl champion picks last. Playoff clubs pick in the order they were knocked out.",
                    "As head coach you make every pick. As a coordinator, the front office picks and leans on your scouting for your side of the ball.",
                    "Rookies sign for a set price by where they were picked, for four years. A good player on a rookie deal is the best bargain in the league.",
                    "Players nobody picks can be signed right after the draft.",
                ),
                Table(listOf(
                    "Quarterback, left tackle, edge" to "Go early: hard to find anywhere else",
                    "Running back, guard, safety" to "Good value on day two and three",
                    "Kicker, punter" to "Late, or after the draft",
                )),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Two prospects have the same range on the media board. How do you find out who's better?",
                listOf("Guess", "Send more scouting trips", "Wait until training camp"), 1,
                "Each trip narrows a prospect's range. Three trips tell you exactly what you'd be getting.",
            ),
        ),
    )

    private val honors = ClinicLesson(
        id = "honors", chapter = ClinicChapter.CLUB, title = "Awards, records and legacy",
        summary = "The ${Award.MVP.short}, league stats, record books, Rings of Honor and the Hall of Fame.",
        pages = listOf(
            ClinicPage(
                "The awards",
                listOf(
                    "The real awards are voted on when the regular season ends and read out at NFL Honors, the night before the Super Bowl: the ${Award.MVP.short} (with full voting), ${Award.OPOY.label}, ${Award.DPOY.label}, the rookie awards, ${Award.COMEBACK.label}, and the coaching awards. The All-Pro teams and Pro Bowl rosters are out right away, and the Super Bowl MVP comes last.",
                    "Winners come from stats, talent and team success, so a great player on a winning team has the best shot. As a coordinator you can win ${Award.ASSISTANT.label}.",
                    "Follow the race all season on the Stats tab of Awards & history (Career tab, or League stats on the Rankings tab).",
                ),
            ),
            ClinicPage(
                "League stats",
                listOf(
                    "The Stats tab shows the whole league or one division at a time: pick All NFL or a division from the chips at the top.",
                    "Player leaders rank the top 10 in passing, rushing, receiving, tackles, sacks and interceptions. Team stats rank every team by record, points and yards for and against, sacks and interception margin.",
                    "Your games count with their real box scores. Every other game's stats are built from its final score and the two rosters, so better players put up bigger numbers.",
                ),
            ),
            ClinicPage(
                "Records and legacy",
                listOf(
                    "Every club, both conferences and the whole NFL keep record books: single game, season and career. The league book starts with the real NFL records, and today's players start with their real career totals; where there is no official record (tackles), it takes a truly big number to get in.",
                    "A conference book holds the best marks set by its clubs. Pick League, Conference or Club at the top of the Records tab.",
                    "When great careers end, clubs add players to their Ring of Honor: ${Award.MVP.short} winners, repeat first-team All-Pros and major award winners. A club career record only helps once it is a career worth celebrating, not just the first mark in a new book.",
                    "Great players become eligible for the Pro Football Hall of Fame five seasons after they retire. Voters look at awards, All-Pro teams, Pro Bowls and career numbers.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Which record books does a 300-yard rushing game at your club go into?",
                listOf("Only your club's", "Your club's, your conference's and the NFL book, if it beats each one", "Only the NFL book"), 1,
                "Every great game is checked against three books: your club's, your conference's and the whole NFL's.",
            ),
            ClinicQuestion(
                "Who can be voted into the Hall of Fame?",
                listOf("Any veteran", "Players with great careers, five seasons after retiring", "Only ${Award.MVP.short} winners"), 1,
                "Like the real Hall, there's a five-season wait, and then the career has to be worth it.",
            ),
        ),
    )
    private val yearbook = ClinicLesson(
        id = "yearbook", chapter = ClinicChapter.CLUB, title = "Your yearbook and scrapbook",
        summary = "A page for every season, career firsts and signature plays to watch again.",
        pages = listOf(
            ClinicPage(
                "A page every season",
                listOf(
                    "When a season ends, its yearbook page is written for you: the record, final ranking, every result, your best wins, the team's stars with their awards, and any club or league records.",
                    "The page opens from the season review, and every page is kept in the Career tab under Yearbook & scrapbook.",
                ),
            ),
            ClinicPage(
                "The signature play",
                listOf(
                    "Each page keeps the season's signature play: the biggest play your team made in a game you called snap by snap. Plays in playoff games, rivalry games and wins count for more.",
                    "Tap it to watch the dots again, with slow motion. Quick-simmed games keep no dots, so a season you simmed may have no signature play.",
                ),
            ),
            ClinicPage(
                "The career scrapbook",
                listOf(
                    "The scrapbook's cover adds up your whole career: record, titles, playoff trips and record, and award winners, with every club you coached.",
                    "Career firsts mark the big moments: first win, first wins over top-10 and top-5 teams, first playoff win, first 10-win season, first titles and your first ${Award.MVP.short} winner.",
                    "Seasons played before the yearbook existed get a shorter page with what your save still knows.",
                    "The scrapbook follows you while you coach. When you retire, your whole career is also written into the retirement yearbook in the title screen's Retired section.",
                ),
            ),
        ),
        quiz = listOf(
            ClinicQuestion(
                "Why might a season's page have no signature play?",
                listOf("You lost too many games", "Every game was quick-simmed", "Only head coaches get one"), 1,
                "Signature plays come from games played snap by snap; quick-simmed games keep no dots to replay.",
            ),
        ),
    )
}
