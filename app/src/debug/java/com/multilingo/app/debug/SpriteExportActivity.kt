package com.multilingo.app.debug

import android.graphics.Bitmap
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.multilingo.app.data.Settings
import com.multilingo.app.ui.characters.AnimatedStickman
import com.multilingo.app.ui.characters.BuddyAnim
import com.multilingo.app.ui.characters.BuddyFrame
import com.multilingo.app.ui.characters.BuddyMood
import com.multilingo.app.ui.characters.Cast
import com.multilingo.app.ui.characters.Expression
import com.multilingo.app.ui.characters.Motion
import com.multilingo.app.ui.theme.MultiLingoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Debug only: saves the characters' animation loops as transparent PNG frames (files/sprites/<who>_<motion>/NN.png), for
 * store pictures and videos outside the app. Logs "SPRITES DONE". Never in release builds.
 */
class SpriteExportActivity : ComponentActivity() {
    private class Shot(val dir: String, val index: Int, val draw: @androidx.compose.runtime.Composable (Modifier) -> Unit)

    private val shots: List<Shot> = buildList {
        for (look in Cast.all) for (m in listOf(Motion.IDLE, Motion.WAVE, Motion.CHEER, Motion.THINK)) repeat((m.period * FPS).toInt()) { i ->
            val face = if (m == Motion.THINK) Expression.THINKING else Expression.HAPPY
            add(Shot("${look.id}_${m.name.lowercase()}", i) { AnimatedStickman(look, m, it, face, widthUnits = 72f, frozenTime = i / FPS) })
        }
        for (a in BuddyAnim.entries) repeat((a.period * FPS).toInt()) { i ->
            val mood = if (a == BuddyAnim.THINK) BuddyMood.CURIOUS else BuddyMood.HAPPY
            add(Shot("kami_${a.name.lowercase()}", i) { BuddyFrame(it, mood, a.at(i / FPS)) })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val out = File(filesDir, "sprites").apply { deleteRecursively() }
        setContent {
            MultiLingoTheme(Settings()) {
                val layer = rememberGraphicsLayer()
                var n by remember { mutableIntStateOf(0) }
                val shot = shots[n]
                val px = with(LocalDensity.current) { if (shot.dir.startsWith("kami")) 700.toDp() to 700.toDp() else 560.toDp() to 900.toDp() }
                val room = 60.dp // jumps and raised arms leave the figure's own box
                Box(Modifier.size(px.first + room * 2, px.second + room * 2).drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }, contentAlignment = Alignment.Center) {
                    shot.draw(Modifier.size(px.first, px.second))
                }
                LaunchedEffect(n) {
                    repeat(3) { withFrameNanos {} } // composed, measured and drawn
                    val picture = layer.toImageBitmap().asAndroidBitmap()
                    withContext(Dispatchers.IO) {
                        File(out, shot.dir).apply { mkdirs() }.resolve("%02d.png".format(shot.index)).outputStream()
                            .use { picture.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                    if (n < shots.lastIndex) n++ else Log.i("Sprites", "SPRITES DONE ${shots.size}")
                }
            }
        }
    }

    private companion object { const val FPS = 15f }
}
