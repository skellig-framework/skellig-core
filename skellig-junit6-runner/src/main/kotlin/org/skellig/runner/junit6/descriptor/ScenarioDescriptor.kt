package org.skellig.runner.junit6.descriptor

import org.junit.platform.engine.TestDescriptor
import org.junit.platform.engine.UniqueId
import org.junit.platform.engine.support.descriptor.AbstractTestDescriptor
import org.junit.platform.engine.support.descriptor.FileSource
import org.skellig.feature.TestScenario
import java.nio.file.Path

class ScenarioDescriptor(id: UniqueId, val scenario: TestScenario, path: Path) :
        AbstractTestDescriptor(id, scenario.name, FileSource.from(path.toFile())) {

        init {
            scenario.steps.orEmpty().forEachIndexed { index, step ->
                addChild(TestStepDescriptor(id.append("step", index.toString()), step, path))
            }
        }

        override fun getType() = TestDescriptor.Type.CONTAINER
    }