package io.github.jithinspace.englishtutor.data

import io.github.jithinspace.englishtutor.data.api.MetricDto
import io.github.jithinspace.englishtutor.data.api.ProgressDto
import java.time.LocalDate
import java.time.format.DateTimeParseException

internal fun MetricDto.toModel() = Metric(value, previous, delta, series, need?.takeIf { it.isNotBlank() })

internal fun ProgressDto.toModel() =
    Progress(
        startingPoint =
            startingPoint?.let {
                StartingPoint(
                    since =
                        try {
                            LocalDate.parse(it.since)
                        } catch (_: DateTimeParseException) {
                            null
                        },
                    talks = it.talks,
                    words = it.words,
                )
            },
        talkingShare = talkingShare.toModel(),
        wordsPerAnswer = wordsPerAnswer.toModel(),
        differentWords = differentWords.toModel(),
        practiceMinutes = practiceMinutes.toModel(),
        fillers =
            FillersTrend(
                direction =
                    when (fillers.direction) {
                        "down" -> Direction.Down
                        "steady" -> Direction.Steady
                        "up" -> Direction.Up
                        else -> null
                    },
                need = fillers.need?.takeIf { it.isNotBlank() },
            ),
        unlocks = unlocks.filter { it.id.isNotBlank() }.map { Unlock(it.id, it.unlocked, it.need) },
        // A state this app does not know is left out: it could not be shown honestly.
        mistakes =
            mistakes.mapNotNull {
                val state =
                    when (it.state) {
                        "working" -> MistakeState.Working
                        "came_back" -> MistakeState.CameBack
                        "fixed" -> MistakeState.Fixed
                        else -> return@mapNotNull null
                    }
                Mistake(it.pattern, it.label, it.example, it.fix, state, it.talks)
            },
    )
