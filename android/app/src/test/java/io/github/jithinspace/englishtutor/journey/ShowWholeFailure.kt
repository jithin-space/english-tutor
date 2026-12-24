package io.github.jithinspace.englishtutor.journey

import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Journey tests fail in ways the build log cuts short (a stray error on another thread is only attached to the
 * failure as "suppressed", which Gradle does not print). This outermost rule rethrows the failure with every
 * suppressed error and cause written out in the message, so the CI log has the real reason.
 */
internal class ShowWholeFailure : TestRule {
    override fun apply(
        base: Statement,
        description: Description,
    ): Statement =
        object : Statement() {
            override fun evaluate() {
                try {
                    base.evaluate()
                } catch (error: Throwable) {
                    throw AssertionError("${error.message}\n\nFull failure:\n${error.stackTraceToString()}", error)
                }
            }
        }
}
