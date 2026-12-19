package com.github.damontecres.wholphin.lab

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.ui.lab.LabColors
import com.github.damontecres.wholphin.ui.lab.LabHero
import com.github.damontecres.wholphin.ui.lab.LabNavItem
import com.github.damontecres.wholphin.ui.lab.LabTopNav
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders Wholphin Lab screens to PNG files under app/build/lab-screens so the
 * redesign can be compared with the prototype without a TV. 960x540dp at xhdpi
 * matches a 1080p Android TV.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class LabScreenshots {
    @get:Rule
    val rule = createComposeRule()

    private fun snap(
        name: String,
        content: @Composable () -> Unit,
    ) {
        rule.setContent {
            WholphinTheme(appThemeColors = AppThemeColors.LAB) {
                Box(
                    Modifier
                        .size(960.dp, 540.dp)
                        .background(LabColors.Background),
                ) {
                    content()
                }
            }
        }
        rule.waitForIdle()
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/lab-screens").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun topNav() =
        snap("01-top-nav") {
            Column {
                LabTopNav(
                    items =
                        listOf(
                            LabNavItem("home", "Home", true) {},
                            LabNavItem("search", "Search", false) {},
                            LabNavItem("movies", "Movies", false) {},
                            LabNavItem("shows", "Shows", false) {},
                            LabNavItem("anime", "Anime", false) {},
                            LabNavItem("fav", "My List", false) {},
                            LabNavItem("settings", "Settings", false) {},
                        ),
                    profileInitial = "A",
                    onProfileClick = {},
                )
                LabSamples.HomeRows()
            }
        }

    @Test
    fun home() =
        snap("02-home") {
            Column {
                LabTopNav(items = LabSamples.nav, profileInitial = "A", onProfileClick = {})
                LabHero(LabSamples.hero, Modifier.height(200.dp))
                LabSamples.HomeRows()
            }
        }
}
