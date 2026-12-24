package io.github.jithinspace.englishtutor.ui.conversation

/** What the page says, from the state of the wait. */
internal enum class PreparingStage { Waiting, Slow, Failed }

internal fun preparingStage(state: ConversationUiState): PreparingStage =
    when {
        state.summaryFailed -> PreparingStage.Failed
        state.summarySlow -> PreparingStage.Slow
        else -> PreparingStage.Waiting
    }
