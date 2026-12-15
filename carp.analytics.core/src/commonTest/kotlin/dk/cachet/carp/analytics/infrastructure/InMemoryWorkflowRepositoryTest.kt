package dk.cachet.carp.analytics.infrastructure

import dk.cachet.carp.analytics.domain.WorkflowRepository
import dk.cachet.carp.analytics.domain.WorkflowRepositoryTest


/**
 * Tests whether [InMemoryWorkflowRepository] is implemented correctly.
 */
class InMemoryWorkflowRepositoryTest : WorkflowRepositoryTest
{
    override fun createRepository(): WorkflowRepository = InMemoryWorkflowRepository()
}
