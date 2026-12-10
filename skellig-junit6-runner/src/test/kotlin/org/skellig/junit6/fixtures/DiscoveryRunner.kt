package org.skellig.junit6.fixtures

import org.skellig.runner.junit6.SkelligTest

@SkelligTest(features = ["dsl", "dsl/basic.skellig"], testSteps = ["dsl/steps.sts"])
class DiscoveryRunner private constructor() {
    init { error("Runner classes must not be instantiated") }
}
