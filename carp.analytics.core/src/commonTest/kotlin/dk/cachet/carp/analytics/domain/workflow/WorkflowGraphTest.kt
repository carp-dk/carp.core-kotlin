package dk.cachet.carp.analytics.domain.workflow

import dk.cachet.carp.analytics.domain.data.FileFormat
import dk.cachet.carp.analytics.domain.data.FileLocation
import dk.cachet.carp.analytics.domain.data.InputDataSpec
import dk.cachet.carp.analytics.domain.data.OutputDataSpec
import dk.cachet.carp.analytics.domain.tasks.CommandTaskDefinition
import dk.cachet.carp.analytics.infrastructure.serialization.CoreAnalyticsSerializer
import dk.cachet.carp.common.application.UUID
import kotlin.test.*


class WorkflowGraphTest
{
    private val environmentId = UUID( "00000000-0000-0000-0000-000000000001" )
    private val metadata = WorkflowMetadata( name = "Sleep", id = UUID( "00000000-0000-0000-0000-000000000002" ) )

    private fun step( name: String, number: Int, vararg readsFrom: String, location: FileLocation = FileLocation() ) = Step(
        metadata = StepMetadata(
            name = name,
            id = uuid( 1, number ),
            descriptorId = "$name-id"
        ),
        inputs = readsFrom.mapIndexed { i, ref ->
            InputDataSpec(
                id = uuid( 2, number * 10 + i ),
                name = "in$i",
                location = location,
                stepRef = ref
            )
        },
        outputs = listOf(
            OutputDataSpec(
                id = uuid( 3, number ),
                name = "out",
                location = FileLocation( "out.csv", FileFormat.CSV )
            )
        ),
        task = CommandTaskDefinition(
            id = uuid( 4, number ),
            name = "$name-task",
            executable = "python"
        ),
        environmentId = environmentId
    )

    private fun uuid( kind: Int, number: Int ) =
        UUID( "00000000-0000-0000-0000-00000000${kind}${number.toString().padStart( 3, '0' )}" )

    private val load = step( "load", 1 )
    private val clean = step( "clean", 2, "load" )
    private val features = step( "features", 3, "clean" )
    private val report = step( "report", 4, "clean", "features" )


    @Test
    fun producersOf_resolves_stepRef_by_id_name_and_descriptor_id()
    {
        val byId = step( "a", 5, load.metadata.id.toString() )
        val byDescriptor = step( "b", 6, "load-id" )
        val graph = WorkflowGraph( metadata, listOf( load, clean, byId, byDescriptor ) )

        assertEquals( listOf( load ), graph.producersOf( clean ) )
        assertEquals( listOf( load ), graph.producersOf( byId ) )
        assertEquals( listOf( load ), graph.producersOf( byDescriptor ) )
    }

    @Test
    fun producersOf_skips_references_to_unknown_steps()
    {
        val dangling = step( "a", 5, "missing" )
        val graph = WorkflowGraph( metadata, listOf( dangling ) )

        assertEquals( emptyList(), graph.producersOf( dangling ) )
    }

    @Test
    fun topologicalOrder_puts_producers_first_and_keeps_declared_order_otherwise()
    {
        val graph = WorkflowGraph( metadata, listOf( report, features, clean, load ) )

        assertEquals( listOf( load, clean, features, report ), graph.topologicalOrder() )
    }

    @Test
    fun branches_and_joins_are_allowed()
    {
        val left = step( "left", 5, "load" )
        val right = step( "right", 6, "load" )
        val join = step( "join", 7, "left", "right" )

        val graph = WorkflowGraph( metadata, listOf( load, left, right, join ) )

        assertEquals( listOf( load, left, right, join ), graph.topologicalOrder() )
    }

    @Test
    fun constructor_fails_on_a_cycle()
    {
        val a = step( "a", 5, "b" )
        val b = step( "b", 6, "a" )

        assertFailsWith<IllegalArgumentException> { WorkflowGraph( metadata, listOf( load, a, b ) ) }
    }

    @Test
    fun constructor_fails_on_a_step_reading_from_itself()
    {
        assertFailsWith<IllegalArgumentException> { WorkflowGraph( metadata, listOf( step( "a", 5, "a" ) ) ) }
    }

    @Test
    fun constructor_fails_on_duplicate_component_ids()
    {
        assertFailsWith<IllegalArgumentException> { WorkflowGraph( metadata, listOf( load, load ) ) }
    }

    @Test
    fun same_content_gives_same_hash()
    {
        val first = WorkflowGraph( metadata, listOf( load, clean ) )
        val second = WorkflowGraph( metadata.copy(), listOf( load.copy(), clean.copy() ) )

        assertEquals( first.contentHash(), second.contentHash() )
    }

    @Test
    fun hash_does_not_depend_on_map_entry_order()
    {
        val ab = step( "a", 5, location = FileLocation( metadata = linkedMapOf( "x" to "1", "y" to "2" ) ) )
        val ba = step( "a", 5, location = FileLocation( metadata = linkedMapOf( "y" to "2", "x" to "1" ) ) )

        assertEquals(
            WorkflowGraph( metadata, listOf( ab ) ).contentHash(),
            WorkflowGraph( metadata, listOf( ba ) ).contentHash()
        )
    }

    @Test
    fun any_change_gives_a_new_hash()
    {
        val base = WorkflowGraph( metadata, listOf( load, clean ) )
        val changed = listOf(
            base.copy( metadata = metadata.copy( description = "changed" ) ),
            base.copy( metadata = metadata.copy( version = Version( 2 ) ) ),
            base.copy( components = listOf( load, clean.copy( environmentId = UUID.randomUUID() ) ) ),
            base.copy( components = listOf( load ) ),
            base.copy( stepsLock = StepsLock( listOf( LockedStep( "lib/clean", "1.0", "abc" ) ) ) )
        )

        changed.forEach { assertNotEquals( base.contentHash(), it.contentHash() ) }
    }

    @Test
    fun hash_is_lowercase_sha256_hex()
    {
        val hash = WorkflowGraph( metadata ).contentHash()

        assertTrue( Regex( "[0-9a-f]{64}" ).matches( hash ) )
    }

    private fun sub( name: String, number: Int, vararg components: WorkflowComponent ) = WorkflowGraph(
        WorkflowMetadata( name = name, id = uuid( 5, number ) ),
        components.toList()
    )

    @Test
    fun a_sub_workflow_reads_from_what_its_steps_read_outside_it()
    {
        val inner = sub( "inner", 1, step( "a", 5, "load" ), step( "b", 6, "a" ) )
        val graph = WorkflowGraph( metadata, listOf( load, inner ) )

        assertEquals( listOf( load ), graph.producersOf( inner ) )
        assertEquals( emptyList(), inner.producersOf( inner.components[ 0 ] ) )
        assertEquals( listOf( inner.components[ 0 ] ), inner.producersOf( inner.components[ 1 ] ) )
    }

    @Test
    fun reading_a_step_inside_a_sub_workflow_depends_on_the_sub_workflow()
    {
        val inner = sub( "inner", 1, step( "a", 5 ) )
        val after = step( "after", 6, "a" )
        val graph = WorkflowGraph( metadata, listOf( after, inner ) )

        assertEquals( listOf( inner ), graph.producersOf( after ) )
        assertEquals( listOf( inner, after ), graph.topologicalOrder() )
    }

    @Test
    fun consumersOf_lists_the_branches_that_read_a_component()
    {
        val left = step( "left", 5, "load" )
        val right = step( "right", 6, "load" )
        val graph = WorkflowGraph( metadata, listOf( load, left, right ) )

        assertEquals( listOf( left, right ), graph.consumersOf( load ) )
    }

    @Test
    fun allSteps_includes_steps_of_sub_workflows_in_declaration_order()
    {
        val a = step( "a", 5, "load" )
        val graph = WorkflowGraph( metadata, listOf( load, sub( "inner", 1, a ), clean ) )

        assertEquals( listOf( load, a, clean ), graph.allSteps() )
    }

    @Test
    fun constructor_fails_on_an_id_repeated_inside_a_sub_workflow()
    {
        assertFailsWith<IllegalArgumentException> { WorkflowGraph( metadata, listOf( load, sub( "inner", 1, load ) ) ) }
    }

    @Test
    fun a_change_inside_a_sub_workflow_gives_a_new_hash()
    {
        val before = WorkflowGraph( metadata, listOf( load, sub( "inner", 1, step( "a", 5, "load" ) ) ) )
        val after = WorkflowGraph( metadata, listOf( load, sub( "inner", 1, step( "a", 5, "clean" ) ) ) )

        assertNotEquals( before.contentHash(), after.contentHash() )
    }

    @Test
    fun serialization_round_trip_keeps_content_and_hash()
    {
        val graph = WorkflowGraph(
            metadata,
            listOf( load, clean, sub( "inner", 1, step( "a", 5, "clean" ) ), features, report ),
            StepsLock( listOf( LockedStep( "lib/clean", "1.0", "abc" ) ) )
        )
        val json = CoreAnalyticsSerializer.json

        val parsed = json.decodeFromString( WorkflowGraph.serializer(), json.encodeToString( WorkflowGraph.serializer(), graph ) )

        assertEquals( graph, parsed )
        assertEquals( graph.contentHash(), parsed.contentHash() )
    }
}
