package dk.cachet.carp.analytics.infrastructure

import dk.cachet.carp.analytics.domain.ExecutionRepository
import dk.cachet.carp.analytics.domain.ExecutionRepositoryTest


/**
 * Tests whether [InMemoryExecutionRepository] is implemented correctly.
 */
class InMemoryExecutionRepositoryTest : ExecutionRepositoryTest
{
    override fun createRepository(): ExecutionRepository = InMemoryExecutionRepository()
}
