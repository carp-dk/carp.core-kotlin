# Adding a task or environment type

A guide for developers who want workflows to run a new kind of code (a task type, for example Julia) or in a new kind of environment (for example a Python virtualenv).
A new type is defined in core and then supported by a runtime. This page covers the core steps; the carp-dsp steps are in [carp-dsp: adding a task or environment type](https://github.com/carp-dk/carp-dsp/blob/main/docs/carp-dsp-extending.md).

Back to [the domain model](carp-analytics-domain.md).

## Where a type is used

```mermaid
flowchart LR
    yaml[/"workflow.yaml"/] --> desc["Descriptor<br/>(carp-dsp authoring)"]
    desc -- "importer" --> def["WorkflowDefinition<br/>(core domain)"]
    def -- "StepCompiler<br/>EnvironmentRefResolver" --> plan["Execution plan<br/>(carp-dsp plan)"]
    plan -- "EnvironmentHandler" --> run["Run<br/>(carp-dsp runtime)"]
```

1. **Core** defines the type, so services and clients can store and exchange it.
2. **carp-dsp authoring** reads it from YAML (importer) and writes it back (exporter).
3. **carp-dsp planning** turns a task into a command, and an environment into a resolved reference.
4. **carp-dsp runtime** sets the environment up, runs commands in it, and tears it down.

A type that is only added in core can be stored, but not written in YAML or run.

## Adding a task type

Running example: a `JuliaTaskDefinition` that runs `julia <script> <args>`.

- [ ] Add `JuliaTaskDefinition` in [`domain/tasks`](../carp.analytics.core/src/commonMain/kotlin/dk/cachet/carp/analytics/domain/tasks): an immutable `@Serializable` data class implementing [`TaskDefinition`](../carp.analytics.core/src/commonMain/kotlin/dk/cachet/carp/analytics/domain/tasks/TaskDefinition.kt), with a stable `@SerialName( "JuliaTaskDefinition" )`.
  Take arguments as `List<ArgToken>`, so inputs and outputs are referred to by id. Use [`RTaskDefinition`](../carp.analytics.core/src/commonMain/kotlin/dk/cachet/carp/analytics/domain/tasks/RTaskDefinition.kt) as the template.
- [ ] Register it under `polymorphic( TaskDefinition::class )` in [`CoreAnalyticsSerializer`](../carp.analytics.core/src/commonMain/kotlin/dk/cachet/carp/analytics/infrastructure/serialization/CoreAnalyticsSerializer.kt).
- [ ] Add a test in `commonTest/.../domain/tasks`: construction rules and a JSON round trip.
- [ ] Add a row to the Tasks table in [the domain model](carp-analytics-domain.md).

### In carp-dsp

Add a YAML descriptor for the task, import and export it, and compile it to a command.
See [adding a task type in carp-dsp](https://github.com/carp-dk/carp-dsp/blob/main/docs/carp-dsp-extending.md#adding-a-task-type).

## Adding an environment type

Running example: a `VenvEnvironmentDefinition` for a Python virtualenv.

- [ ] Add `VenvEnvironmentDefinition` in [`domain/environment`](../carp.analytics.core/src/commonMain/kotlin/dk/cachet/carp/analytics/domain/environment): an immutable `@Serializable` data class implementing [`EnvironmentDefinition`](../carp.analytics.core/src/commonMain/kotlin/dk/cachet/carp/analytics/domain/environment/EnvironmentDefinition.kt) (`id`, `name`, `dependencies`, `environmentVariables`), plus its own fields such as `pythonVersion`.
  Use [`PixiEnvironmentDefinition`](../carp.analytics.core/src/commonMain/kotlin/dk/cachet/carp/analytics/domain/environment/PixiEnvironmentDefinition.kt) as the template. If the environment can install from a lock file, add a `lockFile` field: it is what makes a run reproducible.
- [ ] Register it under `polymorphic( EnvironmentDefinition::class )` in [`CoreAnalyticsSerializer`](../carp.analytics.core/src/commonMain/kotlin/dk/cachet/carp/analytics/infrastructure/serialization/CoreAnalyticsSerializer.kt).
- [ ] Add it to `EnvironmentDefinitionTest` (round trip) and to the Environments table in [the domain model](carp-analytics-domain.md).

### In carp-dsp

Map the environment from YAML and back, resolve it to an `EnvironmentRef`, and add an `EnvironmentHandler` that sets it up and runs commands in it.
See [adding an environment type in carp-dsp](https://github.com/carp-dk/carp-dsp/blob/main/docs/carp-dsp-extending.md#adding-an-environment-type).
