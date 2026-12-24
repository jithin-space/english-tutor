package io.github.jithinspace.englishtutor.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.jithinspace.englishtutor.ui.theme.SheetShape

/**
 * The one bottom window of the app. It opens fully, as high as its content needs, never half way: a half-open
 * window left the last rows under the phone's navigation buttons until the learner dragged it up. The navigation bar
 * inset is added here, for every sheet (#275).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(
    onDismiss: () -> Unit,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SheetShape,
        containerColor = containerColor,
    ) {
        // One place for the phone's navigation buttons: every sheet keeps its last row above them (the inset is
        // consumed once, so a sheet that pads itself as well gets no double gap).
        Column(modifier = Modifier.navigationBarsPadding()) { content() }
    }
}
