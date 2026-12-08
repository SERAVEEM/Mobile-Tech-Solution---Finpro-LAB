package com.concertx.app.data.remote

import com.concertx.app.data.local.entity.ConcertEntity
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Parses the remote Gist JSON concert catalog into [ConcertEntity] records.
 */
object ConcertJsonParser {

    /**
     * Parses a JSON array string [rawJson] into a list of [ConcertEntity].
     * @throws JSONException if [rawJson] is invalid JSON or violates the concert schema.
     */
    @Throws(JSONException::class)
    fun parse(rawJson: String): List<ConcertEntity> = parse(JSONArray(rawJson))

    /**
     * Parses a [JSONArray] into a list of [ConcertEntity].
     * @throws JSONException if any item is malformed or missing required keys.
     */
    @Throws(JSONException::class)
    fun parse(jsonArray: JSONArray): List<ConcertEntity> {
        val concerts = ArrayList<ConcertEntity>(jsonArray.length())
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            concerts.add(parseConcert(obj))
        }
        return concerts
    }

    private fun parseConcert(obj: JSONObject): ConcertEntity = ConcertEntity(
        concertId = requireInt(obj, "concertId"),
        title = requireString(obj, "title"),
        artist = requireString(obj, "artist"),
        venue = requireString(obj, "venue"),
        city = requireString(obj, "city"),
        latitude = requireDouble(obj, "latitude"),
        longitude = requireDouble(obj, "longitude"),
        date = requireString(obj, "date"),
        price = requireInt(obj, "price"),
        image = requireString(obj, "image"),
        description = requireString(obj, "description"),
        stock = requireInt(obj, "stock")
    )

    private fun requireString(obj: JSONObject, key: String): String {
        if (!obj.has(key) || obj.isNull(key)) {
            throw JSONException("Missing or null value for '$key'")
        }
        val value = obj.get(key)
        if (value !is String) {
            throw JSONException("Expected String for '$key'")
        }
        return value
    }

    private fun requireInt(obj: JSONObject, key: String): Int {
        if (!obj.has(key) || obj.isNull(key)) {
            throw JSONException("Missing or null value for '$key'")
        }
        val value = obj.get(key)
        if (value !is Number) {
            throw JSONException("Expected Int for '$key'")
        }
        return obj.getInt(key)
    }

    private fun requireDouble(obj: JSONObject, key: String): Double {
        if (!obj.has(key) || obj.isNull(key)) {
            throw JSONException("Missing or null value for '$key'")
        }
        val value = obj.get(key)
        if (value !is Number) {
            throw JSONException("Expected Double for '$key'")
        }
        return obj.getDouble(key)
    }
}
