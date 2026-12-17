package dk.cachet.carp.analytics.domain.workflow

import dk.cachet.carp.common.application.UUID
import kotlinx.serialization.Serializable

/**
 * A component version number, shown as `major` or `major.minor`.
 */
@Serializable
data class Version(
    val major: Int,
    val minor: Int? = null
)
{
    override fun toString(): String = minor?.let { "$major.$it" } ?: "$major"
}

/**
 * Identity and description shared by steps and workflows.
 */
interface ComponentMetadata
{
    val name: String
    val id: UUID
    val description: String?
    val version: Version
}

/**
 * Identity of a step.
 *
 * @property descriptorId The step's id in the authoring format, if it has one.
 */
@Serializable
data class StepMetadata(
    override val name: String,
    override val id: UUID,
    override val description: String? = null,
    override val version: Version = Version(1),
    val descriptorId: String? = null
) : ComponentMetadata

/**
 * Identity of a workflow.
 */
@Serializable
data class WorkflowMetadata(
    override val name: String,
    override val description: String? = null,
    override val id: UUID,
    override val version: Version = Version(1),
) : ComponentMetadata
