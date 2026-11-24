package dk.cachet.carp.analytics.infrastructure

import dk.cachet.carp.analytics.application.ResultService
import dk.cachet.carp.analytics.application.data.ArtifactRecord
import dk.cachet.carp.analytics.application.data.ArtifactScope
import dk.cachet.carp.common.application.UUID
import dk.cachet.carp.common.application.services.ApiVersion
import dk.cachet.carp.common.infrastructure.serialization.ignoreTypeParameters
import dk.cachet.carp.common.infrastructure.services.ApplicationServiceRequest
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Required
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.serializer
import kotlin.js.JsExport
import kotlin.time.Instant


/**
 * Serializable application service requests to [ResultService] which can be executed on demand.
 */
@Serializable
@JsExport
@Suppress( "NON_EXPORTABLE_TYPE" )
sealed class ResultServiceRequest<out TReturn> : ApplicationServiceRequest<ResultService, TReturn>()
{
    @Required
    override val apiVersion: ApiVersion = ResultService.API_VERSION

    object Serializer : KSerializer<ResultServiceRequest<*>> by ignoreTypeParameters( ::serializer )


    @Serializable
    data class GetExecutionResults( val studyId: UUID, val executionId: UUID ) :
        ResultServiceRequest<List<ArtifactRecord>>()
    {
        override fun getResponseSerializer() = serializer<List<ArtifactRecord>>()
    }

    @Serializable
    data class FindResults(
        val studyId: UUID,
        val workflowId: UUID? = null,
        val scope: ArtifactScope? = null,
        val since: Instant? = null,
        val limit: Int? = null
    ) : ResultServiceRequest<List<ArtifactRecord>>()
    {
        override fun getResponseSerializer() = serializer<List<ArtifactRecord>>()
    }

    @Serializable
    data class GetResult( val studyId: UUID, val artifactId: UUID ) : ResultServiceRequest<ArtifactRecord?>()
    {
        override fun getResponseSerializer() = ArtifactRecord.serializer().nullable
    }

    @Serializable
    data class GetParticipantResults( val studyDeploymentId: UUID, val since: Instant? = null ) :
        ResultServiceRequest<List<ArtifactRecord>>()
    {
        override fun getResponseSerializer() = serializer<List<ArtifactRecord>>()
    }
}
