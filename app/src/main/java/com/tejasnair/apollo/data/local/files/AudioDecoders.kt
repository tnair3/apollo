package com.tejasnair.apollo.data.local.files

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.RenderersFactory
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

/**
 * Plays songs with the phone's own decoders, except for ALAC.
 */
@OptIn(UnstableApi::class)
internal fun audioDecoders(context: Context): RenderersFactory =
    DefaultRenderersFactory(context)
        .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        .setMediaCodecSelector { mimeType, isSecure, isTunneling ->
            if (mimeType == MimeTypes.AUDIO_ALAC) emptyList()
            else MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, isSecure, isTunneling)
        }
