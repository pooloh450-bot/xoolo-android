package app.xoolo.arcade.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Small, forgiving readers for the server's JSON (the room document is large and changes often, so we read it field by field). */
val JSONX = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

val EMPTY_OBJ = JsonObject(emptyMap())
val EMPTY_ARR = JsonArray(emptyList())

fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
fun JsonElement?.asArr(): JsonArray? = this as? JsonArray
private fun JsonElement?.prim(): JsonPrimitive? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }

fun JsonObject?.o(k: String): JsonObject? = this?.get(k) as? JsonObject
fun JsonObject?.a(k: String): JsonArray = (this?.get(k) as? JsonArray) ?: EMPTY_ARR
fun JsonObject?.s(k: String, d: String = ""): String = this?.get(k).prim()?.contentOrNull ?: d
fun JsonObject?.sOrNull(k: String): String? = this?.get(k).prim()?.contentOrNull
fun JsonObject?.l(k: String, d: Long = 0L): Long = this?.get(k).prim()?.let { it.longOrNull ?: it.doubleOrNull?.toLong() } ?: d
fun JsonObject?.i(k: String, d: Int = 0): Int = l(k, d.toLong()).toInt()
fun JsonObject?.d(k: String, d: Double = 0.0): Double = this?.get(k).prim()?.doubleOrNull ?: d
fun JsonObject?.b(k: String): Boolean = this?.get(k).prim()?.let { p -> p.booleanOrNull ?: p.longOrNull?.let { it != 0L } ?: (p.isString && p.content.isNotEmpty()) } ?: false
fun JsonObject?.has(k: String): Boolean = this?.get(k)?.let { it !is JsonNull } ?: false

fun JsonArray.objs(): List<JsonObject> = mapNotNull { it as? JsonObject }
fun JsonArray.longAt(i: Int, d: Long = 0L): Long = getOrNull(i).prim()?.let { it.longOrNull ?: it.doubleOrNull?.toLong() } ?: d
fun JsonArray.boolAt(i: Int): Boolean = getOrNull(i).prim()?.let { it.booleanOrNull ?: it.longOrNull?.let { n -> n != 0L } } ?: false
fun JsonArray.strAt(i: Int): String? = getOrNull(i).prim()?.contentOrNull

/** Build JSON from plain Kotlin values: null, Boolean, Number, String, Map, List, JsonElement. */
fun Any?.toJson(): JsonElement = when (this) {
    null -> JsonNull
    is JsonElement -> this
    is Boolean -> JsonPrimitive(this)
    is Number -> JsonPrimitive(this)
    is String -> JsonPrimitive(this)
    is Map<*, *> -> JsonObject(entries.associate { (k, v) -> k.toString() to v.toJson() })
    is Iterable<*> -> JsonArray(map { it.toJson() })
    is Array<*> -> JsonArray(map { it.toJson() })
    else -> JsonPrimitive(toString())
}

fun jo(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(pairs.associate { (k, v) -> k to v.toJson() })

/** A copy of this object with some fields added or replaced. */
fun JsonObject.with(vararg pairs: Pair<String, Any?>): JsonObject { val m = LinkedHashMap<String, JsonElement>(this); for ((k, v) in pairs) m[k] = v.toJson(); return JsonObject(m) }
