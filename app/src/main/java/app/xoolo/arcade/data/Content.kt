package app.xoolo.arcade.data

import android.content.Context
import app.xoolo.arcade.core.JSONX
import app.xoolo.arcade.core.asObj
import app.xoolo.arcade.core.a
import app.xoolo.arcade.core.o
import app.xoolo.arcade.core.s
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The website's own lists, copied by scripts/export-content.mjs (same order, so indexes match the server). */
object Content {
    @Volatile private var loaded: JsonObject? = null
    private fun get(ctx: Context): JsonObject = loaded ?: synchronized(this) {
        loaded ?: (ctx.assets.open("content.json").use { JSONX.parseToJsonElement(it.readBytes().decodeToString()).asObj()!! }).also { loaded = it }
    }

    fun dailyQuestions(ctx: Context): List<String> = get(ctx).a("dailyQuestions").map { it.jsonPrimitive.content }

    data class Sticker(val name: String, val cat: String)
    fun sticker(ctx: Context, id: String): Sticker? {
        val base = if (id.endsWith("-h")) id.dropLast(2) else id
        val o = get(ctx).o("stickers").o(base) ?: return null
        return Sticker(o.s("name"), o.s("cat"))
    }
    fun catEmoji(cat: String) = when (cat) { "Kisses" -> "💋"; "Hugs" -> "🤗"; "Flirty" -> "😉"; "Missing You" -> "🥺"; "Romantic" -> "🌹"; "Reactions" -> "😆"; else -> "💌" }

    // ---------- games (same lists, same order as the website) ----------
    data class GameInfo(val id: String, val name: String, val emoji: String, val tagline: String, val how: List<String>, val theme: List<Long>)
    fun game(ctx: Context, id: String): GameInfo? {
        val o = get(ctx).o("games").o(id) ?: return null
        return GameInfo(id, o.s("name"), o.s("emoji"), o.s("tagline"), o.a("how").map { it.jsonPrimitive.content },
            o.a("theme").map { 0xFF000000 or it.jsonPrimitive.content.removePrefix("#").toLong(16) })
    }
    private fun strs(e: kotlinx.serialization.json.JsonElement?) = (e as? kotlinx.serialization.json.JsonArray)?.map { (it as? kotlinx.serialization.json.JsonPrimitive)?.content ?: "" } ?: emptyList()
    /** a list of plain strings: path like "caawa.ama" or "lounge.deep.1" */
    fun list(ctx: Context, path: String): List<String> {
        var e: kotlinx.serialization.json.JsonElement? = get(ctx)
        for (k in path.split(".")) { val cur = e; e = when (cur) { is JsonObject -> cur[k]; is kotlinx.serialization.json.JsonArray -> k.toIntOrNull()?.let { cur.getOrNull(it) }; else -> null } }
        return strs(e)
    }
    /** a list of objects (e.g. "caawa.intee" → {q, o[]}) */
    fun objs(ctx: Context, path: String): List<JsonObject> {
        var e: kotlinx.serialization.json.JsonElement? = get(ctx)
        for (k in path.split(".")) { val cur = e; e = when (cur) { is JsonObject -> cur[k]; is kotlinx.serialization.json.JsonArray -> k.toIntOrNull()?.let { cur.getOrNull(it) }; else -> null } }
        return (e as? kotlinx.serialization.json.JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
    }
    /** Mind Match pairs ["Sunrise","Sunset"] */
    fun pairs(ctx: Context, path: String): List<List<String>> {
        var e: kotlinx.serialization.json.JsonElement? = get(ctx)
        for (k in path.split(".")) e = (e as? JsonObject)?.get(k)
        return (e as? kotlinx.serialization.json.JsonArray)?.map { strs(it) } ?: emptyList()
    }

    val MOODS = listOf("🥰", "😊", "😌", "🥱", "😔", "😢", "😤", "🤒", "🤩", "🥺")
}
