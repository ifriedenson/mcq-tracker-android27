package com.mcq_tracker.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import com.mcq_tracker.R
import com.mcq_tracker.domain.OcrImport
import com.mcq_tracker.domain.PaperScanner
import com.mcq_tracker.ui.OcrViewModel
import com.mcq_tracker.ui.components.SectionCard
import com.mcq_tracker.ui.tokens.McqSpacing
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Crops the shot to the chosen rectangle, rotates it and re-encodes it as JPEG, so
 * only the page is sent. The geometry comes from [PaperScanner], the same maths the
 * paper scanner uses.
 */
fun cropAndRotateJpeg(bytes: ByteArray, crop: PaperScanner.Crop, rotation: Int): ByteArray {
    val source = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
    val rect = PaperScanner.normalizeCrop(crop)
    val x = (rect.x * source.width).toInt().coerceIn(0, source.width - 1)
    val y = (rect.y * source.height).toInt().coerceIn(0, source.height - 1)
    val w = (rect.w * source.width).toInt().coerceIn(1, source.width - x)
    val h = (rect.h * source.height).toInt().coerceIn(1, source.height - y)
    val cropped = android.graphics.Bitmap.createBitmap(source, x, y, w, h)
    val angle = PaperScanner.normalizeRotation(rotation).toFloat()
    val matrix = android.graphics.Matrix().apply { postRotate(angle) }
    val rotated = android.graphics.Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, matrix, true)
    val out = java.io.ByteArrayOutputStream()
    rotated.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
    return out.toByteArray()
}

/** The cache file the system camera writes into, shared through the app's provider. */
fun cameraFileUri(context: Context): Uri {
    val folder = File(context.cacheDir, "ocr").apply { mkdirs() }
    val file = File(folder, "page-${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

/**
 * `ocr-modal.js`: take a photo, crop and rotate it, read the page, fix the text
 * and build a note. There is no on-device OCR, so the text comes from the
 * configured vision provider; with no key the screen says so and reads nothing.
 */
@Composable
fun OcrCaptureScreen(vm: OcrViewModel, onBack: () -> Unit, onOpenImport: () -> Unit = {}) {
    val ui by vm.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Uri?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pending
        pending = null
        if (!ok || uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            }
            vm.takenPhoto(bytes)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(McqSpacing.s16),
        verticalArrangement = Arrangement.spacedBy(McqSpacing.s12)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = McqSpacing.touchMin)) {
                Text(stringResource(R.string.ocr_back))
            }
            Text(stringResource(R.string.ocr_title), style = MaterialTheme.typography.headlineSmall)
        }
        Text(
            stringResource(R.string.ocr_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.outline
        )
        Text(
            stringResource(R.string.ocr_boundary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline
        )

        SectionCard(stringResource(R.string.ocr_photo)) {
            if (ui.photo == null) {
                Text(stringResource(R.string.ocr_no_photo))
            } else {
                Text(
                    stringResource(R.string.ocr_photo_size, ui.photo!!.size / 1024)
                )
            }
            Button(
                onClick = {
                    val uri = runCatching { cameraFileUri(context) }.getOrNull()
                    if (uri == null) {
                        vm.fail(OcrImport.CODE_FAILED)
                    } else {
                        pending = uri
                        runCatching { camera.launch(uri) }.onFailure { vm.fail(OcrImport.CODE_FAILED) }
                    }
                },
                enabled = !ui.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) {
                Text(
                    stringResource(
                        if (ui.photo == null) R.string.ocr_take else R.string.ocr_retake
                    )
                )
            }
            if (ui.photoCode.isNotEmpty()) {
                Text(
                    ocrCodeText(ui.photoCode),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        SectionCard(stringResource(R.string.ocr_crop)) {
            CropSlider(stringResource(R.string.ocr_left), ui.crop.x.toFloat()) { value ->
                vm.setCrop(ui.crop.copy(x = value.toDouble(), w = minOf(ui.crop.w, 1.0 - value)))
            }
            CropSlider(stringResource(R.string.ocr_top), ui.crop.y.toFloat()) { value ->
                vm.setCrop(ui.crop.copy(y = value.toDouble(), h = minOf(ui.crop.h, 1.0 - value)))
            }
            CropSlider(stringResource(R.string.ocr_width), ui.crop.w.toFloat()) { value ->
                vm.setCrop(ui.crop.copy(w = value.toDouble()))
            }
            CropSlider(stringResource(R.string.ocr_height), ui.crop.h.toFloat()) { value ->
                vm.setCrop(ui.crop.copy(h = value.toDouble()))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8)) {
                OutlinedButton(
                    onClick = { vm.rotate(-90) },
                    modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.ocr_rotate_left)) }
                OutlinedButton(
                    onClick = { vm.rotate(90) },
                    modifier = Modifier.weight(1f).heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.ocr_rotate_right)) }
            }
            Text(
                stringResource(R.string.ocr_rotation, PaperScanner.normalizeRotation(ui.rotation)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(McqSpacing.s8),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { vm.setPage(ui.page - 1) },
                    enabled = ui.page > 1,
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                ) { Text("-") }
                Text(stringResource(R.string.ocr_page, ui.page))
                OutlinedButton(
                    onClick = { vm.setPage(ui.page + 1) },
                    modifier = Modifier.heightIn(min = McqSpacing.touchMin)
                ) { Text("+") }
            }
        }

        SectionCard(stringResource(R.string.ocr_read_title)) {
            Button(
                onClick = { vm.readPage() },
                enabled = !ui.busy && ui.photo != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) {
                Text(
                    stringResource(if (ui.busy) R.string.ocr_reading else R.string.ocr_read)
                )
            }
            if (ui.errorCode.isNotEmpty()) {
                Text(
                    ocrCodeText(ui.errorCode),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (ui.code.isNotEmpty()) {
                Text(
                    ocrCodeText(ui.code),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }

        SectionCard(stringResource(R.string.ocr_text)) {
            OutlinedTextField(
                value = ui.text,
                onValueChange = vm::updateText,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin * 3),
                label = { Text(stringResource(R.string.ocr_text_hint)) }
            )
            Button(
                onClick = { vm.buildNote() },
                enabled = ui.hasText,
                modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
            ) {
                Text(stringResource(R.string.ocr_build))
            }
            if (ui.noteBuilt) {
                Text(
                    stringResource(R.string.ocr_built),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (ui.noteBuilt) {
                OutlinedButton(
                    onClick = onOpenImport,
                    modifier = Modifier.fillMaxWidth().heightIn(min = McqSpacing.touchMin)
                ) { Text(stringResource(R.string.ocr_open_import)) }
            }
            TextButton(onClick = { vm.clear() }) { Text(stringResource(R.string.ocr_clear)) }
        }
    }
}

@Composable
private fun CropSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text("$label ${(value * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
        Slider(value = value, onValueChange = onChange, valueRange = 0f..1f)
    }
}

/** The sentence for a short code, in the table's language. */
@Composable
fun ocrCodeText(code: String): String = when (code) {
    OcrImport.CODE_NO_PHOTO -> stringResource(R.string.ocr_error_no_photo)
    OcrImport.CODE_NOT_JPEG -> stringResource(R.string.ocr_error_not_jpeg)
    OcrImport.CODE_TOO_LARGE -> stringResource(R.string.ocr_error_too_large)
    OcrImport.CODE_NO_TEXT -> stringResource(R.string.ocr_error_no_text)
    OcrImport.CODE_NO_KEY -> stringResource(R.string.ocr_error_no_key)
    OcrImport.CODE_NO_PRESET -> stringResource(R.string.ocr_error_no_preset)
    OcrImport.CODE_NO_MODEL -> stringResource(R.string.ocr_error_no_model)
    OcrImport.CODE_NO_BASE -> stringResource(R.string.ocr_error_no_base)
    OcrImport.CODE_NO_TRANSPORT -> stringResource(R.string.ocr_error_no_transport)
    OcrImport.CODE_OPCODE -> stringResource(R.string.ocr_error_opencode)
    "rejected_key" -> stringResource(R.string.ocr_error_rejected_key)
    "rate_limited" -> stringResource(R.string.ocr_error_rate_limited)
    "unreachable" -> stringResource(R.string.ocr_error_unreachable)
    "server" -> stringResource(R.string.ocr_error_server)
    "empty_reply" -> stringResource(R.string.ocr_error_empty_reply)
    else -> stringResource(R.string.ocr_error_failed)
}
