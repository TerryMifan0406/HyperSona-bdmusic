package com.aritxonly.bdfun.account

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Resolve local files on IO and hand the playable queue to the shared MusicPlayback engine. */
suspend fun playLocalSongs(context: Context, songs: List<LocalSong>, startIndex: Int): Boolean {
    if (songs.isEmpty()) return false
    val appContext = context.applicationContext
    val store = LocalMusicStore(appContext)
    val queue = withContext(Dispatchers.IO) {
        songs.mapNotNull { song ->
            val path = store.playablePath(song) ?: return@mapNotNull null
            MusicQueueItem(
                provider = HyperSonaProvider.KUGOU,
                track = song.toHyperSonaTrack(),
                url = path,
                localPath = path,
            )
        }
    }
    if (queue.isEmpty()) return false
    val requestedId = songs.getOrNull(startIndex)?.id
    val queueIndex = queue.indexOfFirst { it.track.id == requestedId }.coerceAtLeast(0)
    MusicPlayback.playQueue(appContext, queue, queueIndex)
    return true
}
