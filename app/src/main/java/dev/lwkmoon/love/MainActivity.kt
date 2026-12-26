package dev.lwkmoon.love

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.data.Engine
import dev.lwkmoon.love.push.Notify
import dev.lwkmoon.love.ui.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val invite = mutableStateOf<ByteArray?>(null)
    private val shared = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        if (savedInstanceState == null) read(intent)
        setContent { Love { Root(application as LoveApp, invite.value, { invite.value = null }, shared.value, { shared.value = null }) } }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); read(intent) }

    private fun read(i: Intent) {
        when (i.action) {
            Intent.ACTION_VIEW -> invite.value = i.dataString?.let(Invite::read)
            // Sharing a video from YouTube opens Watch together
            Intent.ACTION_SEND -> shared.value = i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { YouTube.id(it) != null }
        }
    }
}

@Composable fun Love(content: @Composable () -> Unit) = MaterialTheme(darkColorScheme(
    primary = Hue.gold, onPrimary = Hue.onGold, surface = Hue.card, surfaceContainerHigh = Hue.card, onSurface = Hue.cream, onSurfaceVariant = Hue.soft, background = Hue.night, onBackground = Hue.cream), content = content)

@Composable private fun Root(app: LoveApp, invite: ByteArray?, inviteUsed: () -> Unit, shared: String?, sharedUsed: () -> Unit) {
    val engine by app.engine.collectAsState(); val ended by app.ended.collectAsState()
    val e = engine
    if (e == null) Welcome(app.cities, invite, ended, { s, first, me -> app.scope.launch { app.pair(s, first, me); inviteUsed() } }, { app.scope.launch { app.lookAround(it) } })
    else key(e) { Paired(app, e, shared, sharedUsed) }
}

@Composable private fun Paired(app: LoveApp, e: Engine, shared: String?, sharedUsed: () -> Unit) {
    val s by e.state.collectAsState(); val link by e.link.collectAsState()
    if (s.partner == null) return Waiting(e) { app.scope.launch { app.unpair() } }

    var screen by rememberSaveable { mutableStateOf(Screen.Home) }; var where by remember { mutableStateOf<Screen?>(null) }
    // Kept up here, so a half written letter survives leaving the screen
    val moment = rememberSaveable { mutableStateOf("") }; val words = rememberSaveable { mutableStateOf("") }
    var video by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); now = System.currentTimeMillis() } }
    val post: (Event) -> Unit = { ev -> app.scope.launch { e.post(ev) } }
    val back = { screen = when (screen) { Screen.Four, Screen.ThisThat -> Screen.Play; else -> Screen.Home } }
    BackHandler(screen != Screen.Home) { back() }

    if (Build.VERSION.SDK_INT >= 33 && !e.isDemo) {
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
        LaunchedEffect(Unit) { delay(1500); ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }
    LaunchedEffect(shared) { if (shared != null) { video = shared; screen = Screen.Watch; sharedUsed() } }
    // Each phone says which screen it is on, so the other one can offer to join
    LaunchedEffect(screen, link.here) { e.say(Where(screen.name)); if (!link.here) where = null }
    LaunchedEffect(Unit) { e.live.collect { m -> if (m is Where) Screen.entries.firstOrNull { it.name == m.screen }?.let { where = it } } }

    val c = LocalContext.current
    var banner by remember { mutableStateOf<Pair<String, Screen>?>(null) }
    LaunchedEffect(Unit) { var beating: Job? = null; e.news.collect { r ->
        // Ten heartbeats that arrive together feel like one
        if (r.e == Tap && beating?.isActive != true) beating = launch { Haptics.beat(c); delay(Haptics.BEAT); Haptics.beat(c); delay(700) }
        val to = when (r.e) { Drew, is Photo -> Screen.Draw; is Answer -> Screen.Today; is FourStart, is FourDrop -> Screen.Four; is Watch -> Screen.Watch; is Picks -> Screen.ThisThat; is Letter, is Opened -> Screen.Letters; else -> Screen.Home }
        val text = Notify.text(r.e, e.state.value.partner?.name ?: return@collect)
        if (text != null && screen != to) banner = text to to
    } }
    LaunchedEffect(banner) { if (banner != null) { delay(4500); banner = null } }

    val taps = remember { e.news.filter { it.e == Tap }.map { } }
    val photo = { id: String -> app.store.photo(id).path }
    Box(Modifier.fillMaxSize().background(Hue.night)) {
        AnimatedContent(screen, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) }, label = "screen") { now1 ->
            val name = s.partner!!.name
            when (now1) {
                Screen.Home -> Home(s, link, where, now, taps, photo, e.isDemo, { screen = it }, post)
                Screen.Kiss -> KissScreen(name, link, e.lead, e.live, e::say, post, back)
                Screen.Draw -> DrawScreen(name, s.canvas, link, e.live, e::say, post, back)
                Screen.Today -> TodayScreen(s, today(now), e.keys.seed, post, back)
                Screen.Play -> PlayScreen(s, { screen = it }, back)
                Screen.Four -> FourScreen(s, post, back)
                Screen.ThisThat -> ThisThatScreen(s, post, back)
                Screen.Watch -> WatchScreen(s, link, e.lead, e.live, video, e::say, post, back)
                Screen.Letters -> LettersScreen(s, moment, words, post, back)
                Screen.Settings -> SettingsScreen(s, app.cities, e.isDemo, post, { app.scope.launch { app.unpair() } }, back)
            }
        }
        AnimatedVisibility(banner != null, Modifier.align(Alignment.TopCenter), slideInVertically { -it } + fadeIn(), slideOutVertically { -it } + fadeOut()) {
            val shown = remember { banner }
            if (shown != null) Box(Modifier.safeDrawingPadding().padding(12.dp, 8.dp).press("Open") { screen = shown.second; banner = null }.clip(RoundedCornerShape(24.dp)).background(Hue.cream).padding(20.dp, 14.dp)) {
                Words(shown.first, Type.button, color = Hue.onGold, lines = 2)
            }
        }
    }
}
