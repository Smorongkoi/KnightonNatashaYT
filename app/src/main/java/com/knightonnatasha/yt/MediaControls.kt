package com.knightonnatasha.yt

import android.content.Context
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat

/** ปุ่มพวงมาลัยและการ์ดสื่อ: เล่น/พัก และเปลี่ยนเพลง */
class MediaControls(context: Context, private val stage: () -> Stage?) {
    private val session = MediaSessionCompat(context, "KnightonNatashaYT").apply {
        setCallback(object : MediaSessionCompat.Callback() {
            override fun onPlay() { stage()?.play() }
            override fun onPause() { stage()?.pause() }
            override fun onStop() { stage()?.pause() }
            override fun onSkipToNext() { stage()?.track(true) }
            override fun onSkipToPrevious() { stage()?.track(false) }
            override fun onFastForward() { stage()?.seekBy(30) }
            override fun onRewind() { stage()?.seekBy(-30) }
            override fun onSeekTo(pos: Long) { stage()?.seekTo(pos / 1000.0) }
        })
    }
    val token get() = session.sessionToken
    private var shown: Triple<String, String, Long>? = null

    fun update(p: Playback) {
        if (!p.has) { session.isActive = false; return }
        val meta = Triple(p.title, p.artist, (p.dur * 1000).toLong())
        if (meta != shown) {
            shown = meta
            session.setMetadata(
                MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, p.title)
                    .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, p.artist)
                    .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, if (meta.third > 0) meta.third else -1)
                    .build(),
            )
        }
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_STOP or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackStateCompat.ACTION_FAST_FORWARD or PlaybackStateCompat.ACTION_REWIND or
                        PlaybackStateCompat.ACTION_SEEK_TO,
                )
                .setState(
                    if (p.playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                    (p.pos * 1000).toLong(), if (p.playing) 1f else 0f,
                ).build(),
        )
        session.isActive = true
    }

    fun release() = session.release()
}
