package org.skellig.runner.junit6;

import org.junit.platform.commons.support.ReflectionSupport;
import org.junit.platform.engine.*;
import org.junit.platform.engine.discovery.*;
import org.junit.platform.engine.support.descriptor.*;
import org.skellig.feature.Feature;
import org.skellig.feature.TestScenario;
import org.skellig.feature.parser.DefaultFeatureParser;

import java.net.URL;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Predicate;

final class SkelligDiscovery {
    TestDescriptor discover(EngineDiscoveryRequest request, UniqueId id) {
        var engine = new EngineDescriptor(id, "Skellig");
        Set<Class<?>> classes = new LinkedHashSet<>();
        Predicate<Class<?>> annotated = c -> c.isAnnotationPresent(SkelligTest.class);
        Predicate<String> included = name -> request.getFiltersByType(ClassNameFilter.class).stream()
                .allMatch(filter -> filter.apply(name).included());
        request.getSelectorsByType(ClassSelector.class).forEach(s -> classes.add(s.getJavaClass()));
        request.getSelectorsByType(PackageSelector.class).forEach(s -> classes.addAll(
                ReflectionSupport.findAllClassesInPackage(s.getPackageName(), annotated, included)));
        request.getSelectorsByType(ClasspathRootSelector.class).forEach(s -> classes.addAll(
                ReflectionSupport.findAllClassesInClasspathRoot(s.getClasspathRoot(), annotated, included)));
        classes.stream().filter(annotated).sorted(Comparator.comparing(Class::getName))
                .forEach(type -> engine.addChild(discoverRunner(type, id)));
        return engine;
    }

    private RunnerDescriptor discoverRunner(Class<?> type, UniqueId engineId) {
        var runner = new RunnerDescriptor(engineId.append("runner", type.getName()), type);
        var parser = new DefaultFeatureParser();
        Set<Path> resources = new HashSet<>();
        for (String location : runner.options.features()) {
            URL resource = type.getClassLoader().getResource(location);
            if (resource == null || !resource.getProtocol().equals("file")) {
                throw new IllegalArgumentException("Feature location must exist on the filesystem classpath: " + location);
            }
            try {
                for (Feature feature : parser.parse(Path.of(resource.toURI()).toString())) {
                    Path path = Path.of(feature.getFilePath()).toRealPath();
                    if (!resources.add(path)) continue;
                    var descriptor = new FeatureDescriptor(runner.getUniqueId().append("feature", path.toUri().toString()), feature, path);
                    List<TestScenario> scenarios = feature.getScenarios();
                    if (scenarios != null) {
                        for (int index = 0; index < scenarios.size(); index++) {
                            // The parser returns scenario executions in source order (including expanded rows).
                            // This positional segment avoids collisions between duplicate display names.
                            descriptor.addChild(new ScenarioDescriptor(descriptor.getUniqueId().append("scenario", Integer.toString(index)),
                                    scenarios.get(index), path));
                        }
                    }
                    runner.addChild(descriptor);
                }
            } catch (java.io.IOException | java.net.URISyntaxException e) {
                throw new IllegalArgumentException("Cannot read feature location: " + location, e);
            }
        }
        return runner;
    }

    static final class RunnerDescriptor extends AbstractTestDescriptor {
        final Class<?> runnerClass;
        final SkelligTest options;
        RunnerDescriptor(UniqueId id, Class<?> runnerClass) {
            super(id, runnerClass.getName(), ClassSource.from(runnerClass));
            this.runnerClass = runnerClass;
            this.options = runnerClass.getAnnotation(SkelligTest.class);
        }
        @Override public Type getType() { return Type.CONTAINER; }
    }

    static final class FeatureDescriptor extends AbstractTestDescriptor {
        FeatureDescriptor(UniqueId id, Feature feature, Path path) {
            super(id, feature.getName(), FileSource.from(path.toFile()));
        }
        @Override public Type getType() { return Type.CONTAINER; }
    }

    static final class ScenarioDescriptor extends AbstractTestDescriptor {
        final TestScenario scenario;
        ScenarioDescriptor(UniqueId id, TestScenario scenario, Path path) {
            super(id, scenario.getName(), FileSource.from(path.toFile()));
            this.scenario = scenario;
        }
        @Override public Type getType() { return Type.TEST; }
    }
}
