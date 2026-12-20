package org.skellig.runner.junit6.descriptor

import org.junit.platform.engine.TestDescriptor
import org.junit.platform.engine.UniqueId
import org.junit.platform.engine.support.descriptor.AbstractTestDescriptor
import org.junit.platform.engine.support.descriptor.ClassSource
import org.skellig.runner.junit6.SkelligTest

class RunnerDescriptor(id: UniqueId, val runnerClass: Class<*>) :
        AbstractTestDescriptor(id, runnerClass.name, ClassSource.from(runnerClass)) {

        val options: SkelligTest = runnerClass.getAnnotation(SkelligTest::class.java)

        override fun getType() = TestDescriptor.Type.CONTAINER
    }