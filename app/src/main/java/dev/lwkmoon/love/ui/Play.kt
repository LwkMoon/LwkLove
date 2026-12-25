package dev.lwkmoon.love.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.lwkmoon.love.core.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable fun TodayScreen(s: LoveState, day: Long, seed: Long, post: (Event) -> Unit, onBack: () -> Unit) = Page("Today", onBack) {
    val name = s.partner?.name.orEmpty(); val mine = s.myAnswers[day]; val theirs = s.theirAnswers[day]
    var text by remember { mutableStateOf("") }
    Words(Content.question(day, seed), Type.huge.copy(fontSize = Type.title.fontSize * 1.15f, lineHeight = Type.title.lineHeight * 1.15f), Modifier.padding(top = 12.dp, bottom = 24.dp))
    if (mine == null) {
        if (theirs != null) Words("$name already answered. You'll see it when you answer too.", Type.body, Modifier.padding(bottom = 16.dp), color = Hue.gold)
        Field(text, "Your answer", max = 400, single = false) { text = it }
        Spacer(Modifier.height(16.dp))
        BigButton("Send my answer", enabled = text.isNotBlank()) { post(Answer(day, text.trim())) }
    } else {
        Said("You", mine, Hue.raised)
        Spacer(Modifier.height(12.dp))
        if (theirs != null) Said(name, theirs, Hue.card, Hue.silver) else Words("Waiting for $name. You'll both see each other's answer.", Type.body, Modifier.padding(top = 8.dp), color = Hue.soft)
    }
    val past = (s.myAnswers.keys intersect s.theirAnswers.keys).filter { it < day }.sortedDescending().take(30)
    if (past.isNotEmpty()) {
        Words("Before today", Type.title, Modifier.padding(top = 40.dp, bottom = 8.dp))
        past.forEach { d ->
            Words(Content.question(d, seed), Type.button, Modifier.padding(top = 16.dp, bottom = 6.dp), color = Hue.gold)
            Words("You: ${s.myAnswers[d]}"); Words("$name: ${s.theirAnswers[d]}")
        }
    }
}

@Composable private fun Said(who: String, text: String, color: Color, tint: Color = Hue.gold) = Column(Modifier.fillMaxWidth().card(24.dp, color).padding(20.dp, 16.dp)) {
    Words(who, Type.small, color = tint); Words(text, Type.body, Modifier.padding(top = 4.dp))
}

@Composable fun PlayScreen(s: LoveState, go: (Screen) -> Unit, onBack: () -> Unit) = Page("Play", onBack) {
    val name = s.partner?.name.orEmpty()
    GameCard("Four Moons", when {
        s.four == null || s.four.over -> "Line up four before $name does. Take a turn whenever you like."
        s.four.myTurn -> "It's your turn"
        else -> "$name is thinking"
    }, "You ${s.fourWins.first}, $name ${s.fourWins.second}", { go(Screen.Four) }) { piece(Offset(size.width * .36f, size.height / 2), size.height * .3f, true); piece(Offset(size.width * .68f, size.height / 2), size.height * .3f, false) }
    Spacer(Modifier.height(16.dp))
    val r = s.round
    GameCard("This or That", when {
        r in s.myPicks -> "Waiting for $name's picks"
        r in s.theirPicks -> "$name picked. Now you"
        else -> "Five quick picks each. See how alike you are."
    }, if (r > 1) "Last time: ${alike(s, r - 1)} of 5 the same" else "Not played yet", { go(Screen.ThisThat) }) {
        val line = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), join = StrokeJoin.Round)
        drawPath(heart(Offset(size.width * .43f, size.height * .5f), size.height * .27f), Hue.gold, style = line); drawPath(heart(Offset(size.width * .57f, size.height * .5f), size.height * .27f), Hue.silver, style = line)
    }
}

fun alike(s: LoveState, round: Int) = s.myPicks[round].orEmpty().zip(s.theirPicks[round].orEmpty()).count { (a, b) -> a == b }

@Composable private fun GameCard(title: String, text: String, score: String, onClick: () -> Unit, art: DrawScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().press(title, onClick = onClick).card(28.dp)) {
        Canvas(Modifier.fillMaxWidth().height(130.dp).background(Brush.radialGradient(listOf(Color(0xFF3A2414), Hue.card)))) { art() }
        Column(Modifier.padding(20.dp, 16.dp)) { Words(title, Type.title); Words(text, Type.body, Modifier.padding(top = 4.dp)); Words(score, Type.small, Modifier.padding(top = 8.dp)) }
    }

/** I am the moon, my partner is the star, on both phones. The shapes differ, so color isn't needed to tell them apart. */
fun DrawScope.piece(c: Offset, r: Float, mine: Boolean, alpha: Float = 1f) {
    if (mine) {
        drawCircle(Hue.gold, r, c, alpha)
        for ((x, y, s) in listOf(Triple(-.3f, -.25f, .2f), Triple(.35f, .1f, .15f), Triple(-.05f, .45f, .13f))) drawCircle(Color(0xFFD08F46), r * s, c + Offset(x * r, y * r), alpha)
    } else drawPath(Path().apply {
        for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) r * 1.08f else r * .56f; val p = Offset(c.x + (q * cos(a)).toFloat(), c.y + (q * sin(a)).toFloat()); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
        close()
    }, Hue.silver, alpha)
}

@Composable fun FourScreen(s: LoveState, post: (Event) -> Unit, onBack: () -> Unit) = Page("Four Moons", onBack) {
    val c = LocalContext.current; val name = s.partner?.name.orEmpty(); val g = s.four
    fun new() = post(FourStart(randomBytes(6).b64()))
    if (g == null) {
        Words("You're the moon, $name is the star. Drop yours into a column. The first to line up four wins, in any direction.", Type.body, Modifier.padding(bottom = 24.dp))
        BigButton("Start a game") { new() }; return@Page
    }
    Words(when { g.winner == 1 -> "You won"; g.winner == 2 -> "$name won"; g.over -> "A draw. How sweet"; g.myTurn -> "Your turn"; else -> "$name's turn" }, Type.huge, Modifier.padding(vertical = 8.dp))
    val fall = remember { Animatable(1f) }
    LaunchedEffect(g.id, g.moves) { if (g.moves > 0) { fall.snapTo(0f); fall.animateTo(1f, spring(.62f, 260f)) } }
    val still = LocalStillPicture.current
    Canvas(Modifier.fillMaxWidth().aspectRatio(7f / 6f).card(24.dp, Color(0xFF2A221F))
        .semantics { contentDescription = "Board, ${g.moves} moves played" }
        .pointerInput(g) { detectTapGestures { val col = (it.x / size.width * Four.COLS).toInt().coerceIn(0, Four.COLS - 1); if (g.legal(col, true)) { Haptics.tick(c); post(FourDrop(g.id, col)) } } }) {
        val u = size.width / Four.COLS
        g.cells.forEachIndexed { i, v ->
            val col = i % Four.COLS; val row = i / Four.COLS; val p = Offset((col + .5f) * u, (row + .5f) * u)
            drawCircle(Hue.night, u * .4f, p)
            if (v != 0) piece(if (i == g.last && !still) p.copy(y = -u + (p.y + u) * fall.value) else p, u * .36f, v == 1, if (g.over && g.line.isNotEmpty() && i !in g.line) .3f else 1f)
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), Arrangement.SpaceBetween) { Words("You: ${s.fourWins.first}"); Words("$name: ${s.fourWins.second}") }
    if (g.over) BigButton("Play again") { new() }
}

@Composable fun ThisThatScreen(s: LoveState, post: (Event) -> Unit, onBack: () -> Unit) = Page("This or That", onBack) {
    val name = s.partner?.name.orEmpty(); val round = s.round
    var shown by remember { mutableIntStateOf(if (round > 1 && round !in s.myPicks) 0 else round) }
    val picks = remember(round) { mutableStateListOf<Int>() }
    val done = round - 1
    if (round in s.myPicks) {
        Words("Your picks are in", Type.huge, Modifier.padding(vertical = 12.dp)); Words("You'll both see the result when $name has picked.", Type.body, color = Hue.soft); LaunchedEffect(Unit) { shown = 0 }
    } else if (shown == 0 && done >= 1) {
        val n = alike(s, done)
        Words("$n of 5 the same", Type.huge, Modifier.padding(top = 12.dp))
        Words(listOf("Opposites attract, clearly.", "One thing in common. It's a start.", "Different, in a good way.", "You two get each other.", "Almost the same person.", "Are you the same person?")[n], Type.body, Modifier.padding(top = 4.dp, bottom = 20.dp), color = Hue.soft)
        Content.pairs(done).forEachIndexed { i, (a, b) ->
            val x = s.myPicks[done]!!.getOrElse(i) { 0 }; val y = s.theirPicks[done]!!.getOrElse(i) { 0 }
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).card(20.dp, if (x == y) Color(0xFF2B1D12) else Hue.card, if (x == y) Color(0xFF7A5630) else Hue.line).padding(18.dp, 12.dp)) {
                if (x == y) Words("Both: ${if (x == 0) a else b}") else { Words("You: ${if (x == 0) a else b}"); Words("$name: ${if (y == 0) a else b}", color = Hue.silver) }
            }
        }
        Spacer(Modifier.height(12.dp)); BigButton("Next five") { shown = round }
    } else {
        val i = picks.size.coerceAtMost(4); val (a, b) = Content.pairs(round)[i]
        Words("${i + 1} of 5", Type.small, Modifier.padding(top = 8.dp, bottom = 6.dp)); Words("Which one is you?", Type.title, Modifier.padding(bottom = 20.dp))
        fun choose(v: Int) { if (picks.size < 5) picks += v; if (picks.size == 5) post(Picks(round, picks.toList())) }
        listOf(a to Color(0xFF2B1D12), b to Color(0xFF181B22)).forEachIndexed { v, (label, color) ->
            Box(Modifier.fillMaxWidth().padding(bottom = 14.dp).press(label) { choose(v) }.heightIn(min = 150.dp).card(32.dp, color, if (v == 0) Color(0xFF7A5630) else Color(0xFF444B59)).padding(24.dp), Alignment.Center) { Words(label, Type.title, align = TextAlign.Center) }
        }
    }
}
