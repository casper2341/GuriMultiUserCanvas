package com.guri.feature.canvas.export

import android.graphics.Bitmap
import com.guri.core.model.DrawPath
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** Turns the visible strokes into PNG bytes. An interface so ViewModel tests don't need Android's Bitmap. */
interface CanvasImageRenderer {
    suspend fun renderPng(paths: List<DrawPath>, width: Int, height: Int): ByteArray
}

class BitmapCanvasImageRenderer @Inject constructor() : CanvasImageRenderer {
    // Off the main thread: drawing and PNG-encoding a full-screen bitmap takes a moment.
    override suspend fun renderPng(paths: List<DrawPath>, width: Int, height: Int): ByteArray =
        withContext(Dispatchers.Default) {
            val bitmap = CanvasImageExporter.renderPathsToBitmap(paths, width, height)
            ByteArrayOutputStream().use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                bitmap.recycle()
                stream.toByteArray()
            }
        }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class CanvasExportModule {
    @Binds
    @Singleton
    abstract fun bindCanvasImageRenderer(impl: BitmapCanvasImageRenderer): CanvasImageRenderer
}
