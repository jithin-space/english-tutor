package io.github.jithinspace.englishtutor.ui.settings

/** What the pages can open or do outside themselves. */
class SettingsPageActions(
    val onBack: () -> Unit,
    val onOpenKeeps: () -> Unit,
    val onOpenAdvanced: () -> Unit,
    val onScanNewCode: () -> Unit,
)
