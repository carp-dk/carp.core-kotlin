package dk.cachet.carp.analytics.application

import dk.cachet.carp.analytics.application.data.ArtifactRecord
import dk.cachet.carp.analytics.application.data.ArtifactScope
import dk.cachet.carp.common.application.UUID
import dk.cachet.carp.common.application.services.ApiVersion
import dk.cachet.carp.common.application.services.ApplicationService
import dk.cachet.carp.common.application.services.IntegrationEvent
import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import kotlin.time.Instant


/**
 * Returns the artefacts produced by workflow runs.
 */
interface ResultService : ApplicationService<ResultService, ResultService.Event>
{
    companion object { val API_VERSION = ApiVersion( 1, 0 ) }

    @Serializable
    sealed class Event( override val aggregateId: String? ) : IntegrationEvent<ResultService>
    {
        constructor( aggregateId: UUID ) : this( aggregateId.stringRepresentation )

        @Required
        override val apiVersion: ApiVersion = API_VERSION

        /**
         * The run with [executionId] in [studyId] recorded its artefacts.
         * [studyDeploymentIds] lists the deployments that received participant-scoped artefacts.
         */
        @Serializable
        data class ResultsRecorded(
            val studyId: UUID,
            val executionId: UUID,
            val studyDeploymentIds: Set<UUID> = emptySet()
        ) : Event( executionId )
    }


    /**
     * Returns the artefacts produced by the run with [executionId] in [studyId].
     *
     * @return An empty list when no such run exists, or the run has not recorded artefacts yet.
     */
    suspend fun getExecutionResults( studyId: UUID, executionId: UUID ): List<ArtifactRecord>

    /**
     * Returns artefacts in [studyId], newest first.
     *
     * @param workflowId Only artefacts of runs of this workflow, when set.
     * @param scope Only artefacts with this scope, when set.
     * @param since Only artefacts with [ArtifactRecord.producedAt] after this time, when set.
     * @param limit The most artefacts to return, when set.
     */
    suspend fun findResults(
        studyId: UUID,
        workflowId: UUID? = null,
        scope: ArtifactScope? = null,
        since: Instant? = null,
        limit: Int? = null
    ): List<ArtifactRecord>

    /**
     * Returns the artefact with [artifactId], or null when no such artefact exists in [studyId].
     */
    suspend fun getResult( studyId: UUID, artifactId: UUID ): ArtifactRecord?

    /**
     * Returns the participant-scoped artefacts produced for the participant in [studyDeploymentId],
     * across all finished runs, newest first.
     *
     * @param since Only artefacts with [ArtifactRecord.producedAt] after this time, when set.
     * Pass the latest `producedAt` already seen to check for new results; an empty list means there are none.
     */
    suspend fun getParticipantResults( studyDeploymentId: UUID, since: Instant? = null ): List<ArtifactRecord>
}
