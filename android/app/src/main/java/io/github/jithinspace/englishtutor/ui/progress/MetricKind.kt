package io.github.jithinspace.englishtutor.ui.progress

import io.github.jithinspace.englishtutor.R
import io.github.jithinspace.englishtutor.data.Metric
import io.github.jithinspace.englishtutor.data.Progress

/** The four measures on Progress. Each says what it means and how it is measured on its own page (#194). */
internal enum class MetricKind(
    val label: Int,
    val unit: Int,
    val meaning: Int,
    val how: Int,
    val maya: Int,
    /** A share changes in percentage points, the others in plain amounts. */
    val inPoints: Boolean = false,
) {
    TalkingShare(
        R.string.metric_share,
        R.string.metric_share_unit,
        R.string.metric_share_meaning,
        R.string.metric_share_how,
        R.string.metric_share_maya,
        inPoints = true,
    ),
    WordsPerAnswer(
        R.string.metric_length,
        R.string.metric_length_unit,
        R.string.metric_length_meaning,
        R.string.metric_length_how,
        R.string.metric_length_maya,
    ),
    DifferentWords(
        R.string.metric_variety,
        R.string.metric_variety_unit,
        R.string.metric_variety_meaning,
        R.string.metric_variety_how,
        R.string.metric_variety_maya,
    ),
    PracticeMinutes(
        R.string.metric_minutes,
        R.string.metric_minutes_unit,
        R.string.metric_minutes_meaning,
        R.string.metric_minutes_how,
        R.string.metric_minutes_maya,
    ),
    ;

    fun of(progress: Progress): Metric =
        when (this) {
            TalkingShare -> progress.talkingShare
            WordsPerAnswer -> progress.wordsPerAnswer
            DifferentWords -> progress.differentWords
            PracticeMinutes -> progress.practiceMinutes
        }
}
