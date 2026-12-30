package com.multilingo.app.audio

import androidx.annotation.RawRes
import com.multilingo.app.R

enum class SpeechStatus { INITIALIZING, READY, LANGUAGE_MISSING, UNAVAILABLE }

/** MultiLingo's own short sounds (res/raw, made by tools/sfx/make.py). */
enum class Cue(@RawRes val res: Int) {
    CORRECT(R.raw.sfx_correct), WRONG(R.raw.sfx_wrong),
    /** A finished session, by how it went. */
    DONE(R.raw.sfx_done), GOOD(R.raw.sfx_good), PERFECT(R.raw.sfx_perfect),
    STREAK(R.raw.sfx_streak), LEVEL(R.raw.sfx_level),
    /** An XP boost: switched on, saved for later, raised to a higher multiplier, run out. */
    BOOST_ON(R.raw.sfx_boost_on), BOOST_SAVED(R.raw.sfx_boost_saved), BOOST_UP(R.raw.sfx_boost_up), BOOST_END(R.raw.sfx_boost_end);

    companion object {
        fun finished(accuracy: Int) = when { accuracy >= 100 -> PERFECT; accuracy >= 70 -> GOOD; else -> DONE }
    }
}
