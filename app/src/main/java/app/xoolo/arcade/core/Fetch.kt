package app.xoolo.arcade.core

import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/** One piece of a download: it starts at [from] in the file; [total] is the whole file's size (0 = the server didn't say). */
class Piece(val from: Long, val total: Long, val stream: InputStream, val close: () -> Unit)

/** The server said no (an old link gives 403). */
class Refused(val code: Int) : IOException("Refused ($code)")
class Damaged : IOException("Damaged file")

/** A download that keeps what it already has: if the internet drops, it goes on from there instead of starting again. */
object Fetch {
    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Fills [out] and checks it is exactly the right file. [open] gets the place to continue from. Gives up after [tries] failures in a row without any progress. */
    fun file(out: File, sha: String, tries: Int = 8, pause: (Int) -> Unit = { Thread.sleep(minOf(8_000L, 1_000L shl minOf(it, 3))) }, onProgress: (Float) -> Unit = {}, open: (Long) -> Piece) {
        if (sha.isNotEmpty() && out.exists() && sha256(out) == sha.lowercase()) { onProgress(1f); return } // already here
        val part = File(out.path + ".part")
        var fails = 0
        var damaged = 0
        while (true) {
            try {
                val p = open(part.length())
                try {
                    RandomAccessFile(part, "rw").use { f ->
                        f.setLength(p.from); f.seek(p.from)
                        var got = p.from
                        var shown = -1f
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = p.stream.read(buf); if (n < 0) break
                            f.write(buf, 0, n); got += n; fails = 0
                            val k = if (p.total > 0) (got.toFloat() / p.total).coerceIn(0f, 1f) else 0f
                            if (k - shown > 0.01f) { shown = k; onProgress(k) }
                        }
                        if (p.total > 0 && got < p.total) throw EOFException("The connection closed early")
                    }
                } finally { p.close() }
                if (sha.isNotEmpty() && sha256(part) != sha.lowercase()) { part.delete(); damaged++; throw Damaged() }
                out.delete()
                if (!part.renameTo(out)) throw IOException("Couldn't save the file")
                return
            } catch (e: IOException) {
                if (e is Refused && e.code == 416) part.delete() // nothing left to send for this piece: start clean
                else if (e is Refused && e.code in 400..499) throw e
                if (damaged >= 2 || ++fails >= tries) throw e
                pause(fails - 1)
            }
        }
    }
}
