package org.skellig.runner.junit6

import org.junit.platform.engine.EngineDiscoveryRequest
import org.junit.platform.engine.EngineExecutionListener
import org.junit.platform.engine.ExecutionRequest
import org.junit.platform.engine.TestDescriptor
import org.junit.platform.engine.TestEngine
import org.junit.platform.engine.TestExecutionResult
import org.junit.platform.engine.UniqueId
import org.skellig.feature.TestStep
import org.skellig.runner.junit6.descriptor.RunnerDescriptor
import org.skellig.runner.junit6.descriptor.ScenarioDescriptor
import org.skellig.runner.junit6.descriptor.TestStepDescriptor
import org.skellig.teststep.processing.state.TestScenarioScope
import org.skellig.teststep.runner.TestStepRunner

/** Discovers annotated entry points and executes their Skellig scenarios. */
class SkelligTestEngine : TestEngine {
    override fun getId() = "skellig"

    private val skelligTestDiscovery = SkelligDiscovery()

    override fun discover(request: EngineDiscoveryRequest, uniqueId: UniqueId): TestDescriptor =
        skelligTestDiscovery.discover(request, uniqueId)

    override fun execute(request: ExecutionRequest) {
        val root = request.rootTestDescriptor
        val listener = request.engineExecutionListener
        listener.executionStarted(root)
        root.children.forEach { executeRunner(it as RunnerDescriptor, listener) }
        listener.executionFinished(root, TestExecutionResult.successful())
    }

    private fun executeRunner(runner: RunnerDescriptor, listener: EngineExecutionListener) {
        listener.executionStarted(runner)
        var outcome = TestExecutionResult.successful()
        var initialized = false
        try {
            runner.options.context.java.getDeclaredConstructor().newInstance().use { context ->
                val steps = context.initialize(
                    runner.runnerClass.classLoader,
                    runner.options.testSteps.toList(),
                    resolveConfigPath(runner.options.config)
                )
                initialized = true
                for (feature in runner.children) {
                    listener.executionStarted(feature)
                    feature.children.forEach {
                        executeScenario(it as ScenarioDescriptor, steps, context.getDefaultScope(), listener)
                    }
                    listener.executionFinished(feature, TestExecutionResult.successful())
                }
            }
        } catch (failure: Throwable) {
            outcome = TestExecutionResult.failed(failure)
            if (!initialized) {
                runner.children.forEach {
                    listener.executionSkipped(it, "Skellig context initialization failed")
                }
            }
        }
        listener.executionFinished(runner, outcome)
    }

    private fun resolveConfigPath(path: String): String? {
        val key = path.substringAfter("\${", "").substringBefore("}")
        val resolved = if (key.isEmpty()) path else path.replace("\${$key}", System.getProperty(key, ""))
        return resolved.takeIf { it.isNotBlank() }
    }

    private fun executeScenario(
        descriptor: ScenarioDescriptor,
        runner: TestStepRunner,
        scope: TestScenarioScope,
        listener: EngineExecutionListener
    ) {
        listener.executionStarted(descriptor)
        var failure: Throwable? = null
        try {
            for (child in descriptor.children) {
                if (failure != null) {
                    listener.executionSkipped(child, "Previous test step failed")
                } else {
                    val step = (child as TestStepDescriptor).step
                    listener.executionStarted(child)
                    try {
                        executeTestStep(runner, step, scope)
                        listener.executionFinished(child, TestExecutionResult.successful())
                    } catch (error: Throwable) {
                        failure = error
                        listener.executionFinished(child, TestExecutionResult.failed(error))
                    }
                }
            }
        } catch (error: Throwable) {
            failure = error
        } finally {
            try {
                scope.state.clean()
            } catch (cleanupError: Throwable) {
                if (failure == null) failure = cleanupError
                else failure.addSuppressed(cleanupError)
            }
        }
        listener.executionFinished(
            descriptor,
            failure?.let { TestExecutionResult.failed(it) } ?: TestExecutionResult.successful())
    }

    private fun executeTestStep(runner: TestStepRunner, step: TestStep, scope: TestScenarioScope) {
        val result = runner.run(step.name, step.parameters.orEmpty(), scope)
        result.awaitResult()
        // Synchronous results may already be complete; subscribe also delivers their failure.
        result.subscribe { _, _, error -> if (error != null) throw error }
    }
}
