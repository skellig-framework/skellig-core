package org.skellig.junit6.steps

import org.skellig.teststep.runner.annotation.TestStep
import org.skellig.teststep.processing.state.TestScenarioScope

class StepDefinitions {
    @TestStep(name = "Record first")
    fun first(scope: TestScenarioScope) {
        check(scope.id == TestScenarioScope.DEFAULT_ID)
        check(scope.state.get("marker") == null)
        scope.state.set("marker", "first")
        events.add("first")
    }

    @TestStep(name = "Record second")
    fun second(scope: TestScenarioScope) {
        check(scope.state.get("marker") == "first")
        events.add("second")
    }

    @TestStep(name = "Fail now")
    fun fail(scope: TestScenarioScope) {
        check(scope.state.get("marker") == null) { "Scenario state was not released" }
        events.add("failure")
        error("deliberate failure")
    }

    @TestStep(name = "Must not run")
    fun unreachable() { events.add("unreachable") }

    companion object { val events = mutableListOf<String>() }
}
