package dk.cachet.carp.analytics.application.execution

import dk.cachet.carp.analytics.domain.workflow.StepMetadata
import dk.cachet.carp.common.application.UUID
import dk.cachet.carp.common.infrastructure.test.createTestJSON
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant


/**
 * Serialization tests for [ExecutorState], [ExecutionIssue] and [EnvironmentExecutionLogs].
 */
class ExecutionResultTypesTest
{
    private val json = createTestJSON()
    private val now = Instant.fromEpochMilliseconds( 1_700_000_000_000 )

    @Test
    fun can_serialize_and_deserialize_ExecutorState()
    {
        val state = ExecutorState(
            executionId = UUID.randomUUID(),
            status = ExecutionStatus.SUCCEEDED,
            startedAt = now,
            completedAt = now,
            workflowId = UUID.randomUUID(),
            studyId = UUID.randomUUID()
        )

        val serialized = json.encodeToString( ExecutorState.serializer(), state )

        assertEquals( state, json.decodeFromString( ExecutorState.serializer(), serialized ) )
    }

    @Test
    fun can_serialize_and_deserialize_ExecutionIssue()
    {
        val issues = listOf(
            ExecutionIssue( StepMetadata( "a", UUID.randomUUID() ), ExecutionIssueKind.OUTPUT_MISSING, "missing" ),
            ExecutionIssue( kind = ExecutionIssueKind.WORKSPACE_ERROR, message = "no space" )
        )

        issues.forEach {
            val serialized = json.encodeToString( ExecutionIssue.serializer(), it )
            assertEquals( it, json.decodeFromString( ExecutionIssue.serializer(), serialized ) )
        }
    }

    @Test
    fun can_serialize_and_deserialize_EnvironmentExecutionLogs()
    {
        val logs = EnvironmentExecutionLogs(
            setupLogs = listOf( EnvironmentLog( now, "conda", EnvironmentPhase.SETUP, "created" ) ),
            executionLogs = listOf(
                EnvironmentLog( now, "conda", EnvironmentPhase.EXECUTION, "slow", LogLevel.WARN )
            ),
            teardownLogs = listOf(
                EnvironmentLog( now, "conda", EnvironmentPhase.TEARDOWN, "failed", LogLevel.ERROR )
            )
        )

        val serialized = json.encodeToString( EnvironmentExecutionLogs.serializer(), logs )

        assertEquals( logs, json.decodeFromString( EnvironmentExecutionLogs.serializer(), serialized ) )
    }

    @Test
    fun environment_logs_default_to_empty()
    {
        val logs = EnvironmentExecutionLogs()

        assertEquals( 0, logs.setupLogs.size + logs.executionLogs.size + logs.teardownLogs.size )
    }
}
