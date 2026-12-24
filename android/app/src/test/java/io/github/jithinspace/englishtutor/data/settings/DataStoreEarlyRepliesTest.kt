package io.github.jithinspace.englishtutor.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreEarlyRepliesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `faster replies are on until the learner switches them off`() =
        runTest {
            val dataStore =
                PreferenceDataStoreFactory.create(scope = backgroundScope) {
                    File(folder.root, "settings.preferences_pb")
                }
            val earlyReplies = DataStoreEarlyReplies(dataStore)
            assertTrue(earlyReplies.isEnabled())

            earlyReplies.setEnabled(false)

            assertFalse(earlyReplies.isEnabled())
        }
}
