package com.dadplayer.ui.design

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val CLOSE_DISTANCE_RATIO = 0.2f
private const val GESTURE_PULL_RATIO = 0.12f
private val CLOSE_SPEED = 900.dp

/** Follows a downward drag or the back gesture, and closes if the drag is long or fast enough. */
@Composable
fun PullDownToClose(onClose: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val pulled = remember { Animatable(0f) }
    var height by remember { mutableIntStateOf(0) }
    val closeSpeed = with(LocalDensity.current) { CLOSE_SPEED.toPx() }
    val moving = MaterialTheme.shapes.extraLarge
    fun settleBack() = scope.launch { pulled.animateTo(0f, Motion.settling) }

    PredictiveBackHandler { gesture ->
        try {
            gesture.collect { pulled.snapTo(it.progress * height * GESTURE_PULL_RATIO) }
            onClose()
        } catch (cancelled: CancellationException) {
            settleBack()
            throw cancelled
        }
    }
    Box(
        Modifier
            .onSizeChanged { height = it.height }
            .graphicsLayer {
                translationY = pulled.value
                shape = moving
                clip = pulled.value > 0f
            }
            .draggable(
                rememberDraggableState { distance -> scope.launch { pulled.snapTo((pulled.value + distance).coerceAtLeast(0f)) } },
                Orientation.Vertical,
                onDragStopped = { speed ->
                    val closes = pulled.value > height * CLOSE_DISTANCE_RATIO || speed > closeSpeed
                    if (closes) onClose() else settleBack()
                },
            ),
    ) { content() }
}
