package dk.cachet.carp.analytics.domain.workflow

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlin.test.*


class ContentHashTest
{
    @Test
    fun hash_is_sha256_of_the_canonical_json()
    {
        // SHA-256 of `{"a":1,"b":2}`.
        assertEquals(
            "43258cff783fe7036d8a43033f830adfc60ec037382473548ac742b888292777",
            ContentHash.of( Json.parseToJsonElement( """{"b": 2, "a": 1}""" ) )
        )
    }

    @Test
    fun content_hash_ignores_key_order_and_whitespace()
    {
        val a: JsonElement = Json.parseToJsonElement( """{"b": 1, "a": {"y": [1, 2], "x": null}}""" )
        val b: JsonElement = Json.parseToJsonElement( """{"a":{"x":null,"y":[1,2]},"b":1}""" )

        assertEquals( ContentHash.of( a ), ContentHash.of( b ) )
    }

    @Test
    fun content_hash_keeps_array_order()
    {
        assertNotEquals(
            ContentHash.of( Json.parseToJsonElement( "[1, 2]" ) ),
            ContentHash.of( Json.parseToJsonElement( "[2, 1]" ) )
        )
    }
}
