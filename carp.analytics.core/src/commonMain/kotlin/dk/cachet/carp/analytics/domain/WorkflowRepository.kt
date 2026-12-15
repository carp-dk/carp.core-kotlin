package dk.cachet.carp.analytics.domain

import dk.cachet.carp.analytics.domain.workflow.StepsLock
import dk.cachet.carp.analytics.domain.workflow.Version
import dk.cachet.carp.analytics.domain.workflow.WorkflowDefinition
import dk.cachet.carp.analytics.domain.workflow.WorkflowMetadata
import dk.cachet.carp.common.application.UUID


/**
 * Stores the versions of the workflows of each study, with the step library versions each version pins.
 *
 * A workflow is identified by its study and its [WorkflowMetadata.id]. Its versions are kept in the order
 * they were added; the last one added is the latest.
 */
interface WorkflowRepository
{
    /**
     * Adds [definition] to [studyId] as the first version of a new workflow, pinned to [stepsLock].
     *
     * @throws IllegalArgumentException when a workflow with the same id already exists in [studyId].
     */
    suspend fun add( studyId: UUID, definition: WorkflowDefinition, stepsLock: StepsLock = StepsLock() )

    /**
     * Adds [definition] as the latest version of the existing workflow with the same id, pinned to [stepsLock].
     *
     * @throws IllegalArgumentException when no workflow with this id exists in [studyId],
     * or its [WorkflowMetadata.version] is already stored.
     */
    suspend fun addVersion( studyId: UUID, definition: WorkflowDefinition, stepsLock: StepsLock = StepsLock() )

    /**
     * Returns the workflow with [workflowId] in [studyId] at [version], or its latest version when null.
     *
     * @return null when the workflow or the version does not exist.
     */
    suspend fun getById( studyId: UUID, workflowId: UUID, version: Version? = null ): WorkflowDefinition?

    /**
     * Returns the steps lock of the workflow with [workflowId] in [studyId] at [version],
     * or of its latest version when null.
     *
     * @return null when the workflow or the version does not exist.
     */
    suspend fun getStepsLock( studyId: UUID, workflowId: UUID, version: Version? = null ): StepsLock?

    /**
     * Returns the metadata of every version of the workflow with [workflowId] in [studyId], oldest first.
     * Returns an empty list when no such workflow exists.
     */
    suspend fun getVersions( studyId: UUID, workflowId: UUID ): List<WorkflowMetadata>

    /**
     * Returns the metadata of the latest version of every workflow in [studyId].
     */
    suspend fun getForStudy( studyId: UUID ): List<WorkflowMetadata>

    /**
     * Removes the workflow with [workflowId] and all its versions from [studyId].
     *
     * @return true when the workflow was removed; false when it was not stored.
     */
    suspend fun remove( studyId: UUID, workflowId: UUID ): Boolean
}
