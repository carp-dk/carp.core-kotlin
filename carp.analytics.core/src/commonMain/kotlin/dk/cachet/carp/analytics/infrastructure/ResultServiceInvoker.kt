package dk.cachet.carp.analytics.infrastructure

import dk.cachet.carp.analytics.application.ResultService
import dk.cachet.carp.common.infrastructure.services.ApplicationServiceInvoker


/**
 * Invokes [ResultService] methods based on [ResultServiceRequest]s.
 */
object ResultServiceInvoker : ApplicationServiceInvoker<ResultService, ResultServiceRequest<*>>
{
    override suspend fun ResultServiceRequest<*>.invoke( service: ResultService ): Any? =
        when ( this )
        {
            is ResultServiceRequest.GetExecutionResults -> service.getExecutionResults( studyId, executionId )
            is ResultServiceRequest.FindResults -> service.findResults( studyId, workflowId, scope, since, limit )
            is ResultServiceRequest.GetResult -> service.getResult( studyId, artifactId )
            is ResultServiceRequest.GetParticipantResults -> service.getParticipantResults( studyDeploymentId, since )
        }
}
