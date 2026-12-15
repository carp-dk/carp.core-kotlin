package dk.cachet.carp.analytics.domain

import dk.cachet.carp.analytics.application.data.ArtifactRecord
import dk.cachet.carp.analytics.application.data.ArtifactReference
import dk.cachet.carp.analytics.application.data.ArtifactScope
import dk.cachet.carp.analytics.application.execution.ExecutionReport
import dk.cachet.carp.analytics.application.execution.ExecutionStatus
import dk.cachet.carp.analytics.application.execution.ExecutorState
import dk.cachet.carp.common.application.UUID
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant


/**
 * Tests for implementations of [ExecutionRepository].
 */
interface ExecutionRepositoryTest
{
    fun createRepository(): ExecutionRepository


    private fun state(
        studyId: UUID = UUID.randomUUID(),
        workflowId: UUID = UUID.randomUUID(),
        startedAt: Instant = Instant.fromEpochMilliseconds( 1_700_000_000_000 )
    ) = ExecutorState( UUID.randomUUID(), ExecutionStatus.RUNNING, startedAt, null, workflowId, studyId )

    private fun artifact(
        run: ExecutorState,
        producedAt: Instant = run.startedAt,
        deployment: UUID? = null
    ) = ArtifactRecord(
        id = UUID.randomUUID(),
        executionId = run.executionId,
        workflowId = run.workflowId,
        stepId = UUID.randomUUID(),
        outputId = UUID.randomUUID(),
        reference = ArtifactReference( "file:///out.csv", "text/csv", 1, "a".repeat( 64 ) ),
        producedAt = producedAt,
        scope = if ( deployment == null ) ArtifactScope.COHORT else ArtifactScope.PARTICIPANT,
        subjectId = deployment?.toString(),
        studyDeploymentId = deployment
    )

    private fun report( run: ExecutorState, artifacts: List<ArtifactRecord> ) = ExecutionReport(
        executionId = run.executionId,
        planId = UUID.randomUUID(),
        startedAt = run.startedAt,
        finishedAt = run.startedAt,
        status = ExecutionStatus.SUCCEEDED,
        stepResults = emptyList(),
        artifacts = artifacts
    )


    @Test
    fun add_and_getById_succeeds() = runTest {
        val repo = createRepository()
        val run = state()

        repo.add( run )

        assertEquals( run, repo.getById( run.executionId ) )
        assertNull( repo.getById( UUID.randomUUID() ) )
    }

    @Test
    fun cant_add_run_with_existing_id() = runTest {
        val repo = createRepository()
        val run = state()
        repo.add( run )

        assertFailsWith<IllegalArgumentException> { repo.add( run ) }
    }

    @Test
    fun update_replaces_state() = runTest {
        val repo = createRepository()
        val run = state()
        repo.add( run )

        val done = run.copy( status = ExecutionStatus.SUCCEEDED )
        repo.update( done )

        assertEquals( done, repo.getById( run.executionId ) )
    }

    @Test
    fun cant_update_unknown_run() = runTest {
        val repo = createRepository()

        assertFailsWith<IllegalArgumentException> { repo.update( state() ) }
    }

    @Test
    fun find_filters_and_orders_newest_first() = runTest {
        val repo = createRepository()
        val studyId = UUID.randomUUID()
        val workflowId = UUID.randomUUID()
        val t0 = Instant.fromEpochMilliseconds( 1_700_000_000_000 )
        val old = state( studyId, workflowId, t0 )
        val new = state( studyId, workflowId, t0 + 10.minutes )
        val otherWorkflow = state( studyId, startedAt = t0 + 5.minutes )
        val otherStudy = state( startedAt = t0 )
        listOf( old, new, otherWorkflow, otherStudy ).forEach { repo.add( it ) }

        assertEquals( listOf( new, otherWorkflow, old ), repo.find( studyId ) )
        assertEquals( listOf( new, old ), repo.find( studyId, workflowId ) )
        assertEquals( listOf( new ), repo.find( studyId, limit = 1 ) )
        assertEquals( listOf( otherWorkflow, old ), repo.find( studyId, from = t0, to = t0 + 10.minutes ) )
    }

    @Test
    fun putReport_and_getReport_succeeds() = runTest {
        val repo = createRepository()
        val run = state()
        repo.add( run )
        val report = report( run, listOf( artifact( run ) ) )

        repo.putReport( report )

        assertEquals( report, repo.getReport( run.executionId ) )
        assertNull( repo.getReport( UUID.randomUUID() ) )
    }

    @Test
    fun cant_putReport_for_unknown_run() = runTest {
        val repo = createRepository()
        val run = state()

        assertFailsWith<IllegalArgumentException> { repo.putReport( report( run, emptyList() ) ) }
    }

    @Test
    fun findArtifacts_filters_and_orders_newest_first() = runTest {
        val repo = createRepository()
        val studyId = UUID.randomUUID()
        val deployment = UUID.randomUUID()
        val run = state( studyId )
        val otherRun = state()
        repo.add( run )
        repo.add( otherRun )
        val cohort = artifact( run )
        val participant = artifact( run, run.startedAt + 1.minutes, deployment )
        val elsewhere = artifact( otherRun, deployment = deployment )
        repo.putReport( report( run, listOf( cohort, participant ) ) )
        repo.putReport( report( otherRun, listOf( elsewhere ) ) )

        assertEquals( listOf( participant, cohort ), repo.findArtifacts( studyId = studyId ) )
        assertEquals( listOf( participant, cohort ), repo.findArtifacts( executionId = run.executionId ) )
        assertEquals( listOf( participant, cohort ), repo.findArtifacts( workflowId = run.workflowId ) )
        assertEquals( listOf( cohort ), repo.findArtifacts( studyId = studyId, scope = ArtifactScope.COHORT ) )
        assertEquals( setOf( participant, elsewhere ), repo.findArtifacts( studyDeploymentId = deployment ).toSet() )
        assertEquals( listOf( participant ), repo.findArtifacts( studyId = studyId, since = run.startedAt ) )
        assertEquals( listOf( participant ), repo.findArtifacts( studyId = studyId, limit = 1 ) )
    }

    @Test
    fun getArtifact_succeeds() = runTest {
        val repo = createRepository()
        val run = state()
        repo.add( run )
        val artifact = artifact( run )
        repo.putReport( report( run, listOf( artifact ) ) )

        assertEquals( artifact, repo.getArtifact( artifact.id ) )
        assertNull( repo.getArtifact( UUID.randomUUID() ) )
    }
}
