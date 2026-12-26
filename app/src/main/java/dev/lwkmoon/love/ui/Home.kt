package dev.lwkmoon.love.ui

import android.graphics.BitmapFactory
import android.text.format.DateFormat
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.net.Link
import kotlinx.coroutines.flow.Flow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import dev.lwkmoon.love.R
import kotlinx.coroutines.launch
import kotlin.math.*
import java.time.*
import java.time.format.DateTimeFormatter

enum class Screen { Home, Kiss, Draw, Today, Play, Four, ThisThat, Watch, Settings, Letters }

fun today(now: Long): Long = Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()

fun clock(c: android.content.Context, now: Long, zone: String): String =
    Instant.ofEpochMilli(now).atZone(ZoneId.of(zone)).format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(c)) "HH:mm" else "h:mm a"))

/** The one thing worth mentioning right now. */
data class Nudge(val text: String, val action: String, val to: Screen)

fun nudge(s: LoveState, where: Screen?, now: Long): Nudge? {
    val p = s.partner?.name ?: return null; val day = today(now)
    return when {
        where == Screen.Kiss -> Nudge("$p is waiting for a thumb kiss", "Kiss", Screen.Kiss)
        where == Screen.Draw -> Nudge("$p is drawing right now", "Join", Screen.Draw)
        where == Screen.Watch -> Nudge("$p is watching something", "Join", Screen.Watch)
        s.myMood != null && now - s.myMood.at < 6 * 3_600_000 && s.sealed.any { it.moment == Content.momentFor(s.myMood.value.mood) } -> Nudge("$p left you a letter for this", "Open", Screen.Letters)
        day in s.theirAnswers && day !in s.myAnswers -> Nudge("$p answered today's question", "Answer", Screen.Today)
        s.four?.myTurn == true && s.four.moves > 0 -> Nudge("Your turn in Four Moons", "Play", Screen.Four)
        s.round in s.theirPicks && s.round !in s.myPicks -> Nudge("$p picked. Your turn", "Pick", Screen.ThisThat)
        s.sealed.any { now - it.at < 12 * 3_600_000 } -> Nudge("$p sealed a letter for you", "See", Screen.Letters)
        day in s.theirAnswers && day in s.myAnswers -> null
        day !in s.myAnswers -> Nudge("Today's question is here", "Open", Screen.Today)
        else -> null
    }
}

/** How far apart the two lights sit, from 1 down to 0 on the day you meet. */
fun apart(days: Long?): Float = when { days == null -> 1f; days <= 0 -> 0f; else -> .16f + .84f * (days / 45f).coerceAtMost(1f).pow(.6f) }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable fun Home(s: LoveState, link: Link, where: Screen?, now: Long, taps: Flow<Unit>, photo: (String) -> String, demo: Boolean, go: (Screen) -> Unit, post: (Event) -> Unit) {
    val c = LocalContext.current; val density = LocalDensity.current; val scope = rememberCoroutineScope()
    val me = s.me ?: return; val they = s.partner ?: return
    val moon = rememberMoon(Sky.phase(now)); val t by rememberTime()
    val mySun = remember(now / 60_000, me) { Sky.sun(now, me.lat, me.lng) }; val theirSun = remember(now / 60_000, they) { Sky.sun(now, they.lat, they.lng) }
    val dark = (SkyTone(mySun).dark + SkyTone(theirSun).dark) / 2
    val glass = rememberLayer(R.drawable.windows)
    val myWindows by animateFloatAsState(if (s.meAsleep) .06f else 1f, tween(1800), label = "mine"); val theirWindows by animateFloatAsState(if (s.theyAsleep) .06f else 1f, tween(1800), label = "theirs")
    // A spark leaves one light, follows the arc and lands on the other
    val going = remember { Animatable(0f) }; val coming = remember { Animatable(0f) }; val mine = remember { Animatable(0f) }; val theirs = remember { Animatable(0f) }
    val star = remember { Animatable(0f) }
    var feelings by remember { mutableStateOf(false) }; var picture by remember { mutableStateOf(false) }

    suspend fun fly(spark: Animatable<Float, AnimationVector1D>, from: Animatable<Float, AnimationVector1D>, to: Animatable<Float, AnimationVector1D>) {
        from.snapTo(1f); scope.launch { from.animateTo(0f, tween(700)) }
        spark.snapTo(.001f); spark.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)); spark.snapTo(0f)
        to.snapTo(1f); to.animateTo(0f, tween(1500))
    }
    fun beat() { Haptics.beat(c); post(Tap); scope.launch { fly(going, mine, theirs) } }
    LaunchedEffect(Unit) { taps.collect { scope.launch { fly(coming, theirs, mine) } } }
    var stars by remember { mutableIntStateOf(s.stars) }
    LaunchedEffect(s.stars) { if (s.stars > stars) { stars = s.stars; star.snapTo(1f); star.animateTo(0f, tween(1800)) } }

    val days = s.meet?.minus(Instant.ofEpochMilli(now).atZone(ZoneId.of(me.zone)).toLocalDate().toEpochDay())
    val gap by animateFloatAsState(apart(days), tween(1200), label = "gap")
    BoxWithConstraints(Modifier.fillMaxSize().background(Hue.night)) {
        var head by remember { mutableIntStateOf(0) }; var foot by remember { mutableIntStateOf(0) }
        val wide = with(density) { maxWidth.toPx() }
        // The picture reaches a little below the first words, where the city has already faded to black
        val bottom = foot + with(density) { 12.dp.toPx() }
        val sky = rememberSky(mySun, theirSun, if (foot == 0) 0 else (bottom / wide * SkyArt.W).roundToInt())
        Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).height(IntrinsicSize.Max).drawBehind {
            sky(sky, bottom); if (sky != null) windows(glass, bottom, myWindows, theirWindows)
            moments(s.stars, bottom, dark, t, star.value)
            moon(moon, Offset(size.width - 58.dp.toPx(), head - 34.dp.toPx()), 25.dp.toPx())
        }) {
            Column(Modifier.fillMaxWidth().onPlaced { head = (it.positionInParent().y + it.size.height).roundToInt() }.statusBarsPadding().padding(20.dp, 10.dp, 8.dp, 0.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Words(they.name, Type.body.copy(fontSize = 18.sp, fontWeight = FontWeight.Medium), Modifier.weight(1f), lines = 1)
                    Glyph("Settings", { go(Screen.Settings) }, Hue.soft) { gearIcon() }
                }
                // Sized by the screen, so very large text settings can't push it into the moon
                val big = with(density) { 66.dp.toSp() }; val clock = clock(c, now, they.zone).split(" ")
                Row {
                    Words(clock[0], Type.huge.copy(fontSize = big, lineHeight = big, fontWeight = FontWeight(250), letterSpacing = (-.02).em), Modifier.alignByBaseline(), lines = 1)
                    if (clock.size > 1) Words(clock[1], Type.huge.copy(fontSize = big * .24f, lineHeight = big), Modifier.alignByBaseline().padding(start = 6.dp), color = Hue.soft, lines = 1)
                }
                val mood = s.theirMood?.takeIf { now - it.at < 20 * 3_600_000 }?.value?.let { Content.mood(it.mood) + if (it.note.isBlank()) "" else ": ${it.note}" }
                Words(when {
                    s.theyAsleep -> "Asleep"
                    link.here -> "Here with you now"
                    mood != null -> mood
                    !link.on -> "You're offline. Things will send later."
                    else -> Sky.phaseName(Sky.phase(now))
                }, modifier = Modifier.padding(end = 96.dp), lines = 2)
                if (link.here && !s.theyAsleep && mood != null) Words(mood, Type.body, Modifier.padding(end = 96.dp), color = Hue.gold, lines = 2)
            }

            Between(me, they, gap, Sky.km(me, they), clock(c, now, me.zone), Modifier.weight(1f)
                .semantics { contentDescription = "Send a heartbeat to ${they.name}"; role = Role.Button; onClick { beat(); true } }
                .pointerInput(Unit) { detectTapGestures { beat() } }) { a, b, lift ->
                fun at(p: Float) = Offset(a.x + (b.x - a.x) * p, a.y - lift * sin(PI.toFloat() * p))
                val pulse = .9f + .1f * sin(t * 1.7f)
                if (b.x - a.x > 4) for (i in 0 until 48) { val p = i / 48f; drawLine(ARC, at(p), at((i + 1) / 48f), 1.1.dp.toPx(), StrokeCap.Round, alpha = .42f + .5f * abs(p - .5f) * 2) }
                fun spark(p: Float, back: Boolean) { if (p > 0f) for (i in 0..14) { val q = p - i * .012f; if (q > 0) drawCircle(if (i == 0) Hue.cream else Hue.gold, (3.4f - i * .2f).dp.toPx(), at(if (back) 1 - q else q), alpha = 1f - i / 15f) } }
                spark(going.value, false); spark(coming.value, true)
                light(a, Hue.cream, if (s.meAsleep) .3f else pulse, mine.value)
                if (gap > 0f) light(b, Hue.cream, if (s.theyAsleep) .2f else if (link.here) pulse else .62f, theirs.value)
            }

            Column(Modifier.fillMaxWidth().onPlaced { foot = it.positionInParent().y.roundToInt() }.padding(horizontal = 16.dp).navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.SpaceBetween, Alignment.Bottom) {
                    Column(Modifier.weight(1f).press("Set the day you meet") { go(Screen.Settings) }) {
                        Words(when { days == null -> "Someday"; days > 1 -> "%,d days".format(days); days == 1L -> "Tomorrow"; days == 0L -> "Today"; else -> "Together" }, Type.number, lines = 1)
                        Words(when { days == null -> "Set the day you meet"; days > 0 -> "until you meet"; days == 0L -> "is the day"; else -> "at last" }, Type.small, lines = 1)
                    }
                    val since = s.since?.let { Instant.ofEpochMilli(now).atZone(ZoneId.of(me.zone)).toLocalDate().toEpochDay() - it }
                    Column(Modifier.press("The day you got together") { go(Screen.Settings) }, horizontalAlignment = Alignment.End) {
                        Words(if (since == null) "Since when?" else if (since == 1L) "1 day" else "%,d days".format(since.coerceAtLeast(0)), Type.title.copy(fontSize = 21.sp, lineHeight = 30.sp, fontWeight = FontWeight(300)), lines = 1)
                        Words(if (since == null) "Add your first day" else "together", Type.small, lines = 1)
                    }
                }
                Spacer(Modifier.height(12.dp))
                val n = nudge(s, where, now)
                Row(Modifier.fillMaxWidth().then(if (n != null) Modifier.press(n.action) { go(n.to) } else Modifier.press("How are you?") { feelings = true }).card(22.dp)
                    .heightIn(min = 60.dp).padding(10.dp, 8.dp, 18.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val p = s.photo; val b = remember(p?.value) { p?.let { BitmapFactory.decodeFile(photo(it.value), BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap() } }
                    if (b != null) Image(b, "The last photo", Modifier.press("Open the photo") { picture = true }.size(44.dp).clip(RoundedCornerShape(13.dp)), contentScale = ContentScale.Crop)
                    Words(n?.text ?: if (s.meAsleep) "You said goodnight" else "How are you right now?", modifier = Modifier.weight(1f).padding(start = if (b != null) 12.dp else 8.dp), lines = 2)
                    Words(n?.action ?: "Tell ${they.name}", Type.button, Modifier.padding(start = 12.dp), color = Hue.gold, lines = 1)
                }
                FlowRow(Modifier.fillMaxWidth(), Arrangement.Center) {
                    Box(Modifier.press("Mood") { feelings = true }.heightIn(min = 48.dp).padding(horizontal = 14.dp), Alignment.Center) { Words("My mood", Type.button.copy(fontSize = 15.sp), color = Hue.soft) }
                    // Gold while a sealed one is waiting
                    Box(Modifier.press("Letters") { go(Screen.Letters) }.heightIn(min = 48.dp).padding(horizontal = 14.dp), Alignment.Center) { Words("Letters", Type.button.copy(fontSize = 15.sp), color = if (s.sealed.isEmpty()) Hue.soft else Hue.gold) }
                    Box(Modifier.press("Sleep") { post(Night(!s.meAsleep)) }.heightIn(min = 48.dp).padding(horizontal = 14.dp), Alignment.Center) { Words(if (s.meAsleep) "Good morning" else "Say goodnight", Type.button.copy(fontSize = 15.sp), color = Hue.soft) }
                }
                // Gold marks the place your partner is in right now
                Row(Modifier.fillMaxWidth().card(26.dp).padding(horizontal = 4.dp, vertical = 6.dp)) {
                    Door("Kiss", where == Screen.Kiss, { go(Screen.Kiss) }) { kissIcon() }
                    Door("Draw", where == Screen.Draw, { go(Screen.Draw) }) { drawIcon() }
                    Door("Today", where == Screen.Today, { go(Screen.Today) }) { todayIcon() }
                    Door("Play", where in listOf(Screen.Play, Screen.Four, Screen.ThisThat), { go(Screen.Play) }) { playIcon() }
                    Door("Watch", where == Screen.Watch, { go(Screen.Watch) }) { watchIcon() }
                }
                if (demo) Words("This is a preview. Noor isn't real, and nothing is sent.", Type.small, Modifier.fillMaxWidth().padding(top = 6.dp), align = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
    if (feelings) ModalBottomSheet({ feelings = false }, containerColor = Hue.card, contentColor = Hue.cream) { MoodSheet(they.name) { feelings = false; post(it) } }
    if (picture && s.photo != null) androidx.compose.ui.window.Dialog({ picture = false }) {
        val b = remember(s.photo.value) { BitmapFactory.decodeFile(photo(s.photo.value))?.asImageBitmap() }
        if (b != null) Image(b, "Photo", Modifier.fillMaxWidth().press("Close") { picture = false }.clip(RoundedCornerShape(24.dp)))
    }
}

private val ARC = Color(0xFFF4C488)
/** Keeps the names readable in front of a bright evening. */
private val SOFT = androidx.compose.ui.graphics.Shadow(Color(0xB3000000), Offset(0f, 1f), 10f)

/** The two lights with their names, and the distance written between them. */
@Composable private fun Between(me: Profile, they: Profile, gap: Float, km: Int, myClock: String, modifier: Modifier, draw: DrawScope.(Offset, Offset, Float) -> Unit) {
    fun half(w: Float) = w * .347f * gap
    fun lift(w: Float) = half(w) * .42f
    fun Density.level(h: Float, w: Float) = max(h - 168.dp.toPx(), lift(w) + 18.dp.toPx())
    val one = gap < .42f
    Layout({
        Label(if (one) "You and ${they.name}" else "You", if (one) listOf(me.city, they.city).distinct().joinToString(" and ") else "${me.city}, $myClock")
        Label(if (one) "" else they.name, if (one) "" else they.city)
        Words(if (km < 5) "Same city" else "%,d km".format(km), Type.small.copy(shadow = SOFT), color = Hue.cream.copy(alpha = .88f), lines = 1)
    }, modifier.fillMaxWidth().heightIn(min = 250.dp).drawBehind { val x = half(size.width); val y = level(size.height, size.width); draw(Offset(size.width / 2 - x, y), Offset(size.width / 2 + x, y), lift(size.width)) }) { all, k ->
        val w = k.maxWidth.toFloat(); val h = if (k.hasBoundedHeight) k.maxHeight else k.minHeight; val x = half(w); val y = level(h.toFloat(), w).roundToInt()
        // Each name gets up to half the width, and a long one moves inwards instead of being cut off
        val edge = 12.dp.roundToPx(); val room = (if (one) w else w / 2).roundToInt() - edge - 4.dp.roundToPx()
        val p = all.mapIndexed { i, m -> m.measure(Constraints(maxWidth = max(if (i == 2) (2 * x).roundToInt() - 8.dp.roundToPx() else room, 0))) }
        layout(k.maxWidth, h) {
            val low = y + 14.dp.roundToPx()
            if (one) p[0].place(((w - p[0].width) / 2).roundToInt(), low)
            else {
                p[0].place(max((w / 2 - x - p[0].width / 2).roundToInt(), edge), low); p[1].place(min((w / 2 + x - p[1].width / 2).roundToInt(), k.maxWidth - edge - p[1].width), low)
                p[2].place(((w - p[2].width) / 2).roundToInt(), y - p[2].height / 2)
            }
        }
    }
}

@Composable private fun Label(name: String, place: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Words(name, Type.body.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, shadow = SOFT), align = TextAlign.Center, lines = 1)
    Words(place, Type.small.copy(fontSize = 13.sp, lineHeight = 17.sp, shadow = SOFT), color = Hue.cream.copy(alpha = .88f), align = TextAlign.Center, lines = 1)
}

@Composable private fun RowScope.Door(label: String, lit: Boolean, onClick: () -> Unit, icon: DrawScope.() -> Unit) =
    Column(Modifier.weight(1f).press(label, onClick = onClick).heightIn(min = 56.dp).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val tint = if (lit) Hue.gold else Hue.cream.copy(alpha = .82f)
        Canvas(Modifier.size(25.dp)) {
            drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), androidx.compose.ui.graphics.Paint().apply { colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint) })
            icon(); drawContext.canvas.restore()
        }
        Words(label, Type.small.copy(fontSize = 13.sp, lineHeight = 17.sp), Modifier.padding(top = 5.dp), color = tint, lines = 1)
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable fun MoodSheet(name: String, onSend: (Mood) -> Unit) = Column(Modifier.padding(20.dp, 0.dp, 20.dp, 32.dp).navigationBarsPadding().imePadding()) {
    var mood by remember { mutableStateOf<String?>(null) }; var note by remember { mutableStateOf("") }
    Words("How are you right now?", Type.title)
    FlowRow(Modifier.padding(vertical = 18.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Content.moods.forEach { (id, label) -> Pill(label, mood == id) { mood = id } } }
    Field(note, "Add a few words, if you like", max = 80) { note = it }
    Spacer(Modifier.height(16.dp))
    BigButton("Tell $name", enabled = mood != null) { onSend(Mood(mood!!, note.trim())) }
}
