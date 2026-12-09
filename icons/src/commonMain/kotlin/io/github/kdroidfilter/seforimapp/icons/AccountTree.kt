package io.github.kdroidfilter.seforimapp.icons

/*
   Material Symbols' account_tree, by Google: a box and the boxes it branches to, for a book's related books (the books
   it is based on and those written on them).

   Licensed under the Apache License, Version 2.0 (the "License");
   you may not use this file except in compliance with the License.
   You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

   Unless required by applicable law or agreed to in writing, software
   distributed under the License is distributed on an "AS IS" BASIS,
   WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
   See the License for the specific language governing permissions and
   limitations under the License.
*/
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** A box and the two boxes it branches to (Material Symbols' account_tree), its root at the start in either direction. */
val AccountTree: ImageVector
    get() {
        if (_AccountTree != null) return _AccountTree!!

        _AccountTree =
            ImageVector
                .Builder(
                    name = "AccountTree",
                    defaultWidth = 16.dp,
                    defaultHeight = 16.dp,
                    viewportWidth = 960f,
                    viewportHeight = 960f,
                    autoMirror = true,
                ).apply {
                    path(
                        fill = SolidColor(Color.Black),
                    ) {
                        // The three boxes and the lines between them
                        moveTo(600f, 840f)
                        verticalLineToRelative(-120f)
                        horizontalLineTo(440f)
                        verticalLineToRelative(-400f)
                        horizontalLineToRelative(-80f)
                        verticalLineToRelative(120f)
                        horizontalLineTo(80f)
                        verticalLineToRelative(-320f)
                        horizontalLineToRelative(280f)
                        verticalLineToRelative(120f)
                        horizontalLineToRelative(240f)
                        verticalLineToRelative(-120f)
                        horizontalLineToRelative(280f)
                        verticalLineToRelative(320f)
                        horizontalLineTo(600f)
                        verticalLineToRelative(-120f)
                        horizontalLineToRelative(-80f)
                        verticalLineToRelative(320f)
                        horizontalLineToRelative(80f)
                        verticalLineToRelative(-120f)
                        horizontalLineToRelative(280f)
                        verticalLineToRelative(320f)
                        horizontalLineTo(600f)
                        close()
                        // Their insides
                        hole(680f, 360f)
                        hole(680f, 760f)
                        hole(160f, 360f)
                    }
                }.build()

        return _AccountTree!!
    }

private const val HOLE_WIDTH = 120f
private const val HOLE_HEIGHT = 160f

// A box's inside, from its bottom start corner at [x], [y], drawn the other way round from the boxes
private fun PathBuilder.hole(
    x: Float,
    y: Float,
) {
    moveTo(x, y)
    horizontalLineToRelative(HOLE_WIDTH)
    verticalLineToRelative(-HOLE_HEIGHT)
    horizontalLineTo(x)
    verticalLineToRelative(HOLE_HEIGHT)
    close()
}

private var _AccountTree: ImageVector? = null
