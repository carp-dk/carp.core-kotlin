package dk.cachet.carp.analytics.infrastructure

import dk.cachet.carp.analytics.application.data.ArtifactRecord
import dk.cachet.carp.analytics.application.data.ArtifactScope
import dk.cachet.carp.analytics.application.execution.ExecutionReport
import dk.cachet.carp.analytics.application.execution.ExecutorState
import dk.cachet.carp.analytics.domain.ExecutionRepository
import dk.cachet.carp.common.application.UUID
import kotlin.time.Instant


/**
 * An [ExecutionRepository] which holds runs in memory as long as the instance is held in memory.
 */
class InMemoryExecutionRepository : ExecutionRepository
{
    private val runs: MutableMap<UUID, ExecutorState> = mutableMapOf()
    private val reports: MutableMap<UUID, ExecutionReport> = mutableMapOf()


    override suspend fun add( state: ExecutorState )
    {
        require( state.executionId !in runs ) { "A run with this id is already stored." }

        runs[ state.executionId ] = state
    }

    override suspend fun update( state: ExecutorState )
    {
        require( state.executionId in runs ) { "No run with this id is stored." }

        runs[ state.executionId ] = state
    }

    override suspend fun getById( executionId: UUID ): ExecutorState? = runs[ executionId ]

    override suspend fun find(
        studyId: UUID,
        workflowId: UUID?,
        from: Instant?,
        to: Instant?,
        limit: Int?
    ): List<ExecutorState> =
        runs.values
            .filter { it.studyId == studyId }
            .filter { workflowId == null || it.workflowId == workflowId }
            .filter { from == null || it.startedAt >= from }
            .filter { to == null || it.startedAt < to }
            .sortedByDescending { it.startedAt }
            .take( limit ?: Int.MAX_VALUE )

    override suspend fun putReport( report: ExecutionReport )
    {
        require( report.executionId in runs ) { "No run with this id is stored." }

        reports[ report.executionId ] = report
    }

    override suspend fun getReport( executionId: UUID ): ExecutionReport? = reports[ executionId ]

    override suspend fun findArtifacts(
        studyId: UUID?,
        executionId: UUID?,
        workflowId: UUID?,
        scope: ArtifactScope?,
        studyDeploymentId: UUID?,
        since: Instant?,
        limit: Int?
    ): List<ArtifactRecord> =
        reports.values
            .filter { studyId == null || runs[ it.executionId ]?.studyId == studyId }
            .flatMap { it.artifacts }
            .filter { executionId == null || it.executionId == executionId }
            .filter { workflowId == null || it.workflowId == workflowId }
            .filter { scope == null || it.scope == scope }
            .filter { studyDeploymentId == null || it.studyDeploymentId == studyDeploymentId }
            .filter { since == null || it.producedAt > since }
            .sortedByDescending { it.producedAt }
            .take( limit ?: Int.MAX_VALUE )

    override suspend fun getArtifact( artifactId: UUID ): ArtifactRecord? =
        reports.values.firstNotNullOfOrNull { report -> report.artifacts.firstOrNull { it.id == artifactId } }
}
