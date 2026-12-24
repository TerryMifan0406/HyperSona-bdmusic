package com.musicfusion.ui.teak

/** Loads a remote album image on the current platform. */
internal expect suspend fun loadRemoteArtworkBytes(url: String): ByteArray?
