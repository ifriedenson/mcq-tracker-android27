package com.mcq_tracker.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mcq_tracker.domain.ImageOcclusion
import com.mcq_tracker.ui.tokens.McqSpacing
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Decodes a picked local image for an occlusion card. A vault path from the
 * plugin cannot be resolved on Android, so it returns null and the caller shows
 * the plugin's own fallback copy instead of failing the card.
 */
@Composable
fun rememberOcclusionBitmap(path: String): ImageBitmap? {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(initialValue = null, path) {
        value = if (!ImageOcclusion.isLocalImage(path)) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(Uri.parse(path))?.use { stream ->
                        val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                        BitmapFactory.decodeStream(stream, null, options)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }
    return image
}

/**
 * The plugin's occlusion surface (`cards-view.js:148`): the diagram with one
 * mask box, opaque while hidden and tinted with its label once revealed.
 * When [editable] is on, dragging on the diagram draws a new mask, which is the
 * Android equivalent of typing `x, y, width, height, label`.
 */
@Composable
fun OcclusionDiagram(
    path: String,
    mask: ImageOcclusion.Mask,
    revealed: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    editable: Boolean = false,
    onMaskChange: (ImageOcclusion.Mask) -> Unit = {}
) {
    val bitmap = rememberOcclusionBitmap(path)
    BoxWithConstraints(modifier.fillMaxWidth().height(280.dp)) {
        if (bitmap == null) {
            Text(
                ImageOcclusion.diagramHint(path),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(McqSpacing.s12)
            )
            return@BoxWithConstraints
        }
        val density = LocalDensity.current
        val containerWidth = constraints.maxWidth.toFloat()
        val containerHeight = constraints.maxHeight.toFloat()
        val scale = minOf(containerWidth / bitmap.width, containerHeight / bitmap.height)
        val drawWidth = bitmap.width * scale
        val drawHeight = bitmap.height * scale
        var start by remember { mutableStateOf(Offset.Zero) }
        var current by remember { mutableStateOf(Offset.Zero) }
        Box(
            Modifier
                .size(with(density) { drawWidth.toDp() }, with(density) { drawHeight.toDp() })
                .align(Alignment.Center)
                .pointerInput(editable, drawWidth, drawHeight) {
                    if (!editable) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset -> start = offset; current = offset },
                        onDrag = { change, _ -> current = change.position },
                        onDragEnd = {
                            onMaskChange(
                                ImageOcclusion.fromDrag(
                                    ImageOcclusion.percent(start.x, drawWidth),
                                    ImageOcclusion.percent(start.y, drawHeight),
                                    ImageOcclusion.percent(current.x, drawWidth),
                                    ImageOcclusion.percent(current.y, drawHeight),
                                    mask.label
                                )
                            )
                        }
                    )
                }
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = "Occlusion diagram",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds
            )
            val box = ImageOcclusion.boxIn(mask, drawWidth, drawHeight)
            val accent = MaterialTheme.colorScheme.primary
            Box(
                Modifier
                    .offset { IntOffset(box.left.roundToInt(), box.top.roundToInt()) }
                    .size(
                        with(density) { box.width.toDp() },
                        with(density) { box.height.toDp() }
                    )
                    .background(if (revealed) accent.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface)
                    .border(2.dp, accent)
            ) {
                if (revealed) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.Center).padding(McqSpacing.s4)
                    )
                }
            }
            if (editable) {
                Text(
                    "Drag on the diagram to draw the hidden area",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .background(Color(0x99000000))
                        .padding(McqSpacing.s4)
                )
            }
        }
    }
}
