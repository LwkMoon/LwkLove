package dev.lwkmoon.love.data

import dev.lwkmoon.love.core.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** A pretend partner named Noor, for looking around before you invite the real one. */
class Demo {
    private lateinit var engine: Engine
    private lateinit var scope: CoroutineScope
    private var thumb: Job? = null

    fun start(engine: Engine, scope: CoroutineScope) { this.engine = engine; this.scope = scope }

    fun heard(e: Event) {
        when (e) {
            is Answer -> later(2500) { engine.fromDemo(Answer(e.day, "Falling asleep on call with you. Even when you snore.")) }
            is FourStart, is FourDrop -> later(1100) {
                val g = engine.state.value.four ?: return@later
                val open = (0 until Four.COLS).filter { g.legal(it, false) }
                if (open.isEmpty()) return@later
                val col = open.firstOrNull { g.drop(it).winner == 2 }
                    ?: open.firstOrNull { g.copy(moves = g.moves + 1).drop(it).winner == 1 }
                    ?: open.minBy { kotlin.math.abs(it - 3) * 10 + (0..12).random() }
                engine.fromDemo(FourDrop(g.id, col))
            }
            is Picks -> later(1800) { engine.fromDemo(Picks(e.round, e.picks.mapIndexed { i, p -> if (i == 2) 1 - p else p })) }
            Drew -> later(1500) { heart() }
            Tap -> later(2200) { engine.fromDemo(Tap) }
            is Letter -> later(6000) { engine.state.value.letters.firstOrNull { it.mine && it.openedAt == null }?.let { engine.fromDemo(Opened(it.id)) } }
            is Night -> later(1500) { engine.fromDemo(Night(e.asleep)) }
            else -> Unit
        }
    }

    fun heard(l: Live) {
        if (l !is Thumb) return
        thumb?.cancel()
        thumb = scope.launch { delay(if (l.down) 420 else 250); engine.fromDemo(l.copy(x = l.x + 250, y = l.y + 180)) }
    }

    private suspend fun heart() {
        val pts = heartPoints(5000, 6200, 150)
        val id = randomBytes(6).b64()
        pts.chunked(8).forEach { engine.fromDemo(Line(id, 0, 170, it)); delay(45) }
        engine.fromDemo(Ink(id, 0, 170, pts))
    }

    private fun later(ms: Long, f: suspend () -> Unit) { scope.launch { delay(ms); f() } }

    companion object {
        fun heartPoints(cx: Int, cy: Int, size: Int) = (0..60).flatMap {
            val t = Math.PI * 2 * it / 60
            listOf((cx + size * 16 * sin(t).pow(3)).toInt(),
                (cy - size * (13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t))).toInt())
        }

        /** A little history, so nothing starts out empty. */
        fun story(me: String, mine: Profile, now: Long): List<Record> {
            var i = 0
            val day = LocalDate.now(ZoneOffset.UTC).toEpochDay()
            fun r(from: String, minutesAgo: Int, e: Event) = Record("demo-${i++}", from, now - minutesAgo * 60_000L, e)
            val london = Profile("Noor", "London", 51.5, -0.12, "Europe/London", Profile.NOW)
            return listOf(r(me, 9000, mine),
                r("demo", 8999, if (mine.city == "London") london.copy(city = "Karachi", lat = 24.87, lng = 66.99, zone = "Asia/Karachi") else london),
                r(me, 8000, Meet(day + 23)), r(me, 8100, Since(day - 247))) +
                List(64) { r(if (it % 2 == 0) me else "demo", 7000 - it * 90, Tap) } +
                r("demo", 400, Ink("demo-heart", 0, 170, heartPoints(5000, 6000, 170))) +
                r("demo", 399, Ink("demo-line", 1, 90, (0..40).flatMap { listOf(1800 + it * 160, 10600 + (300 * sin(it / 4.0)).toInt()) })) +
                r("demo", 4300, Letter("you miss me", "Close your eyes for a second. I'm on the sofa, you're stealing the blanket, and the tea is too hot to drink.\n\nThat's where we're going. Every day you count is one less between here and there.")) +
                r(me, 6000, Letter("you had a bad day", "It's allowed to be a bad day. You're still my favorite person in it.")) +
                r("demo", 55, Mood("miss", "saw a dog that walks like you"))
        }
    }
}
