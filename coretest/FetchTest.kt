import app.xoolo.arcade.core.*
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URI

/** The update download against a server that behaves like a bad connection. */
fun main() {
    val data = ByteArray(9_000_000).also { java.util.Random(7).nextBytes(it) }
    val dir = File("/tmp/fetchtest").apply { deleteRecursively(); mkdirs() }
    val good = File(dir, "good").apply { writeBytes(data) }; val sha = Fetch.sha256(good)
    var cut = 0; var bad = 0; var no = 0; var ranges = 0; var sent = 0L; var plain = false
    val srv = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    srv.createContext("/") { x ->
        if (no > 0) { no--; x.sendResponseHeaders(403, -1); x.close(); return@createContext }
        val r = if (plain) null else x.requestHeaders.getFirst("Range")?.let { Regex("bytes=(\\d+)-").find(it)?.groupValues?.get(1)?.toInt() }
        val from = r ?: 0; if (r != null) ranges++
        if (from >= data.size) { x.sendResponseHeaders(416, -1); x.close(); return@createContext }
        x.sendResponseHeaders(if (r != null) 206 else 200, (data.size - from).toLong())
        val end = if (cut > 0) { cut--; minOf(data.size, from + 1_700_000) } else data.size
        val out = if (bad > 0) { bad--; ByteArray(data.size) } else data
        try { x.responseBody.write(out, from, end - from); sent += end - from; x.responseBody.flush() } catch (_: Exception) {}
        x.close()
    }
    srv.start(); val url = "http://127.0.0.1:${srv.address.port}/a.apk"
    val open = { from: Long ->
        val c = URI(url).toURL().openConnection() as HttpURLConnection
        if (from > 0) c.setRequestProperty("Range", "bytes=$from-")
        val code = c.responseCode
        if (code !in 200..299) throw Refused(code)
        val start = if (code == 206) from else 0L
        Piece(start, start + c.contentLengthLong, c.inputStream) { c.disconnect() }
    }
    var fails = 0
    fun ok(b: Boolean, m: String) { println((if (b) "ok   " else "FAIL ") + m); if (!b) fails++ }
    fun reset(n: String): File { ranges = 0; sent = 0; return File(dir, n) }
    val quick: (Int) -> Unit = { Thread.sleep(5) }
    var a = reset("a"); val seen = ArrayList<Float>(); Fetch.file(a, sha, pause = quick, onProgress = { seen += it }, open = open); ok(Fetch.sha256(a) == sha && seen.last() > .99f && seen == seen.sorted(), "a normal download")
    sent = 0; Fetch.file(a, sha, pause = quick, open = open); ok(sent == 0L, "already here: nothing is downloaded twice")
    a = reset("b"); cut = 4; Fetch.file(a, sha, pause = quick, open = open); ok(Fetch.sha256(a) == sha && ranges == 4 && sent == data.size.toLong(), "internet drops 4 times: goes on from the same place ($ranges pieces, ${sent / data.size.toDouble()}x sent)")
    a = reset("c"); cut = 2; plain = true; Fetch.file(a, sha, pause = quick, open = open); plain = false; ok(Fetch.sha256(a) == sha, "a server that can't continue: starts again and finishes")
    a = reset("d"); bad = 1; Fetch.file(a, sha, pause = quick, open = open); ok(Fetch.sha256(a) == sha, "damaged once: downloads it again")
    a = reset("e"); bad = 9; ok(runCatching { Fetch.file(a, sha, pause = quick, open = open) }.exceptionOrNull() is Damaged && !a.exists(), "always damaged: stops, never installs it"); bad = 0
    a = reset("f"); no = 1; ok((runCatching { Fetch.file(a, sha, pause = quick, open = open) }.exceptionOrNull() as? Refused)?.code == 403, "old link: says so at once")
    a = reset("g"); File(a.path + ".part").writeBytes(data.copyOf(3_000_000)); Fetch.file(a, sha, pause = quick, open = open); ok(Fetch.sha256(a) == sha && sent == 6_000_000L, "app was closed in the middle: only the rest is downloaded")
    a = reset("h"); File(a.path + ".part").writeBytes(data); Fetch.file(a, sha, pause = quick, open = open); ok(Fetch.sha256(a) == sha, "everything was there but not finished")
    a = reset("i"); srv.stop(0); val t = System.currentTimeMillis(); ok(runCatching { Fetch.file(a, sha, tries = 4, pause = quick, open = open) }.isFailure && System.currentTimeMillis() - t < 5000, "no internet at all: gives up")
    println(if (fails == 0) "ALL UPDATE TESTS PASSED" else "$fails FAILED"); System.exit(if (fails == 0) 0 else 1)
}
