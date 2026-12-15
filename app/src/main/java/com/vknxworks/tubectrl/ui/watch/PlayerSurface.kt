package com.vknxworks.tubectrl.ui.watch

import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.vknxworks.tubectrl.container

/**
 * The video picture, fitted into the box with its own aspect ratio (black around it). Only one surface shows the
 * player at a time: the last one put on screen (the watch page, the mini player, picture-in-picture or Shorts).
 */
@Composable
fun PlayerSurface(videoWidth: Int, videoHeight: Int, modifier: Modifier = Modifier, fill: Boolean = false) {
    val ctx = LocalContext.current
    val player = ctx.container.player
    val view = remember { SurfaceView(ctx) }
    val engine by player.engine.collectAsStateWithLifecycle()
    DisposableEffect(view, engine) {
        val exo = player.player
        exo.setVideoSurfaceView(view)
        onDispose { exo.clearVideoSurfaceView(view) }
    }
    val ratio = if (videoWidth > 0 && videoHeight > 0) videoWidth.toFloat() / videoHeight else 16f / 9f
    // Fitted inside the box (letterboxed), never stretched or cut off.
    BoxWithConstraints(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        val boxRatio = if (maxHeight.value > 0f && maxHeight != androidx.compose.ui.unit.Dp.Infinity) maxWidth / maxHeight else ratio
        AndroidView(
            factory = { view },
            modifier = if (fill) Modifier.fillMaxSize() else if (ratio > boxRatio) Modifier.fillMaxWidth().aspectRatio(ratio) else Modifier.fillMaxHeight().aspectRatio(ratio, matchHeightConstraintsFirst = true),
        )
    }
}
