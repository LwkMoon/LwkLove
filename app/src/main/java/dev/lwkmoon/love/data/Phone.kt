package dev.lwkmoon.love.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.os.Build
import android.provider.MediaStore
import dev.lwkmoon.love.core.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The couple's history on this phone. Photos are files, because database rows have to stay small. */
class PhoneStore(private val context: Context) : SQLiteOpenHelper(context, "love.db", null, 1), Store {
    private val photos = File(context.filesDir, "photos").apply { mkdirs() }

    override fun onCreate(db: SQLiteDatabase) =
        db.execSQL("CREATE TABLE rec (id TEXT PRIMARY KEY, at INTEGER NOT NULL, json TEXT NOT NULL, sent INTEGER NOT NULL)")
    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit

    fun photo(id: String) = File(photos, "$id.jpg")

    private fun query(where: String): List<Record> =
        readableDatabase.rawQuery("SELECT json FROM rec $where ORDER BY at", null).use { c ->
            buildList { while (c.moveToNext()) runCatching { json.decodeFromString<Record>(c.getString(0)) }.getOrNull()?.let(::add) }
        }

    @Synchronized override fun load() = query("")

    @Synchronized override fun add(r: Record, sent: Boolean) {
        val e = r.e
        val slim = if (e is Photo && e.jpeg.isNotEmpty()) {
            photo(r.id).writeBytes(e.jpeg.unb64())
            r.copy(e = Photo(""))
        } else r
        writableDatabase.insertWithOnConflict("rec", null, ContentValues().apply {
            put("id", r.id); put("at", r.at); put("json", json.encodeToString(slim)); put("sent", if (sent) 1 else 0)
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    // load() skips what it can't read, so a kept message appears by itself after an update
    @Synchronized override fun keep(id: String, at: Long, text: String) {
        writableDatabase.insertWithOnConflict("rec", null, ContentValues().apply {
            put("id", id); put("at", at); put("json", text); put("sent", 1)
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    @Synchronized override fun sent(id: String) {
        writableDatabase.execSQL("UPDATE rec SET sent = 1 WHERE id = ?", arrayOf(id))
    }

    @Synchronized override fun unsent() = query("WHERE sent = 0").map { r ->
        if (r.e is Photo) r.copy(e = Photo(photo(r.id).takeIf { it.exists() }?.readBytes()?.b64().orEmpty())) else r
    }

    @Synchronized override fun forget(ids: Collection<String>) = writableDatabase.run {
        beginTransaction()
        try { ids.forEach { delete("rec", "id = ?", arrayOf(it)) }; setTransactionSuccessful() } finally { endTransaction() }
    }

    @Synchronized fun erase() {
        close()
        context.deleteDatabase("love.db")
        photos.listFiles()?.forEach { it.delete() }
    }
}

/** Keeps the couple's secret, locked with a key that never leaves this phone's secure hardware. */
class Vault(context: Context) {
    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("love", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("love", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun load(): Pairing? = runCatching {
        val b = prefs.getString("pair", null)!!.unb64()
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12)) }
        val (s, m, k, first) = c.doFinal(b, 12, b.size - 12).decodeToString().split(" ")
        Pairing(s.unb64(), m, k, first == "1")
    }.getOrNull()

    fun save(p: Pairing) {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val text = listOf(p.secret.b64(), p.member, p.memberKey, if (p.creator) "1" else "0").joinToString(" ")
        prefs.edit().putString("pair", (c.iv + c.doFinal(text.toByteArray())).b64()).commit()
    }

    fun erase() { prefs.edit().clear().commit() }
}

object Pictures {
    private const val MAX_BYTES = 700_000

    /** Shrinks a picked photo until it fits through the server. Location and camera details are dropped on the way. */
    fun pack(context: Context, uri: Uri): ByteArray? = runCatching {
        val b = if (Build.VERSION.SDK_INT >= 28)
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val s = minOf(1f, 1440f / maxOf(info.size.width, info.size.height))
                d.setTargetSize((info.size.width * s).toInt().coerceAtLeast(1), (info.size.height * s).toInt().coerceAtLeast(1))
            }
        else @Suppress("DEPRECATION") MediaStore.Images.Media.getBitmap(context.contentResolver, uri).let {
            val s = minOf(1f, 1440f / maxOf(it.width, it.height))
            Bitmap.createScaledBitmap(it, (it.width * s).toInt().coerceAtLeast(1), (it.height * s).toInt().coerceAtLeast(1), true)
        }
        (85 downTo 25 step 15).firstNotNullOfOrNull { q ->
            ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray().takeIf { it.size <= MAX_BYTES }
        }
    }.getOrNull()
}
