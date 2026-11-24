package dk.cachet.carp.analytics.infrastructure

import dk.cachet.carp.analytics.application.ResultService
import dk.cachet.carp.analytics.application.data.ArtifactRecord
import dk.cachet.carp.analytics.application.data.ArtifactScope
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.artifact
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.deploymentId
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.executionId
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.startedAt
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.studyId
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.workflowId
import dk.cachet.carp.analytics.infrastructure.serialization.CoreAnalyticsSerializer
import dk.cachet.carp.common.application.UUID
import dk.cachet.carp.common.infrastructure.serialization.createDefaultJSON
import dk.cachet.carp.common.infrastructure.services.ApplicationServiceRequest
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.elementDescriptors
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant


/**
 * Tests for [ResultServiceRequest], [ResultServiceInvoker] and [ResultService.Event].
 */
class ResultServiceInfrastructureTest
{
    private val json = createDefaultJSON( CoreAnalyticsSerializer.module )

    private val requests: Map<ResultServiceRequest<*>, String> = mapOf(
        ResultServiceRequest.GetExecutionResults( studyId, executionId ) to "getExecutionResults",
        ResultServiceRequest.FindResults( studyId, workflowId, ArtifactScope.PARTICIPANT, startedAt, 10 ) to
            "findResults",
        ResultServiceRequest.GetResult( studyId, artifact.id ) to "getResult",
        ResultServiceRequest.GetParticipantResults( deploymentId, startedAt ) to "getParticipantResults"
    )

    @OptIn( ExperimentalSerializationApi::class )
    @Test
    fun all_request_objects_tested()
    {
        val tested = requests.keys.mapNotNull { it::class.simpleName }.toSet()
        val all = ResultServiceRequest.Serializer.descriptor
            .getElementDescriptor( 1 ).elementDescriptors
            .map { it.serialName.split( '.' ).last() }
            .toSet()

        assertEquals( all, tested )
    }

    @Test
    fun can_serialize_and_deserialize_requests()
    {
        requests.keys.forEach { request ->
            val serialized = json.encodeToString( ResultServiceRequest.Serializer, request )
            assertEquals( request, json.decodeFromString( ResultServiceRequest.Serializer, serialized ) )
        }
    }

    @Test
    fun optional_request_fields_can_be_left_out()
    {
        val requests = listOf(
            ResultServiceRequest.FindResults( studyId ),
            ResultServiceRequest.GetParticipantResults( deploymentId )
        )

        requests.forEach { request ->
            val serialized = json.encodeToString( ResultServiceRequest.Serializer, request )
            assertEquals( request, json.decodeFromString( ResultServiceRequest.Serializer, serialized ) )
        }
    }

    @Test
    fun serialized_request_contains_api_version()
    {
        requests.keys.forEach { request ->
            val serialized = json.encodeToJsonElement( ResultServiceRequest.Serializer, request ) as JsonObject
            assertTrue( ApplicationServiceRequest<*, *>::apiVersion.name in serialized )
        }
    }

    @Test
    fun invoker_calls_matching_service_method_and_response_serializes() = runTest {
        requests.forEach { (request, method) ->
            val service = RecordingResultService()

            val response = ResultServiceInvoker.invokeOnService( request, service )

            assertEquals( method, service.lastCall )
            @Suppress( "UNCHECKED_CAST" )
            val serializer = request.getResponseSerializer() as KSerializer<Any?>
            assertEquals( response, json.decodeFromString( serializer, json.encodeToString( serializer, response ) ) )
        }
    }

    @Test
    fun can_serialize_and_deserialize_events()
    {
        val event = ResultService.Event.ResultsRecorded( studyId, executionId, setOf( deploymentId ) )

        val serialized = json.encodeToString( ResultService.Event.serializer(), event )
        val parsed = json.decodeFromString( ResultService.Event.serializer(), serialized )

        assertEquals( event, parsed )
        assertEquals( executionId.stringRepresentation, parsed.aggregateId )
    }


    private class RecordingResultService : ResultService
    {
        var lastCall: String? = null

        private fun <T> record( name: String, result: T ): T = result.also { lastCall = name }

        override suspend fun getExecutionResults( studyId: UUID, executionId: UUID ): List<ArtifactRecord> =
            record( "getExecutionResults", listOf( artifact ) )
        override suspend fun findResults(
            studyId: UUID,
            workflowId: UUID?,
            scope: ArtifactScope?,
            since: Instant?,
            limit: Int?
        ): List<ArtifactRecord> = record( "findResults", listOf( artifact ) )
        override suspend fun getResult( studyId: UUID, artifactId: UUID ): ArtifactRecord? =
            record( "getResult", artifact )
        override suspend fun getParticipantResults( studyDeploymentId: UUID, since: Instant? ): List<ArtifactRecord> =
            record( "getParticipantResults", listOf( artifact ) )
    }
}
