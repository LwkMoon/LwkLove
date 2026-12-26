package dev.lwkmoon.love

import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.data.*
import dev.lwkmoon.love.net.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.net.Socket

class MemoryStore : Store {
    private val all = LinkedHashMap<String, Record>(); private val unsent = LinkedHashSet<String>()
    @Synchronized override fun load() = all.values.toList()
    @Synchronized override fun add(r: Record, sent: Boolean) { all[r.id] = r; if (!sent) unsent += r.id }
    @Synchronized override fun sent(id: String) { unsent -= id }
    @Synchronized override fun unsent() = unsent.map(all::getValue)
    @Synchronized override fun forget(ids: Collection<String>) { ids.forEach(all::remove) }
    val kept = LinkedHashMap<String, String>()
    @Synchronized override fun keep(id: String, at: Long, text: String) { kept[id] = text }
}

/** Two real clients against the real server. Start it first with `npm run dev` in server/. */
class SyncTest {
    private val http = RoomClient.http()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val secret = Invite.new()
    private val server = "http://127.0.0.1:8787"

    @Before fun serverIsUp() = assumeTrue("server is not running", runCatching { Socket("127.0.0.1", 8787).close() }.isSuccess)
    /** A server that just started can take a while over its first answer. */
    @Before fun serverIsWarm() { repeat(20) { if (runCatching { java.net.URL("$server/health").openConnection().apply { connectTimeout = 3000; readTimeout = 3000 }.getInputStream().close() }.isSuccess) return; Thread.sleep(500) } }
    @After fun stop() { scope.cancel(); http.dispatcher.cancelAll() }

    private fun phone(creator: Boolean, store: Store = MemoryStore(), id: Pairing = Pairing(secret, randomBytes(16).b64(), randomBytes(16).b64(), creator)) =
        Engine(id, store, http, server, scope)

    private suspend fun <T> Flow<T>.wait(what: String, f: (T) -> Boolean): T =
        withTimeoutOrNull(8000) { first(f) } ?: throw AssertionError("timed out: $what")

    private fun run(f: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(40_000, f) }

    @Test fun `things flow both ways while both are here`() = run {
        val a = phone(true); val b = phone(false)
        a.room.start(); a.link.wait("a on") { it.on }; b.room.start()
        a.link.wait("a sees b") { it.here }; b.link.wait("b sees a") { it.here }
        val heard = async(start = CoroutineStart.UNDISPATCHED) { b.live.wait("thumb") { it is Thumb } }
        a.say(Thumb(5000, 7000, true))
        assertEquals(Thumb(5000, 7000, true), heard.await())
        a.post(Profile("A", "Karachi", 24.87, 66.99, "Asia/Karachi")); b.post(Tap); a.post(Ink("s", 1, 90, (0..400).toList()))
        b.state.wait("b has all") { it.partner?.name == "A" && it.canvas.size == 1 }
        a.state.wait("a got the tap") { it.lastTap?.mine == false }
        assertEquals(a.state.value.stars, b.state.value.stars)
    }

    @Test fun `written offline, delivered later, in both directions`() = run {
        val a = phone(true); val b = phone(false)
        a.post(Mood("miss", "come home")); a.post(Photo("x".repeat(700_000)))
        assertTrue("a sends in the background", a.syncOnce()); a.room.stop()
        b.post(Tap)
        assertTrue("b fetches in the background", b.syncOnce()); b.room.stop()
        assertEquals("come home", b.state.value.theirMood!!.value.note); assertNotNull(b.state.value.photo)
        assertTrue(a.syncOnce())
        assertEquals(b.state.value.stars, a.state.value.stars)
    }

    @Test fun `a restart keeps everything and nothing arrives twice`() = run {
        val store = MemoryStore(); val id = Pairing(secret, randomBytes(16).b64(), randomBytes(16).b64(), false)
        val a = phone(true); val b = phone(false, store, id)
        a.room.start(); a.link.wait("a on") { it.on }; b.room.start(); b.link.wait("b on") { it.on }
        repeat(30) { a.post(Tap) }
        b.state.wait("30 taps") { it.stars == 30 }; delay(300); b.room.stop()
        repeat(5) { a.post(Tap) }
        val again = phone(false, store, id)
        assertEquals(30, again.state.value.stars)
        assertTrue(again.syncOnce()); assertEquals(35, again.state.value.stars)
    }

    @Test fun `a letter arrives sealed, and opening it is seen on both phones`() = run {
        val a = phone(true); val b = phone(false)
        a.start(); a.link.wait("a on") { it.on }; b.start(); a.link.wait("b here") { it.here }
        a.post(Letter("you miss me", "Look at the moon. I'm looking too."))
        val got = b.state.wait("letter") { it.sealed.isNotEmpty() }.sealed.single()
        assertEquals("you miss me", got.moment); assertFalse(got.mine)
        b.post(Opened(got.id))
        assertNotNull(a.state.wait("opened") { it.letters.single().openedAt != null }.letters.single().openedAt)
        assertTrue(b.state.value.sealed.isEmpty())
    }

    @Test fun `something from a newer version is kept, not lost`() = run {
        val store = MemoryStore(); val a = phone(true); val b = phone(false, store)
        a.room.start(); a.link.wait("a on") { it.on }; b.room.start(); a.link.wait("b here") { it.here }
        val text = """{"id":"future-record","from":"x","at":5,"e":{"k":"hologram","size":3}}"""
        a.room.put("future-record", a.keys.seal(text.toByteArray(), "future-record"), false)
        a.post(Tap); b.state.wait("the next message still arrives") { it.stars == 1 }
        assertEquals(mapOf("future-record" to text), store.kept.toMap())
    }

    @Test fun `after an update the partner hears what this phone can do`() = run {
        val a = phone(true); val b = phone(false)
        a.post(Profile("A", "Karachi", 24.87, 66.99, "Asia/Karachi")); assertFalse(a.state.value.me!!.readsLetters)
        a.start(); a.link.wait("a on") { it.on }; b.start()
        assertTrue(b.state.wait("version") { it.partner?.readsLetters == true }.partner!!.name == "A")
    }

    @Test fun `leaving reaches the partner, and a third phone is refused`() = run {
        val a = phone(true); val b = phone(false); val c = phone(false)
        a.room.start(); a.link.wait("a on") { it.on }; b.room.start(); a.link.wait("b here") { it.here }
        c.room.start(); assertEquals(Ended.Full, c.link.wait("c refused") { it.ended != null }.ended)
        b.leave(); assertEquals(Ended.Closed, a.link.wait("a told") { it.ended != null }.ended)
    }

    @Test fun `an invite nobody opened yet is not a room`() = run {
        val b = phone(false); b.room.start()
        assertEquals(Ended.NoRoom, b.link.wait("no room") { it.ended != null }.ended)
    }
}
