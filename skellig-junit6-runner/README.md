# Skellig JUnit 6 runner

`skellig-junit6-runner` provides the native JUnit Platform engine `skellig`.
It discovers annotated Java and Kotlin classes without test methods, inheritance,
JUnit suite annotations, or `@RunWith`. The existing `skellig-junit-runner` stays available.

This is the basic synchronous execution slice from ticket #147. Build and consumer
verification use Maven; Gradle integration was excluded from this ticket by request.

## Entry points

Java (`src/test/java/example/FeatureTest.java`):

```java
import org.skellig.runner.junit6.SkelligTest;

@SkelligTest(features = {"features/hello.sf"}, testSteps = {"steps"})
public class FeatureTest {}
```

Kotlin (`src/test/kotlin/example/FeatureTest.kt`):

```kotlin
import org.skellig.runner.junit6.SkelligTest

@SkelligTest(features = ["features/hello.sf"], testSteps = ["steps"])
class FeatureTest
```

Place resources under `src/test/resources`. Feature locations are filesystem-backed
classpath files or directories; `.sf`, `.skellig`, and `.sfeature` are supported.
Overlapping locations are deduplicated within a runner. Step locations use the existing
runtime: classpath `.sts` files/directories or Java/Kotlin step-definition package names.
See the [Maven consumer](src/it/maven-consumer/pom.xml), which reuses the entry-point
tests in [src/test/java/example](src/test/java/example) and resources in `src/test/resources`.

Use a class name matching Surefire's normal test naming patterns, such as `FeatureTest`.
The engine also handles explicit Platform class, package, and classpath-root selectors.
Runner classes are metadata entry points and are never instantiated.

## Maven dependencies

Add `org.skelligframework:skellig-junit6-runner` in test scope at your installed Skellig
version. Import `org.junit:junit-bom:6.1.3` and add `org.junit.platform:junit-platform-launcher`
in test scope. Configure `maven-surefire-plugin:3.5.1`. No JUnit 4 provider, Vintage engine,
or Jupiter engine is needed by a consumer running only Skellig tests.

The module's own tests use Jupiter. Its dependency management aligns Platform engine,
commons, launcher, and Jupiter API/engine at **6.1.3**, without changing the legacy
runner's dependency declarations. This follows the [JUnit Maven guidance](https://docs.junit.org/6.1.3/running-tests/build-support.html).

Verified tools: **Oracle JDK 27**, **Maven 3.9.16**, **Kotlin 2.4.20**, and **Surefire 3.5.1**.
The new Java module targets Java 17, but the existing parent compiles some dependencies
for Java 27; this checkout and the consumer were verified on JDK 27. A Java 17 runtime
for the entire dependency graph and IntelliJ launch/rerun workflows have not been verified.

From the repository root:

```sh
mvn -pl skellig-junit6-runner -am install -DskipTests -Dkotlin.compiler.daemon=false
skellig_version=$(mvn -q help:evaluate -Dexpression=project.version -DforceStdout)
mvn -f skellig-junit6-runner/src/it/maven-consumer/pom.xml clean verify \
  -Dskellig.version="$skellig_version" -Dkotlin.compiler.daemon=false
```

The repository's Git versioning extension derives the installed version from the branch
or tag, so use the evaluated version rather than the placeholder `0.0.0` in the source POM.
The consumer runs one real scenario through each of the Java and Kotlin entry points
in `src/test/java/example`; both also run in the module’s normal test suite. Kotlin test
compilation includes that directory. The consumer POM does not inherit the Skellig parent. The daemon flag allows compilation
in environments where the Kotlin daemon directory is unavailable.

## Current behavior

Discovery parses features and creates engine → runner → feature containers with scenario
tests beneath them. Steps are not JUnit tests. Discovery initializes no context, processors,
or plugins and executes no hooks or steps. Source information points to runner classes and
feature files. Unique IDs combine runner class, canonical resource URI, and scenario-execution
position; duplicate names remain distinct and unchanged resources retain their IDs. The
positional identity can be extended for example-row selection in the subsequent ticket.

Execution creates one fresh `SkelligTestContext` per nonempty runner execution and uses its
default scope. Synchronous body steps run sequentially. The first failed body step stops
that scenario's remaining body steps; other scenarios continue. Scenario state is cleaned
between scenarios. Context closure is attempted after success, body failure, and partial
initialization failure. Initialization failure skips the runner's feature subtrees; closure
failure fails the runner container without replacing already-reported scenario results.
An initialization failure retains a closure failure as a suppressed exception.

The annotation exposes `features`, `testSteps`, `config`, `context`, `includeTags`, and
`excludeTags`. Basic locations, a literal config path, and a custom context class work now.
Tag selection (including the declared `@Ignore` default), system-property overrides, and
full option semantics belong to ticket 02. Feature/scenario setup and cleanup hooks,
selective unique-ID reruns, full example-row behavior, asynchronous lifecycle guarantees,
plugin/report integration, and parallel scheduling belong to later tickets. This slice
executes scenario bodies only. It introduces no coordination or restrictions between
concurrent runner classes and makes no guarantee about their shared resources.

## Tests

```sh
mvn -pl skellig-junit6-runner -am test -Dtest=SkelligEngineTest \
  -Dsurefire.failIfNoSpecifiedTests=false -Dkotlin.compiler.daemon=false
```

Tests use the public Platform launcher with real features, DSL steps, annotated step methods,
and custom runtime fixtures. They check discovery side effects, Java/Kotlin entry points,
stable distinct identities, default-scope state, execution events, fail-fast bodies,
fresh contexts, and closure on failure. The processor/plugin construction probes run from
user configuration during execution; they do not add engine plugin support in this ticket.
