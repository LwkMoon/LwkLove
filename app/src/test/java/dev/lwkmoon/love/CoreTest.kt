package dev.lwkmoon.love

import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.ui.HeartSound
import dev.lwkmoon.love.ui.Haptics
import dev.lwkmoon.love.ui.apart
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class CoreTest {
    @Test fun `both phones derive the same keys and strangers do not`() {
        val secret = Invite.new()
        val a = Keys(secret); val b = Keys(secret.copyOf()); val other = Keys(Invite.new())
        assertEquals(a.room, b.room); assertEquals(a.auth, b.auth); assertEquals(a.seed, b.seed)
        val sealed = a.seal("hi moon".toByteArray(), "id1")
        assertEquals("hi moon", b.open(sealed, "id1")!!.decodeToString())
        assertNull("another couple", other.open(sealed, "id1"))
        assertNull("moved to another message", b.open(sealed, "id2"))
        assertNull("changed on the way", b.open(sealed.dropLast(2) + "AA", "id1"))
        assertNull("junk", b.open("!!", "id1"))
        assertNotEquals("same text never looks the same twice", sealed, a.seal("hi moon".toByteArray(), "id1"))
    }

    @Test fun `invites are read from links, codes and whole messages`() {
        val s = Invite.new(); val link = Invite.link("https://love.lwkmoon.dev", s)
        for (t in listOf(link, "  ${s.b64()} \n", "lwklove://join/${s.b64()}", "jaan open this $link okay?"))
            assertArrayEquals(t, s, Invite.read(t))
        for (t in listOf("", "hello", link.dropLast(3), link + "xx", "https://love.lwkmoon.dev/j")) assertNull(t, Invite.read(t))
    }

    private fun rec(from: String, at: Long, e: Event, id: String = "r$at$from") = Record(id, from, at, e)

    @Test fun `any arrival order gives the same result, seen from both sides`() {
        val rs = listOf(
            rec("a", 1, Profile("A", "Karachi", 24.87, 66.99, "Asia/Karachi")), rec("b", 2, Profile("B", "London", 51.5, -0.12, "Europe/London")),
            rec("a", 3, Ink("s1", 0, 90, listOf(1, 2, 3, 4))), rec("b", 4, Ink("s2", 1, 90, listOf(5, 6))), rec("a", 5, Unink("s1")),
            rec("a", 6, Answer(10, "you")), rec("b", 7, Answer(10, "the airport")), rec("a", 8, Answer(10, "changed")),
            rec("a", 9, FourStart("g")), rec("a", 10, FourDrop("g", 3)), rec("a", 11, FourDrop("g", 3)), rec("b", 12, FourDrop("g", 3)),
            rec("b", 13, Tap), rec("a", 14, Meet(20600)), rec("b", 15, Meet(20650)), rec("b", 16, Picks(1, listOf(0, 1))),
        )
        val want = reduce(rs, "a")
        repeat(50) { assertEquals(want, reduce(rs.shuffled(Random(it)), "a")) }
        assertEquals(listOf("s2"), want.canvas.map { it.id })
        assertEquals("you", want.myAnswers[10]); assertEquals("the airport", want.theirAnswers[10])
        assertEquals("moving twice in a row is ignored", 2, want.four!!.moves)
        assertTrue(want.four!!.myTurn)
        assertEquals(20650L, want.meet); assertEquals(1, want.round)
        val b = reduce(rs, "b")
        assertEquals(want.stars, b.stars); assertEquals(want.four!!.moves, b.four!!.moves)
        assertFalse(b.four!!.myTurn); assertEquals("you", b.theirAnswers[10])
    }

    @Test fun `an undo that arrives before its stroke still wins`() {
        assertTrue(reduce(listOf(rec("a", 1, Unink("s")), rec("a", 2, Ink("s", 0, 1, listOf(0, 0)))), "a").canvas.isEmpty())
    }

    @Test fun `a letter is opened only by the one it was written for, and only once`() {
        val rs = listOf(rec("a", 10, Letter("you miss me", "hey you"), "L1"), rec("b", 20, Letter("we had a fight", "sorry"), "L2"),
            rec("a", 21, Opened("L1")), rec("b", 5, Opened("L1")), rec("b", 40, Opened("L1")), rec("b", 41, Opened("nope")))
        val a = reduce(rs, "a"); val b = reduce(rs, "b")
        repeat(20) { assertEquals(a, reduce(rs.shuffled(Random(it)), "a")) }
        assertEquals(listOf("L2", "L1"), a.letters.map { it.id })
        assertEquals("the first opening counts, even from a slow clock", 5L, a.letters[1].openedAt)
        assertEquals(listOf("L2"), a.sealed.map { it.id }); assertTrue("nothing left for b", b.sealed.isEmpty())
        assertEquals(3, a.stars); assertEquals(a.stars, b.stars)
        assertNull("the writer can't open it", reduce(rs.take(3), "a").letters.last().openedAt)
    }

    @Test fun `an app that never said its version gets no letters`() {
        val old = json.decodeFromString<Event>("""{"k":"me","name":"N","city":"London","lat":51.5,"lng":-0.12,"zone":"Europe/London"}""") as Profile
        assertFalse(old.readsLetters); assertTrue(old.copy(v = Profile.NOW).readsLetters)
        assertTrue(json.encodeToString<Event>(old.copy(v = Profile.NOW)).contains("\"v\":2"))
    }

    @Test fun `four in a row is found in every direction`() {
        fun play(vararg cols: Int) = cols.fold(Four("g", true)) { g, c -> assertTrue(g.legal(c, g.myTurn)); g.drop(c) }
        assertEquals("up", 1, play(0, 1, 0, 1, 0, 1, 0).winner)
        assertEquals("across", 1, play(0, 0, 1, 1, 2, 2, 3).winner)
        assertEquals("second player", 2, play(6, 0, 0, 1, 1, 2, 2, 3).winner)
        assertEquals("diagonal", 1, play(0, 1, 1, 2, 2, 3, 2, 3, 3, 5, 3).winner)
        assertEquals("other diagonal", 1, play(6, 5, 5, 4, 4, 3, 4, 3, 3, 0, 3).winner)
        assertNull(play(0, 1, 2, 3).winner)
        val full = play(0, 0, 0, 0, 0, 0)
        assertFalse("a full column", full.legal(0, true)); assertFalse("not their turn", full.legal(1, false))
    }

    @Test fun `the sky matches the real one`() {
        fun at(s: String) = java.time.Instant.parse(s).toEpochMilli()
        assertEquals("full moon 3 January 2026", 0.5, Sky.phase(at("2026-01-03T10:03:00Z")), 0.03)
        assertTrue("new moon 17 February 2026", Sky.phase(at("2026-02-17T12:01:00Z")).let { minOf(it, 1 - it) } < 0.03)
        assertEquals("Quito, noon at the equinox", 89.0, Sky.sun(at("2026-03-20T17:21:00Z"), -0.18, -78.47), 2.0)
        assertEquals("London, noon at midsummer", 62.0, Sky.sun(at("2026-06-21T12:02:00Z"), 51.5, -0.12), 1.0)
        assertTrue("Karachi at midnight", Sky.sun(at("2026-12-25T19:00:00Z"), 24.87, 66.99) < -40)
        assertTrue("Karachi at noon", Sky.sun(at("2026-12-25T07:30:00Z"), 24.87, 66.99) > 40)
        val karachi = Profile("", "", 24.87, 66.99, ""); val london = Profile("", "", 51.5, -0.12, "")
        assertEquals(6330.0, Sky.km(karachi, london).toDouble(), 60.0)
    }

    @Test fun `the lights move closer every day until they meet`() {
        val gaps = (60L downTo 0L).map { apart(it) }
        assertEquals(1f, gaps.first()); assertEquals(0f, gaps.last()); assertEquals(1f, apart(null)); assertEquals(0f, apart(-3))
        assertTrue(gaps.zipWithNext().all { (a, b) -> b <= a })
    }

    @Test fun `the first day is shared and can be changed by either of you`() {
        val all = listOf(Record("a", "me", 1, Since(100)), Record("b", "you", 2, Since(90)))
        assertEquals(90L, reduce(all, "me").since); assertEquals(reduce(all, "me").since, reduce(all.reversed(), "you").since)
    }

    @Test fun `the heartbeat sounds twice, never clips and ends in silence`() {
        val w = HeartSound.wave(); val r = HeartSound.RATE
        fun loud(from: Double, to: Double) = (from * r).toInt().until((to * r).toInt()).maxOf { kotlin.math.abs(w[it].toInt()) }
        assertTrue(w.maxOf { kotlin.math.abs(it.toInt()) } < 28_000)
        assertTrue(loud(.0, .1) > 20_000); assertTrue(loud(HeartSound.DUB, HeartSound.DUB + .1) > 12_000)
        assertTrue(loud(.33, .375) < 3_000); assertEquals(0, w.last().toInt()); assertTrue(kotlin.math.abs(w[0].toInt()) < 500)
        assertTrue("ends before the next beat", w.size * 1000L / r < Haptics.BEAT)
    }
}
