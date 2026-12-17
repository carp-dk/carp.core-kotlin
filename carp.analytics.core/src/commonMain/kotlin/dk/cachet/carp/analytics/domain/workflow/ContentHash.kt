package dk.cachet.carp.analytics.domain.workflow

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.kotlincrypto.hash.sha2.SHA256


/**
 * Hashes JSON content so that equal content gives an equal hash.
 */
internal object ContentHash
{
    /**
     * Returns the SHA-256 hash of [json] in canonical form (object keys sorted, no whitespace), as lowercase hex.
     */
    fun of( json: JsonElement ): String =
        SHA256().digest( canonical( json ).toString().encodeToByteArray() )
            .joinToString( "" ) { ( it.toInt() and BYTE_MASK ).toString( HEX ).padStart( 2, '0' ) }

    private const val BYTE_MASK = 0xff
    private const val HEX = 16

    private fun canonical( json: JsonElement ): JsonElement = when ( json )
    {
        is JsonObject -> JsonObject( json.entries.sortedBy { it.key }.associate { it.key to canonical( it.value ) } )
        is JsonArray -> JsonArray( json.map { canonical( it ) } )
        else -> json
    }
}

