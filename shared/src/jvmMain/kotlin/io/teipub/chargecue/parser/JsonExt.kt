package io.teipub.chargecue.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

internal val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

internal fun parseJson(raw: String): JsonElement? =
    raw.trim().takeIf { it.isNotEmpty() }?.let { lenientJson.parseToJsonElement(it) }

internal val JsonElement?.obj: JsonObject? get() = this as? JsonObject
internal val JsonElement?.arr: JsonArray? get() = this as? JsonArray
internal val JsonElement?.str: String? get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
internal val JsonElement?.int: Int? get() = (this as? JsonPrimitive)?.takeIf { this !is JsonNull }?.intOrNull
internal val JsonElement?.bool: Boolean? get() = (this as? JsonPrimitive)?.takeIf { this !is JsonNull }?.booleanOrNull

/** "85%", "85", " 85 % ", "64.5%" → 정수(반올림). 범위를 벗어나거나 숫자가 아니면 null. */
internal fun parsePercent(raw: String?): Int? =
    raw?.trim()?.removeSuffix("%")?.trim()?.toDoubleOrNull()?.let { Math.round(it).toInt() }?.takeIf { it in 0..100 }
