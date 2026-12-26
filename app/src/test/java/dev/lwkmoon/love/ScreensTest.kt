package dev.lwkmoon.love

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.data.Demo
import dev.lwkmoon.love.net.Link
import dev.lwkmoon.love.ui.*
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/** Draws every screen to a picture in the build folder. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w400dp-h860dp-xhdpi")
class ScreensTest {
    @get:Rule val rule = createComposeRule()
    private val evening = Instant.parse("2026-12-22T21:42:00Z").toEpochMilli()
    private val me = Profile("Sam", "Karachi", 24.87, 66.99, "Asia/Karachi")
    private val here = Link(on = true, paired = true, here = true)
    private fun story(at: Long, vararg more: Pair<String, Event>) =
        reduce(Demo.story("me", me, at) + more.mapIndexed { i, (who, e) -> Record("x$i", who, at + i, e) }, "me")

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { CompositionLocalProvider(LocalStillPicture provides true) { Love(content) } }
        rule.onRoot().captureRoboImage("${System.getProperty("user.home")}/.lwk-build/LwkLove/shots/$name.png")
    }
    private fun home(name: String, at: Long, s: LoveState = story(at), link: Link = here, where: Screen? = null) =
        shot(name) { Home(s, link, where, at, emptyFlow(), { "" }, false, {}, {}) }

    @Test fun welcome() = shot("01-welcome") { Welcome(emptyList(), null, null, { _, _, _ -> }, {}) }
    @Test fun homeNight() = home("02-home-night", evening)
    @Test fun homeDay() = home("03-home-day", Instant.parse("2026-12-24T12:10:00Z").toEpochMilli(), where = Screen.Draw)
    @Test fun homeDusk() = home("04-home-dusk", Instant.parse("2026-12-24T16:10:00Z").toEpochMilli(), story(evening, "me" to Answer(today(evening), "x")))
    @Test fun homeAsleep() = home("05-home-asleep", evening, story(evening, "demo" to Night(true)), Link(on = true, paired = true))
    @Test fun kiss() = shot("06-kiss") { KissScreen("Noor", here, true, flowOf(Thumb(900, 700, true)), {}, {}, {}) }
    @Test fun draw() = shot("07-draw") { DrawScreen("Noor", story(evening).canvas, here, emptyFlow(), {}, {}, {}) }
    @Test fun question() = shot("08-today") { TodayScreen(story(evening, "me" to Answer(20_000, "Your laugh, before you even say hello."), "demo" to Answer(20_000, "The way you say my name when you're half asleep.")), 20_000, 4, {}, {}) }
    @Test fun four() = shot("09-four") {
        val moves = listOf(3, 3, 2, 4, 4, 2, 1, 5, 3).mapIndexed { i, c -> (if (i % 2 == 0) "me" else "demo") to FourDrop("g", c) }
        FourScreen(story(evening, *(listOf("me" to FourStart("g")) + moves).toTypedArray()), {}, {})
    }
    @Test fun thisThat() = shot("10-this-that") { ThisThatScreen(story(evening), {}, {}) }
    @Test fun play() = shot("11-play") { PlayScreen(story(evening), {}, {}) }
    @Test fun settings() = shot("12-settings") { SettingsScreen(story(evening), emptyList(), false, {}, {}, {}) }
    @Test fun homeSoon() = home("14-home-soon", evening, story(evening, "me" to Meet(today(evening) + 4)), where = Screen.Kiss)
    @Test fun homeLongNames() = home("17-home-long", evening, story(evening, "me" to me.copy(city = "Rawalpindi"), "demo" to Profile("Maximiliana", "San Francisco de Macoris", 19.3, -70.25, "America/Santo_Domingo")))
    @Test fun homeMet() = home("15-home-met", Instant.parse("2026-12-24T16:10:00Z").toEpochMilli(), story(evening, "me" to Meet(java.time.LocalDate.of(2026, 12, 24).toEpochDay())))
    @Test fun kissing() = shot("16-kissing") { KissScreen("Noor", here, true, flowOf(Thumb(300, 200, true)), {}, {}, {}) }
    @Test fun thumbsMeet() {
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalStillPicture provides true) { Love { KissScreen("Noor", here, true, flowOf(Thumb(260, 180, true)), {}, {}, {}) } } }
        rule.mainClock.advanceTimeBy(200)
        rule.onRoot().performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("There you are").assertExists()
        rule.onRoot().captureRoboImage("${System.getProperty("user.home")}/.lwk-build/LwkLove/shots/18-thumbs-meet.png")
    }
    private fun letters(name: String, s: LoveState, moment: String = "", text: String = "", first: String = "", posted: (Event) -> Unit = {}) =
        shot(name) { LettersScreen(s, mutableStateOf(moment), mutableStateOf(text), posted, {}, first) }
    @Test fun lettersList() = letters("19-letters", story(evening, "demo" to Letter("we had a fight", "x")))
    @Test fun letterWrite() = letters("20-letter-write", story(evening), "you can't sleep", "Count the days instead of sheep. There are fewer every night.", "write")
    @Test fun letterOpened() = story(evening).let { s -> letters("21-letter-open", s.copy(letters = s.letters.map { it.copy(openedAt = evening) }), first = s.sealed.single().id) }
    @Test fun letterOldPartner() { val s = story(evening)
        letters("22-letter-old", s.copy(partner = s.partner!!.copy(v = 0), letters = emptyList())); rule.onNodeWithText("Write a letter").assertIsNotEnabled() }
    @Test fun letterOpensOnlyWhenHeld() {
        val s = story(evening); val sent = mutableListOf<Event>(); rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalStillPicture provides true) { Love { LettersScreen(s, mutableStateOf(""), mutableStateOf(""), { sent += it }, {}, s.sealed.single().id) } } }
        rule.mainClock.advanceTimeBy(200)
        val seal = rule.onNodeWithContentDescription("Hold to open the letter")
        seal.performTouchInput { down(center) }; rule.mainClock.advanceTimeBy(700); seal.performTouchInput { up() }; rule.mainClock.advanceTimeBy(1000)
        assertTrue("a short press opens nothing", sent.isEmpty())
        seal.performTouchInput { down(center) }; rule.mainClock.advanceTimeBy(1000)
        rule.onRoot().captureRoboImage("${System.getProperty("user.home")}/.lwk-build/LwkLove/shots/23-letter-seal.png")
        rule.mainClock.advanceTimeBy(900); seal.performTouchInput { up() }
        assertEquals(listOf<Event>(Opened(s.sealed.single().id)), sent)
    }
    @Test fun letterForAMood() {
        fun at(vararg e: Pair<String, Event>) = nudge(story(evening, *e), null, evening + 1000)!!.to
        assertEquals(Screen.Letters, at("me" to Mood("miss"))); assertEquals(Screen.Today, at("me" to Mood("happy"))); assertEquals(Screen.Today, at())
        assertEquals("a new one is worth a mention", Screen.Letters, at("demo" to Letter("it rains", "x")))
        assertEquals("it rains", moment(" Open when it rains. ")); assertEquals("you open the door", moment("you open the door"))
    }
    @Test @Config(qualifiers = "w320dp-h568dp-xhdpi", fontScale = 1.3f) fun smallPhoneBigText() = home("13-small", evening, story(evening, "me" to me.copy(city = "Rawalpindi")))
}
