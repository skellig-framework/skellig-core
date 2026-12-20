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
import org.skellig.feature.Feature
import org.skellig.feature.metadata.TagsFilter
import org.skellig.feature.parser.DefaultFeatureParser
import org.skellig.runner.junit6.descriptor.FeatureDescriptor
import org.skellig.runner.junit6.descriptor.RunnerDescriptor
import org.skellig.runner.junit6.descriptor.ScenarioDescriptor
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
            .map { discoverRunner(it, id) }
            .filter { it.children.isNotEmpty() }
            .forEach(engine::addChild)
        return engine
    }

    private fun discoverRunner(type: Class<*>, engineId: UniqueId): RunnerDescriptor {
        val runner = RunnerDescriptor(engineId.append(RUNNER, type.name), type)
        val parser = DefaultFeatureParser()
        val tags = TagsFilter(
            readTags("skellig.includeTags", runner.options.includeTags),
            readTags("skellig.excludeTags", runner.options.excludeTags)
        )
        val processedPaths = mutableSetOf<Path>()
        for (featureLocation in runner.options.features) {
            val resource = type.classLoader.getResource(featureLocation)
            require(resource != null && resource.protocol == FILE) {
                "Feature must exist on the filesystem classpath: $featureLocation"
            }
            // Parse one file at a time so directory errors identify the offending file.
            for (file in Path.of(resource.toURI()).toFile().walk().filter { it.isFile }) {
                val path = file.toPath().toRealPath()
                if (path !in processedPaths) {
                    val feature = try {
                        parser.parse(file.path).singleOrNull() ?: continue
                    } catch (error: Exception) {
                        throw IllegalArgumentException("Failed to parse feature '$path': ${error.message}", error)
                    }
                    processedPaths.add(path)
                    addFeature(runner, feature, path, tags)
                }
            }
        }
        return runner
    }

    private fun readTags(property: String, defaults: Array<String>): Set<String> =
        System.getProperty(property)?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()
            ?: defaults.toSet()

    private fun addFeature(runner: RunnerDescriptor, feature: Feature, path: Path, tags: TagsFilter) {
        val descriptor = FeatureDescriptor(runner.uniqueId.append(FEATURE, path.toUri().toString()), feature, path)
        // Keep source positions stable when filtering scenarios and expanded example rows.
        feature.scenarios.orEmpty().forEachIndexed { index, scenario ->
            if (tags.checkTagsAreIncluded(scenario.tags)) {
                val id = descriptor.uniqueId.append(SCENARIO, index.toString())
                descriptor.addChild(ScenarioDescriptor(id, scenario, path))
            }
        }
        if (descriptor.children.isNotEmpty()) runner.addChild(descriptor)
    }
}
