package app.lessphone.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lessphone.R
import kotlinx.coroutines.flow.drop

/** What is being looked for, or nothing at all. */
val TextFieldState.wanted: String get() = text.toString().trim()

@Composable
fun SearchIcon(modifier: Modifier = Modifier) = Canvas(modifier.size(18.dp)) {
    val stroke = 1.6.dp.toPx()
    drawCircle(Ink.dim, size.width * .35f, Offset(size.width * .4f, size.height * .4f), style = Stroke(stroke))
    drawLine(Ink.dim, Offset(size.width * .66f, size.height * .66f), Offset(size.width * .94f, size.height * .94f), stroke, StrokeCap.Round)
}

/** Finds an app in a list to choose from. It waits for a tap: most of the time a list opens to be looked at. */
@Composable
fun SearchField(field: TextFieldState, modifier: Modifier = Modifier) {
    val keyboard = LocalSoftwareKeyboardController.current
    val label = stringResource(R.string.search_apps)
    Row(modifier.fillMaxWidth().background(Ink.panel, RoundedCornerShape(14.dp)), verticalAlignment = Alignment.CenterVertically) {
        SearchIcon(Modifier.padding(start = 16.dp).size(18.dp))
        BasicTextField(
            state = field,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = textStyle(17.sp),
            cursorBrush = SolidColor(Ink.text),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            onKeyboardAction = { keyboard?.hide() },
            modifier = Modifier.weight(1f).padding(start = 12.dp).semantics { contentDescription = label },
            decorator = { inner ->
                Box(Modifier.height(48.dp), Alignment.CenterStart) {
                    if (field.text.isEmpty()) Label(label, Modifier.clearAndSetSemantics { }, size = 17.sp, color = Ink.dim)
                    inner()
                }
            },
        )
        if (field.text.isNotEmpty()) Box(Modifier.size(48.dp).quietClick { field.clearText() }, Alignment.Center) { CloseIcon(stringResource(R.string.clear)) }
    }
}

/** Every new search starts at its best match, which stands at [top]. Scrolling through them needs no keyboard. */
@Composable
fun SearchMoves(field: TextFieldState, list: LazyListState, top: Int) {
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(field, list) { snapshotFlow { field.wanted }.drop(1).collect { list.scrollToItem(top) } }
    LaunchedEffect(list) { list.interactionSource.interactions.collect { if (it is DragInteraction.Start) keyboard?.hide() } }
}
