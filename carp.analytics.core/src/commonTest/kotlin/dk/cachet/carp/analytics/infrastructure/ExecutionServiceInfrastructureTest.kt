package dk.cachet.carp.analytics.infrastructure

import dk.cachet.carp.analytics.application.ExecutionService
import dk.cachet.carp.analytics.application.data.ArtifactRecord
import dk.cachet.carp.analytics.application.execution.ExecutionReport
import dk.cachet.carp.analytics.application.execution.ExecutionStatus
import dk.cachet.carp.analytics.application.execution.ExecutorState
import dk.cachet.carp.analytics.domain.workflow.WorkflowDefinition
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.artifact
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.definition
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.deploymentId
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.executionId
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.report
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.startedAt
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.state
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
 * Tests for [ExecutionServiceRequest], [ExecutionServiceInvoker] and [ExecutionService.Event].
 */
class ExecutionServiceInfrastructureTest
{
    private val json = createDefaultJSON( CoreAnalyticsSerializer.module )

    private val requests: Map<ExecutionServiceRequest<*>, String> = mapOf(
        ExecutionServiceRequest.ExecuteWorkflow( studyId, workflowId ) to "executeWorkflow",
        ExecutionServiceRequest.ExecuteWorkflowFromDefinition( studyId, definition ) to "executeWorkflowFromDefinition",
        ExecutionServiceRequest.CancelExecution( studyId, executionId ) to "cancelExecution",
        ExecutionServiceRequest.GetExecutionState( studyId, executionId ) to "getExecutionState",
        ExecutionServiceRequest.GetExecutionResult( studyId, executionId ) to "getExecutionResult",
        ExecutionServiceRequest.FindExecutions( studyId, workflowId, startedAt, startedAt, 10 ) to "findExecutions",
        ExecutionServiceRequest.GetParticipantResults( deploymentId, startedAt ) to "getParticipantResults"
    )

    @OptIn( ExperimentalSerializationApi::class )
    @Test
    fun all_request_objects_tested()
    {
        val tested = requests.keys.mapNotNull { it::class.simpleName }.toSet()
        val all = ExecutionServiceRequest.Serializer.descriptor
            .getElementDescriptor( 1 ).elementDescriptors
            .map { it.serialName.split( '.' ).last() }
            .toSet()

        assertEquals( all, tested )
    }

    @Test
    fun can_serialize_and_deserialize_requests()
    {
        requests.keys.forEach { request ->
            val serialized = json.encodeToString( ExecutionServiceRequest.Serializer, request )
            assertEquals( request, json.decodeFromString( ExecutionServiceRequest.Serializer, serialized ) )
        }
    }

    @Test
    fun serialized_request_contains_api_version()
    {
        requests.keys.forEach { request ->
            val serialized = json.encodeToJsonElement( ExecutionServiceRequest.Serializer, request ) as JsonObject
            assertTrue( ApplicationServiceRequest<*, *>::apiVersion.name in serialized )
        }
    }

    @Test
    fun invoker_calls_matching_service_method_and_response_serializes() = runTest {
        requests.forEach { (request, method) ->
            val service = RecordingExecutionService()

            val response = ExecutionServiceInvoker.invokeOnService( request, service )

            assertEquals( method, service.lastCall )
            @Suppress( "UNCHECKED_CAST" )
            val serializer = request.getResponseSerializer() as KSerializer<Any?>
            assertEquals( response, json.decodeFromString( serializer, json.encodeToString( serializer, response ) ) )
        }
    }

    @Test
    fun can_serialize_and_deserialize_events()
    {
        val stepId = UUID.randomUUID()
        val events = listOf(
            ExecutionService.Event.RunStarted( studyId, workflowId, executionId ),
            ExecutionService.Event.StepStarted( executionId, stepId ),
            ExecutionService.Event.StepCompleted( executionId, stepId, ExecutionStatus.SUCCEEDED ),
            ExecutionService.Event.RunCompleted( executionId ),
            ExecutionService.Event.RunFailed( executionId ),
            ExecutionService.Event.RunCancelled( executionId )
        )

        events.forEach { event ->
            val serialized = json.encodeToString( ExecutionService.Event.serializer(), event )
            val parsed = json.decodeFromString( ExecutionService.Event.serializer(), serialized )
            assertEquals( event, parsed )
            assertEquals( executionId.stringRepresentation, parsed.aggregateId )
        }
    }


    private class RecordingExecutionService : ExecutionService
    {
        var lastCall: String? = null

        private fun <T> record( name: String, result: T ): T = result.also { lastCall = name }

        override suspend fun executeWorkflow( studyId: UUID, workflowId: UUID ): ExecutorState =
            record( "executeWorkflow", state )
        override suspend fun executeWorkflowFromDefinition(
            studyId: UUID,
            definition: WorkflowDefinition
        ): ExecutorState = record( "executeWorkflowFromDefinition", state )
        override suspend fun cancelExecution( studyId: UUID, executionId: UUID ): ExecutorState? =
            record( "cancelExecution", state.copy( status = ExecutionStatus.CANCELLED ) )
        override suspend fun getExecutionState( studyId: UUID, executionId: UUID ): ExecutorState? =
            record( "getExecutionState", state )
        override suspend fun getExecutionResult( studyId: UUID, executionId: UUID ): ExecutionReport? =
            record( "getExecutionResult", report )
        override suspend fun findExecutions(
            studyId: UUID,
            workflowId: UUID?,
            from: Instant?,
            to: Instant?,
            limit: Int?
        ): List<ExecutorState> = record( "findExecutions", listOf( state ) )
        override suspend fun getParticipantResults( studyDeploymentId: UUID, since: Instant? ): List<ArtifactRecord> =
            record( "getParticipantResults", listOf( artifact ) )
    }
}
