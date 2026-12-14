package com.abu3lhassan.daydan.core

import com.abu3lhassan.daydan.backup.JsonFormatException
import com.abu3lhassan.daydan.backup.JsonIn
import com.abu3lhassan.daydan.backup.JsonOut
import com.abu3lhassan.daydan.backup.JsonToken
import java.io.StringReader
import java.io.StringWriter

/**
 * Small JSON tree on top of the project's own streaming reader/writer (pure Kotlin, so stores are unit-testable).
 * Objects are Map<String, Any?>, arrays List<Any?>, numbers Long (or Double when fractional), plus String, Boolean, null.
 */
object JsonTree {
    fun parse(text: String): Any? {
        val json = JsonIn(StringReader(text))
        val value = read(json)
        json.endDocument()
        return value
    }

    fun stringify(value: Any?): String {
        val out = StringWriter()
        val json = JsonOut(out)
        write(json, value)
        json.flush()
        return out.toString()
    }

    fun read(json: JsonIn): Any? = when (json.peek()) {
        JsonToken.BEGIN_OBJECT -> {
            val map = LinkedHashMap<String, Any?>()
            json.beginObject()
            while (json.hasNext()) { val name = json.nextName(); map[name] = read(json) }
            json.endObject()
            map
        }
        JsonToken.BEGIN_ARRAY -> {
            val list = ArrayList<Any?>()
            json.beginArray()
            while (json.hasNext()) list.add(read(json))
            json.endArray()
            list
        }
        JsonToken.STRING -> json.nextString()
        JsonToken.BOOLEAN -> json.nextBoolean()
        JsonToken.NULL -> { json.nextNull(); null }
        JsonToken.NUMBER -> {
            val text = json.nextScalarAsText()
            text.toLongOrNull() ?: text.toDoubleOrNull() ?: throw JsonFormatException("bad number $text")
        }
        else -> throw JsonFormatException("unexpected ${json.peek()}")
    }

    fun write(json: JsonOut, value: Any?) {
        when (value) {
            null -> json.value(null as String?)
            is String -> json.value(value)
            is Boolean -> json.value(value)
            is Int -> json.value(value)
            is Long -> json.value(value)
            is Double -> json.value(value.toLong().takeIf { it.toDouble() == value } ?: throw IllegalArgumentException("fractions are not stored"))
            is Map<*, *> -> {
                json.beginObject()
                for ((k, v) in value) { json.name(k.toString()); write(json, v) }
                json.endObject()
            }
            is Iterable<*> -> { json.beginArray(); value.forEach { write(json, it) }; json.endArray() }
            else -> throw IllegalArgumentException("cannot write ${value::class.java.simpleName}")
        }
    }
}

/** Typed reads from a JSON object map; missing or wrong-typed fields give the default. */
@Suppress("UNCHECKED_CAST")
class JObj(val map: Map<String, Any?>) {
    fun str(key: String, default: String = ""): String = map[key] as? String ?: default
    fun strOrNull(key: String): String? = map[key] as? String
    fun long(key: String, default: Long = 0L): Long = (map[key] as? Number)?.toLong() ?: default
    fun longOrNull(key: String): Long? = (map[key] as? Number)?.toLong()
    fun int(key: String, default: Int = 0): Int = (map[key] as? Number)?.toInt() ?: default
    fun bool(key: String, default: Boolean = false): Boolean = map[key] as? Boolean ?: default
    fun list(key: String): List<Any?> = map[key] as? List<Any?> ?: emptyList()
    fun objs(key: String): List<JObj> = list(key).mapNotNull { (it as? Map<String, Any?>)?.let(::JObj) }
    fun obj(key: String): JObj? = (map[key] as? Map<String, Any?>)?.let(::JObj)
    fun ints(key: String): List<Int> = list(key).mapNotNull { (it as? Number)?.toInt() }

    companion object {
        fun parse(text: String?): JObj? = try {
            @Suppress("UNCHECKED_CAST")
            (text?.let { JsonTree.parse(it) } as? Map<String, Any?>)?.let(::JObj)
        } catch (e: Exception) { null }
    }
}
