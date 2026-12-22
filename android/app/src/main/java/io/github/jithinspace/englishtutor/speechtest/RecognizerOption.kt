package io.github.jithinspace.englishtutor.speechtest

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/** One speech recogniser the phone offers. A null [component] on a non-[onDevice] option is the phone's default. */
data class RecognizerOption(
    val label: String,
    val component: ComponentName?,
    val onDevice: Boolean,
)

/** Every recogniser service installed on the phone, plus the phone's default and Android's on-device one. */
fun listRecognizers(context: Context): List<RecognizerOption> {
    val found = mutableListOf(RecognizerOption("Phone default", null, false))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
        found += RecognizerOption("On-device (Android)", null, true)
    }
    val packages = context.packageManager
    packages.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0).forEach { info ->
        val service = info.serviceInfo
        val name = ComponentName(service.packageName, service.name)
        found += RecognizerOption("${info.loadLabel(packages)} (${service.packageName})", name, false)
    }
    return found
}

/** What the screen says about where the voice goes. Android does not confirm it, so the wording stays careful. */
fun privacyNote(option: RecognizerOption): String =
    if (option.onDevice) {
        "On-device recogniser: Android says the voice stays on the phone, but it depends on the phone's speech pack " +
            "and we cannot check it."
    } else {
        "This recogniser may send your voice to its maker's servers (Google or Samsung) to turn it into text. " +
            "Do not say anything private. Our own server gets nothing from this test."
    }
