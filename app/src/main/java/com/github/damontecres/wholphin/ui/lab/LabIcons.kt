package com.github.damontecres.wholphin.ui.lab

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Sahra's own line icons (24x24, one stroke weight) and logo. */
object LabIcons {
    val Search by lazy { line("search", circle(10.5f, 10.5f, 6.5f) + "M15.5 15.5 21 21") }
    val Home by lazy { line("home", "M4 11 12 4l8 7v9h-5.5v-6h-5v6H4z") }
    val Discover by lazy { line("discover", circle(12f, 12f, 9f) + "M15.5 8.5l-2 5-5 2 2-5z") }
    val MyList by lazy { line("my list", "M6 4h12v17l-6-4.5L6 21z") }
    val Library by lazy { line("library", "M4 5v15M9 5v15M13.5 5.5l5 14") }
    val Settings by lazy {
        line("settings", "M4 7h9M17 7h3M4 17h3M11 17h9" + circle(15f, 7f, 2f) + circle(9f, 17f, 2f))
    }
    val Power by lazy { line("power", "M12 3v9M6.8 6.8a7.5 7.5 0 1 0 10.4 0") }
    val Sleep by lazy { line("sleep", "M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5z") }
    val Music by lazy { line("music", "M9 18V5l11-2v13" + circle(6.5f, 18f, 2.5f) + circle(17.5f, 16f, 2.5f)) }

    val Logo by lazy {
        ImageVector
            .Builder("sahra", 28.dp, 28.dp, 312f, 312f)
            .addGroup(translationX = -99f, translationY = -100f)
            .addPath(
                pathData =
                    PathParser()
                        .parsePathString(
                            "M284 102C190 100 130 175 130 256c0 90 70 154 153 154 34 0 60-10 80-23-90-4-153-72-153-154 " +
                                "0-54 26-104 74-131zM243 219v89l78-44z",
                        ).toNodes(),
                fill = SolidColor(LabColors.Accent),
            ).clearGroup()
            .build()
    }

    private fun circle(
        cx: Float,
        cy: Float,
        r: Float,
    ) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

    private fun line(
        name: String,
        path: String,
    ): ImageVector =
        ImageVector
            .Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()
}
