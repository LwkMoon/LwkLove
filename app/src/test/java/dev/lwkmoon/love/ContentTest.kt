package dev.lwkmoon.love

import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.ui.YouTube
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.ZoneId

class ContentTest {
    @Test fun `questions don't repeat until all were used`() {
        val n = generateSequence(1) { it + 1 }.first { k -> (0L..k).map { Content.question(it, 5) }.toSet().size <= k }
        assertTrue("only $n questions", n >= 70)
        assertEquals(Content.question(20_700, 9), Content.question(20_700, 9))
        for (r in 1..30) assertEquals(5, Content.pairs(r).toSet().size)
    }

    @Test fun `cities are found and every clock works`() {
        val all = City.parse(File("src/main/assets/cities.txt").readText())
        assertTrue(all.size > 7000); all.map { it.zone }.toSet().forEach { ZoneId.of(it) }
        for ((q, want) in listOf("kara" to "Karachi", "london" to "London", "sao pau" to "Sao Paulo", "lahor" to "Lahore")) {
            val hit = City.search(all, q).firstOrNull(); assertTrue("$q gave ${hit?.name}", hit != null && (hit.name == want || hit.ascii == want))
        }
    }

    @Test fun `video links in every shape`() {
        for (u in listOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=3", "https://youtu.be/dQw4w9WgXcQ?si=x", "look https://youtube.com/shorts/dQw4w9WgXcQ", "https://music.youtube.com/watch?list=a&v=dQw4w9WgXcQ", "https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
            assertEquals(u, "dQw4w9WgXcQ", YouTube.id(u))
        for (u in listOf("https://vimeo.com/1", "https://youtube.com/@someone", "https://youtu.be/short", "');alert(1)//")) assertNull(u, YouTube.id(u))
    }
}
