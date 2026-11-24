package dk.cachet.carp.analytics.infrastructure

import dk.cachet.carp.analytics.application.SubmitResult
import dk.cachet.carp.analytics.application.data.ArtifactRecord
import dk.cachet.carp.analytics.application.data.ArtifactReference
import dk.cachet.carp.analytics.application.data.ArtifactScope
import dk.cachet.carp.analytics.application.execution.ExecutionReport
import dk.cachet.carp.analytics.application.execution.ExecutionStatus
import dk.cachet.carp.analytics.application.execution.ExecutorState
import dk.cachet.carp.analytics.domain.environment.CondaEnvironmentDefinition
import dk.cachet.carp.analytics.domain.validation.ValidationErrorCode
import dk.cachet.carp.analytics.domain.validation.ValidationIssue
import dk.cachet.carp.analytics.domain.validation.ValidationResult
import dk.cachet.carp.analytics.domain.validation.ValidationSeverity
import dk.cachet.carp.analytics.domain.workflow.LockedStep
import dk.cachet.carp.analytics.domain.workflow.StepsLock
import dk.cachet.carp.analytics.domain.workflow.Version
import dk.cachet.carp.analytics.domain.workflow.Workflow
import dk.cachet.carp.analytics.domain.workflow.WorkflowDefinition
import dk.cachet.carp.analytics.domain.workflow.WorkflowMetadata
import dk.cachet.carp.common.application.UUID
import kotlin.time.Instant


/**
 * Shared example objects for the analytics service tests.
 */
object AnalyticsTestObjects
{
    val studyId = UUID.randomUUID()
    val deploymentId = UUID.randomUUID()
    val workflowId = UUID.randomUUID()
    val executionId = UUID.randomUUID()
    val startedAt = Instant.fromEpochMilliseconds( 1_700_000_000_000 )

    val metadata = WorkflowMetadata( name = "Sleep", id = workflowId, version = Version( 1, 0 ) )

    private val environmentId = UUID.randomUUID()
    val definition = WorkflowDefinition(
        Workflow( metadata ),
        mapOf( environmentId to CondaEnvironmentDefinition( environmentId, "python", listOf( "numpy" ) ) )
    )

    val validation = ValidationResult(
        listOf(
            ValidationIssue(
                severity = ValidationSeverity.WARNING,
                code = ValidationErrorCode.WORKFLOW_ENVIRONMENT_NOT_PINNED,
                message = "Not pinned."
            )
        )
    )

    val submitResult = SubmitResult( metadata, validation )

    val stepsLock = StepsLock( listOf( LockedStep( "sensing.sleep", "1.0", "abc" ) ) )

    val state = ExecutorState(
        executionId = executionId,
        status = ExecutionStatus.RUNNING,
        startedAt = startedAt,
        workflowId = workflowId,
        studyId = studyId
    )

    val artifact = ArtifactRecord(
        id = UUID.randomUUID(),
        executionId = executionId,
        workflowId = workflowId,
        stepId = UUID.randomUUID(),
        outputId = UUID.randomUUID(),
        reference = ArtifactReference( "file:///out.csv", "text/csv", 2048, "a".repeat( 64 ) ),
        producedAt = startedAt,
        scope = ArtifactScope.PARTICIPANT,
        subjectId = deploymentId.toString(),
        studyDeploymentId = deploymentId
    )

    val report = ExecutionReport(
        executionId = executionId,
        planId = UUID.randomUUID(),
        startedAt = startedAt,
        finishedAt = startedAt,
        status = ExecutionStatus.SUCCEEDED,
        stepResults = emptyList(),
        artifacts = listOf( artifact )
    )
}
