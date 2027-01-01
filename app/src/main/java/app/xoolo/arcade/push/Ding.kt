package app.xoolo.arcade.push

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.Uri
import app.xoolo.arcade.R

/** One short "ding". It follows the phone's notification volume, so a silent phone stays silent. */
object Ding {
    val attrs: AudioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private var pool: SoundPool? = null
    private var id = 0
    private var ready = false
    private val fxIds = mutableMapOf<String, Int>()

    fun uri(ctx: Context): Uri = Uri.parse("android.resource://${ctx.packageName}/${R.raw.ding}")

    /** Loaded once when the app starts, so the first message already sounds. */
    @Synchronized fun load(ctx: Context) {
        if (pool != null) return
        pool = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(attrs).build().also { p ->
            p.setOnLoadCompleteListener { _, _, status -> ready = status == 0 }
            id = p.load(ctx.applicationContext, R.raw.ding, 1)
            for ((name, raw) in listOf("kiss" to R.raw.fx_kiss, "love" to R.raw.fx_love, "daddy" to R.raw.fx_daddy, "mommy" to R.raw.fx_mommy, "xoolo" to R.raw.fx_xoolo)) fxIds[name] = p.load(ctx.applicationContext, raw, 1)
        }
    }

    /** A chat sound (kiss, love, daddy, mommy, xoolo); like the ding, quiet on a silent phone. */
    fun fx(ctx: Context, name: String) { load(ctx); fxIds[name]?.let { pool?.play(it, 1f, 1f, 2, 0, 1f) } }

    fun play(ctx: Context) { load(ctx); if (ready) pool?.play(id, 1f, 1f, 1, 0, 1f) }
}
