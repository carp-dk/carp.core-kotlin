package dk.cachet.carp.analytics.domain

import dk.cachet.carp.analytics.domain.environment.SystemEnvironmentDefinition
import dk.cachet.carp.analytics.domain.tasks.CommandTaskDefinition
import dk.cachet.carp.analytics.domain.workflow.LockedStep
import dk.cachet.carp.analytics.domain.workflow.Step
import dk.cachet.carp.analytics.domain.workflow.StepMetadata
import dk.cachet.carp.analytics.domain.workflow.StepsLock
import dk.cachet.carp.analytics.domain.workflow.Version
import dk.cachet.carp.analytics.domain.workflow.Workflow
import dk.cachet.carp.analytics.domain.workflow.WorkflowDefinition
import dk.cachet.carp.analytics.domain.workflow.WorkflowMetadata
import dk.cachet.carp.common.application.UUID
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue


/**
 * Tests for implementations of [WorkflowRepository].
 */
interface WorkflowRepositoryTest
{
    fun createRepository(): WorkflowRepository


    private fun definition( id: UUID = UUID.randomUUID(), version: Version = Version( 1 ) ): WorkflowDefinition
    {
        val environmentId = UUID.randomUUID()
        val workflow = Workflow( WorkflowMetadata( name = "Sleep", id = id, version = version ) )
        workflow.addComponent(
            Step(
                StepMetadata( "a", UUID.randomUUID() ),
                task = CommandTaskDefinition( UUID.randomUUID(), "a", executable = "echo" ),
                environmentId = environmentId
            )
        )
        return WorkflowDefinition( workflow, mapOf( environmentId to SystemEnvironmentDefinition( environmentId, "system" ) ) )
    }


    @Test
    fun add_and_getById_succeeds() = runTest {
        val repo = createRepository()
        val studyId = UUID.randomUUID()
        val definition = definition()

        repo.add( studyId, definition )
        val found = repo.getById( studyId, definition.workflow.metadata.id )

        assertEquals( definition, found )
        assertEquals( definition.workflow.getComponents(), found?.workflow?.getComponents() )
        assertNotSame( definition, found )
    }

    @Test
    fun stored_workflow_does_not_change_when_caller_changes_it() = runTest {
        val repo = createRepository()
        val studyId = UUID.randomUUID()
        val definition = definition()
        repo.add( studyId, definition )

        definition.workflow.removeComponent( definition.workflow.getComponents().single() )

        val found = repo.getById( studyId, definition.workflow.metadata.id )
        assertEquals( 1, found?.workflow?.getComponents()?.size )
    }

    @Test
    fun cant_add_workflow_with_existing_id() = runTest {
        val repo = createRepository()
        val studyId = UUID.randomUUID()
        val definition = definition()
        repo.add( studyId, definition )

        assertFailsWith<IllegalArgumentException> { repo.add( studyId, definition ) }
    }

    @Test
    fun same_workflow_id_can_be_used_in_two_studies() = runTest {
        val repo = createRepository()
        val definition = definition()

        repo.add( UUID.randomUUID(), definition )
        repo.add( UUID.randomUUID(), definition )
    }

    @Test
    fun getById_returns_null_when_not_found() = runTest {
        val repo = createRepository()

        assertNull( repo.getById( UUID.randomUUID(), UUID.randomUUID() ) )
    }

    @Test
    fun addVersion_makes_it_the_latest() = runTest {
        val repo = createRepository()
        val studyId = UUID.randomUUID()
        val v1 = definition( version = Version( 1 ) )
        val v2 = definition( v1.workflow.metadata.id, Version( 2 ) )
        val lock = StepsLock( listOf( LockedStep( "core.a", "1.0", "hash" ) ) )

        repo.add( studyId, v1 )
        repo.addVersion( studyId, v2, lock )

        val workflowId = v1.workflow.metadata.id
        assertEquals( v2, repo.getById( studyId, workflowId ) )
        assertEquals( v1, repo.getById( studyId, workflowId, Version( 1 ) ) )
        assertEquals( lock, repo.getStepsLock( studyId, workflowId ) )
        assertEquals( StepsLock(), repo.getStepsLock( studyId, workflowId, Version( 1 ) ) )
        assertEquals( listOf( Version( 1 ), Version( 2 ) ), repo.getVersions( studyId, workflowId ).map { it.version } )
    }

    @Test
    fun getById_returns_null_for_unknown_version() = runTest {
        val repo = createRepository()
        val studyId = UUID.randomUUID()
        val definition = definition()
        repo.add( studyId, definition )

        assertNull( repo.getById( studyId, definition.workflow.metadata.id, Version( 9 ) ) )
        assertNull( repo.getStepsLock( studyId, definition.workflow.metadata.id, Version( 9 ) ) )
    }

    @Test
    fun cant_addVersion_to_unknown_workflow() = runTest {
        val repo = createRepository()

        assertFailsWith<IllegalArgumentException> { repo.addVersion( UUID.randomUUID(), definition() ) }
    }

    @Test
    fun cant_addVersion_with_stored_version() = runTest {
        val repo = createRepository()
        val studyId = UUID.randomUUID()
        val definition = definition()
        repo.add( studyId, definition )

        assertFailsWith<IllegalArgumentException> { repo.addVersion( studyId, definition ) }
    }

    @Test
    fun getForStudy_returns_latest_version_of_each_workflow_in_study() = runTest {
        val repo = createRepository()
        val studyId = UUID.randomUUID()
        val a = definition()
        val aV2 = definition( a.workflow.metadata.id, Version( 2 ) )
        val b = definition()
        repo.add( studyId, a )
        repo.addVersion( studyId, aV2 )
        repo.add( studyId, b )
        repo.add( UUID.randomUUID(), definition() )

        val found = repo.getForStudy( studyId )

        assertEquals( setOf( aV2.workflow.metadata, b.workflow.metadata ), found.toSet() )
    }

    @Test
    fun remove_deletes_all_versions() = runTest {
        val repo = createRepository()
        val studyId = UUID.randomUUID()
        val definition = definition()
        val workflowId = definition.workflow.metadata.id
        repo.add( studyId, definition )

        assertTrue( repo.remove( studyId, workflowId ) )
        assertNull( repo.getById( studyId, workflowId ) )
        assertTrue( repo.getVersions( studyId, workflowId ).isEmpty() )
        assertFalse( repo.remove( studyId, workflowId ) )
    }
}
