package org.skellig.runner.junit6;

import org.junit.platform.engine.*;
import org.skellig.teststep.runner.context.SkelligTestContext;
import org.skellig.teststep.runner.TestStepRunner;
import org.skellig.teststep.processing.state.TestScenarioScope;
import kotlin.Unit;
import java.util.Arrays;
import java.util.Collections;

import static org.skellig.runner.junit6.SkelligDiscovery.*;

/** Discovers annotated entry points and executes their Skellig scenarios. */
public final class SkelligTestEngine implements TestEngine {
    @Override
    public String getId() { return "skellig"; }

    @Override
    public TestDescriptor discover(EngineDiscoveryRequest request, UniqueId uniqueId) {
        return new SkelligDiscovery().discover(request, uniqueId);
    }

    @Override
    public void execute(ExecutionRequest request) {
        var root = request.getRootTestDescriptor();
        var listener = request.getEngineExecutionListener();
        listener.executionStarted(root);
        for (TestDescriptor child : root.getChildren()) {
            executeRunner((RunnerDescriptor) child, listener);
        }
        listener.executionFinished(root, TestExecutionResult.successful());
    }
    private void executeRunner(RunnerDescriptor runner, EngineExecutionListener listener) {
        listener.executionStarted(runner);
        TestExecutionResult outcome = TestExecutionResult.successful();
        boolean initialized = false;
        try (SkelligTestContext context = runner.options.context().getDeclaredConstructor().newInstance()) {
            var steps = context.initialize(runner.runnerClass.getClassLoader(), Arrays.asList(runner.options.testSteps()),
                    runner.options.config().isEmpty() ? null : runner.options.config());
            initialized = true;
            for (TestDescriptor feature : runner.getChildren()) {
                listener.executionStarted(feature);
                for (TestDescriptor scenario : feature.getChildren()) {
                    executeScenario((ScenarioDescriptor) scenario, steps, context.getDefaultScope(), listener);
                }
                listener.executionFinished(feature, TestExecutionResult.successful());
            }
        } catch (Throwable failure) {
            outcome = TestExecutionResult.failed(failure);
            if (!initialized) {
                runner.getChildren().forEach(feature -> listener.executionSkipped(feature, "Skellig context initialization failed"));
            }
        }
        listener.executionFinished(runner, outcome);
    }

    private void executeScenario(ScenarioDescriptor descriptor, TestStepRunner runner,
                                 TestScenarioScope scope, EngineExecutionListener listener) {
        listener.executionStarted(descriptor);
        Throwable failure = null;
        try {
            if (descriptor.scenario.getSteps() != null) {
                for (var step : descriptor.scenario.getSteps()) {
                    var result = runner.run(step.getName(),
                            step.getParameters() == null ? Collections.emptyMap() : step.getParameters(), scope);
                    result.awaitResult();
                    // Synchronous results may already be complete; subscribe also delivers their failure.
                    result.subscribe((processedStep, response, error) -> {
                        if (error != null) throw error;
                        return Unit.INSTANCE;
                    });
                }
            }
        } catch (Throwable error) {
            failure = error;
        } finally {
            try {
                scope.getState().clean();
            } catch (Throwable cleanupError) {
                if (failure == null) failure = cleanupError;
                else failure.addSuppressed(cleanupError);
            }
        }
        listener.executionFinished(descriptor, failure == null
                ? TestExecutionResult.successful() : TestExecutionResult.failed(failure));
    }
}
