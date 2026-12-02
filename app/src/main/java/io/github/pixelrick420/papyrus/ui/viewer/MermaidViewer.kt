package io.github.pixelrick420.papyrus.ui.viewer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.pixelrick420.papyrus.R
import io.github.pixelrick420.papyrus.viewer.MermaidCanvas
import io.github.pixelrick420.papyrus.viewer.MermaidPicture
import kotlin.math.max
import kotlin.math.min

internal data class MermaidViewerDiagram(
    val source: String,
    val picture: MermaidPicture,
    val label: String? = null,
)

@Composable
internal fun MermaidViewer(
    diagram: MermaidViewerDiagram,
    onClose: () -> Unit,
) {
    BackHandler(enabled = true, onBack = onClose)
    val picture = diagram.picture
    val density = LocalDensity.current.density
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val fit = remember(viewport, picture, density) {
        fitScale(viewport, picture.width * density, picture.height * density)
    }
    val ceiling = remember(fit) {
        val readable = if (fit > 0f) 1f / fit else 4f
        max(fit * 4f, readable).coerceAtMost(80f)
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var translation by remember { mutableStateOf(Offset.Zero) }
    var showSource by rememberSaveable { mutableStateOf(false) }

    fun bounded(value: Offset, atScale: Float): Offset {
        val width = picture.width * density * atScale
        val height = picture.height * density * atScale
        val x = boundedAxis(value.x, width, viewport.width)
        val y = boundedAxis(value.y, height, viewport.height)
        return Offset(x, y)
    }

    LaunchedEffect(fit, viewport) {
        if (fit <= 0f || viewport.width <= 0 || viewport.height <= 0) return@LaunchedEffect
        scale = fit
        translation = bounded(
            Offset(
                (viewport.width - picture.width * density * fit) / 2f,
                (viewport.height - picture.height * density * fit) / 2f,
            ),
            fit,
        )
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.viewer_mermaid_close),
                    )
                }
                Text(
                    diagram.label ?: stringResource(R.string.viewer_mermaid_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { showSource = !showSource }) {
                    Text(
                        stringResource(
                            if (showSource) R.string.viewer_mermaid_hide_source else R.string.viewer_mermaid_show_source,
                        ),
                    )
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .clipToBounds()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .onSizeChanged { viewport = it }
                    .pointerInput(picture) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            if (fit <= 0f) return@detectTransformGestures
                            val previous = scale
                            val next = (previous * zoom).coerceIn(fit, ceiling)
                            val focalX = (centroid.x - translation.x) / previous
                            val focalY = (centroid.y - translation.y) / previous
                            scale = next
                            translation = bounded(
                                Offset(centroid.x - focalX * next + pan.x, centroid.y - focalY * next + pan.y),
                                next,
                            )
                        }
                    },
            ) {
                if (showSource) {
                    SelectionContainer {
                        Text(
                            diagram.source,
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Canvas(
                        Modifier
                            .size(width = picture.width.dp, height = picture.height.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = translation.x
                                translationY = translation.y
                                transformOrigin = TransformOrigin(0f, 0f)
                            },
                    ) {
                        drawIntoCanvas { canvas ->
                            MermaidCanvas.draw(canvas.nativeCanvas, picture, size.width, size.height)
                        }
                    }
                }
            }
        }
    }
}

private fun fitScale(viewport: IntSize, widthPx: Float, heightPx: Float): Float {
    if (viewport.width <= 0 || viewport.height <= 0 || widthPx <= 0f || heightPx <= 0f) return 0f
    return min(viewport.width / widthPx, viewport.height / heightPx)
}

private fun boundedAxis(value: Float, content: Float, viewport: Int): Float {
    if (viewport <= 0 || content <= 0f) return 0f
    if (content <= viewport) return (viewport - content) / 2f
    return value.coerceIn(viewport - content, 0f)
}
