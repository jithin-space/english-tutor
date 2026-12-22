package io.github.jithinspace.englishtutor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TutorNameHolderTest {
    @Test
    fun `has no name until one is set, and ignores a blank one`() {
        val holder = TutorNameHolder()
        assertNull(holder.name.value)

        holder.set("  ")
        assertNull(holder.name.value)

        holder.set(" Asha ")
        assertEquals("Asha", holder.name.value)
    }

    @Test
    fun `clear forgets the name`() {
        val holder = TutorNameHolder()
        holder.set("Asha")

        holder.clear()

        assertNull(holder.name.value)
    }
}
