package dk.cachet.carp.analytics.infrastructure

import dk.cachet.carp.analytics.domain.WorkflowRepository
import dk.cachet.carp.analytics.domain.workflow.StepsLock
import dk.cachet.carp.analytics.domain.workflow.Version
import dk.cachet.carp.analytics.domain.workflow.WorkflowDefinition
import dk.cachet.carp.analytics.domain.workflow.WorkflowMetadata
import dk.cachet.carp.analytics.infrastructure.serialization.CoreAnalyticsSerializer
import dk.cachet.carp.common.application.UUID


/**
 * A [WorkflowRepository] which holds workflows in memory as long as the instance is held in memory.
 */
class InMemoryWorkflowRepository : WorkflowRepository
{
    // Definitions are stored serialized: a `Workflow` is mutable, so callers must never share an instance with the store.
    private class StoredVersion( val metadata: WorkflowMetadata, val definition: String, val stepsLock: StepsLock )

    private val workflows: MutableMap<Pair<UUID, UUID>, MutableList<StoredVersion>> = mutableMapOf()

    private val json = CoreAnalyticsSerializer.json


    override suspend fun add( studyId: UUID, definition: WorkflowDefinition, stepsLock: StepsLock )
    {
        val key = studyId to definition.workflow.metadata.id
        require( key !in workflows ) { "A workflow with this id already exists in the study." }

        workflows[ key ] = mutableListOf( store( definition, stepsLock ) )
    }

    override suspend fun addVersion( studyId: UUID, definition: WorkflowDefinition, stepsLock: StepsLock )
    {
        val versions = requireNotNull( workflows[ studyId to definition.workflow.metadata.id ] )
            { "No workflow with this id exists in the study." }
        val version = definition.workflow.metadata.version
        require( versions.none { it.metadata.version == version } ) { "Version $version is already stored." }

        versions.add( store( definition, stepsLock ) )
    }

    override suspend fun getById( studyId: UUID, workflowId: UUID, version: Version? ): WorkflowDefinition? =
        find( studyId, workflowId, version )
            ?.let { json.decodeFromString( WorkflowDefinition.serializer(), it.definition ) }

    override suspend fun getStepsLock( studyId: UUID, workflowId: UUID, version: Version? ): StepsLock? =
        find( studyId, workflowId, version )?.stepsLock

    override suspend fun getVersions( studyId: UUID, workflowId: UUID ): List<WorkflowMetadata> =
        workflows[ studyId to workflowId ].orEmpty().map { it.metadata }

    override suspend fun getForStudy( studyId: UUID ): List<WorkflowMetadata> =
        workflows
            .filterKeys { it.first == studyId }
            .values.map { it.last().metadata }

    override suspend fun remove( studyId: UUID, workflowId: UUID ): Boolean =
        workflows.remove( studyId to workflowId ) != null


    private fun store( definition: WorkflowDefinition, stepsLock: StepsLock ) = StoredVersion(
        definition.workflow.metadata,
        json.encodeToString( WorkflowDefinition.serializer(), definition ),
        stepsLock
    )

    private fun find( studyId: UUID, workflowId: UUID, version: Version? ): StoredVersion?
    {
        val versions = workflows[ studyId to workflowId ] ?: return null
        return if ( version == null ) versions.last() else versions.firstOrNull { it.metadata.version == version }
    }
}
