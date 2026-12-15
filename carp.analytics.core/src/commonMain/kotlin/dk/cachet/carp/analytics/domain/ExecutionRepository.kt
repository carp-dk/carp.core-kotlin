package dk.cachet.carp.analytics.domain

import dk.cachet.carp.analytics.application.data.ArtifactRecord
import dk.cachet.carp.analytics.application.data.ArtifactScope
import dk.cachet.carp.analytics.application.execution.ExecutionReport
import dk.cachet.carp.analytics.application.execution.ExecutorState
import dk.cachet.carp.common.application.UUID
import kotlin.time.Instant


/**
 * Stores workflow runs, the report of each run that ended, and the artefacts the runs produced.
 */
interface ExecutionRepository
{
    /**
     * Adds a new run.
     *
     * @throws IllegalArgumentException when a run with the same [ExecutorState.executionId] is already stored.
     */
    suspend fun add( state: ExecutorState )

    /**
     * Replaces the stored state of a run with [state].
     *
     * @throws IllegalArgumentException when no run with this [ExecutorState.executionId] is stored.
     */
    suspend fun update( state: ExecutorState )

    /**
     * Returns the run with [executionId], or null when it is not stored.
     */
    suspend fun getById( executionId: UUID ): ExecutorState?

    /**
     * Returns runs in [studyId], newest start first.
     *
     * @param workflowId Only runs of this workflow, when set.
     * @param from Only runs started at or after this time, when set.
     * @param to Only runs started before this time, when set.
     * @param limit The most runs to return, when set.
     */
    suspend fun find(
        studyId: UUID,
        workflowId: UUID? = null,
        from: Instant? = null,
        to: Instant? = null,
        limit: Int? = null
    ): List<ExecutorState>

    /**
     * Stores [report] for its run, replacing any earlier report. Its [ExecutionReport.artifacts] become findable.
     *
     * @throws IllegalArgumentException when the run of the report is not stored.
     */
    suspend fun putReport( report: ExecutionReport )

    /**
     * Returns the report of the run with [executionId], or null when the run has no report.
     */
    suspend fun getReport( executionId: UUID ): ExecutionReport?

    /**
     * Returns stored artefacts that match all set filters, newest first.
     *
     * @param studyId Only artefacts of runs in this study, when set.
     * @param executionId Only artefacts of this run, when set.
     * @param workflowId Only artefacts of runs of this workflow, when set.
     * @param scope Only artefacts with this scope, when set.
     * @param studyDeploymentId Only artefacts about the participant in this study deployment, when set.
     * @param since Only artefacts with [ArtifactRecord.producedAt] after this time, when set.
     * @param limit The most artefacts to return, when set.
     */
    @Suppress( "LongParameterList" )
    suspend fun findArtifacts(
        studyId: UUID? = null,
        executionId: UUID? = null,
        workflowId: UUID? = null,
        scope: ArtifactScope? = null,
        studyDeploymentId: UUID? = null,
        since: Instant? = null,
        limit: Int? = null
    ): List<ArtifactRecord>

    /**
     * Returns the artefact with [artifactId], or null when it is not stored.
     */
    suspend fun getArtifact( artifactId: UUID ): ArtifactRecord?
}
