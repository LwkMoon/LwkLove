package dev.lwkmoon.love.core

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val random = SecureRandom()

fun randomBytes(n: Int) = ByteArray(n).also(random::nextBytes)
fun ByteArray.b64(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(this)
fun String.unb64(): ByteArray = Base64.getUrlDecoder().decode(this)

/**
 * Everything a couple shares comes from one random secret, which travels only inside the invite link.
 * The server gets the room name and a password for it. Neither can be turned back into the key.
 */
class Keys(secret: ByteArray) {
    private val prk = hmac("LwkLove v1".toByteArray(), secret)
    val room: String = expand("room", 24).b64()
    val auth: String = expand("auth", 24).b64()
    /** Same number on both phones, used to shuffle the daily questions. */
    val seed: Long = expand("seed", 8).fold(0L) { a, b -> (a shl 8) or (b.toLong() and 0xff) }
    private val key = SecretKeySpec(expand("messages", 32), "AES")

    fun seal(plain: ByteArray, about: String): String {
        val iv = randomBytes(12)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        c.updateAAD("$room/$about".toByteArray())
        return (iv + c.doFinal(plain)).b64()
    }

    /** Null when the text was changed, belongs to another message, or was made with another key. */
    fun open(sealed: String, about: String): ByteArray? = runCatching {
        val b = sealed.unb64()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, b, 0, 12))
        c.updateAAD("$room/$about".toByteArray())
        c.doFinal(b, 12, b.size - 12)
    }.getOrNull()

    private fun expand(info: String, size: Int) =
        hmac(prk, info.toByteArray() + 1).copyOf(size)

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(data) }
}

object Invite {
    fun new(): ByteArray = randomBytes(24)

    fun link(server: String, secret: ByteArray) = "$server/j#${secret.b64()}"

    /** Accepts the link, the app link, the bare code, or a whole chat message with one of them inside. */
    fun read(text: String): ByteArray? {
        val code = Regex("(?:/j#|join/)([A-Za-z0-9_-]{32})(?![A-Za-z0-9_-])").find(text)?.groupValues?.get(1)
            ?: text.trim().takeIf { it.matches(Regex("[A-Za-z0-9_-]{32}")) }
        return code?.let { runCatching { it.unb64() }.getOrNull() }?.takeIf { it.size == 24 }
    }
}
