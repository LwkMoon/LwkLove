package dev.lwkmoon.love.core

import kotlin.random.Random

object Content {
    /** Today's question. The same one on both phones, and no repeats until all of them were used. */
    fun question(day: Long, seed: Long): String {
        val turn = Math.floorDiv(day, questions.size.toLong())
        return questions.shuffled(Random(seed + turn))[Math.floorMod(day, questions.size.toLong()).toInt()]
    }

    fun pairs(round: Int): List<Pair<String, String>> = List(5) { thisOrThat[((round - 1) * 5 + it) % thisOrThat.size] }

    val moods = listOf("happy" to "Happy", "miss" to "Missing you", "calm" to "Calm", "tired" to "Tired", "low" to "Low", "excited" to "Excited", "busy" to "Busy", "clingy" to "Clingy")
    fun mood(id: String) = moods.firstOrNull { it.first == id }?.second ?: "Here"

    /** Ways to finish "Open when", each with the mood that brings the letter up. */
    val moments = listOf("you miss me" to "miss", "you can't sleep" to null, "you had a bad day" to "low", "you're too tired" to "tired", "we had a fight" to null,
        "you need a hug" to "clingy", "you have good news" to "happy", "you're on your way to me" to "excited")
    fun momentFor(mood: String) = moments.firstOrNull { it.second == mood }?.first

    private val thisOrThat = """
        Long call|Lots of little texts
        Sunrise together|Sunset together
        Cook at home|Street food
        Window seat|Aisle seat
        Hold hands|Arm around you
        Surprise visit|Countdown together
        Beach|Mountains
        Voice note|Handwritten letter
        Rainy day in|Sunny day out
        Big wedding|Tiny wedding
        Forehead kiss|Hand kiss
        Road trip|Train ride
        Say sorry first|Need a minute first
        Share the blanket|Two blankets
        Tea|Coffee
        Film at home|Film at the cinema
        Matching outfits|Never ever
        Old love songs|New love songs
        City flat|House with a garden
        Dance in the kitchen|Dance at a party
        Breakfast in bed|Midnight snack
        Cat|Dog
        Plan every hour|Get lost on purpose
        Photos of us|Photos of the food
        Morning person|Night person
        Big gift once|Small gifts often
        Sit side by side|Sit across
        Sweet|Salty
        Falling asleep on call|Good morning call
        Snow|Sea
        Read together|Play games together
        Loud laugh|Quiet smile
        Carry the bags|Carry the snacks
        Airport hug|Doorstep hug
        Pet names|Real names
        Stay up talking|Wake up early talking
        One long trip|Many short trips
        Window open|Window closed
        Pizza|Biryani
        Watch it again|Watch something new
    """.trimIndent().lines().map { it.split("|").let { (a, b) -> a to b } }

    private val questions = """
        What is the first thing you want to do when we meet again?
        Which small habit of mine do you miss most?
        When did you first know it was more than a crush?
        What song sounds like us?
        What would our perfect ordinary Sunday look like?
        What is one thing I said that you still think about?
        Where should we live one day, and why there?
        What did you almost text me today?
        Which photo of us is your favorite?
        What do you wish I knew about your week?
        What smell makes you think of me?
        If I landed in one hour, what would you be wearing?
        What are you proud of that you haven't told me?
        What is the bravest thing we have done together?
        How do you like to be comforted when you're sad?
        What tradition should be only ours?
        What was your first impression of me, honestly?
        Which meal do you want to cook for me first?
        What do you want us to be better at?
        What made you laugh today?
        If we had one free day in any city, which one?
        What do you tell your friends about me?
        What is a dream you're a little shy about?
        When do you feel most loved by me?
        What is something I do that makes your day easier?
        What would you put in a box for us to open in ten years?
        Which of our conversations would you replay?
        What scares you about the distance?
        What is good about the distance?
        What should we stop worrying about?
        What is one thing you want to learn together?
        Which film couple are we, and which are we not?
        What does home feel like to you?
        What did you believe about love before we met?
        What is the kindest thing someone did for you lately?
        If today had a title, what would it be?
        What would you like more of from me this week?
        What is your favorite thing about my voice?
        Which place near you do you want to show me first?
        What is something you forgave me for?
        What little thing always gives your mood away?
        How do you want us to celebrate our next good news?
        What do you think I'm underrated at?
        What were you like at fifteen, and would I have liked you?
        What is one promise you want us to keep?
        Which day with me would you live again?
        What do you do when you miss me and I'm asleep?
        What is your favorite message from me?
        What would you name our boat, cafe or cat?
        What is something you'd never do without me?
        How can I help with something hard right now?
        What part of your day do you wish I could see?
        What is the most romantic thing that isn't usually called romantic?
        What have I changed your mind about?
        Which of your family stories should I know?
        What do you want to be doing together in five years?
        What are three words for us right now?
        What is something new you noticed about yourself?
        Which of my clothes would you steal?
        What should our next video call have that the last one didn't?
        What do you find beautiful that other people miss?
        What was the best part of today?
        What is a rule for fighting fair that you like?
        When did you last feel really looked after?
        What would you do with me on a rainy evening?
        What compliment do you never get tired of?
        What food will always be ours?
        What is one thing on your list that we should finally do?
        What would you say to us on the day we met?
        Which season are we in, and which one is next?
    """.trimIndent().lines()
}

data class City(val name: String, val ascii: String, val region: String, val country: String, val lat: Double, val lng: Double, val zone: String) {
    companion object {
        fun parse(text: String) = text.lineSequence().mapNotNull { l ->
            l.split("|").takeIf { it.size == 7 }?.let { City(it[0], it[1], it[2], it[3], it[4].toDouble(), it[5].toDouble(), it[6]) }
        }.toList()

        /** The list is sorted by size, so the city people mean usually comes first. */
        fun search(all: List<City>, q: String): List<City> {
            val t = q.trim()
            if (t.length < 2) return emptyList()
            fun hit(s: String) = s.startsWith(t, true)
            return all.asSequence().filter { hit(it.name) || hit(it.ascii) }.take(6).toList()
                .ifEmpty { all.asSequence().filter { it.name.contains(t, true) || hit(it.region) || hit(it.country) }.take(6).toList() }
        }
    }
}
