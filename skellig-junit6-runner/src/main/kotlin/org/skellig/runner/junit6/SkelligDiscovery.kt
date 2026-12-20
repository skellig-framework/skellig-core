package org.skellig.runner.junit6

import org.junit.platform.commons.support.ReflectionSupport
import org.junit.platform.engine.EngineDiscoveryRequest
import org.junit.platform.engine.TestDescriptor
import org.junit.platform.engine.UniqueId
import org.junit.platform.engine.discovery.ClassNameFilter
import org.junit.platform.engine.discovery.ClassSelector
import org.junit.platform.engine.discovery.ClasspathRootSelector
import org.junit.platform.engine.discovery.PackageSelector
import org.junit.platform.engine.support.descriptor.EngineDescriptor
import org.skellig.feature.parser.DefaultFeatureParser
import org.skellig.runner.junit6.descriptor.FeatureDescriptor
import org.skellig.runner.junit6.descriptor.RunnerDescriptor
import org.skellig.runner.junit6.descriptor.ScenarioDescriptor
import java.net.URL
import java.nio.file.Path
import java.util.function.Predicate

internal class SkelligDiscovery {

    companion object {
        private const val FEATURE = "feature"
        private const val SCENARIO = "scenario"
        private const val SKELLIG = "Skellig"
        private const val RUNNER = "runner"
        private const val FILE = "file"
    }

    fun discover(request: EngineDiscoveryRequest, id: UniqueId): TestDescriptor {
        val engine = EngineDescriptor(id, SKELLIG)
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
        val runner = RunnerDescriptor(engineId.append(RUNNER, type.name), type)
        val parser = DefaultFeatureParser()
        val processedPaths = mutableSetOf<Path>()
        for (featureLocation in runner.options.features) {
            val resource = type.classLoader.getResource(featureLocation)
            require(resource != null && resource.protocol == FILE) {
                "Feature must exist on the filesystem classpath: $featureLocation"
            }
            addFeature(parser, resource, processedPaths, runner)
        }
        return runner
    }

    private fun addFeature(
        parser: DefaultFeatureParser,
        resource: URL,
        resources: MutableSet<Path>,
        runner: RunnerDescriptor
    ) {
        for (feature in parser.parse(Path.of(resource.toURI()).toString())) {
            val path = Path.of(feature.filePath).toRealPath()
            if (resources.add(path)) {
                val descriptor = FeatureDescriptor(
                    runner.uniqueId.append(FEATURE, path.toUri().toString()), feature, path
                )
                // The parser returns scenario executions in source order (including expanded rows).
                // This positional segment avoids collisions between duplicate display names.
                feature.scenarios.orEmpty().forEachIndexed { index, scenario ->
                    descriptor.addChild(
                        ScenarioDescriptor(
                            descriptor.uniqueId.append(SCENARIO, index.toString()), scenario, path
                        )
                    )
                }
                runner.addChild(descriptor)
            }
        }
    }
}
