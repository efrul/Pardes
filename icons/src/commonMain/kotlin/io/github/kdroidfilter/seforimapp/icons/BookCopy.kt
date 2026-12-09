package io.github.kdroidfilter.seforimapp.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

val BookCopy: ImageVector
    get() {
        if (_BookCopy != null) return _BookCopy!!

        _BookCopy =
            ImageVector
                .Builder(
                    name = "BookCopy",
                    defaultWidth = 24.dp,
                    defaultHeight = 24.dp,
                    viewportWidth = 24f,
                    viewportHeight = 24f,
                    autoMirror = true,
                ).apply {
                    path(
                        stroke = SolidColor(Color.Black),
                        strokeLineWidth = 2f,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    ) {
                        moveTo(5f, 7f)
                        arcToRelative(2f, 2f, 0f, false, false, -2f, 2f)
                        verticalLineToRelative(11f)
                    }
                    path(
                        stroke = SolidColor(Color.Black),
                        strokeLineWidth = 2f,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    ) {
                        moveTo(5.803f, 18f)
                        horizontalLineTo(5f)
                        arcToRelative(2f, 2f, 0f, false, false, 0f, 4f)
                        horizontalLineToRelative(9.5f)
                        arcToRelative(0.5f, 0.5f, 0f, false, false, 0.5f, -0.5f)
                        verticalLineTo(21f)
                    }
                    path(
                        stroke = SolidColor(Color.Black),
                        strokeLineWidth = 2f,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    ) {
                        moveTo(9f, 15f)
                        verticalLineTo(4f)
                        arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
                        horizontalLineToRelative(9.5f)
                        arcToRelative(0.5f, 0.5f, 0f, false, true, 0.5f, 0.5f)
                        verticalLineToRelative(14f)
                        arcToRelative(0.5f, 0.5f, 0f, false, true, -0.5f, 0.5f)
                        horizontalLineTo(11f)
                        arcToRelative(2f, 2f, 0f, false, true, 0f, -4f)
                        horizontalLineToRelative(10f)
                    }
                }.build()

        return _BookCopy!!
    }

private var _BookCopy: ImageVector? = null
