package com.musicfusion.ui.design

import androidx.compose.ui.graphics.ImageBitmap

expect fun decodeArtwork(bytes: ByteArray?): ImageBitmap?
