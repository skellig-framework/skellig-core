# Skellig JUnit 6 runner

`skellig-junit6-runner` provides the native JUnit Platform engine `skellig`.
It discovers annotated Java and Kotlin classes without test methods, inheritance,
JUnit suite annotations, or `@RunWith`. The existing `skellig-junit-runner` stays available.

## Entry points

Kotlin (`src/test/kotlin/org/skellig/junit6/examples/FeatureSkelligTest.kt`):

```kotlin
import org.skellig.runner.junit6.SkelligTest

@SkelligTest(features = ["features/hello.sf"], testSteps = ["steps"])
class FeatureSkelligTest
```

Place resources under `src/test/resources`. Feature locations are filesystem-backed
classpath files or directories; `.sf`, `.skellig`, and `.sfeature` are supported.
Directories are searched recursively. Overlapping paths to the same file count once per
runner. Two runner classes can select the same file with different options. Features
inside packaged JARs are unsupported. For `testSteps`, supply classpath `.sts` files,
directories, Java/Kotlin step-definition package names, or a combination of these.
See the [Maven consumer](src/test/maven-consumer/pom.xml), which reuses the entry-point
tests in [src/test/kotlin/org/skellig/junit6/examples](src/test/kotlin/org/skellig/junit6/examples) and resources in `src/test/resources`.

Use a class name matching Surefire's normal test naming patterns, such as `FeatureTest`.
The engine also handles explicit Platform class, package, and classpath-root selectors.
Runner classes are metadata entry points and are never instantiated.

## Selection and runtime options

```kotlin
@SkelligTest(
    features = ["features"],
    testSteps = ["steps", "com.example.steps"],
    includeTags = ["@Smoke", "@Fast"],
    excludeTags = ["@Ignore", "@Slow"],
    config = "config/\${env}.conf"
)
class SmokeTest
```

A scenario matches if it has any included tag or the include list is empty. Any
excluded tag wins. Each row inherits feature and scenario tags plus the tags of its
own Examples block. Defaults include all scenarios except those tagged `@Ignore`.
An explicit exclusion list replaces that default. Filtered scenarios are absent
from the JUnit plan.

At discovery, `skellig.includeTags` and `skellig.excludeTags` JVM system properties
each replace the corresponding annotation list. Comma-separated entries are trimmed
and blanks discarded. For example, `-Dskellig.includeTags=@Smoke,@Api` selects either
tag, and `-Dskellig.excludeTags=` clears exclusions, including `@Ignore`.

At execution, `-Denv=ci` in this example selects the classpath resource `config/ci.conf`.
A missing property contributes an empty string. A blank config path leaves the context
without a config file. The standard context retains the existing HOCON loading and
JVM system-property overrides. Set `context = MyContext::class` to supply a
`SkelligTestContext` subclass with a public no-argument constructor.

Missing feature locations and malformed files fail discovery. A valid selection with
no matching scenarios yields zero tests, with no context construction or feature
lifecycle work. The build tool controls whether zero tests fail the build.

## Maven dependencies

Add `org.skelligframework:skellig-junit6-runner` in test scope at your installed Skellig
version. Import `org.junit:junit-bom:6.1.3` and add `org.junit.platform:junit-platform-launcher`
in test scope. Configure `maven-surefire-plugin:3.5.1`. No JUnit 4 provider, Vintage engine,
or Jupiter engine is needed by a consumer running only Skellig tests.

The module's own tests use Jupiter. Its dependency management aligns Platform engine,
commons, launcher, and Jupiter API/engine at **6.1.3**, without changing the legacy
runner's dependency declarations. This follows the [JUnit Maven guidance](https://docs.junit.org/6.1.3/running-tests/build-support.html).

Verified tools: **Oracle JDK 27**, **Maven 3.9.16**, **Kotlin 2.4.20**, and **Surefire 3.5.1**.
The Kotlin module targets JVM 17, but the existing parent compiles some dependencies
for Java 27; this checkout and the consumer were verified on JDK 27. A Java 17 runtime
for the entire dependency graph and IntelliJ launch/rerun workflows have not been verified.

From the repository root:

```sh
mvn -pl skellig-junit6-runner -am install -DskipTests -Dkotlin.compiler.daemon=false
skellig_version=$(mvn -q help:evaluate -Dexpression=project.version -DforceStdout)
mvn -f skellig-junit6-runner/src/test/maven-consumer/pom.xml clean verify \
  -Dskellig.version="$skellig_version" -Dkotlin.compiler.daemon=false
```

The repository's Git versioning extension derives the installed version from the branch
or tag, so use the evaluated version rather than the placeholder `0.0.0` in the source POM.
The consumer runs one real scenario through each of the Kotlin entry points
in `src/test/kotlin/org/skellig/junit6/examples`; both also run in the module’s normal test suite.
The consumer compiles only those examples and does not inherit the Skellig parent.
The daemon flag allows compilation
in environments where the Kotlin daemon directory is unavailable.

## Current behavior

Discovery creates engine → runner → feature → scenario containers. Each scenario body
step is a JUnit test. Discovery initializes no context, processors,
or plugins and executes no hooks or steps. Source information points to runner classes and
feature files. Unique IDs combine runner class, canonical resource URI, and scenario and step
positions; duplicate names remain distinct and unchanged resources retain their IDs. The
positional identity can be extended for example-row selection in the subsequent ticket.

Execution creates one fresh `SkelligTestContext` per nonempty runner execution and uses its
default scope. Synchronous body steps run sequentially. The first failed body step stops
that scenario's remaining body steps; other scenarios continue. Scenario state is cleaned
between scenarios. Context closure is attempted after success, body failure, and partial
initialization failure. Initialization failure skips the runner's feature subtrees; closure
failure fails the runner container without replacing already-reported scenario results.
An initialization failure retains a closure failure as a suppressed exception.

Feature/scenario setup and cleanup hooks,
selective unique-ID reruns, full example-row behavior, asynchronous lifecycle guarantees,
plugin/report integration, and parallel scheduling belong to later tickets. This slice
executes scenario bodies only. It introduces no coordination or restrictions between
concurrent runner classes and makes no guarantee about their shared resources.

## Tests

```sh
mvn -pl skellig-junit6-runner -am test '-Dtest=org/skellig/junit6/**/*Test' \
  -Dsurefire.failIfNoSpecifiedTests=false -Dkotlin.compiler.daemon=false
```

Tests use the public Platform launcher with real features, DSL steps, annotated step methods,
and custom runtime fixtures. They check discovery side effects, Kotlin entry points,
stable distinct identities, default-scope state, execution events, fail-fast bodies,
fresh contexts, and closure on failure. The processor/plugin construction probes run from
user configuration during execution; they do not add engine plugin support in this ticket.
