package dev.lwkmoon.love.core

import kotlin.math.*

/** The real moon and sun, close enough for a sky you look at. */
object Sky {
    private const val MONTH = 29.530588853

    /** 0 new, 0.5 full, back to 1. */
    fun phase(ms: Long): Double {
        val days = (ms - 947_182_440_000L) / 86_400_000.0 // new moon of 6 January 2000, 18:14 UTC
        return ((days / MONTH) % 1 + 1) % 1
    }

    fun phaseName(p: Double) = when {
        p < 0.03 || p > 0.97 -> "New moon"
        p < 0.22 -> "Waxing crescent"
        p < 0.28 -> "First quarter"
        p < 0.47 -> "Waxing gibbous"
        p < 0.53 -> "Full moon"
        p < 0.72 -> "Waning gibbous"
        p < 0.78 -> "Last quarter"
        else -> "Waning crescent"
    }

    /** Height of the sun in degrees. Below 0 it has set, below -12 it is properly dark. */
    fun sun(ms: Long, lat: Double, lng: Double): Double {
        val d = (ms - 946_728_000_000L) / 86_400_000.0
        val g = Math.toRadians(357.529 + 0.98560028 * d)
        val l = Math.toRadians(280.459 + 0.98564736 * d + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        val ra = atan2(cos(e) * sin(l), cos(l))
        val dec = asin(sin(e) * sin(l))
        val sidereal = Math.toRadians((18.697374558 + 24.06570982441908 * d) * 15 + lng)
        val h = sidereal - ra
        val la = Math.toRadians(lat)
        return Math.toDegrees(asin(sin(la) * sin(dec) + cos(la) * cos(dec) * cos(h)))
    }

    fun km(a: Profile, b: Profile): Int {
        val dLat = Math.toRadians(b.lat - a.lat); val dLng = Math.toRadians(b.lng - a.lng)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2).pow(2)
        return (2 * 6371 * asin(min(1.0, sqrt(h)))).roundToInt()
    }
}
