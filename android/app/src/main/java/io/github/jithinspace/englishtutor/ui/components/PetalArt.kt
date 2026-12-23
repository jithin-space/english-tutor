package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser

/**
 * The talk button's drawn parts, from Arjun's vector files (design/lilibo/petals, 23 Dec). Every path lives in one
 * 110 x 128 viewport, so the layers stack with no offsets; every petal turns about [PIVOT_X], [PIVOT_Y]. The hex
 * colours in the files are for preview only: the button draws these paths with theme colours.
 */
internal const val PETAL_VIEW_WIDTH = 110f
internal const val PETAL_VIEW_HEIGHT = 128f
internal const val PIVOT_X = 55f
internal const val PIVOT_Y = 92f

private const val LEFT_UNDERLAY =
    "M57.0 94.0C57.7 93.3 59.6 91.9 60.7 90.0C61.8 88.2 62.8 85.6 63.4 83.1C64.0 80.6 64.7 77.7 64.5 " +
        "75.1C64.2 72.6 63.4 70.1 61.9 67.9C60.4 65.7 57.5 63.9 55.4 62.0C53.4 60.2 51.1 56.9 49.8 " +
        "56.9C48.4 56.9 47.8 60.0 47.3 62.0C46.8 64.0 46.9 66.9 46.7 69.1C46.5 71.4 46.1 73.6 46.3 " +
        "75.7C46.6 77.9 46.9 79.9 48.2 82.1C49.4 84.4 52.5 87.2 53.9 89.2C55.3 91.3 56.2 93.6 56.7 " +
        "94.4C57.2 95.2 56.3 94.8 57.0 94.0Z"

private const val LEFT_OUTLINE =
    "M54.8 92.4C55.5 91.7 57.4 90.3 58.5 88.4C59.6 86.6 60.6 84.0 61.2 81.5C61.8 79.0 62.5 76.1 62.3 " +
        "73.5C62.0 71.0 61.2 68.5 59.7 66.3C58.2 64.1 55.3 62.3 53.2 60.4C51.2 58.6 48.9 55.3 47.6 " +
        "55.3C46.2 55.3 45.6 58.4 45.1 60.4C44.6 62.4 44.7 65.3 44.5 67.5C44.3 69.8 43.9 72.0 44.1 " +
        "74.1C44.4 76.3 44.7 78.3 46.0 80.5C47.2 82.8 50.3 85.6 51.7 87.6C53.1 89.7 54.0 92.0 54.5 " +
        "92.8C55.0 93.6 54.1 93.2 54.8 92.4Z"

private const val RIGHT_UNDERLAY =
    "M57.4 94.0C56.7 93.3 54.8 91.9 53.7 90.0C52.6 88.2 51.6 85.6 51.0 83.1C50.4 80.6 49.7 77.7 49.9 " +
        "75.1C50.2 72.6 51.0 70.1 52.5 67.9C54.0 65.7 56.9 63.9 59.0 62.0C61.0 60.2 63.3 56.9 64.6 " +
        "56.9C66.0 56.9 66.6 60.0 67.1 62.0C67.6 64.0 67.5 66.9 67.7 69.1C67.9 71.4 68.3 73.6 68.1 " +
        "75.7C67.8 77.9 67.5 79.9 66.2 82.1C65.0 84.4 61.9 87.2 60.5 89.2C59.1 91.3 58.2 93.6 57.7 " +
        "94.4C57.2 95.2 58.1 94.8 57.4 94.0Z"

private const val RIGHT_OUTLINE =
    "M55.2 92.4C54.5 91.7 52.6 90.3 51.5 88.4C50.4 86.6 49.4 84.0 48.8 81.5C48.2 79.0 47.5 76.1 47.7 " +
        "73.5C48.0 71.0 48.8 68.5 50.3 66.3C51.8 64.1 54.7 62.3 56.8 60.4C58.8 58.6 61.1 55.3 62.4 " +
        "55.3C63.8 55.3 64.4 58.4 64.9 60.4C65.4 62.4 65.3 65.3 65.5 67.5C65.7 69.8 66.1 72.0 65.9 " +
        "74.1C65.6 76.3 65.3 78.3 64.0 80.5C62.8 82.8 59.7 85.6 58.3 87.6C56.9 89.7 56.0 92.0 55.5 " +
        "92.8C55.0 93.6 55.9 93.2 55.2 92.4Z"

private const val CENTRE_UNDERLAY =
    "M57.4 94.0C56.7 93.2 54.8 91.6 53.6 89.6C52.4 87.5 51.3 84.6 50.3 81.9C49.4 79.1 48.4 75.9 48.1 " +
        "73.1C47.9 70.3 48.0 67.5 48.9 65.1C49.9 62.7 52.2 60.6 53.6 58.6C55.0 56.6 56.1 52.9 57.4 " +
        "52.9C58.8 52.9 60.7 56.3 61.8 58.5C62.9 60.8 63.4 63.8 64.2 66.3C64.9 68.9 66.0 71.3 66.3 " +
        "73.7C66.5 76.2 66.6 78.4 65.6 80.9C64.6 83.4 61.7 86.5 60.4 88.7C59.1 91.0 58.2 93.5 57.7 " +
        "94.4C57.2 95.3 58.1 94.8 57.4 94.0Z"

private const val CENTRE_OUTLINE =
    "M55.2 92.4C54.5 91.6 52.6 90.0 51.4 88.0C50.2 85.9 49.1 83.0 48.1 80.3C47.2 77.5 46.2 74.3 45.9 " +
        "71.5C45.7 68.7 45.8 65.9 46.7 63.5C47.7 61.1 50.0 59.0 51.4 57.0C52.8 55.0 53.9 51.3 55.2 " +
        "51.3C56.6 51.3 58.5 54.7 59.6 56.9C60.7 59.2 61.2 62.2 62.0 64.7C62.7 67.3 63.8 69.7 64.1 " +
        "72.1C64.3 74.6 64.4 76.8 63.4 79.3C62.4 81.8 59.5 84.9 58.2 87.1C56.9 89.4 56.0 91.9 55.5 " +
        "92.8C55.0 93.7 55.9 93.2 55.2 92.4Z"

private const val MIC_CAPSULE =
    "M45 50 a10 10 0 0 1 20 0 v22 a10 10 0 0 1 -20 0 z"

private const val MIC_CUP =
    "M38 72 a17 17 0 0 0 34 0 M55 89 v12 M47 101 h16"

private const val STEM =
    "M54.4 120.0C54.9 119.0 56.6 116.0 57.1 114.0C57.7 112.0 57.5 110.0 57.5 108.0C57.6 106.0 57.6 " +
        "104.0 57.6 102.0C57.5 100.0 57.8 98.0 57.4 96.0C57.0 94.0 55.5 91.0 55.1 90.0"

/** One petal: the soft fill under it and its outline. */
internal class PetalPaths(
    val underlay: Path,
    val outline: Path,
)

/** All the paths, parsed once. */
internal object PetalArt {
    val left = PetalPaths(parse(LEFT_UNDERLAY), parse(LEFT_OUTLINE))
    val right = PetalPaths(parse(RIGHT_UNDERLAY), parse(RIGHT_OUTLINE))
    val centre = PetalPaths(parse(CENTRE_UNDERLAY), parse(CENTRE_OUTLINE))
    val capsule: Path = parse(MIC_CAPSULE)
    val cup: Path = parse(MIC_CUP)
    val stem: Path = parse(STEM)

    private fun parse(data: String): Path = PathParser().parsePathString(data).toPath()
}
