package org.skellig.runner.junit6

import org.junit.platform.commons.annotation.Testable
import org.skellig.teststep.runner.context.SkelligTestContext
import java.lang.annotation.Inherited
import kotlin.reflect.KClass

/** A class entry point for Skellig feature discovery and execution. */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
@Inherited
@Testable
annotation class SkelligTest(
    val features: Array<String>,
    val testSteps: Array<String>,
    val config: String = "",
    val context: KClass<out SkelligTestContext> = SkelligTestContext::class,
    val includeTags: Array<String> = [],
    val excludeTags: Array<String> = ["@Ignore"]
)
