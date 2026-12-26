package dev.lwkmoon.love.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val json = Json { ignoreUnknownKeys = true; classDiscriminator = "k"; encodeDefaults = false }

/** Something that happened, kept forever on both phones. */
@Serializable
sealed interface Event

@Serializable @SerialName("me")
data class Profile(
    val name: String, val city: String, val lat: Double, val lng: Double, val zone: String,
    /** What this phone's app understands. 0.1.0 never sent it and throws letters away, so nothing new may go there. */
    val v: Int = 0,
) : Event {
    val readsLetters get() = v >= 2

    companion object { const val NOW = 2 }
}

@Serializable @SerialName("tap") data object Tap : Event
@Serializable @SerialName("kiss") data class Kiss(val seconds: Int) : Event

/** Points are x, y, x, y in ten-thousandths of the canvas width, so both phones draw the same picture. */
@Serializable @SerialName("ink")
data class Ink(val stroke: String, val color: Int, val width: Int, val pts: List<Int>) : Event
@Serializable @SerialName("unink") data class Unink(val stroke: String) : Event
@Serializable @SerialName("wipe") data object Wipe : Event
@Serializable @SerialName("drew") data object Drew : Event

/** [jpeg] is emptied after it is saved as a file. */
@Serializable @SerialName("photo") data class Photo(val jpeg: String) : Event

@Serializable @SerialName("meet") data class Meet(val day: Long?) : Event
/** The day you got together. */
@Serializable @SerialName("since") data class Since(val day: Long?) : Event
@Serializable @SerialName("mood") data class Mood(val mood: String, val note: String = "") : Event
@Serializable @SerialName("night") data class Night(val asleep: Boolean) : Event
@Serializable @SerialName("answer") data class Answer(val day: Long, val text: String) : Event
@Serializable @SerialName("four") data class FourStart(val game: String) : Event
@Serializable @SerialName("drop") data class FourDrop(val game: String, val col: Int) : Event
@Serializable @SerialName("picks") data class Picks(val round: Int, val picks: List<Int>) : Event
@Serializable @SerialName("watch") data class Watch(val video: String) : Event
/** Stays sealed until the partner opens it. [moment] finishes the sentence "Open when". */
@Serializable @SerialName("letter") data class Letter(val moment: String, val text: String) : Event
@Serializable @SerialName("opened") data class Opened(val letter: String) : Event

/** Something happening right now, never stored. */
@Serializable
sealed interface Live

@Serializable @SerialName("thumb") data class Thumb(val x: Int, val y: Int, val down: Boolean) : Live
@Serializable @SerialName("line")
data class Line(val stroke: String, val color: Int, val width: Int, val pts: List<Int>) : Live
@Serializable @SerialName("play") data class Play(val video: String, val playing: Boolean, val ms: Long) : Live
@Serializable @SerialName("where") data class Where(val screen: String) : Live

@Serializable
data class Record(val id: String, val from: String, val at: Long, val e: Event)

data class Stroke(val id: String, val mine: Boolean, val color: Int, val width: Int, val pts: List<Int>)
data class Stamp<T>(val value: T, val at: Long, val mine: Boolean)

data class Envelope(val id: String, val mine: Boolean, val moment: String, val text: String, val at: Long, val openedAt: Long?)

data class LoveState(
    val me: Profile? = null,
    val partner: Profile? = null,
    val meet: Long? = null,
    val since: Long? = null,
    val myMood: Stamp<Mood>? = null,
    val theirMood: Stamp<Mood>? = null,
    val meAsleep: Boolean = false,
    val theyAsleep: Boolean = false,
    val canvas: List<Stroke> = emptyList(),
    val canvasAt: Long = 0,
    /** Id of the newest photo, which is also its file name. */
    val photo: Stamp<String>? = null,
    val myAnswers: Map<Long, String> = emptyMap(),
    val theirAnswers: Map<Long, String> = emptyMap(),
    val four: Four? = null,
    val fourWins: Pair<Int, Int> = 0 to 0,
    val myPicks: Map<Int, List<Int>> = emptyMap(),
    val theirPicks: Map<Int, List<Int>> = emptyMap(),
    val watch: Stamp<String>? = null,
    val lastTap: Stamp<Unit>? = null,
    /** Newest first. */
    val letters: List<Envelope> = emptyList(),
    /** One star in the sky for every shared moment. It only ever goes up. */
    val stars: Int = 0,
) {
    val sealed: List<Envelope> get() = letters.filter { !it.mine && it.openedAt == null }
    val round: Int get() = generateSequence(1) { it + 1 }.first { it !in myPicks || it !in theirPicks }
}

/** Both phones run this over the same records and always end up with the same result, whatever order they arrived in. */
fun reduce(records: Collection<Record>, me: String): LoveState {
    var s = LoveState()
    val strokes = LinkedHashMap<String, Stroke>()
    val undone = HashSet<String>()
    var four: Four? = null
    var wins = 0 to 0
    val mine = HashMap<Long, String>(); val theirs = HashMap<Long, String>()
    val letters = ArrayList<Envelope>(); val opened = HashMap<Pair<String, Boolean>, Long>()
    val myPicks = HashMap<Int, List<Int>>(); val theirPicks = HashMap<Int, List<Int>>()

    for (r in records.sortedWith(compareBy({ it.at }, { it.id }))) {
        val my = r.from == me
        when (val e = r.e) {
            is Profile -> s = if (my) s.copy(me = e) else s.copy(partner = e)
            Tap -> s = s.copy(lastTap = Stamp(Unit, r.at, my), stars = s.stars + 1)
            is Kiss, Drew -> s = s.copy(stars = s.stars + 1)
            is Ink -> if (e.stroke !in undone) {
                strokes[e.stroke] = Stroke(e.stroke, my, e.color, e.width, e.pts)
                s = s.copy(canvasAt = r.at)
            }
            is Unink -> { undone += e.stroke; strokes.remove(e.stroke) }
            Wipe -> { strokes.clear(); s = s.copy(canvasAt = r.at) }
            is Photo -> s = s.copy(photo = Stamp(r.id, r.at, my), stars = s.stars + 1)
            is Meet -> s = s.copy(meet = e.day)
            is Since -> s = s.copy(since = e.day)
            is Mood -> s = if (my) s.copy(myMood = Stamp(e, r.at, true), stars = s.stars + 1)
                           else s.copy(theirMood = Stamp(e, r.at, false), stars = s.stars + 1)
            is Night -> s = if (my) s.copy(meAsleep = e.asleep) else s.copy(theyAsleep = e.asleep)
            is Answer -> if ((if (my) mine else theirs).putIfAbsent(e.day, e.text) == null) s = s.copy(stars = s.stars + 1)
            is FourStart -> four = Four(e.game, myFirst = my)
            is FourDrop -> {
                val g = four
                if (g != null && g.id == e.game && g.legal(e.col, my)) {
                    four = g.drop(e.col)
                    if (four.winner != null) {
                        wins = if (my) wins.first + 1 to wins.second else wins.first to wins.second + 1
                        s = s.copy(stars = s.stars + 1)
                    }
                }
            }
            is Picks -> if ((if (my) myPicks else theirPicks).putIfAbsent(e.round, e.picks) == null) s = s.copy(stars = s.stars + 1)
            is Watch -> s = s.copy(watch = Stamp(e.video, r.at, my), stars = s.stars + 1)
            is Letter -> letters += Envelope(r.id, my, e.moment, e.text, r.at, null)
            is Opened -> opened.putIfAbsent(e.letter to my, r.at)
        }
    }
    // Matched up at the end, because a phone with a slow clock can open a letter "before" it was written.
    // Only the one it was written for can open it.
    val post = letters.asReversed().map { it.copy(openedAt = opened[it.id to !it.mine]) }
    return s.copy(letters = post, stars = s.stars + post.size + post.count { it.openedAt != null }, canvas = strokes.values.toList(), four = four, fourWins = wins,
        myAnswers = mine, theirAnswers = theirs, myPicks = myPicks, theirPicks = theirPicks)
}

/** Four in a row on a 7 by 6 sky. Cells hold 1 for me, 2 for my partner. */
data class Four(
    val id: String, val myFirst: Boolean,
    val cells: List<Int> = List(COLS * ROWS) { 0 }, val moves: Int = 0,
    val line: List<Int> = emptyList(), val last: Int = -1,
) {
    val myTurn get() = !over && (moves % 2 == 0) == myFirst
    val winner: Int? get() = line.firstOrNull()?.let { cells[it] }
    val over get() = line.isNotEmpty() || moves == cells.size

    fun legal(col: Int, mine: Boolean) = !over && myTurn == mine && col in 0 until COLS && cells[col] == 0

    fun drop(col: Int): Four {
        val at = (ROWS - 1 downTo 0).first { cells[it * COLS + col] == 0 } * COLS + col
        val next = cells.toMutableList().also { it[at] = if (myTurn) 1 else 2 }
        return copy(cells = next, moves = moves + 1, line = winning(next, at), last = at)
    }

    private fun winning(c: List<Int>, at: Int): List<Int> {
        for ((dx, dy) in listOf(1 to 0, 0 to 1, 1 to 1, 1 to -1)) {
            val run = mutableListOf(at)
            for (dir in listOf(1, -1)) {
                var x = at % COLS + dx * dir; var y = at / COLS + dy * dir
                while (x in 0 until COLS && y in 0 until ROWS && c[y * COLS + x] == c[at]) {
                    run += y * COLS + x; x += dx * dir; y += dy * dir
                }
            }
            if (run.size >= 4) return run
        }
        return emptyList()
    }

    companion object { const val COLS = 7; const val ROWS = 6 }
}
