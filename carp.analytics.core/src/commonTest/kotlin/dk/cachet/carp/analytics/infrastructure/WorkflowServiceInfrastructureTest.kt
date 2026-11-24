package dk.cachet.carp.analytics.infrastructure

import dk.cachet.carp.analytics.application.SubmitResult
import dk.cachet.carp.analytics.application.WorkflowService
import dk.cachet.carp.analytics.domain.validation.ValidationResult
import dk.cachet.carp.analytics.domain.workflow.StepsLock
import dk.cachet.carp.analytics.domain.workflow.Version
import dk.cachet.carp.analytics.domain.workflow.WorkflowDefinition
import dk.cachet.carp.analytics.domain.workflow.WorkflowMetadata
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.definition
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.metadata
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.stepsLock
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.studyId
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.submitResult
import dk.cachet.carp.analytics.infrastructure.AnalyticsTestObjects.validation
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


/**
 * Tests for [WorkflowServiceRequest] and [WorkflowServiceInvoker].
 */
class WorkflowServiceInfrastructureTest
{
    private val json = createDefaultJSON( CoreAnalyticsSerializer.module )

    private val requests: Map<WorkflowServiceRequest<*>, String> = mapOf(
        WorkflowServiceRequest.ValidateWorkflow( studyId, "name: x" ) to "validateWorkflow",
        WorkflowServiceRequest.SubmitWorkflow( studyId, "name: x" ) to "submitWorkflow",
        WorkflowServiceRequest.CreateWorkflow( studyId, definition ) to "createWorkflow",
        WorkflowServiceRequest.UpdateWorkflow( studyId, definition ) to "updateWorkflow",
        WorkflowServiceRequest.GetWorkflow( studyId, workflowId, Version( 1 ) ) to "getWorkflow",
        WorkflowServiceRequest.ListWorkflows( studyId ) to "listWorkflows",
        WorkflowServiceRequest.ListWorkflowVersions( studyId, workflowId ) to "listWorkflowVersions",
        WorkflowServiceRequest.GetStepsLock( studyId, workflowId ) to "getStepsLock",
        WorkflowServiceRequest.DeleteWorkflow( studyId, workflowId ) to "deleteWorkflow"
    )

    @OptIn( ExperimentalSerializationApi::class )
    @Test
    fun all_request_objects_tested()
    {
        val tested = requests.keys.mapNotNull { it::class.simpleName }.toSet()
        val all = WorkflowServiceRequest.Serializer.descriptor
            .getElementDescriptor( 1 ).elementDescriptors
            .map { it.serialName.split( '.' ).last() }
            .toSet()

        assertEquals( all, tested )
    }

    @Test
    fun can_serialize_and_deserialize_requests()
    {
        requests.keys.forEach { request ->
            val serialized = json.encodeToString( WorkflowServiceRequest.Serializer, request )
            assertEquals( request, json.decodeFromString( WorkflowServiceRequest.Serializer, serialized ) )
        }
    }

    @Test
    fun serialized_request_contains_api_version()
    {
        requests.keys.forEach { request ->
            val serialized = json.encodeToJsonElement( WorkflowServiceRequest.Serializer, request ) as JsonObject
            assertTrue( ApplicationServiceRequest<*, *>::apiVersion.name in serialized )
        }
    }

    @Test
    fun invoker_calls_matching_service_method_and_response_serializes() = runTest {
        requests.forEach { (request, method) ->
            val service = RecordingWorkflowService()

            val response = WorkflowServiceInvoker.invokeOnService( request, service )

            assertEquals( method, service.lastCall )
            @Suppress( "UNCHECKED_CAST" )
            val serializer = request.getResponseSerializer() as KSerializer<Any?>
            assertEquals( response, json.decodeFromString( serializer, json.encodeToString( serializer, response ) ) )
        }
    }


    private class RecordingWorkflowService : WorkflowService
    {
        var lastCall: String? = null

        private fun <T> record( name: String, result: T ): T = result.also { lastCall = name }

        override suspend fun validateWorkflow( studyId: UUID, workflowYaml: String ): ValidationResult =
            record( "validateWorkflow", validation )
        override suspend fun submitWorkflow( studyId: UUID, workflowYaml: String ): SubmitResult =
            record( "submitWorkflow", submitResult )
        override suspend fun createWorkflow( studyId: UUID, definition: WorkflowDefinition ): Boolean =
            record( "createWorkflow", true )
        override suspend fun updateWorkflow( studyId: UUID, definition: WorkflowDefinition ): Boolean =
            record( "updateWorkflow", true )
        override suspend fun getWorkflow( studyId: UUID, workflowId: UUID, version: Version? ): WorkflowDefinition? =
            record( "getWorkflow", definition )
        override suspend fun listWorkflows( studyId: UUID ): List<WorkflowMetadata> =
            record( "listWorkflows", listOf( metadata ) )
        override suspend fun listWorkflowVersions( studyId: UUID, workflowId: UUID ): List<WorkflowMetadata> =
            record( "listWorkflowVersions", listOf( metadata ) )
        override suspend fun getStepsLock( studyId: UUID, workflowId: UUID, version: Version? ): StepsLock? =
            record( "getStepsLock", stepsLock )
        override suspend fun deleteWorkflow( studyId: UUID, workflowId: UUID ): Boolean =
            record( "deleteWorkflow", true )
    }
}
