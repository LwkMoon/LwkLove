package dev.lwkmoon.love.data

import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.net.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient

interface Store {
    fun load(): List<Record>
    fun add(r: Record, sent: Boolean)
    fun sent(id: String)
    /** Unsent records with their full contents, oldest first. */
    fun unsent(): List<Record>
    fun forget(ids: Collection<String>)
    /** Holds on to a message from a newer version, so it shows up once this app is updated. */
    fun keep(id: String, at: Long, text: String)
}

data class Pairing(val secret: ByteArray, val member: String, val memberKey: String, val creator: Boolean)

/** One couple: their records, their state and their connection. Nothing in here needs Android. */
class Engine(
    val pairing: Pairing,
    private val store: Store,
    http: OkHttpClient,
    server: String,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
    /** Set when someone is only looking around. Nothing is sent, and a pretend partner answers. */
    private val demo: Demo? = null,
) {
    val keys = Keys(pairing.secret)
    private val me = pairing.member
    private val lock = Mutex()
    private val records = LinkedHashMap<String, Record>()
    private var clock = 0L

    private val _state = MutableStateFlow(LoveState())
    val state: StateFlow<LoveState> = _state
    private val _live = MutableSharedFlow<Live>(extraBufferCapacity = 256)
    val live: SharedFlow<Live> = _live
    /** Records from the partner, once each, as they arrive. */
    private val _news = MutableSharedFlow<Record>(extraBufferCapacity = 256)
    val news: SharedFlow<Record> = _news
    /** Messages still to be fetched after connecting, or null before the first contact. */
    private val waiting = MutableStateFlow<Int?>(null)
    private val pending = MutableStateFlow(0)
    private var again: Job? = null

    init {
        store.load().forEach { records[it.id] = it }
        clock = records.values.maxOfOrNull { it.at } ?: 0
        _state.value = reduce(records.values, me)
        pending.value = store.unsent().size
    }

    val room: RoomClient = RoomClient(http, server, keys, me, pairing.memberKey, pairing.creator, scope, object : RoomClient.Listener {
        override fun onLive(sealed: String) {
            keys.open(sealed, "live")?.let { b ->
                runCatching { json.decodeFromString<Live>(b.decodeToString()) }.getOrNull()?.let(_live::tryEmit)
            }
        }
        override suspend fun onMessage(id: String, sealed: String) {
            val text = keys.open(sealed, id)?.decodeToString()
            val r = text?.let { runCatching { json.decodeFromString<Record>(it) }.getOrNull() }
            if (text != null && r == null) runCatching {
                val o = json.parseToJsonElement(text).jsonObject
                if (o["id"]!!.jsonPrimitive.content == id) store.keep(id, o["at"]!!.jsonPrimitive.long, text)
            }
            // Forged records are confirmed and dropped, or they would come back forever.
            if (r != null && r.id == id && r.from != me && id !in records) { add(r, true); _news.emit(records.getValue(id)) }
            waiting.update { it?.let { n -> maxOf(0, n - 1) } }
        }
        override fun onSent(id: String) { scope.launch { store.sent(id); pending.value = store.unsent().size } }
        override fun onReady(waiting: Int) { this@Engine.waiting.value = waiting; scope.launch { flush() } }
        override fun onSkipped() {
            if (again?.isActive != true) again = scope.launch { delay(3000); flush() }
        }
    })
    private val demoLink = MutableStateFlow(Link(on = true, paired = true, here = true))
    val link: StateFlow<Link> get() = if (demo != null) demoLink else room.link
    val isDemo get() = demo != null
    /** Exactly one of the two phones is the lead, so shared things are written down once. */
    val lead get() = isDemo || records.values.firstOrNull { it.from != me }?.let { me < it.from } ?: true

    fun start() {
        if (demo != null) return demo.start(this, scope)
        room.start()
        // After an update, the other phone hears what this one can do now
        state.value.me?.takeIf { it.v < Profile.NOW }?.let { scope.launch { post(it.copy(v = Profile.NOW)) } }
    }
    fun stop() { if (demo == null) room.stop() }

    /** Lets the pretend partner do something. */
    suspend fun fromDemo(e: Event) { val r = Record(randomBytes(12).b64(), "demo", maxOf(now(), clock + 1), e); add(r, true); _news.emit(r) }
    fun fromDemo(l: Live) { _live.tryEmit(l) }

    /** Saves it here first, then sends it. Without internet it waits and goes out later. */
    suspend fun post(e: Event): Record {
        val r = lock.withLock {
            clock = maxOf(now(), clock + 1)
            Record(randomBytes(12).b64(), me, clock, e)
        }
        add(r, demo != null)
        if (demo != null) demo.heard(e) else { pending.update { it + 1 }; send(r) }
        return r
    }

    fun say(l: Live) {
        if (demo != null) return demo.heard(l)
        if (link.value.here) room.live(keys.seal(json.encodeToString<Live>(l).toByteArray(), "live"))
    }

    private suspend fun add(r: Record, sent: Boolean) = lock.withLock {
        store.add(r, sent)
        clock = maxOf(clock, r.at.coerceAtMost(now() + 600_000))
        records[r.id] = if (r.e is Photo) r.copy(e = Photo("")) else r
        if (r.e is Wipe || r.e is Unink) dropOldInk()
        _state.value = reduce(records.values, me)
    }

    /** Wiped strokes will never be seen again, so they don't need to take up space. */
    private fun dropOldInk() {
        val wipe = records.values.filter { it.e is Wipe }.maxByOrNull { it.at } ?: return
        val unsent = store.unsent().mapTo(HashSet()) { it.id }
        val old = records.values.filter { (it.e is Ink || it.e is Unink || it.e is Wipe) && it.at < wipe.at && it.id !in unsent }.map { it.id }
        old.forEach(records::remove)
        store.forget(old)
    }

    private fun send(r: Record) = room.put(r.id, keys.seal(json.encodeToString(r).toByteArray(), r.id), r.e.notifies)

    suspend fun flush() = withContext(Dispatchers.IO) { store.unsent().forEach { send(it); delay(20) } }

    /** Connects just long enough to fetch and send everything. Used when the app isn't open. */
    suspend fun syncOnce(limit: Long = 20_000): Boolean {
        waiting.value = null
        room.start()
        return withTimeoutOrNull(limit) {
            combine(waiting, pending, link) { w, p, l -> l.ended != null || (w == 0 && p == 0) }.first { it }
        } ?: false
    }

    suspend fun leave() {
        room.leave()
        delay(400)
        room.stop()
    }
}

/** Whether it is worth waking the other phone. Strokes and settings can wait until they open the app. */
val Event.notifies get() = when (this) {
    is Ink, is Unink, Wipe, is Profile, is Picks, is Kiss -> false
    else -> true
}
