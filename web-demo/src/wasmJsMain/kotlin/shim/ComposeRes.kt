@file:Suppress("PackageDirectoryMismatch")
package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import app.lessphone.icons
import shim.Words

@Composable fun stringResource(id: Int, vararg args: Any): String = Words.string(id, *args)
@Composable fun pluralStringResource(id: Int, count: Int, vararg args: Any): String = Words.plural(id, count, *args)

@Composable
fun painterResource(id: Int): Painter = rememberVectorPainter(remember(id) {
    val icon = icons[id]
    ImageVector.Builder("icon", 24.dp, 24.dp, 24f, 24f).apply {
        icon.paths.forEach {
            addPath(
                PathParser().parsePathString(it).toNodes(), stroke = SolidColor(Color.White), strokeLineWidth = icon.width,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
})
