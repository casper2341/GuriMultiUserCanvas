package com.guri.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/** Modules of white space kept round the code: the QR spec asks for four so scanners find its edges. */
private const val QUIET_ZONE = 4

/**
 * A square QR code for [content], drawn as vector modules so it stays sharp at any size.
 *
 * Always dark on white, whatever the theme: some camera apps can't read a light-on-dark code.
 */
@Composable
fun QrCode(
    content: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val matrix = remember(content) { encodeQr(content) }
    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .semantics { this.contentDescription = contentDescription }
    ) {
        val modules = matrix.width + 2 * QUIET_ZONE
        val cell = size.minDimension / modules
        drawRect(Color.White)
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix[x, y]) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset((x + QUIET_ZONE) * cell, (y + QUIET_ZONE) * cell),
                        // A hair wider than one cell, so anti-aliasing leaves no seams between modules.
                        size = Size(cell + 0.5f, cell + 0.5f)
                    )
                }
            }
        }
    }
}

/** The bare modules: the quiet zone is drawn by [QrCode], not stored. */
internal fun encodeQr(content: String): BitMatrix = QRCodeWriter().encode(
    content,
    BarcodeFormat.QR_CODE,
    0,
    0,
    mapOf(
        EncodeHintType.MARGIN to 0,
        // No CHARACTER_SET hint: it adds an ECI header that some older scanners can't read, and
        // invite links are plain ASCII anyway.
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M
    )
)
