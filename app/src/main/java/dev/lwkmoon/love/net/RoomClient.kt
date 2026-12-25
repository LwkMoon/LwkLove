package dev.lwkmoon.love.net

import dev.lwkmoon.love.core.Keys
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.*
import okhttp3.*
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.random.Random

enum class Ended { NoRoom, WrongKey, Full, Closed }

data class Link(
    val on: Boolean = false,
    val paired: Boolean = false,
    /** The partner has the app open right now. */
    val here: Boolean = false,
    val ended: Ended? = null,
)

/** Keeps one connection to the couple's room, and reconnects for as long as it is wanted. */
class RoomClient(
    private val http: OkHttpClient,
    private val server: String,
    private val keys: Keys,
    private val member: String,
    private val memberKey: String,
    private val create: Boolean,
    private val scope: CoroutineScope,
    private val listener: Listener,
) {
    interface Listener {
        fun onLive(sealed: String)
        /** Returns once the message is safely stored, because the server deletes it after that. */
        suspend fun onMessage(id: String, sealed: String)
        fun onSent(id: String)
        /** Connected, with [waiting] messages about to arrive. Time to send whatever is unsent. */
        fun onReady(waiting: Int)
        /** The server asked for a pause and skipped something. */
        fun onSkipped()
    }

    private val _link = MutableStateFlow(Link())
    val link: StateFlow<Link> = _link

    @Volatile private var ws: WebSocket? = null
    @Volatile private var wanted = false
    private var tries = 0
    private var retry: Job? = null

    @Synchronized fun start() {
        if (wanted) return
        wanted = true; tries = 0
        connect()
    }

    @Synchronized fun stop() {
        wanted = false
        retry?.cancel()
        ws?.close(1000, null); ws = null
        _link.value = _link.value.copy(on = false, here = false)
    }

    fun live(sealed: String) = send { put("t", "live"); put("d", sealed) }
    fun put(id: String, sealed: String, notify: Boolean) =
        send { put("t", "put"); put("id", id); put("d", sealed); if (notify) put("n", 1) }
    fun token(v: String) = send { put("t", "token"); put("v", v) }
    fun leave() = send { put("t", "leave") }

    private fun send(build: JsonObjectBuilder.() -> Unit): Boolean =
        _link.value.on && ws?.send(buildJsonObject(build).toString()) == true

    @Synchronized private fun connect() {
        if (!wanted) return
        val req = Request.Builder().url("$server/v1/room/${keys.room}")
            .header("X-Love-Auth", keys.auth).header("X-Love-Member", member).header("X-Love-Key", memberKey)
            .apply { if (create) header("X-Love-Create", "1") }.build()
        val inbox = Channel<JsonObject>(Channel.UNLIMITED)
        // One reader, so messages are stored and confirmed strictly in order.
        val reader = scope.launch {
            for (m in inbox) {
                val s = m["s"]!!.jsonPrimitive.long
                listener.onMessage(m["id"]!!.jsonPrimitive.content, m["d"]!!.jsonPrimitive.content)
                send { put("t", "ack"); put("s", s) }
            }
        }
        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket !== ws) return
                val m = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
                fun flag(k: String) = m[k]?.jsonPrimitive?.booleanOrNull == true
                when (m["t"]?.jsonPrimitive?.content) {
                    "hi" -> {
                        tries = 0
                        _link.value = Link(on = true, paired = flag("paired"), here = flag("here"))
                        listener.onReady(m["n"]?.jsonPrimitive?.intOrNull ?: 0)
                    }
                    "here" -> _link.value = _link.value.copy(paired = true, here = flag("on"))
                    "live" -> listener.onLive(m["d"]!!.jsonPrimitive.content)
                    "msg" -> inbox.trySend(m)
                    "ok" -> listener.onSent(m["id"]!!.jsonPrimitive.content)
                    "err" -> if (m["e"]?.jsonPrimitive?.content == "slow") listener.onSkipped()
                    "closed" -> end(Ended.Closed)
                }
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                if (webSocket !== ws) return
                when (code) {
                    4040 -> end(Ended.NoRoom)
                    4003 -> end(Ended.WrongKey)
                    4009 -> end(Ended.Full)
                    4004 -> end(Ended.Closed)
                    4001 -> { wanted = false; dropped() }
                    else -> dropped()
                }
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                inbox.close()
                if (webSocket === ws) dropped()
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { inbox.close() }
        })
        reader.invokeOnCompletion { inbox.close() }
    }

    private fun end(why: Ended) {
        wanted = false
        _link.value = Link(ended = why)
    }

    @Synchronized private fun dropped() {
        ws = null
        _link.value = _link.value.copy(on = false, here = false)
        if (!wanted) return
        retry?.cancel()
        retry = scope.launch {
            delay(min(20_000L, 400L shl min(tries++, 6)) + Random.nextLong(300))
            connect()
        }
    }

    companion object {
        fun http(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS).pingInterval(20, TimeUnit.SECONDS).build()
    }
}
