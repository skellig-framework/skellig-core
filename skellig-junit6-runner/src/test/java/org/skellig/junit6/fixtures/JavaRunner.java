package org.skellig.junit6.fixtures;

import org.skellig.runner.junit6.SkelligTest;

@SkelligTest(features = {"dsl", "dsl/basic.skellig"}, testSteps = {"dsl/steps.sts"})
public class JavaRunner {
    private JavaRunner() { throw new AssertionError("Runner classes must not be instantiated"); }
}
