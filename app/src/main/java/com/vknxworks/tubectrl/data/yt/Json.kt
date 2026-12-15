package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Small helpers for walking InnerTube's JSON the way TubeCtrl for Linux does with serde_json's Value:
 * [g] is `get`, [at] is `pointer`, [str] is `as_str` (strings only), [num] is `as_u64`/`as_i64` (numbers only).
 */
val JsonLoose = Json { ignoreUnknownKeys = true; isLenient = true }

fun parseJson(text: String): JsonElement = JsonLoose.parseToJsonElement(text)

fun JsonElement?.g(key: String): JsonElement? = (this as? JsonObject)?.get(key)

fun JsonElement?.at(pointer: String): JsonElement? {
    var cur: JsonElement? = this
    if (pointer.isEmpty()) return cur
    for (raw in pointer.removePrefix("/").split('/')) {
        val part = raw.replace("~1", "/").replace("~0", "~")
        cur = when (cur) {
            is JsonObject -> cur[part]
            is JsonArray -> part.toIntOrNull()?.let { cur.getOrNull(it) }
            else -> null
        }
        if (cur == null) return null
    }
    return cur
}

/** The string value (null for numbers, booleans and everything else). */
fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

/** A JSON number as a whole number (null for strings). */
fun JsonElement?.num(): Long? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }

fun JsonElement?.dbl(): Double? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull

fun JsonElement?.bool(): Boolean? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

/** A number, or a string holding one ("12345"). */
fun JsonElement?.numOrStr(): Long? = num() ?: str()?.trim()?.toLongOrNull()

fun JsonElement?.arr(): List<JsonElement> = (this as? JsonArray) ?: emptyList()

fun JsonElement?.obj(): JsonObject? = this as? JsonObject

fun JsonElement?.isNullOrMissing(): Boolean = this == null || this is JsonNull

/** The first value of [key] anywhere in this answer. */
fun JsonElement?.find(key: String): JsonElement? = when (this) {
    is JsonObject -> this[key] ?: this.values.firstNotNullOfOrNull { it.find(key) }
    is JsonArray -> this.firstNotNullOfOrNull { it.find(key) }
    else -> null
}

/** Every value of [key] anywhere in this answer (not looking inside a found value). */
fun JsonElement?.findAll(key: String): List<JsonElement> {
    val out = ArrayList<JsonElement>()
    fun go(v: JsonElement?) {
        when (v) {
            is JsonObject -> for ((k, x) in v) if (k == key) out.add(x) else go(x)
            is JsonArray -> v.forEach { go(it) }
            else -> {}
        }
    }
    go(this)
    return out
}
