package dev.lwkmoon.love

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.data.*
import dev.lwkmoon.love.net.Ended
import dev.lwkmoon.love.net.RoomClient
import dev.lwkmoon.love.push.Notify
import dev.lwkmoon.love.push.Push
import dev.lwkmoon.love.widget.LoveWidget
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@OptIn(FlowPreview::class)
class LoveApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http by lazy { RoomClient.http() }
    private val vault by lazy { Vault(this) }
    val store by lazy { PhoneStore(this) }
    val cities by lazy { City.parse(assets.open("cities.txt").bufferedReader().readText()) }

    private val _engine = MutableStateFlow<Engine?>(null)
    val engine: StateFlow<Engine?> = _engine
    /** Why the last room ended, shown once on the first screen. */
    val ended = MutableStateFlow<Ended?>(null)
    @Volatile var open = false; private set
    private var watching: Job? = null
    private var closing: Job? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        Notify.channels(this)
        vault.load()?.let { use(Engine(it, store, http, BuildConfig.SERVER, scope)) }
        Push.start(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { open = true; closing?.cancel(); engine.value?.start(); Notify.clear(this@LoveApp) }
            override fun onStop(owner: LifecycleOwner) {
                open = false
                // Stays connected briefly, so the last things done still get out.
                closing = scope.launch { delay(8_000); if (!open) engine.value?.stop() }
            }
        })
    }

    private fun use(e: Engine) {
        _engine.value = e
        watching?.cancel()
        watching = scope.launch {
            launch { e.news.collect { if (!open && !e.isDemo) Notify.show(this@LoveApp, it, e.state.value) } }
            launch { e.link.collect { l -> if (l.on) Push.send(e); l.ended?.let { ended.value = it; forget() } } }
            e.state.map { Triple(it.canvas, it.photo, it.partner) }.distinctUntilChanged().debounce(600)
                .collect { if (!e.isDemo) LoveWidget.refresh(this@LoveApp) }
        }
        if (open) e.start()
    }

    suspend fun pair(secret: ByteArray, creator: Boolean, me: Profile) {
        ended.value = null
        val p = Pairing(secret, randomBytes(16).b64(), randomBytes(16).b64(), creator)
        vault.save(p)
        val e = Engine(p, store, http, BuildConfig.SERVER, scope)
        e.post(me.copy(v = Profile.NOW))
        use(e)
    }

    suspend fun lookAround(me: Profile) {
        val p = Pairing(Invite.new(), "me", "me", true)
        val e = Engine(p, DemoStore(Demo.story("me", me.copy(v = Profile.NOW), System.currentTimeMillis())), http, "", scope, demo = Demo())
        use(e)
    }

    /** Deletes the room on the server and everything on this phone. */
    suspend fun unpair() {
        val e = engine.value ?: return
        if (!e.isDemo) e.leave()
        forget()
    }

    private fun forget() {
        val e = engine.value ?: return
        _engine.value = null
        e.stop()
        if (!e.isDemo) { vault.erase(); store.erase(); LoveWidget.refresh(this) }
        watching?.cancel()
    }

    companion object { lateinit var instance: LoveApp; private set }
}

private class DemoStore(private val story: List<Record>) : Store {
    override fun load() = story
    override fun add(r: Record, sent: Boolean) = Unit
    override fun sent(id: String) = Unit
    override fun unsent() = emptyList<Record>()
    override fun forget(ids: Collection<String>) = Unit
    override fun keep(id: String, at: Long, text: String) = Unit
}
