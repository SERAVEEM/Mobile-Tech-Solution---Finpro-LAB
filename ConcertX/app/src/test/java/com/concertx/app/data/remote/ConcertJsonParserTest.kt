package com.concertx.app.data.remote

import org.json.JSONArray
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConcertJsonParserTest {

    @Test
    fun parse_validJsonString_returnsMappedConcerts() {
        val json = """
            [
              {
                "concertId": 1,
                "title": "NIKI Buzz World Tour",
                "artist": "NIKI",
                "venue": "Beach City International Stadium",
                "city": "Jakarta",
                "latitude": -6.1194,
                "longitude": 106.8606,
                "date": "2025-02-14",
                "price": 1750000,
                "image": "niki",
                "description": "Live in Jakarta",
                "stock": 50
              },
              {
                "concertId": 2,
                "title": "LANY a beautiful blur",
                "artist": "LANY",
                "venue": "ICE BSD Hall 5",
                "city": "Tangerang",
                "latitude": -6.3006,
                "longitude": 106.6365,
                "date": "2025-10-09",
                "price": 1500000,
                "image": "lany",
                "description": "World tour Asia leg",
                "stock": 0
              }
            ]
        """.trimIndent()

        val result = ConcertJsonParser.parse(json)

        assertEquals(2, result.size)
        val first = result[0]
        assertEquals(1, first.concertId)
        assertEquals("NIKI Buzz World Tour", first.title)
        assertEquals("NIKI", first.artist)
        assertEquals("Beach City International Stadium", first.venue)
        assertEquals("Jakarta", first.city)
        assertEquals(-6.1194, first.latitude, 0.0001)
        assertEquals(106.8606, first.longitude, 0.0001)
        assertEquals("2025-02-14", first.date)
        assertEquals(1750000, first.price)
        assertEquals("niki", first.image)
        assertEquals("Live in Jakarta", first.description)
        assertEquals(50, first.stock)
        assertEquals(0, result[1].stock)
    }

    @Test
    fun parse_emptyJsonArray_returnsEmptyList() {
        val result = ConcertJsonParser.parse(JSONArray("[]"))
        assertTrue(result.isEmpty())
    }

    @Test(expected = JSONException::class)
    fun parse_malformedJson_throwsJsonException() {
        ConcertJsonParser.parse("{invalid")
    }

    @Test(expected = JSONException::class)
    fun parse_missingRequiredKey_throwsJsonException() {
        val json = """
            [
              {
                "concertId": 1,
                "title": "Test Concert",
                "artist": "Artist",
                "venue": "Venue",
                "city": "Jakarta",
                "latitude": -6.2,
                "longitude": 106.8,
                "date": "2025-05-01",
                "price": 500000,
                "image": "tulus",
                "description": "Desc"
              }
            ]
        """.trimIndent()
        ConcertJsonParser.parse(json)
    }

    @Test(expected = JSONException::class)
    fun parse_nullStringField_throwsJsonException() {
        val json = """
            [
              {
                "concertId": 1,
                "title": null,
                "artist": "Artist",
                "venue": "Venue",
                "city": "Jakarta",
                "latitude": -6.2,
                "longitude": 106.8,
                "date": "2025-05-01",
                "price": 500000,
                "image": "tulus",
                "description": "Desc",
                "stock": 10
              }
            ]
        """.trimIndent()
        ConcertJsonParser.parse(json)
    }

    @Test(expected = JSONException::class)
    fun parse_nonNumericPrice_throwsJsonException() {
        val json = """
            [
              {
                "concertId": 1,
                "title": "Test",
                "artist": "Artist",
                "venue": "Venue",
                "city": "Jakarta",
                "latitude": -6.2,
                "longitude": 106.8,
                "date": "2025-05-01",
                "price": "free",
                "image": "tulus",
                "description": "Desc",
                "stock": 10
              }
            ]
        """.trimIndent()
        ConcertJsonParser.parse(json)
    }

    @Test(expected = JSONException::class)
    fun parse_nonStringTitle_throwsJsonException() {
        val json = """
            [
              {
                "concertId": 1,
                "title": 123,
                "artist": "Artist",
                "venue": "Venue",
                "city": "Jakarta",
                "latitude": -6.2,
                "longitude": 106.8,
                "date": "2025-05-01",
                "price": 500000,
                "image": "tulus",
                "description": "Desc",
                "stock": 10
              }
            ]
        """.trimIndent()
        ConcertJsonParser.parse(json)
    }
}
