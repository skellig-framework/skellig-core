package org.skellig.junit6.probes

import org.skellig.feature.event.SkelligTestEventDispatcher
import org.skellig.feature.hook.annotation.BeforeTestScenario
import org.skellig.plugin.SkelligPlugin
import org.skellig.teststep.processing.model.TestStep
import org.skellig.teststep.processing.model.factory.TestStepFactory
import org.skellig.teststep.processing.processor.TestStepProcessor
import org.skellig.teststep.processing.processor.config.*
import org.skellig.teststep.reader.value.expression.ValueExpression

object Infrastructure {
    val events = mutableListOf<String>()
}

// A user-supplied processor config can acquire resources and construct plugins.
// Neither the config nor those resources may be initialized while discovering tests.
class ProbeConfig : TestStepProcessorConfig<ProbeStep> {
    override fun config(details: TestStepProcessorConfigDetails): ConfiguredTestStepProcessorDetails<ProbeStep> {
        ProbePlugin()
        return ConfiguredTestStepProcessorDetails(ProbeProcessor(), ProbeFactory())
    }
}

class ProbePlugin : SkelligPlugin {
    init { Infrastructure.events.add("plugin") }
    override fun init(eventDispatcher: SkelligTestEventDispatcher) = Unit
    override fun getName() = "discovery-probe"
}

class ProbeStep(override val name: String) : TestStep

class ProbeProcessor : TestStepProcessor<ProbeStep> {
    init { Infrastructure.events.add("processor") }
    override fun process(testStep: ProbeStep): TestStepProcessor.TestStepRunResult {
        Infrastructure.events.add("step")
        return TestStepProcessor.TestStepRunResult(testStep).apply { notify(null, null) }
    }
    override fun getTestStepClass() = ProbeStep::class.java
    override fun close() { Infrastructure.events.add("processor closed") }
}

class ProbeFactory : TestStepFactory<ProbeStep> {
    override fun isConstructableFrom(rawTestStep: Map<ValueExpression, ValueExpression?>) = true
    override fun create(testStepName: String, rawTestStep: Map<ValueExpression, ValueExpression?>,
                        parameters: Map<String, Any?>) = ProbeStep(testStepName)
}

class ProbeHooks {
    @BeforeTestScenario
    fun before() { Infrastructure.events.add("hook") }
}
