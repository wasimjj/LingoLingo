package com.multilingo.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.getValue

class SoundEffects(context: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    // Loading takes a moment; a cue asked for before then is simply not heard.
    private val ids = Cue.entries.associateWith { pool.load(context, it.res, 1) }

    fun play(cue: Cue) { runCatching { pool.play(ids.getValue(cue), 1f, 1f, 1, 0, 1f) } }

    fun release() = pool.release()
}
