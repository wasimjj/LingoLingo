@file:OptIn(ExperimentalResourceApi::class)
package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import android.content.Assets
import com.multilingo.app.R
import com.multilingo.app.i18n.Texts
import java.io.File
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.decodeToImageVector

@Composable
fun stringResource(id: Int, vararg args: Any): String { LocalContext.current; return Texts.string(id, args) }

private val vectors = HashMap<Int, ImageVector>()
private val bitmaps = HashMap<Int, ImageBitmap>()

/** The same drawables as the Android app: vector XML or WebP. */
@Composable
fun painterResource(id: Int): Painter {
    val file = R.files.getValue(id)
    if (file.endsWith(".xml")) {
        val density = LocalDensity.current
        return rememberVectorPainter(vectors.getOrPut(id) { File(Assets.path("res/$file")).readBytes().decodeToImageVector(density) })
    }
    // shortcut: only the last few pictures stay decoded; raise it if a screen ever shows more at once.
    return remember(id) { BitmapPainter(bitmaps[id] ?: File(Assets.path("res/$file")).readBytes().decodeToImageBitmap().also { if (bitmaps.size > 6) bitmaps.clear(); bitmaps[id] = it }) }
}
