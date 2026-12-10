package org.skellig.runner.junit6;

import org.junit.platform.commons.annotation.Testable;
import org.skellig.teststep.runner.context.SkelligTestContext;
import java.lang.annotation.*;

/** A class entry point for Skellig feature discovery and execution. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@Testable
public @interface SkelligTest {
    String[] features();
    String[] testSteps();
    String config() default "";
    Class<? extends SkelligTestContext> context() default SkelligTestContext.class;
    String[] includeTags() default {};
    String[] excludeTags() default {"@Ignore"};
}
