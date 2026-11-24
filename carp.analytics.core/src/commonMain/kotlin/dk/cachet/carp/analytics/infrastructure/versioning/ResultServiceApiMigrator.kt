package dk.cachet.carp.analytics.infrastructure.versioning

import dk.cachet.carp.analytics.application.ResultService
import dk.cachet.carp.analytics.infrastructure.ResultServiceInvoker
import dk.cachet.carp.analytics.infrastructure.ResultServiceRequest
import dk.cachet.carp.common.infrastructure.versioning.ApplicationServiceApiMigrator


val ResultServiceApiMigrator = ApplicationServiceApiMigrator(
    ResultService.API_VERSION,
    ResultServiceInvoker,
    ResultServiceRequest.Serializer,
    ResultService.Event.serializer(),
    emptyList()
)
