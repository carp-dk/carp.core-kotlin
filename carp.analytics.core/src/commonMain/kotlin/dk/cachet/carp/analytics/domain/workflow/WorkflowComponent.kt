package dk.cachet.carp.analytics.domain.workflow

import kotlinx.serialization.Serializable


/**
 * A part of a workflow graph: a [Step], or a nested [WorkflowGraph] used as a sub-workflow.
 */
@Serializable
sealed interface WorkflowComponent
{
    val metadata: ComponentMetadata
}
