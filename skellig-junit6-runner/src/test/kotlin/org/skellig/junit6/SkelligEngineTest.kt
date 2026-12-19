package org.skellig.junit6

import org.skellig.runner.junit6.SkelligTest

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.platform.engine.TestExecutionResult
import org.junit.platform.launcher.TestExecutionListener
import org.junit.platform.launcher.TestIdentifier
import org.junit.platform.launcher.listeners.SummaryGeneratingListener
import org.skellig.junit6.steps.StepDefinitions
import org.junit.platform.engine.discovery.DiscoverySelectors.selectClass
import org.junit.platform.engine.discovery.DiscoverySelectors.selectPackage
import org.junit.platform.engine.discovery.DiscoverySelectors.selectClasspathRoots
import org.junit.platform.engine.discovery.ClassNameFilter.includeClassNamePatterns
import java.nio.file.Path
import org.junit.platform.launcher.EngineFilter.includeEngines
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder.request
import org.junit.platform.launcher.core.LauncherFactory
import org.skellig.teststep.runner.context.SkelligTestContext

class SkelligEngineTest {
    @Test
    fun `empty features do not construct a context`() {
        DiscoveryContext.constructed = false
        val summary = SummaryGeneratingListener()
        LauncherFactory.create().execute(request().selectors(selectClass(EmptyRunner::class.java))
            .filters(includeEngines("skellig")).build(), summary)
        assertEquals(0, summary.summary.testsFoundCount)
        assertEquals(0, summary.summary.totalFailureCount)
        assertFalse(DiscoveryContext.constructed)
    }

    @Test
    fun `closure failure fails the runner while preserving successful scenario results`() {
        val summary = SummaryGeneratingListener()
        LauncherFactory.create().execute(request().selectors(selectClass(FailingCloseRunner::class.java))
            .filters(includeEngines("skellig")).build(), summary)
        assertEquals(4, summary.summary.testsSucceededCount)
        assertEquals(1, summary.summary.containersFailedCount)
        assertEquals("closure failed", summary.summary.failures.single().exception.message)
    }

    @Test
    fun `discovery has no processor plugin step or hook effects`() {
        org.skellig.junit6.probes.Infrastructure.events.clear()
        DiscoveryContext.constructed = false
        val launcher = LauncherFactory.create()
        val selection = request().selectors(selectClass(InfrastructureRunner::class.java))
            .filters(includeEngines("skellig")).build()
        val plan = launcher.discover(selection)
        assertTrue(org.skellig.junit6.probes.Infrastructure.events.isEmpty())
        assertFalse(DiscoveryContext.constructed)
        val summary = SummaryGeneratingListener()
        launcher.execute(plan, summary)
        assertEquals(1, summary.summary.testsSucceededCount, summary.summary.failures.toString())
        assertEquals(listOf("plugin", "processor", "step", "processor closed"), org.skellig.junit6.probes.Infrastructure.events)
        assertTrue(DiscoveryContext.constructed)
    }

    @Test
    fun `Runners discover through class package and classpath selectors and execute DSL steps`() {
        val runnerClass = Class.forName("org.skellig.junit6.fixtures.DiscoveryRunner")
        val launcher = LauncherFactory.create()
        val selections = listOf(
            listOf(selectClass(runnerClass)),
            listOf(selectPackage("org.skellig.junit6.fixtures")),
            selectClasspathRoots(setOf(Path.of(runnerClass.protectionDomain.codeSource.location.toURI())))
        )
        val identities = selections.map { selectors ->
            val selection = request().selectors(selectors).filters(includeEngines("skellig"),
                includeClassNamePatterns("org\\.skellig\\.junit6\\.fixtures\\.DiscoveryRunner")).build()
            val plan = launcher.discover(selection)
            val tests = plan.roots.flatMap { plan.getDescendants(it) }.filter { it.isTest }
            assertEquals(listOf("Save value", "Check value", "Save value", "Check value"), tests.map { it.displayName })
            assertEquals(4, tests.map { it.uniqueId }.distinct().size)
            val summary = SummaryGeneratingListener()
            launcher.execute(plan, summary)
            assertEquals(4, summary.summary.testsSucceededCount, summary.summary.failures.toString())
            assertEquals(0, summary.summary.totalFailureCount)
            tests.map { it.uniqueId }
        }
        assertEquals(identities[0], identities[1])
        assertEquals(identities[0], identities[2])
    }

    @Test
    fun `initialization failure skips scenarios and still attempts context closure`() {
        StepDefinitions.events.clear()
        val summary = SummaryGeneratingListener()
        LauncherFactory.create().execute(request().selectors(selectClass(InvalidConfigRunner::class.java))
            .filters(includeEngines("skellig")).build(), summary)
        assertEquals(0, summary.summary.testsStartedCount)
        assertEquals(4, summary.summary.testsSkippedCount)
        assertEquals(1, summary.summary.containersFailedCount)
        val failure = summary.summary.failures.single().exception
        assertTrue(failure.message!!.contains("does not exist"))
        assertEquals("closure failed", failure.suppressed.single().message)
        assertEquals(listOf("closed"), StepDefinitions.events)
    }

    @Test
    fun `executes sequential bodies and closes a fresh context even after failure`() {
        StepDefinitions.events.clear()
        DiscoveryContext.instances.clear()
        val launcher = LauncherFactory.create()
        val selection = request().selectors(selectClass(KotlinRunner::class.java))
            .filters(includeEngines("skellig")).build()
        repeat(2) {
            val summary = SummaryGeneratingListener()
            val events = mutableListOf<Pair<Boolean, TestIdentifier>>()
            val lifecycle = object : TestExecutionListener {
                override fun executionStarted(id: TestIdentifier) {
                    events.add(true to id)
                }
                override fun executionFinished(id: TestIdentifier, result: TestExecutionResult) {
                    events.add(false to id)
                }
            }
            launcher.execute(selection, summary, lifecycle)
            assertEquals(3, summary.summary.testsStartedCount)
            assertEquals(2, summary.summary.testsSucceededCount)
            assertEquals(1, summary.summary.testsSkippedCount)
            assertEquals(1, summary.summary.containersFailedCount)
            assertEquals(1, summary.summary.testsFailedCount)
            val active = mutableSetOf<String>()
            val finished = mutableSetOf<String>()
            for ((started, id) in events) {
                if (started) {
                    id.parentId.ifPresent { assertTrue(it in active, "Parent must start first") }
                    assertTrue(active.add(id.uniqueId), "Each descriptor starts once")
                } else {
                    assertFalse(active.any { it.startsWith(id.uniqueId + "/") }, "Children must finish first")
                    assertTrue(active.remove(id.uniqueId), "Each descriptor must be started")
                    assertTrue(finished.add(id.uniqueId), "Each descriptor finishes once")
                }
            }
            assertEquals(8, finished.size)
            assertTrue(active.isEmpty())
            assertTrue(summary.summary.failures.all { it.exception.stackTraceToString().contains("deliberate failure") })
        }
        assertEquals(listOf("first", "second", "failure", "closed", "first", "second", "failure", "closed"), StepDefinitions.events)
        assertEquals(2, DiscoveryContext.instances.size)
        assertNotSame(DiscoveryContext.instances[0], DiscoveryContext.instances[1])
    }

    @Test
    fun `discovers scenarios without starting the runtime`() {
        DiscoveryContext.constructed = false
        val launcher = LauncherFactory.create()
        val selection = request().selectors(selectClass(KotlinRunner::class.java))
            .filters(includeEngines("skellig")).build()
        val plan = launcher.discover(selection)
        val engine = plan.roots.single()
        val runner = plan.getChildren(engine).single()
        val feature = plan.getChildren(runner).single()
        assertEquals("Basic feature", feature.displayName)
        assertTrue(listOf(engine, runner, feature).all { it.isContainer && !it.isTest })
        assertEquals(listOf("Passing scenario", "Failing scenario"), plan.getChildren(feature).map { it.displayName })
        val scenarios = plan.getChildren(feature)
        assertTrue(scenarios.all { it.isContainer && !it.isTest })
        assertEquals(listOf("Record first", "Record second", "Fail now", "Must not run"),
            scenarios.flatMap { plan.getChildren(it) }.map { it.displayName })
        assertTrue(scenarios.flatMap { plan.getChildren(it) }
            .all { it.isTest && !it.isContainer && plan.getChildren(it).isEmpty() })
        assertFalse(DiscoveryContext.constructed)
    }
}

@SkelligTest(features = ["basic.sf"], testSteps = ["org.skellig.junit6.steps"], context = DiscoveryContext::class)
class KotlinRunner

class DiscoveryContext : SkelligTestContext() {
    init { constructed = true; instances.add(this) }
    override fun close() {
        try { super.close() } finally { StepDefinitions.events.add("closed") }
    }
    companion object {
        var constructed = false
        val instances = mutableListOf<DiscoveryContext>()
    }
}

@SkelligTest(features = ["basic.sf"], testSteps = [], config = "missing.conf", context = FailingCloseContext::class)
class InvalidConfigRunner

class FailingCloseContext : SkelligTestContext() {
    override fun close() {
        super.close()
        StepDefinitions.events.add("closed")
        error("closure failed")
    }
}

@SkelligTest(features = ["infrastructure.sf"], testSteps = ["infrastructure.sts", "org.skellig.junit6.probes"],
    config = "infrastructure.conf", context = DiscoveryContext::class)
class InfrastructureRunner

@SkelligTest(features = ["empty.sf"], testSteps = [], context = DiscoveryContext::class)
class EmptyRunner

@SkelligTest(features = ["dsl"], testSteps = ["dsl"], context = FailingCloseContext::class)
class FailingCloseRunner
