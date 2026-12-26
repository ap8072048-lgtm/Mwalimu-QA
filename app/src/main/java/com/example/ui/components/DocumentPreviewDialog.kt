package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.formatFileSize
import com.example.ui.i18n.LocalAppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_TEXT_PREVIEW_BYTES = 200 * 1024

private enum class PreviewKind {
    PDF,
    IMAGE,
    TEXT,
    UNSUPPORTED
}

private fun classifyPreviewKind(fileName: String, mimeType: String?): PreviewKind {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    val mime = mimeType.orEmpty().lowercase()
    return when {
        ext == "pdf" || mime == "application/pdf" -> PreviewKind.PDF
        mime.startsWith("image/") || ext in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp") -> PreviewKind.IMAGE
        mime.startsWith("text/") ||
            mime in setOf("application/json", "application/xml", "application/javascript") ||
            ext in setOf(
                "txt", "md", "csv", "tsv", "json", "xml", "html", "htm",
                "kt", "java", "py", "js", "ts", "css", "sql", "log",
                "yaml", "yml", "ini", "cfg", "properties", "sh", "c", "cpp", "h"
            ) -> PreviewKind.TEXT
        else -> PreviewKind.UNSUPPORTED
    }
}

fun canPreviewDocumentInApp(fileName: String?, mimeType: String?): Boolean =
    classifyPreviewKind(fileName.orEmpty(), mimeType) != PreviewKind.UNSUPPORTED

@Composable
fun DocumentPreviewDialog(
    file: File,
    fileName: String,
    mimeType: String?,
    fileSizeBytes: Long?,
    onOpenExternal: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val kind = remember(fileName, mimeType) { classifyPreviewKind(fileName, mimeType) }
    val sizeLabel = remember(fileSizeBytes, file) {
        val bytes = fileSizeBytes?.takeIf { it > 0L } ?: file.length()
        if (bytes > 0L) formatFileSize(bytes) else ""
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_preview_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.cancel)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fileName.ifBlank { "Document" },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (sizeLabel.isNotBlank()) {
                            Text(
                                text = sizeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("preview_share_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = strings.shareFileAction)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                    contentAlignment = Alignment.Center
                ) {
                    when (kind) {
                        PreviewKind.PDF -> PdfPreviewBody(file = file)
                        PreviewKind.IMAGE -> ImageFilePreviewBody(file = file, contentDescription = fileName)
                        PreviewKind.TEXT -> TextFilePreviewBody(file = file)
                        PreviewKind.UNSUPPORTED -> UnsupportedPreviewBody(
                            fileName = fileName,
                            sizeLabel = sizeLabel,
                            onOpenExternal = onOpenExternal
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Bottom actions bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onOpenExternal,
                        modifier = Modifier.weight(1f).testTag("preview_open_external_button")
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onSave,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.weight(1f).testTag("preview_save_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.save, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPreviewBody(file: File) {
    var pfd by remember(file) { mutableStateOf<ParcelFileDescriptor?>(null) }
    var renderer by remember(file) { mutableStateOf<PdfRenderer?>(null) }
    var pageCount by remember(file) { mutableIntStateOf(0) }
    var pageIndex by remember(file) { mutableIntStateOf(0) }
    var pageBitmap by remember(file) { mutableStateOf<Bitmap?>(null) }
    var errorMsg by remember(file) { mutableStateOf<String?>(null) }
    var isLoading by remember(file) { mutableStateOf(true) }
    var scale by remember(pageIndex) { mutableFloatStateOf(1f) }
    var offsetX by remember(pageIndex) { mutableFloatStateOf(0f) }
    var offsetY by remember(pageIndex) { mutableFloatStateOf(0f) }

    DisposableEffect(file) {
        onDispose {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
            renderer = null
            pfd = null
        }
    }

    LaunchedEffect(file) {
        isLoading = true
        errorMsg = null
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                val r = PdfRenderer(fd)
                fd to r
            }
        }
        opened.onSuccess { (fd, r) ->
            pfd = fd
            renderer = r
            pageCount = r.pageCount
            if (r.pageCount == 0) {
                errorMsg = "This PDF has no pages."
                isLoading = false
            }
        }.onFailure { err ->
            errorMsg = err.localizedMessage ?: "Could not render PDF."
            isLoading = false
        }
    }

    LaunchedEffect(renderer, pageIndex) {
        val activeRenderer = renderer ?: return@LaunchedEffect
        if (pageCount <= 0) return@LaunchedEffect
        val safeIdx = pageIndex.coerceIn(0, pageCount - 1)
        isLoading = true
        val bmpRes = withContext(Dispatchers.IO) {
            runCatching {
                activeRenderer.openPage(safeIdx).use { page ->
                    val targetWidth = (page.width * 2).coerceIn(640, 1600)
                    val targetHeight = (targetWidth * (page.height.toFloat() / page.width.coerceAtLeast(1))).toInt()
                        .coerceIn(480, 2400)
                    val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            }
        }
        bmpRes.onSuccess { pageBitmap = it }
            .onFailure { errorMsg = it.localizedMessage ?: "Could not render page." }
        isLoading = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(pageIndex) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        if (nextScale > 1f) {
                            offsetX += pan.x
                            offsetY += pan.y
                        } else {
                            offsetX = 0f
                            offsetY = 0f
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                errorMsg != null -> Text(
                    text = errorMsg.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp)
                )
                isLoading && pageBitmap == null -> CircularProgressIndicator()
                pageBitmap != null -> Image(
                    bitmap = pageBitmap!!.asImageBitmap(),
                    contentDescription = "PDF page ${pageIndex + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        }
                )
            }
        }

        if (pageCount > 1) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { if (pageIndex > 0) pageIndex-- },
                        enabled = pageIndex > 0,
                        modifier = Modifier.testTag("pdf_prev_page")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Previous page")
                    }
                    Text(
                        text = "Page ${pageIndex + 1} / $pageCount",
                        style = MaterialTheme.typography.labelLarge
                    )
                    IconButton(
                        onClick = { if (pageIndex < pageCount - 1) pageIndex++ },
                        enabled = pageIndex < pageCount - 1,
                        modifier = Modifier.testTag("pdf_next_page")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Next page")
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageFilePreviewBody(file: File, contentDescription: String) {
    var bitmap by remember(file) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(file) { mutableStateOf(false) }
    var scale by remember(file) { mutableFloatStateOf(1f) }
    var offsetX by remember(file) { mutableFloatStateOf(0f) }
    var offsetY by remember(file) { mutableFloatStateOf(0f) }

    LaunchedEffect(file) {
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(file.absolutePath, opts)
                    ?: error("Unsupported image data.")
            }
        }
        decoded.onSuccess { bitmap = it }.onFailure { failed = true }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.92f))
            .pointerInput(file) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val next = (scale * zoom).coerceIn(1f, 4f)
                    scale = next
                    if (next > 1f) {
                        offsetX += pan.x
                        offsetY += pan.y
                    } else {
                        offsetX = 0f
                        offsetY = 0f
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        when {
            failed -> Text("Could not preview this image.", color = Color.White)
            bitmap == null -> CircularProgressIndicator(color = Color.White)
            else -> Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        translationY = offsetY
                    }
            )
        }
    }
}

@Composable
private fun TextFilePreviewBody(file: File) {
    var content by remember(file) { mutableStateOf<String?>(null) }
    var truncated by remember(file) { mutableStateOf(false) }
    var errorMsg by remember(file) { mutableStateOf<String?>(null) }

    LaunchedEffect(file) {
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val len = file.length()
                val isTrunc = len > MAX_TEXT_PREVIEW_BYTES
                val bytes = file.inputStream().use { input ->
                    val buf = ByteArray(minOf(len, MAX_TEXT_PREVIEW_BYTES.toLong()).toInt().coerceAtLeast(0))
                    var total = 0
                    while (total < buf.size) {
                        val read = input.read(buf, total, buf.size - total)
                        if (read <= 0) break
                        total += read
                    }
                    if (total == buf.size) buf else buf.copyOf(total)
                }
                String(bytes, Charsets.UTF_8) to isTrunc
            }
        }
        res.onSuccess { (text, isTrunc) ->
            content = text
            truncated = isTrunc
        }.onFailure {
            errorMsg = it.localizedMessage ?: "Could not read text file."
        }
    }

    when {
        errorMsg != null -> Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(24.dp))
        content == null -> CircularProgressIndicator()
        else -> Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (truncated) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "Showing the first 200 KB. Open or save to view the full file.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
            Text(
                text = content.orEmpty(),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun UnsupportedPreviewBody(
    fileName: String,
    sizeLabel: String,
    onOpenExternal: () -> Unit
) {
    val ext = fileName.substringAfterLast('.', "").uppercase().ifBlank { "FILE" }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = fileName,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Text(
            text = fileName,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Text(
            text = listOf(ext, sizeLabel).filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "In-app preview is available for PDFs, images, and text files. Use Open to view this document in another app.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        FilledTonalButton(onClick = onOpenExternal, shape = RoundedCornerShape(50)) {
            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Open with app")
        }
    }
}
