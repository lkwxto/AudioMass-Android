package com.example.audiomassapp

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer

object NativeAudioTrimmer {
    @OptIn(UnstableApi::class)
    fun trimAudio(
        context: Context,
        inputUri: Uri,
        outputPath: String,
        startMs: Long,
        endMs: Long,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val clippingConfig = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(startMs)
            .setEndPositionMs(endMs)
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(inputUri)
            .setClippingConfiguration(clippingConfig)
            .build()

        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, result: ExportResult) {
                    onSuccess()
                }

                override fun onError(
                    composition: Composition,
                    result: ExportResult,
                    exception: ExportException
                ) {
                    onError(exception.message ?: "原生裁剪失败")
                }
            })
            .build()

        transformer.start(mediaItem, outputPath)
    }
}
