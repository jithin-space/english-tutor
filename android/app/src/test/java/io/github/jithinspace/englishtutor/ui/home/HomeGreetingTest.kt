package io.github.jithinspace.englishtutor.ui.home

import io.github.jithinspace.englishtutor.R
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeGreetingTest {
    @Test
    fun `morning hours say good morning`() {
        listOf(4, 9, 11).forEach { assertEquals(R.string.home_greeting_morning, greetingRes(it)) }
    }

    @Test
    fun `early afternoon says good afternoon`() {
        listOf(12, 16).forEach { assertEquals(R.string.home_greeting_afternoon, greetingRes(it)) }
    }

    @Test
    fun `evening and night say good evening`() {
        listOf(17, 23, 0, 3).forEach { assertEquals(R.string.home_greeting_evening, greetingRes(it)) }
    }
}
