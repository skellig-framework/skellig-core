package org.skellig.runner.junit6

import org.junit.platform.commons.support.ReflectionSupport
import org.junit.platform.engine.EngineDiscoveryRequest
import org.junit.platform.engine.TestDescriptor
import org.junit.platform.engine.UniqueId
import org.junit.platform.engine.discovery.ClassNameFilter
import org.junit.platform.engine.discovery.ClassSelector
import org.junit.platform.engine.discovery.ClasspathRootSelector
import org.junit.platform.engine.discovery.PackageSelector
import org.junit.platform.engine.support.descriptor.AbstractTestDescriptor
import org.junit.platform.engine.support.descriptor.ClassSource
import org.junit.platform.engine.support.descriptor.EngineDescriptor
import org.junit.platform.engine.support.descriptor.FileSource
import org.skellig.feature.Feature
import org.skellig.feature.TestScenario
import org.skellig.feature.parser.DefaultFeatureParser
import java.io.IOException
import java.net.URISyntaxException
import java.nio.file.Path
import java.util.function.Predicate

internal class SkelligDiscovery {
    fun discover(request: EngineDiscoveryRequest, id: UniqueId): TestDescriptor {
        val engine = EngineDescriptor(id, "Skellig")
        val classes = linkedSetOf<Class<*>>()
        val annotated = Predicate<Class<*>> { it.isAnnotationPresent(SkelligTest::class.java) }
        val included = Predicate<String> { name ->
            request.getFiltersByType(ClassNameFilter::class.java).all { it.apply(name).included() }
        }
        request.getSelectorsByType(ClassSelector::class.java).forEach { classes.add(it.javaClass) }
        request.getSelectorsByType(PackageSelector::class.java).forEach {
            classes.addAll(ReflectionSupport.findAllClassesInPackage(it.packageName, annotated, included))
        }
        request.getSelectorsByType(ClasspathRootSelector::class.java).forEach {
            classes.addAll(ReflectionSupport.findAllClassesInClasspathRoot(it.classpathRoot, annotated, included))
        }
        classes.filter { annotated.test(it) }.sortedBy { it.name }
            .forEach { engine.addChild(discoverRunner(it, id)) }
        return engine
    }

    private fun discoverRunner(type: Class<*>, engineId: UniqueId): RunnerDescriptor {
        val runner = RunnerDescriptor(engineId.append("runner", type.name), type)
        val parser = DefaultFeatureParser()
        val resources = mutableSetOf<Path>()
        for (location in runner.options.features) {
            val resource = type.classLoader.getResource(location)
            require(resource != null && resource.protocol == "file") {
                "Feature location must exist on the filesystem classpath: $location"
            }
            try {
                for (feature in parser.parse(Path.of(resource.toURI()).toString())) {
                    val path = Path.of(feature.filePath).toRealPath()
                    if (!resources.add(path)) continue
                    val descriptor = FeatureDescriptor(
                        runner.uniqueId.append("feature", path.toUri().toString()), feature, path
                    )
                    // The parser returns scenario executions in source order (including expanded rows).
                    // This positional segment avoids collisions between duplicate display names.
                    feature.scenarios.orEmpty().forEachIndexed { index, scenario ->
                        descriptor.addChild(ScenarioDescriptor(
                            descriptor.uniqueId.append("scenario", index.toString()), scenario, path
                        ))
                    }
                    runner.addChild(descriptor)
                }
            } catch (error: IOException) {
                throw IllegalArgumentException("Cannot read feature location: $location", error)
            } catch (error: URISyntaxException) {
                throw IllegalArgumentException("Cannot read feature location: $location", error)
            }
        }
        return runner
    }

    class RunnerDescriptor(id: UniqueId, val runnerClass: Class<*>) :
        AbstractTestDescriptor(id, runnerClass.name, ClassSource.from(runnerClass)) {
        val options: SkelligTest = runnerClass.getAnnotation(SkelligTest::class.java)
        override fun getType() = TestDescriptor.Type.CONTAINER
    }

    class FeatureDescriptor(id: UniqueId, feature: Feature, path: Path) :
        AbstractTestDescriptor(id, feature.name, FileSource.from(path.toFile())) {
        override fun getType() = TestDescriptor.Type.CONTAINER
    }

    class ScenarioDescriptor(id: UniqueId, val scenario: TestScenario, path: Path) :
        AbstractTestDescriptor(id, scenario.name, FileSource.from(path.toFile())) {
        override fun getType() = TestDescriptor.Type.TEST
    }
}
