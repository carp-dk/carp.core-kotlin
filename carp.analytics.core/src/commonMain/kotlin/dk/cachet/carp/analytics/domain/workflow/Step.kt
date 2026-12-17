package dk.cachet.carp.analytics.domain.workflow

import dk.cachet.carp.analytics.domain.data.InputDataSpec
import dk.cachet.carp.analytics.domain.data.OutputDataSpec
import dk.cachet.carp.analytics.domain.data.ValidationResult
import dk.cachet.carp.analytics.domain.tasks.TaskDefinition
import dk.cachet.carp.common.application.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


/**
 * One step of a workflow: the task it runs, the data it reads and writes, and the environment it runs in.
 *
 * An input with a `stepRef` reads the output of another step in the same workflow.
 */
@Serializable
@SerialName( "Step" )
data class Step(
    override val metadata: StepMetadata,
    val inputs: List<InputDataSpec> = emptyList(),
    val outputs: List<OutputDataSpec> = emptyList(),
    val task: TaskDefinition,
    val environmentId: UUID
) : WorkflowComponent
{
    /**
     * Returns [ValidationResult.Success] when every input and output is valid,
     * or a failure listing the problems, each prefixed with the input or output it concerns.
     */
    fun validate(): ValidationResult
    {
        val errors =
            inputs.flatMap { input -> errorsOf( input.validate() ).map { "Input '${input.name}': $it" } } +
            outputs.flatMap { output -> errorsOf( output.validate() ).map { "Output '${output.name}': $it" } }

        return if ( errors.isEmpty() ) ValidationResult.Success else ValidationResult.Failure( errors )
    }

    private fun errorsOf( result: ValidationResult ): List<String> =
        ( result as? ValidationResult.Failure )?.errors.orEmpty()
}
