package dk.cachet.carp.analytics.domain.workflow

import dk.cachet.carp.analytics.infrastructure.serialization.CoreAnalyticsSerializer
import dk.cachet.carp.common.application.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable


/**
 * The content of one workflow version: its metadata, its components and the library step versions it pins.
 *
 * Components are steps or nested graphs (sub-workflows). They form a directed acyclic graph through the `stepRef`
 * of step inputs. A `stepRef` names the step it reads from by the step's id, name or descriptor id. A sub-workflow
 * reads from whatever its steps read from outside it, and is read from when another component reads one of its
 * steps. A reference that names no step in the graph adds no edge.
 *
 * The graph keeps its structure: how it is run (flattened, branch by branch, sub-workflow by sub-workflow) is up
 * to the planner.
 *
 * Like `StudyProtocolSnapshot` for protocols, this is plain, serializable content. Its [contentHash] identifies it,
 * so a version can show its content has not changed.
 *
 * @throws IllegalArgumentException when two components share an id anywhere in the graph, a step reads from
 * itself, or the components of this graph form a cycle.
 */
@Serializable
@SerialName( "WorkflowGraph" )
data class WorkflowGraph(
    override val metadata: WorkflowMetadata,
    val components: List<WorkflowComponent> = emptyList(),
    val stepsLock: StepsLock = StepsLock()
) : WorkflowComponent
{
    init
    {
        val ids = idsOf( this ).drop( 1 )
        require( ids.toSet().size == ids.size ) { "Component ids in a workflow graph must be unique." }

        val readsItself = components.filter { c -> externalRefsOf( c ).any { provides( c, it ) } }
        require( readsItself.isEmpty() ) {
            "A step may not read from itself: ${readsItself.joinToString { it.metadata.name }}."
        }

        val ordered = topologicalOrder()
        require( ordered.size == components.size ) {
            val inCycle = components.filter { it !in ordered }.joinToString { it.metadata.name }
            "The components of a workflow graph may not form a cycle; these do: $inCycle."
        }
    }


    /**
     * Returns the components of this graph that [component] reads from, without duplicates.
     */
    fun producersOf( component: WorkflowComponent ): List<WorkflowComponent> =
        externalRefsOf( component )
            .mapNotNull { ref -> components.firstOrNull { it != component && provides( it, ref ) } }
            .distinct()

    /**
     * Returns the components of this graph that read from [component].
     */
    fun consumersOf( component: WorkflowComponent ): List<WorkflowComponent> =
        components.filter { component in producersOf( it ) }

    /**
     * Returns the components of this graph so that every component comes after the components it reads from.
     * Components that do not depend on each other keep the order they are declared in.
     */
    fun topologicalOrder(): List<WorkflowComponent>
    {
        val placed = mutableListOf<WorkflowComponent>()
        val remaining = components.toMutableList()
        while ( remaining.isNotEmpty() )
        {
            val next = remaining.firstOrNull { c -> producersOf( c ).all { it in placed } } ?: break
            placed.add( next )
            remaining.remove( next )
        }
        return placed
    }

    /**
     * Returns every step in this graph and its sub-workflows, depth first, in declaration order.
     */
    fun allSteps(): List<Step> = components.flatMap {
        when ( it )
        {
            is Step -> listOf( it )
            is WorkflowGraph -> it.allSteps()
        }
    }

    /**
     * Returns the SHA-256 hash of this graph's canonical JSON, as lowercase hex.
     *
     * Equal content gives an equal hash, whatever the order of entries in maps; any change to the metadata,
     * components (at any depth) or steps lock gives a new one. The order of components and inputs is part of
     * the content.
     */
    fun contentHash(): String
    {
        val json = CoreAnalyticsSerializer.json.encodeToJsonElement( serializer(), this )
        return ContentHash.of( json )
    }
}


private fun idsOf( component: WorkflowComponent ): List<UUID> = when ( component )
{
    is Step -> listOf( component.metadata.id )
    is WorkflowGraph -> listOf( component.metadata.id ) + component.components.flatMap { idsOf( it ) }
}

/** Whether [component] is, or contains, the step [ref] names, or is the sub-workflow it names. */
private fun provides( component: WorkflowComponent, ref: String ): Boolean = when ( component )
{
    is Step -> ref == component.metadata.id.toString() ||
        ref == component.metadata.name ||
        ref == component.metadata.descriptorId
    is WorkflowGraph -> ref == component.metadata.id.toString() ||
        ref == component.metadata.name ||
        component.components.any { provides( it, ref ) }
}

/** The `stepRef`s [component] reads that it does not provide itself. */
private fun externalRefsOf( component: WorkflowComponent ): List<String> = when ( component )
{
    is Step -> component.inputs.mapNotNull { it.stepRef }
    is WorkflowGraph -> component.allSteps()
        .flatMap { step -> step.inputs.mapNotNull { it.stepRef } }
        .filterNot { ref -> provides( component, ref ) }
}
