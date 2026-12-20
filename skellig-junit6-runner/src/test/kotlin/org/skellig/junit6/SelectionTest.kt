package org.skellig.junit6

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.platform.commons.JUnitException
import org.junit.platform.engine.discovery.DiscoverySelectors.selectClass
import org.junit.platform.launcher.EngineFilter.includeEngines
import org.junit.platform.launcher.TestPlan
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder.request
import org.junit.platform.launcher.core.LauncherFactory
import org.junit.platform.launcher.listeners.SummaryGeneratingListener
import org.skellig.runner.junit6.SkelligTest

class SelectionTest {
    private val launcher = LauncherFactory.create()

    private fun selection(vararg runners: Class<*>) = request()
        .selectors(runners.map { selectClass(it) })
        .filters(includeEngines("skellig")).build()

    private fun TestPlan.scenariosByRunner() = getChildren(roots.single()).associate { runner ->
        val feature = getChildren(runner).single()
        runner.displayName to getChildren(feature).map { it.displayName }
    }

    @Test
    fun `overlapping resources are selected once per runner using inherited and local tags`() {
        val plan = launcher.discover(selection(FastRunner::class.java, SuiteRunner::class.java))
        val runners = plan.scenariosByRunner()
        assertEquals(listOf("Quick", "Row blue"), runners[FastRunner::class.java.name])
        assertEquals(listOf("Quick", "Row red"), runners[SuiteRunner::class.java.name])

        val summary = SummaryGeneratingListener()
        launcher.execute(plan, summary)
        assertEquals(4, summary.summary.testsSucceededCount, summary.summary.failures.toString())
        assertEquals(0, summary.summary.testsSkippedCount)
        assertEquals(0, summary.summary.totalFailureCount)
    }

    @Test
    fun `properties replace annotation lists and empty values clear them`() {
        fun scenarios() = launcher.discover(selection(FastRunner::class.java)).scenariosByRunner().values.single()

        withProperties("skellig.includeTags" to "@Red, @Fast", "skellig.excludeTags" to "@Red") {
            assertEquals(listOf("Quick", "Ignored"), scenarios())
        }
        withProperties("skellig.includeTags" to "", "skellig.excludeTags" to "") {
            assertEquals(listOf("Quick", "Ignored", "Row blue", "Row red"), scenarios())
        }
    }

    @Test
    fun `no matching scenarios leaves no feature or runtime work`() {
        DiscoveryContext.instances.clear()
        val summary = SummaryGeneratingListener()
        withProperties("skellig.includeTags" to "@Absent") {
            val plan = launcher.discover(selection(InfrastructureRunner::class.java))
            assertTrue(plan.roots.all { plan.getChildren(it).isEmpty() })
            launcher.execute(plan, summary)
        }
        assertEquals(0, summary.summary.testsFoundCount)
        assertEquals(0, summary.summary.totalFailureCount)
        assertTrue(DiscoveryContext.instances.isEmpty())
    }

    private fun withProperties(vararg values: Pair<String, String>, test: () -> Unit) {
        val previous = values.associate { (key, value) -> key to System.setProperty(key, value) }
        try {
            test()
        } finally {
            previous.forEach { (key, value) ->
                if (value == null) System.clearProperty(key) else System.setProperty(key, value)
            }
        }
    }

    @Test
    fun `config path is resolved when the custom context starts`() {
        DiscoveryContext.instances.clear()
        val plan = launcher.discover(selection(ConfigRunner::class.java))
        assertTrue(DiscoveryContext.instances.isEmpty())

        val summary = SummaryGeneratingListener()
        withProperties("selection.config" to "infrastructure") {
            launcher.execute(plan, summary)
        }
        assertEquals(1, summary.summary.testsSucceededCount, summary.summary.failures.toString())
        val config = DiscoveryContext.instances.single().config!!
        assertEquals("org.skellig.junit6.probes", config.getString("packageToScan"))
        assertEquals(System.getProperty("java.version"), config.getString("java.version"))
    }

    @Test
    fun `discovery identifies missing resources and malformed files inside directories`() {
        fun failure(runner: Class<*>): String {
            val error = assertThrows(JUnitException::class.java) { launcher.discover(selection(runner)) }
            return generateSequence<Throwable>(error) { it.cause }.joinToString { it.message.orEmpty() }
        }
        assertTrue(failure(MissingRunner::class.java).contains("missing.sf"))
        val malformed = failure(MalformedRunner::class.java)
        assertTrue(malformed.contains("broken.sf"), malformed)
        assertTrue(malformed.contains("line 2"), malformed)
    }
}

@SkelligTest(features = ["selection", "selection/tagged.sfeature"], testSteps = ["org.skellig.junit6.steps"],
    includeTags = ["@Fast", "@Blue"])
class FastRunner

@SkelligTest(features = ["selection/tagged.sfeature"], testSteps = ["org.skellig.junit6.steps"],
    includeTags = ["@Suite"], excludeTags = ["@Ignore", "@Blue"])
class SuiteRunner

@SkelligTest(features = ["infrastructure.sf"], testSteps = ["infrastructure.sts"],
    config = "\${selection.config}.conf", context = DiscoveryContext::class)
class ConfigRunner

@SkelligTest(features = ["missing.sf"], testSteps = [])
class MissingRunner

@SkelligTest(features = ["invalid"], testSteps = [])
class MalformedRunner
