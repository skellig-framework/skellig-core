package org.skellig.runner.junit6.descriptor

import org.junit.platform.engine.TestDescriptor
import org.junit.platform.engine.UniqueId
import org.junit.platform.engine.support.descriptor.AbstractTestDescriptor
import org.junit.platform.engine.support.descriptor.FileSource
import org.skellig.feature.TestStep
import java.nio.file.Path

class TestStepDescriptor(id: UniqueId, val step: TestStep, path: Path) :
        AbstractTestDescriptor(id, step.name, FileSource.from(path.toFile())) {

        override fun getType() = TestDescriptor.Type.TEST
    }