package io.github.jithinspace.englishtutor.speechtest

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/** Throwaway screen to try the phone's speech recognisers (not for merging, not part of a release). */
class SpeechTestActivity : ComponentActivity() {
    private lateinit var tester: SpeechTester

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tester = SpeechTester(this)
        setContent { MaterialTheme { SpeechTestScreen(tester) } }
    }

    override fun onDestroy() {
        tester.destroy()
        super.onDestroy()
    }
}

private val SENTENCES =
    listOf(
        "Yesterday I go to the beach.",
        "Um, I think, uh, we should start tomorrow.",
        "I was going, I went to the office.",
        "We are working on FOSS geospatial tools.",
    )

@Composable
private fun SpeechTestScreen(tester: SpeechTester) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    Column(
        modifier =
            Modifier
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Speech test (throwaway)", style = MaterialTheme.typography.headlineSmall)
        Text("Say these as written, on purpose, with the mistakes:")
        SENTENCES.forEach { Text("• $it") }
        Text("Recogniser", style = MaterialTheme.typography.titleMedium)
        tester.options.forEach { option ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .selectable(selected = option == tester.chosen, role = Role.RadioButton) {
                            tester.chosen = option
                        },
            ) {
                RadioButton(selected = option == tester.chosen, onClick = null)
                Text(option.label, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Text(privacyNote(tester.chosen), color = MaterialTheme.colorScheme.error)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Switch(
                checked = tester.ownAudio,
                onCheckedChange = { tester.ownAudio = it },
                enabled = tester.canFeedOwnAudio,
            )
            Text(
                if (tester.canFeedOwnAudio) {
                    "Feed our own recorded audio to the recogniser"
                } else {
                    "Feeding our own audio needs Android 13 or later: the recogniser uses the microphone itself"
                },
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(MaterialTheme.colorScheme.primary)
                    .pointerInput(tester.chosen, tester.ownAudio) {
                        detectTapGestures(
                            onPress = {
                                val allowed =
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                        PackageManager.PERMISSION_GRANTED
                                if (allowed) {
                                    tester.press()
                                    tryAwaitRelease()
                                    tester.release()
                                } else {
                                    ask.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                        )
                    },
        ) {
            Text("Hold to talk", color = MaterialTheme.colorScheme.onPrimary)
        }
        Text(tester.status)
        Text("Partial: ${tester.partial}")
        Text("Final: ${tester.finalText}", style = MaterialTheme.typography.titleMedium)
        Text("Release to final text: ${tester.millis?.let { "$it ms" } ?: "-"}")
        Text(tester.audioNote)
        Text("Earlier tries (newest first)", style = MaterialTheme.typography.titleMedium)
        tester.runs.forEach { run ->
            Text("${run.millis ?: "-"} ms | ${run.audioMode} | ${run.recognizer}\n“${run.text}”")
        }
    }
}
