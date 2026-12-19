package org.skellig.runner.junit6.descriptor

import org.junit.platform.engine.TestDescriptor
import org.junit.platform.engine.UniqueId
import org.junit.platform.engine.support.descriptor.AbstractTestDescriptor
import org.junit.platform.engine.support.descriptor.FileSource
import org.skellig.feature.Feature
import java.nio.file.Path

class FeatureDescriptor(id: UniqueId, feature: Feature, path: Path) :
        AbstractTestDescriptor(id, feature.name, FileSource.from(path.toFile())) {

        override fun getType() = TestDescriptor.Type.CONTAINER
    }