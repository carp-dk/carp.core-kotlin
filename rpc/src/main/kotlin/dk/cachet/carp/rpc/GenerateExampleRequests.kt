@file:Suppress(
    "ArgumentListWrapping",
    "BooleanLiteralArgument",
    "MagicNumber",
    "MaximumLineLength",
    "TopLevelPropertyNaming"
)

package dk.cachet.carp.rpc

import dk.cachet.carp.analytics.application.ExecutionService
import dk.cachet.carp.analytics.application.ResultService
import dk.cachet.carp.analytics.application.SubmitResult
import dk.cachet.carp.analytics.application.WorkflowService
import dk.cachet.carp.analytics.application.data.ArtifactRecord
import dk.cachet.carp.analytics.application.data.ArtifactReference
import dk.cachet.carp.analytics.application.data.ArtifactScope
import dk.cachet.carp.analytics.application.execution.ExecutionReport
import dk.cachet.carp.analytics.application.execution.ExecutionStatus
import dk.cachet.carp.analytics.application.execution.ExecutorState
import dk.cachet.carp.analytics.application.execution.StepRunResult
import dk.cachet.carp.analytics.domain.validation.ValidationErrorCode
import dk.cachet.carp.analytics.domain.validation.ValidationIssue
import dk.cachet.carp.analytics.domain.validation.ValidationResult
import dk.cachet.carp.analytics.domain.validation.ValidationSeverity
import dk.cachet.carp.analytics.domain.workflow.LockedStep
import dk.cachet.carp.analytics.domain.workflow.StepMetadata
import dk.cachet.carp.analytics.domain.workflow.StepsLock
import dk.cachet.carp.analytics.domain.workflow.Version
import dk.cachet.carp.analytics.domain.workflow.Workflow
import dk.cachet.carp.analytics.domain.workflow.WorkflowDefinition
import dk.cachet.carp.analytics.domain.workflow.WorkflowMetadata
import dk.cachet.carp.analytics.infrastructure.ExecutionServiceRequest
import dk.cachet.carp.analytics.infrastructure.ResultServiceRequest
import dk.cachet.carp.analytics.infrastructure.WorkflowServiceRequest
import dk.cachet.carp.common.application.*
import dk.cachet.carp.common.application.data.*
import dk.cachet.carp.common.application.data.input.*
import dk.cachet.carp.common.application.devices.*
import dk.cachet.carp.common.application.sampling.*
import dk.cachet.carp.common.application.services.ApplicationService
import dk.cachet.carp.common.application.tasks.*
import dk.cachet.carp.common.application.triggers.*
import dk.cachet.carp.common.application.users.*
import dk.cachet.carp.common.infrastructure.serialization.createDefaultJSON
import dk.cachet.carp.common.infrastructure.services.*
import dk.cachet.carp.data.application.*
import dk.cachet.carp.data.infrastructure.*
import dk.cachet.carp.deployments.application.*
import dk.cachet.carp.deployments.application.users.*
import dk.cachet.carp.deployments.infrastructure.*
import dk.cachet.carp.protocols.application.*
import dk.cachet.carp.protocols.domain.StudyProtocol
import dk.cachet.carp.protocols.domain.start
import dk.cachet.carp.protocols.infrastructure.*
import dk.cachet.carp.studies.application.*
import dk.cachet.carp.studies.application.users.*
import dk.cachet.carp.studies.infrastructure.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.reflect.KFunction
import kotlin.reflect.KSuspendFunction3
import kotlin.reflect.full.declaredFunctions
import kotlin.reflect.jvm.javaMethod
import kotlin.reflect.jvm.jvmErasure
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant


/**
 * Generate a single [ExampleRequest] for each of the methods in the application service identified by [serviceInfo].
 */
fun generateExampleRequests( serviceInfo: ApplicationServiceInfo ): List<ExampleRequest>
{
    val requestMethods = serviceInfo.serviceKlass.kotlin.declaredFunctions
    val exampleRequests = exampleRequests.filter { it.key.javaMethod?.declaringClass == serviceInfo.serviceKlass }

    val json = Json( createDefaultJSON() ) { prettyPrint = true }

    return requestMethods.map { request ->
        // Retrieve example and verify whether it is valid.
        val requestName = serviceInfo.serviceName + "." + request.name
        val example = checkNotNull( exampleRequests[ request ] )
            { "No example request and response instances provided for $requestName." }
        check( example.request.matchesServiceRequest( request ) )
            { "Incorrect request instance provided for $requestName." }
        check( request.returnType.jvmErasure.isInstance( example.response ) )
            { "Incorrect response instance provided for $requestName." }

        // Create example JSON.
        val exampleJson = json.encodeToJsonElement( serviceInfo.loggedRequestSerializer, example ) as JsonObject
        val requestObjectJson = json.encodeToString( checkNotNull( exampleJson[ "request" ] ) )
        val responseJson = json.encodeToString( checkNotNull( exampleJson[ "response" ] ) )

        ExampleRequest(
            checkNotNull( request.javaMethod ),
            ExampleRequest.JsonExample( example.request::class.java, requestObjectJson ),
            ExampleRequest.JsonExample( request.returnType.javaClass, responseJson )
        )
    }
}

// Example protocol with a single smartphone.
private val ownerId = UUID( "491f03fc-964b-4783-86a6-a528bbfe4e94" )
private val protocolId = UUID( "25fe92a5-0d52-4e37-8d05-31f347d72d3d" )
private val protocolCreatedOn = Instant.fromEpochSeconds( 1642503419 )
private val phone = Smartphone.create( "Participant's phone" ) {
    defaultSamplingConfiguration {
        geolocation { batteryNormal { granularity = Granularity.Detailed } }
    }
}
private val participantRole = ParticipantRole( "Participant", false )
private val bikeBeacon = AltBeacon( "Participant's bike", true )
private val measurePhoneMovement = BackgroundTask(
    "Monitor movement",
    listOf( Smartphone.Sensors.GEOLOCATION.measure { }, Smartphone.Sensors.STEP_COUNT.measure { } ),
    "Track step count and geolocation for one week.",
    7.days
)
private val measureBikeProximity = BackgroundTask(
    "Monitor proximity to bike",
    listOf( AltBeacon.Sensors.SIGNAL_STRENGTH.measure { } ),
    null,
    7.days
)
private val startOfStudyTrigger = phone.atStartOfStudy()
private val phoneProtocol = StudyProtocol(
    ownerId,
    "Nonmotorized transport study",
    "Track how much nonmotorized movement participants perform.",
    protocolId,
    protocolCreatedOn
).apply {
    addPrimaryDevice( phone )
    addParticipantRole( participantRole )
    addConnectedDevice( bikeBeacon, phone )
    addTaskControl( startOfStudyTrigger.start( measurePhoneMovement, phone ) )
    addTaskControl( startOfStudyTrigger.start( measureBikeProximity, bikeBeacon ) )
    applicationData = ApplicationData( "{\"uiTheme\": \"black\"}" )
}.getSnapshot()
private val startOfStudyTriggerId = phoneProtocol.triggers.entries.first { it.value == startOfStudyTrigger }.key
private val expectedParticipantData = setOf(
    ExpectedParticipantData(
        ParticipantAttribute.DefaultParticipantAttribute( CarpInputDataTypes.SEX ),
        AssignedTo.Roles( setOf( participantRole.role ) )
    )
)

// Example protocol factory protocols.
private val customProtocol = runBlocking {
    ProtocolFactoryServiceHost().createCustomProtocol(
        ownerId,
        "Fictional Company study",
        """{"collect-data": "heartrate, gps"}""",
        "Collect heartrate and GPS using Fictional Company's software."
    )
}.copy( id = UUID( "4d8c75c7-9604-48fa-8f9b-5ed3e4bd5df8" ), createdOn = protocolCreatedOn )

// Study matching the example protocol.
private val studyId = UUID( "791fd191-4279-482f-9ef5-5b4508efd959" )
private const val studyName = "Copenhagen transportation study"
private const val studyDescription = "Track how people walk/bike in Copenhagen."
private val studyCreatedOn = Instant.fromEpochSeconds( 1642503800 )
private val studyConfiguringStatus = StudyStatus.Configuring( studyId, studyName, studyCreatedOn, null, true, true, false, false )
private val studyLiveStatus = StudyStatus.Live( studyId, studyName, studyCreatedOn, phoneProtocol.id, false, false, true )

// Deployment data matching the example protocol.
private val deploymentId = UUID( "c9cc5317-48da-45f2-958e-58bc07f34681" )
private val deploymentName = "Boaty McBoatface"
private val updatedDeploymentName = "Plowy McPlowface"
private val deploymentIds = setOf( deploymentId, UUID( "d4a9bba4-860e-4c58-a356-8a91605dc1ee" ) )
private val deploymentCreatedOn = Instant.fromEpochSeconds( 1642504000 )
private val participantId = UUID( "32880e82-01c9-40cf-a6ed-17ff3348f251" )
private val participantAccount = EmailAccountIdentity( "boaty@mcboatface.com" )
private val participantAccountId = UUID( "ca60cb7f-de18-44b6-baf9-3c8e6a73005a" )
private val updatedParticipantId = UUID( "b1d89f6c-07e5-4f24-9b86-7bcbe5535c39" )
private val updatedParticipantAccount = EmailAccountIdentity( "plowy@mcplowface.com" )
private val studyInvitation = StudyInvitation(
    studyName,
    "Participate in this study, which keeps track of how much you walk and bike!",
    ApplicationData( "{\"trialGroup\", \"A\"}" )
)
private val participantAssignedRoles = AssignedTo.Roles( setOf( participantRole.role ) )
private val roleAssignment = setOf( AssignedParticipantRoles( participantId, participantAssignedRoles ) )
private val updatedRoleAssignment = setOf( AssignedParticipantRoles( updatedParticipantId, participantAssignedRoles ) )
private val participantInvitation = ParticipantInvitation(
    participantId,
    participantAssignedRoles,
    participantAccount,
    studyInvitation
)
private val participantData = ParticipantData(
    deploymentId,
    emptyMap(),
    listOf(
        ParticipantData.RoleData(
            participantRole.role,
            mapOf( CarpInputDataTypes.SEX to Sex.Male )
        )
    )
)
private val bikeBeaconPreregistration = bikeBeacon.createRegistration {
    manufacturerId = 0x118
    organizationId = UUID( "4e990957-0838-414c-bf25-2d391e2990b5" )
    majorId = 42
    minorId = 42
    additionalSpecifications = ApplicationData( """{"Model": "AnyBeacon B42"}""" )
}.copy( registrationCreatedOn = deploymentCreatedOn )
private val phoneRegistration = phone.createRegistration {
    deviceId = UUID( "fc7b41b0-e9e2-4b5d-8c3d-5119b556a3f0" ).toString()
}.copy( registrationCreatedOn = Instant.fromEpochSeconds( 1642514110 ) )
private val bikeBeaconStatus = DeviceDeploymentStatus.Registered( bikeBeacon, phoneRegistration, false, emptySet(), emptySet() )
private val participantStatusList = listOf(
    ParticipantStatus( participantId, participantAssignedRoles, setOf( phone.roleName ) )
)
private val invitedDeploymentStatus = StudyDeploymentStatus.Invited(
    deploymentCreatedOn,
    deploymentId,
    listOf(
        DeviceDeploymentStatus.Unregistered( phone, true, setOf( phone.roleName ), emptySet() ),
        bikeBeaconStatus
    ),
    participantStatusList,
    null
)
private val runningDeploymentStatus = StudyDeploymentStatus.Running(
    deploymentCreatedOn,
    deploymentId,
    listOf(
        DeviceDeploymentStatus.Deployed( phone, phoneRegistration ),
        bikeBeaconStatus
    ),
    participantStatusList,
    Instant.fromEpochSeconds( 1642504500 )
)
private val stoppedDeploymentStatus = StudyDeploymentStatus.Stopped(
    deploymentCreatedOn,
    deploymentId,
    listOf(
        DeviceDeploymentStatus.Deployed( phone, phoneRegistration ),
        bikeBeaconStatus
    ),
    participantStatusList,
    runningDeploymentStatus.startedOn,
    Instant.fromEpochSeconds( 1642506000 )
)
private val participants = setOf( Participant( participantAccount, participantId ) )
private val updatedParticipants = setOf( Participant( updatedParticipantAccount, updatedParticipantId ) )
private val participantGroupInvitedOn = Instant.fromEpochSeconds( 1642514010 )
private val phoneDeviceDeployment = PrimaryDeviceDeployment(
    phone,
    phoneRegistration,
    setOf( bikeBeacon ),
    mapOf( bikeBeacon.roleName to bikeBeaconPreregistration ),
    setOf( measurePhoneMovement, measureBikeProximity ),
    mapOf( startOfStudyTriggerId to phone.atStartOfStudy() ),
    setOf(
        TaskControl( startOfStudyTriggerId, measurePhoneMovement.name, phone.roleName, TaskControl.Control.Start ),
        TaskControl( startOfStudyTriggerId, measureBikeProximity.name, bikeBeacon.roleName, TaskControl.Control.Start )
    ),
    expectedParticipantData,
    phoneProtocol.applicationData
)

// Data matching the example protocol.
private val phoneGeoDataStream = dataStreamId<Geolocation>( deploymentId, phone.roleName )
private val phoneStepsDataStream = dataStreamId<StepCount>( deploymentId, phone.roleName )
private val expectedDataStreams = setOf(
    DataStreamsConfiguration.ExpectedDataStream.fromDataStreamId( phoneGeoDataStream ),
    DataStreamsConfiguration.ExpectedDataStream.fromDataStreamId( phoneStepsDataStream )
)
private val geoDataSequence =
    MutableDataStreamSequence<Geolocation>( phoneGeoDataStream, 0, listOf( startOfStudyTriggerId ) ).apply {
        appendMeasurements( measurement( Geolocation( 55.68061908805645, 12.582050313435703, sensorSpecificData = SignalStrength( 0 ) ), 1642505045000000L ) )
        appendMeasurements( measurement( Geolocation( 55.680802203873114, 12.581802212861367 ), 1642505144000000L ) )
    }
private val stepsDataSequence =
    MutableDataStreamSequence<StepCount>( phoneStepsDataStream, 0, listOf( startOfStudyTriggerId ) ).apply {
        appendMeasurements( measurement( StepCount( 0 ), 1642505045000000L ) )
        appendMeasurements( measurement( StepCount( 30 ), 1642505144000000L ) )
    }
private val phoneDataStreamBatch = MutableDataStreamBatch().apply {
    appendSequence( geoDataSequence )
    appendSequence( stepsDataSequence )
}
private val dataStreamSequenceIds = listOf(
    DataStreamStatus( phoneGeoDataStream, geoDataSequence.range.last, true ),
    DataStreamStatus( phoneStepsDataStream, stepsDataSequence.range.last, true )
)

// Examples for WorkflowService.
private val exampleWorkflowId = UUID( "00000000-0000-0000-0000-000000000123" )
private val exampleWorkflowMetadata = WorkflowMetadata(
    id = exampleWorkflowId,
    name = "Sleep Quality Analysis",
    version = Version( 1, 0 )
)
private val exampleWorkflow = Workflow( exampleWorkflowMetadata )
private val exampleWorkflowDefinition = WorkflowDefinition( exampleWorkflow, emptyMap() )
private const val exampleWorkflowYaml =
    "name: Sleep Quality Analysis\nversion: 1.0\nsteps:\n  - uses: sensing.sleep.quality@1.0\n"
private val exampleValidationWarning = ValidationIssue(
    severity = ValidationSeverity.WARNING,
    code = ValidationErrorCode.WORKFLOW_ENVIRONMENT_NOT_PINNED,
    message = "Environment 'python' does not pin its dependency versions."
)
private val exampleStepsLock = StepsLock(
    listOf( LockedStep( "sensing.sleep.quality", "1.0", "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08" ) )
)

// Examples for ExecutionService.
private val exampleExecutionId = UUID( "00000000-0000-0000-0000-000000000456" )
private val exampleStepId = UUID( "00000000-0000-0000-0000-000000000789" )
private val exampleOutputId = UUID( "00000000-0000-0000-0000-000000000abc" )
private val exampleExecutionState = ExecutorState(
    executionId = exampleExecutionId,
    workflowId = exampleWorkflowId,
    status = ExecutionStatus.RUNNING,
    startedAt = Instant.fromEpochMilliseconds( 1642505045000 ),
    completedAt = null,
    studyId = studyId
)
private val exampleArtifactId = UUID( "00000000-0000-0000-0000-000000000aaa" )
private val exampleArtifact = ArtifactRecord(
    id = exampleArtifactId,
    executionId = exampleExecutionId,
    workflowId = exampleWorkflowId,
    stepId = exampleStepId,
    outputId = exampleOutputId,
    reference = ArtifactReference(
        uri = "https://carp.example.org/artifacts/00000000-0000-0000-0000-000000000456/sleep-quality.csv",
        mimeType = "text/csv",
        sizeBytes = 2048,
        sha256 = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08"
    ),
    producedAt = Instant.fromEpochMilliseconds( 1642505145000 ),
    scope = ArtifactScope.PARTICIPANT,
    subjectId = deploymentId.toString(),
    studyDeploymentId = deploymentId
)
private val exampleExecutionResult = ExecutionReport(
    executionId = exampleExecutionId,
    planId = UUID( "00000000-0000-0000-0000-000000000def" ),
    startedAt = Instant.fromEpochMilliseconds( 1642505045000 ),
    finishedAt = Instant.fromEpochMilliseconds( 1642505145000 ),
    status = ExecutionStatus.SUCCEEDED,
    stepResults = listOf(
        StepRunResult(
            stepMetadata = StepMetadata( id = exampleStepId, name = "sleep-quality" ),
            status = ExecutionStatus.SUCCEEDED,
            startedAt = Instant.fromEpochMilliseconds( 1642505045000 ),
            finishedAt = Instant.fromEpochMilliseconds( 1642505145000 ),
            failure = null,
            outputs = emptyList()
        )
    ),
    artifacts = listOf( exampleArtifact )
)


private fun <TService : ApplicationService<TService, *>, TResponse> example(
    request: ApplicationServiceRequest<TService, TResponse>,
    response: Any? = Unit
) = LoggedRequest.Succeeded( request, emptyList(), emptyList(), response )

private val exampleRequests: Map<KFunction<*>, LoggedRequest.Succeeded<*>> = mapOf(
    // ProtocolService
    ProtocolService::add to example(
        request = ProtocolServiceRequest.Add( phoneProtocol, "Version 1" )
    ),
    ProtocolService::addVersion to example(
        request = ProtocolServiceRequest.AddVersion( phoneProtocol.copy( name = "Walking/biking study" ), "Version 2: new name" )
    ),
    ProtocolService::updateParticipantDataConfiguration to example(
        request = ProtocolServiceRequest.UpdateParticipantDataConfiguration( protocolId, "Version 3: ask participant data", expectedParticipantData ),
        response = phoneProtocol.copy( expectedParticipantData = expectedParticipantData )
    ),
    ProtocolService::getBy to example(
        request = ProtocolServiceRequest.GetBy( protocolId, "Version 1" ),
        response = phoneProtocol
    ),
    ProtocolService::getAllForOwner to example(
        request = ProtocolServiceRequest.GetAllForOwner( ownerId ),
        response = listOf( phoneProtocol )
    ),
    ProtocolService::getVersionHistoryFor to example(
        request = ProtocolServiceRequest.GetVersionHistoryFor( protocolId ),
        response = listOf(
            ProtocolVersion( "Version 1", protocolCreatedOn ),
            ProtocolVersion( "Version 2: new name", protocolCreatedOn + 10.seconds ),
            ProtocolVersion( "Version 3: ask participant data", protocolCreatedOn + 20.seconds )
        )
    ),

    // ProtocolFactoryService
    ProtocolFactoryService::createCustomProtocol to example(
        request = ProtocolFactoryServiceRequest.CreateCustomProtocol(
            ownerId,
            customProtocol.name,
            customProtocol.tasks.filterIsInstance<CustomProtocolTask>().single().studyProtocol,
            customProtocol.description
        ),
        response = customProtocol
    ),

    // StudyService
    StudyService::createStudy to example(
        request = StudyServiceRequest.CreateStudy( ownerId, studyName, studyDescription, studyInvitation ),
        response = studyConfiguringStatus
    ),
    StudyService::setInternalDescription to example(
        request = StudyServiceRequest.SetInternalDescription( studyId, "Copenhagen/Denmark transportation study", studyDescription ),
        response = studyConfiguringStatus.copy( name = "Copenhagen/Denmark transportation study" )
    ),
    StudyService::getStudyDetails to example(
        request = StudyServiceRequest.GetStudyDetails( studyId ),
        response = StudyDetails( studyId, ownerId, studyName, studyCreatedOn, studyDescription, studyInvitation, phoneProtocol )
    ),
    StudyService::getStudyStatus to example(
        request = StudyServiceRequest.GetStudyStatus( studyId ),
        response = studyLiveStatus
    ),
    StudyService::getStudiesOverview to example(
        request = StudyServiceRequest.GetStudiesOverview( ownerId ),
        response = listOf(
            studyConfiguringStatus,
            StudyStatus.Live( UUID( "3566eb9c-1d2f-4ed9-bf8a-8ea43638773d" ), "Heartrate study", studyCreatedOn, phoneProtocol.id, false, false, true )
        )
    ),
    StudyService::setInvitation to example(
        request = StudyServiceRequest.SetInvitation( studyId, studyInvitation ),
        response = studyConfiguringStatus
    ),
    StudyService::setProtocol to example(
        request = StudyServiceRequest.SetProtocol( studyId, phoneProtocol ),
        response = StudyStatus.Configuring( studyId, studyName, studyCreatedOn, phoneProtocol.id, true, true, false, true )
    ),
    StudyService::removeProtocol to example(
        request = StudyServiceRequest.RemoveProtocol( studyId ),
        response = StudyStatus.Configuring( studyId, studyName, studyCreatedOn, null, true, true, false, false )
    ),
    StudyService::goLive to example(
        request = StudyServiceRequest.GoLive( studyId ),
        response = studyLiveStatus
    ),
    StudyService::remove to example(
        request = StudyServiceRequest.Remove( studyId ),
        response = true
    ),

    // RecruitmentService
    run<KSuspendFunction3<RecruitmentService, UUID, EmailAddress, Participant>> {
        RecruitmentService::addParticipant
    } to example(
        request = RecruitmentServiceRequest.AddParticipantByEmailAddress( studyId, participantAccount.emailAddress ),
        response = Participant( participantAccount, participantId )
    ),
    run<KSuspendFunction3<RecruitmentService, UUID, Username, Participant>> {
        RecruitmentService::addParticipant
    } to example(
        request = RecruitmentServiceRequest.AddParticipantByUsername( studyId, Username( "John Doe" ) ),
        response = Participant( UsernameAccountIdentity( "John Doe" ), UUID( "d7436912-ac9f-4f9b-a29e-376af8a0fbb4" ) )
    ),
    RecruitmentService::getParticipant to example(
        request = RecruitmentServiceRequest.GetParticipant( studyId, participantId ),
        response = Participant( participantAccount, participantId )
    ),
    RecruitmentService::getParticipants to example(
        request = RecruitmentServiceRequest.GetParticipants( studyId ),
        response = listOf(
            Participant( participantAccount, participantId ),
            Participant( UsernameAccountIdentity( "John Doe" ), UUID( "d7436912-ac9f-4f9b-a29e-376af8a0fbb4" ) )
        )
    ),
    @Suppress( "DEPRECATION" )
    Pair(
        RecruitmentService::inviteNewParticipantGroup,
        example(
            request =
                RecruitmentServiceRequest.InviteNewParticipantGroup(
                    studyId,
                    setOf( AssignedParticipantRoles( participantId, participantAssignedRoles ) )
                ),
            response = ParticipantGroupStatus.Invited(
                deploymentId,
                participants,
                roleAssignment,
                participantGroupInvitedOn,
                invitedDeploymentStatus
            )
        )
    ),
    RecruitmentService::createParticipantGroup to example(
        request = RecruitmentServiceRequest.CreateParticipantGroup(
            deploymentId,
            setOf( AssignedParticipantRoles( participantId, participantAssignedRoles ) ),
            studyId,
            ParticipantGroupRepresentation( deploymentName )
        ),
        response = ParticipantGroupStatus.Staged(
            deploymentId,
            participants,
            setOf( AssignedParticipantRoles( participantId, participantAssignedRoles ) ),
            ParticipantGroupRepresentation( deploymentName )
        )
    ),
    RecruitmentService::updateParticipantGroup to example(
        request = RecruitmentServiceRequest.UpdateParticipantGroup(
            deploymentId,
            group = updatedRoleAssignment,
            representation = ParticipantGroupRepresentation( updatedDeploymentName )
        ),
        response = ParticipantGroupStatus.Staged(
            deploymentId,
            updatedParticipants,
            updatedRoleAssignment,
            ParticipantGroupRepresentation( updatedDeploymentName )
        )
    ),
    RecruitmentService::inviteParticipantGroup to example(
        request = RecruitmentServiceRequest.InviteParticipantGroup( deploymentId ),
        response = ParticipantGroupStatus.Invited(
            deploymentId,
            participants,
            roleAssignment,
            participantGroupInvitedOn,
            invitedDeploymentStatus,
            ParticipantGroupRepresentation( deploymentName )
        )
    ),
    RecruitmentService::getParticipantGroupStatusList to example(
        request = RecruitmentServiceRequest.GetParticipantGroupStatusList( studyId ),
        response = listOf(
            ParticipantGroupStatus.Running(
                deploymentId,
                participants,
                roleAssignment,
                participantGroupInvitedOn,
                runningDeploymentStatus,
                runningDeploymentStatus.startedOn,
                ParticipantGroupRepresentation( deploymentName )
            )
        )
    ),
    RecruitmentService::stopParticipantGroup to example(
        request = RecruitmentServiceRequest.StopParticipantGroup( studyId, deploymentId ),
        response = ParticipantGroupStatus.Stopped(
            deploymentId,
            participants,
            roleAssignment,
            participantGroupInvitedOn,
            stoppedDeploymentStatus,
            stoppedDeploymentStatus.startedOn,
            stoppedDeploymentStatus.stoppedOn,
            ParticipantGroupRepresentation( deploymentName )
        )
    ),

    // DeploymentService
    DeploymentService::createStudyDeployment to example(
        request = DeploymentServiceRequest.CreateStudyDeployment(
            deploymentId,
            phoneProtocol,
            listOf( participantInvitation ),
            mapOf( bikeBeacon.roleName to bikeBeaconPreregistration )
        ),
        response = invitedDeploymentStatus
    ),
    DeploymentService::removeStudyDeployments to example(
        request = DeploymentServiceRequest.RemoveStudyDeployments( deploymentIds ),
        response = setOf( deploymentId )
    ),
    DeploymentService::getStudyDeploymentStatus to example(
        request = DeploymentServiceRequest.GetStudyDeploymentStatus( deploymentId ),
        response = invitedDeploymentStatus
    ),
    DeploymentService::getStudyDeploymentStatusList to example(
        request = DeploymentServiceRequest.GetStudyDeploymentStatusList( setOf( deploymentId ) ),
        response = listOf( invitedDeploymentStatus )
    ),
    DeploymentService::registerDevice to example(
        request = DeploymentServiceRequest.RegisterDevice( deploymentId, phone.roleName, phoneRegistration ),
        response = StudyDeploymentStatus.DeployingDevices(
            deploymentCreatedOn,
            deploymentId,
            listOf(
                DeviceDeploymentStatus.Registered( phone, phoneRegistration, true, emptySet(), emptySet() ),
                bikeBeaconStatus
            ),
            participantStatusList,
            null
        )
    ),
    DeploymentService::unregisterDevice to example(
        request = DeploymentServiceRequest.UnregisterDevice( deploymentId, phone.roleName ),
        response = invitedDeploymentStatus
    ),
    DeploymentService::getDeviceDeploymentFor to example(
        request = DeploymentServiceRequest.GetDeviceDeploymentFor( deploymentId, phone.roleName ),
        response = phoneDeviceDeployment
    ),
    DeploymentService::deviceDeployed to example(
        request = DeploymentServiceRequest.DeviceDeployed( deploymentId, phone.roleName, phoneDeviceDeployment.lastUpdatedOn ),
        response = runningDeploymentStatus
    ),
    DeploymentService::stop to example(
        request = DeploymentServiceRequest.Stop( deploymentId ),
        response = stoppedDeploymentStatus
    ),

    // ParticipationService
    ParticipationService::getActiveParticipationInvitations to example(
        request = ParticipationServiceRequest.GetActiveParticipationInvitations( participantAccountId ),
        response = setOf(
            ActiveParticipationInvitation(
                Participation( deploymentId, participantAssignedRoles, participantId ),
                studyInvitation,
                setOf( AssignedPrimaryDevice( phone ) )
            )
        )
    ),
    ParticipationService::getParticipantData to example(
        request = ParticipationServiceRequest.GetParticipantData( deploymentId ),
        response = participantData
    ),
    ParticipationService::getParticipantDataList to example(
        request = ParticipationServiceRequest.GetParticipantDataList( setOf( deploymentId ) ),
        response = listOf( participantData )
    ),
    ParticipationService::setParticipantData to example(
        request = ParticipationServiceRequest.SetParticipantData( deploymentId, participantData.roles.first().data, participantRole.role ),
        response = participantData
    ),

    // DataStreamService
    DataStreamService::openDataStreams to example(
        request = DataStreamServiceRequest.OpenDataStreams( DataStreamsConfiguration( deploymentId, expectedDataStreams ) )
    ),
    DataStreamService::appendToDataStreams to example(
        request = DataStreamServiceRequest.AppendToDataStreams( deploymentId, phoneDataStreamBatch )
    ),
    DataStreamService::getDataStream to example(
        request = DataStreamServiceRequest.GetDataStream( phoneGeoDataStream, 0, 100 ),
        response = MutableDataStreamBatch().apply { appendSequence( geoDataSequence ) }
    ),
    DataStreamService::getDataStreamsStatus to example(
        request = DataStreamServiceRequest.GetDataStreamsStatus( deploymentId ),
        response = dataStreamSequenceIds
    ),
    DataStreamService::closeDataStreams to example(
        request = DataStreamServiceRequest.CloseDataStreams( deploymentIds )
    ),
    DataStreamService::removeDataStreams to example(
        request = DataStreamServiceRequest.RemoveDataStreams( deploymentIds ),
        response = deploymentIds
    ),

    // WorkflowService
    WorkflowService::validateWorkflow to example(
        request = WorkflowServiceRequest.ValidateWorkflow( studyId, exampleWorkflowYaml ),
        response = ValidationResult( listOf( exampleValidationWarning ) )
    ),
    WorkflowService::submitWorkflow to example(
        request = WorkflowServiceRequest.SubmitWorkflow( studyId, exampleWorkflowYaml ),
        response = SubmitResult( exampleWorkflowMetadata, ValidationResult( listOf( exampleValidationWarning ) ) )
    ),
    WorkflowService::createWorkflow to example(
        request = WorkflowServiceRequest.CreateWorkflow( studyId, exampleWorkflowDefinition ),
        response = true
    ),
    WorkflowService::updateWorkflow to example(
        request = WorkflowServiceRequest.UpdateWorkflow( studyId, exampleWorkflowDefinition ),
        response = true
    ),
    WorkflowService::getWorkflow to example(
        request = WorkflowServiceRequest.GetWorkflow( studyId, exampleWorkflowId ),
        response = exampleWorkflowDefinition
    ),
    WorkflowService::listWorkflows to example(
        request = WorkflowServiceRequest.ListWorkflows( studyId ),
        response = listOf( exampleWorkflowMetadata )
    ),
    WorkflowService::listWorkflowVersions to example(
        request = WorkflowServiceRequest.ListWorkflowVersions( studyId, exampleWorkflowId ),
        response = listOf( exampleWorkflowMetadata )
    ),
    WorkflowService::getStepsLock to example(
        request = WorkflowServiceRequest.GetStepsLock( studyId, exampleWorkflowId ),
        response = exampleStepsLock
    ),
    WorkflowService::deleteWorkflow to example(
        request = WorkflowServiceRequest.DeleteWorkflow( studyId, exampleWorkflowId ),
        response = true
    ),

    // ExecutionService
    ExecutionService::executeWorkflow to example(
        request = ExecutionServiceRequest.ExecuteWorkflow( studyId, exampleWorkflowId ),
        response = exampleExecutionState
    ),
    ExecutionService::executeWorkflowFromDefinition to example(
        request = ExecutionServiceRequest.ExecuteWorkflowFromDefinition( studyId, exampleWorkflowDefinition ),
        response = exampleExecutionState
    ),
    ExecutionService::cancelExecution to example(
        request = ExecutionServiceRequest.CancelExecution( studyId, exampleExecutionId ),
        response = exampleExecutionState.copy(
            status = ExecutionStatus.CANCELLED,
            completedAt = Instant.fromEpochMilliseconds( 1642505100000 )
        )
    ),
    ExecutionService::getExecutionState to example(
        request = ExecutionServiceRequest.GetExecutionState( studyId, exampleExecutionId ),
        response = exampleExecutionState
    ),
    ExecutionService::getExecutionResult to example(
        request = ExecutionServiceRequest.GetExecutionResult( studyId, exampleExecutionId ),
        response = exampleExecutionResult
    ),
    ExecutionService::findExecutions to example(
        request = ExecutionServiceRequest.FindExecutions( studyId, exampleWorkflowId, limit = 1 ),
        response = listOf( exampleExecutionState )
    ),

    // ResultService
    ResultService::getExecutionResults to example(
        request = ResultServiceRequest.GetExecutionResults( studyId, exampleExecutionId ),
        response = listOf( exampleArtifact )
    ),
    ResultService::findResults to example(
        request = ResultServiceRequest.FindResults(
            studyId,
            exampleWorkflowId,
            ArtifactScope.PARTICIPANT,
            Instant.fromEpochMilliseconds( 1642505000000 ),
            10
        ),
        response = listOf( exampleArtifact )
    ),
    ResultService::getResult to example(
        request = ResultServiceRequest.GetResult( studyId, exampleArtifactId ),
        response = exampleArtifact
    ),
    ResultService::getParticipantResults to example(
        request = ResultServiceRequest.GetParticipantResults(
            deploymentId,
            Instant.fromEpochMilliseconds( 1642505000000 )
        ),
        response = listOf( exampleArtifact )
    )
)
