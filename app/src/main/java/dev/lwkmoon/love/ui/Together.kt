package dev.lwkmoon.love.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as Outline
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.data.Pictures
import dev.lwkmoon.love.net.Link
import dev.lwkmoon.love.widget.LoveWidget
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Thumb positions are measured from the middle of the screen in ten-thousandths of its width, so different phones agree. */
@Composable fun KissScreen(name: String, link: Link, lead: Boolean, live: Flow<Live>, say: (Live) -> Unit, post: (Event) -> Unit, onBack: () -> Unit) {
    val c = LocalContext.current; val t by rememberTime()
    var mine by remember { mutableStateOf<Offset?>(null) }; var theirs by remember { mutableStateOf<Offset?>(null) }
    val both = mine != null && theirs != null
    val near = both && (mine!! - theirs!!).getDistance() < 1700f
    val bloom by animateFloatAsState(if (near) 1f else 0f, spring(.6f, 90f), label = "bloom")
    var beat by remember { mutableFloatStateOf(0f) }
    val sound = remember { if (HeartSound.on(c)) HeartSound() else null }
    DisposableEffect(Unit) { onDispose { sound?.release() } }

    LaunchedEffect(Unit) { live.collect { if (it is Thumb) theirs = if (it.down) Offset(it.x.toFloat(), it.y.toFloat()) else null } }
    LaunchedEffect(link.here) { if (!link.here) theirs = null }
    // Repeats now and then, so a lost message can't leave a thumb stuck
    LaunchedEffect(Unit) { while (true) { delay(400); mine?.let { say(Thumb(it.x.roundToInt(), it.y.roundToInt(), true)) } } }
    LaunchedEffect(near) {
        if (!near) return@LaunchedEffect
        val from = System.currentTimeMillis()
        try {
            while (true) {
                delay(Haptics.BEAT - System.currentTimeMillis() % Haptics.BEAT)
                Haptics.beat(c); sound?.play(); beat = 1f
                launch { animate(1f, 0f, animationSpec = tween(700)) { v, _ -> beat = v } }
            }
        } finally {
            val s = ((System.currentTimeMillis() - from) / 1000).toInt()
            if (lead && s >= 1) post(Kiss(s))
        }
    }

    Box(Modifier.fillMaxSize().nightSky().semantics { contentDescription = "Hold your thumb here to kiss $name" }.pointerInput(Unit) {
        fun units(p: Offset) = Offset((p.x - size.width / 2f) / size.width * 10_000, (p.y - size.height / 2f) / size.width * 10_000)
        awaitEachGesture {
            var last = 0L
            val d = awaitFirstDown(); mine = units(d.position); Haptics.tick(c)
            say(Thumb(mine!!.x.roundToInt(), mine!!.y.roundToInt(), true))
            while (true) {
                val p = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                if (!p.pressed) break
                p.consume(); mine = units(p.position)
                if (p.uptimeMillis - last > 40) { last = p.uptimeMillis; say(Thumb(mine!!.x.roundToInt(), mine!!.y.roundToInt(), true)) }
            }
            mine?.let { say(Thumb(it.x.roundToInt(), it.y.roundToInt(), false)) }; mine = null
        }
    }) {
        Canvas(Modifier.fillMaxSize()) {
            fun px(o: Offset) = Offset(o.x / 10_000 * size.width + size.width / 2, o.y / 10_000 * size.width + size.height / 2)
            if (bloom > .01f) drawRect(Brush.radialGradient(listOf(Color(0xFF7A3512).copy(alpha = .62f * bloom.coerceIn(0f, 1f)), Color.Transparent), center, size.height * .62f))
            if (bloom > .01f && both) {
                val m = px((mine!! + theirs!!) / 2f); val r = size.width * (.34f + .1f * beat) * bloom
                drawCircle(Brush.radialGradient(listOf(Hue.ember.copy(alpha = (.35f + .4f * beat) * bloom), Color.Transparent), m, r * 1.9f), r * 1.9f, m)
                for (i in 0..3) drawPath(heart(m, r * (.95f + i * .34f + beat * .1f)), Hue.gold.copy(alpha = (.85f - i * .22f) * bloom), style = Outline((1.6f - i * .2f).dp.toPx(), join = StrokeJoin.Round))
            }
            // Shows where to press before anyone has
            if (mine == null && theirs == null) {
                val breath = .5f + .5f * kotlin.math.sin(t * 1.6f)
                for (i in 0..2) drawPath(heart(center, size.width * (.2f + i * .09f + breath * .012f * (i + 1))), Hue.gold.copy(alpha = (.5f - i * .16f) * (.7f + .3f * breath)), style = Outline(1.3.dp.toPx(), join = StrokeJoin.Round))
            }
            theirs?.let { thumb(px(it), Hue.silver, t, bloom, beat) }
            mine?.let { thumb(px(it), Hue.gold, t + 1, bloom, beat) }
        }
        Box(Modifier.safeDrawingPadding().padding(8.dp)) { Glyph("Back", onBack) { arrow() } }
        Column(Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(28.dp, 0.dp, 28.dp, 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Words(when {
                near -> "There you are"
                both -> "Find each other's thumb"
                mine != null -> "Waiting for $name"
                theirs != null -> "$name is holding on"
                else -> "Hold your thumb here"
            }, Type.title, align = TextAlign.Center)
            Words(when {
                near -> "That's one heartbeat, in two places."
                !link.here && mine == null -> "$name isn't here yet. Your last kiss can wait a minute."
                else -> "When your thumbs meet, both phones share a heartbeat."
            }, Type.body, Modifier.padding(top = 8.dp), color = Hue.soft, align = TextAlign.Center)
            if (!link.here && mine == null) { Spacer(Modifier.height(16.dp)); var sent by remember { mutableStateOf(false) }
                Pill(if (sent) "Heartbeat sent" else "Call $name over", sent) { if (!sent) { sent = true; post(Tap) } } }
        }
    }
}

private fun DrawScope.thumb(p: Offset, color: Color, t: Float, bloom: Float, beat: Float) {
    val r = size.width * .115f * (1 + .08f * beat * bloom)
    // Mine burns warm, theirs is cool like moonlight, and both turn warm when they meet
    val glow = lerp(if (color == Hue.gold) Hue.ember else Color(0xFF7C92B4), Hue.ember, bloom.coerceIn(0f, 1f))
    drawCircle(Brush.radialGradient(0f to glow.copy(alpha = .75f), .4f to glow.copy(alpha = .28f), 1f to Color.Transparent, center = p, radius = r * 3f), r * 3f, p)
    drawCircle(Brush.radialGradient(0f to Color(0xFFFFF1DC), .45f to color, 1f to color.copy(alpha = 0f), center = p, radius = r * 1.15f), r * 1.15f, p)
    val w = (t * .6f) % 1f
    drawCircle(color.copy(alpha = (1 - w) * .4f), r * (1 + w * 1.1f), p, style = Outline(1.3.dp.toPx()))
}

fun heart(c: Offset, r: Float) = Path().apply {
    moveTo(c.x, c.y + r * .78f)
    cubicTo(c.x - r * 1.35f, c.y - r * .1f, c.x - r * .72f, c.y - r * 1.05f, c.x, c.y - r * .38f)
    cubicTo(c.x + r * .72f, c.y - r * 1.05f, c.x + r * 1.35f, c.y - r * .1f, c.x, c.y + r * .78f); close()
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable fun DrawScreen(name: String, strokes: List<Stroke>, link: Link, live: Flow<Live>, say: (Live) -> Unit, post: (Event) -> Unit, onBack: () -> Unit) {
    val c = LocalContext.current; val scope = rememberCoroutineScope()
    var color by remember { mutableIntStateOf(0) }; var width by remember { mutableIntStateOf(130) }
    val current = remember { mutableStateListOf<Int>() }
    val incoming = remember { mutableStateMapOf<String, Line>() }
    // Shown until the saved stroke comes back, so a line never blinks when the finger lifts
    val fresh = remember { mutableStateListOf<Stroke>() }
    var drew by remember { mutableStateOf(false) }; var wiping by remember { mutableStateOf(false) }; var note by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { live.collect { if (it is Line) incoming[it.stroke] = it.copy(pts = incoming[it.stroke]?.pts.orEmpty() + it.pts) } }
    LaunchedEffect(strokes) { val ids = strokes.mapTo(HashSet()) { it.id }; incoming.keys.filter { it in ids }.forEach(incoming::remove); fresh.removeAll { it.id in ids } }
    LaunchedEffect(link.here) { if (!link.here) incoming.clear() }
    DisposableEffect(Unit) { onDispose { if (drew) post(Drew) } }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            note = "Sending your photo"
            val b = withContext(Dispatchers.IO) { Pictures.pack(c, uri) }
            if (b == null) note = "That photo couldn't be opened. Try another one." else { post(Photo(b.b64())); note = "Photo sent to $name"; delay(2500); note = null }
        }
    }

    Page("Draw", onBack, scroll = false, end = {
        Glyph("Send a photo", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { photoIcon() }
        Glyph("Undo", { strokes.lastOrNull { it.mine }?.let { post(Unink(it.id)) } }) { undoIcon() }
        Glyph("Clear the page", { wiping = true }) { clearIcon() }
    }) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            val w = minOf(maxWidth, maxHeight * .75f)
            Canvas(Modifier.size(w, w * 4 / 3).card(28.dp, Color(LoveWidget.PAPER))
                .semantics { contentDescription = "The page you share with $name" }
                .pointerInput(Unit) {
                    val k = 10_000f / size.width
                    fun point(o: Offset) = listOf((o.x * k).roundToInt().coerceIn(0, 10_000), (o.y * k).roundToInt().coerceIn(0, 13_333))
                    awaitEachGesture {
                        val d = awaitFirstDown(); d.consume()
                        val id = randomBytes(9).b64(); var last = d.uptimeMillis; var told = 0
                        current.clear(); current += point(d.position)
                        while (true) {
                            val p = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                            p.consume()
                            for (o in p.historical.map { it.position } + p.position) {
                                val (x, y) = point(o); val n = current.size
                                if (hypot((x - current[n - 2]).toFloat(), (y - current[n - 1]).toFloat()) > 45 && n < 6000) current += listOf(x, y)
                            }
                            if (p.uptimeMillis - last > 45 && current.size > told) { say(Line(id, color, width, current.subList(told, current.size).toList())); told = current.size; last = p.uptimeMillis }
                            if (!p.pressed) break
                        }
                        val all = current.toList(); current.clear(); drew = true
                        fresh += Stroke(id, true, color, width, all); post(Ink(id, color, width, all))
                    }
                }) {
                val k = size.width / 10_000
                // Drawn with light: a wide faint line under the real one
                fun line(pts: List<Int>, col: Int, wd: Int) {
                    val p = LoveWidget.path(pts, k).asComposePath(); val ink = Color(LoveWidget.INKS.getOrElse(col) { LoveWidget.INKS[0] })
                    for ((wider, alpha) in LoveWidget.GLOW) drawPath(p, ink, alpha, Outline(wd * k * wider, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                strokes.forEach { line(it.pts, it.color, it.width) }; fresh.forEach { line(it.pts, it.color, it.width) }
                incoming.values.forEach { line(it.pts, it.color, it.width) }
                if (current.isNotEmpty()) line(current, color, width)
            }
            if (strokes.isEmpty() && current.isEmpty() && incoming.isEmpty() && fresh.isEmpty()) Words("Draw something for $name.\nIt lands on their home screen.", Type.body, color = Hue.soft, align = TextAlign.Center)
        }
        Words(note ?: if (link.here) "$name is here and sees every line" else "$name will see this later", Type.small, Modifier.fillMaxWidth().padding(vertical = 12.dp), align = TextAlign.Center)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            val names = listOf("Gold", "Rose", "Mauve", "Sky", "Sage", "Cream")
            LoveWidget.INKS.forEachIndexed { i, v -> Box(Modifier.press(names[i]) { color = i }.size(44.dp).semantics { contentDescription = names[i] + if (color == i) ", chosen" else "" }, Alignment.Center) {
                Box(Modifier.size(if (color == i) 38.dp else 28.dp).clip(CircleShape).background(Color(v)).border(if (color == i) 2.dp else 0.dp, if (color == i) Hue.cream else Color.Transparent, CircleShape)) } }
            Box(Modifier.press("Pen size") { width = when (width) { 70 -> 130; 130 -> 260; else -> 70 } }.size(48.dp).card(24.dp), Alignment.Center) {
                Box(Modifier.size(when (width) { 70 -> 7.dp; 130 -> 13.dp; else -> 22.dp }).clip(CircleShape).background(Hue.cream)) }
        }
    }
    if (wiping) Ask("Clear the page?", "It disappears for both of you.", "Clear it", { wiping = false }) { wiping = false; post(Wipe) }
}

@Composable fun Ask(title: String, text: String, yes: String, onNo: () -> Unit, onYes: () -> Unit) = androidx.compose.ui.window.Dialog(onNo) {
    Column(Modifier.card(28.dp).padding(24.dp)) {
        Words(title, Type.title); Words(text, Type.body, Modifier.padding(top = 8.dp, bottom = 24.dp), color = Hue.soft)
        BigButton(yes, onClick = onYes); Spacer(Modifier.height(8.dp)); BigButton("Keep it", quiet = true, onClick = onNo)
    }
}
