package com.guri.feature.canvas

import com.guri.core.model.DrawPath
import com.guri.feature.canvas.export.CanvasImageRenderer

/** Records what it was asked to draw and returns [png]. */
class FakeCanvasImageRenderer(var png: ByteArray = byteArrayOf(1, 2, 3)) : CanvasImageRenderer {
    val calls = mutableListOf<Triple<List<DrawPath>, Int, Int>>()

    override suspend fun renderPng(paths: List<DrawPath>, width: Int, height: Int): ByteArray {
        calls += Triple(paths, width, height)
        return png
    }
}
