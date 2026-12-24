package app.xoolo.arcade.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Makes a phone photo small enough to send (upright, JPEG), like the website's shrink(). */
object Images {
    class Shrunk(val bytes: ByteArray, val w: Int, val h: Int)

    suspend fun shrink(ctx: Context, uri: Uri, maxSide: Int, maxBytes: Int, quality: Int = 84): Shrunk = withContext(Dispatchers.IO) {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val ins = cr.openInputStream(uri) ?: throw IllegalArgumentException("Couldn’t open that picture")
        ins.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IllegalArgumentException("That file isn’t a picture")
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val raw = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: throw IllegalArgumentException("Couldn’t read that picture")
        val rot = try {
            cr.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        } catch (_: Exception) { 0 }
        val scale = minOf(1f, maxSide.toFloat() / max(raw.width, raw.height))
        val m = Matrix().apply { if (scale < 1f) postScale(scale, scale); if (rot != 0) postRotate(rot.toFloat()) }
        val bmp = if (scale < 1f || rot != 0) Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true) else raw
        var q = quality
        var side = 1f
        var out: ByteArray
        var cur = bmp
        while (true) {
            val bos = ByteArrayOutputStream()
            cur.compress(Bitmap.CompressFormat.JPEG, q, bos)
            out = bos.toByteArray()
            if (out.size <= maxBytes) break
            if (q > 60) q -= 10 else { side *= 0.8f; cur = Bitmap.createScaledBitmap(bmp, (bmp.width * side).roundToInt().coerceAtLeast(1), (bmp.height * side).roundToInt().coerceAtLeast(1), true) }
        }
        Shrunk(out, cur.width, cur.height)
    }

    /** Gallery pictures: up to 2048 px, under 2.4 MB (server limit 2.5 MB). */
    suspend fun forGallery(ctx: Context, uri: Uri) = shrink(ctx, uri, 2048, 2_350_000, 86)
    /** Chat photos: up to 1600 px, under 680 KB (server limit ~700 KB). */
    suspend fun forChat(ctx: Context, uri: Uri) = shrink(ctx, uri, 1600, 680_000, 82)

    suspend fun readBytes(ctx: Context, uri: Uri, limit: Int): ByteArray = withContext(Dispatchers.IO) {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalArgumentException("Couldn’t open that file")
        if (bytes.size > limit) throw IllegalArgumentException("That file is too big (max ${limit / 1_000_000} MB)")
        bytes
    }

    fun displayName(ctx: Context, uri: Uri): String = try {
        ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (_: Exception) { null } ?: "Song"

    fun mime(ctx: Context, uri: Uri): String = ctx.contentResolver.getType(uri) ?: "audio/mpeg"
}
