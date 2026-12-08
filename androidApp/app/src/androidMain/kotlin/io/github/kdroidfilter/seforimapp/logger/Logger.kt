// Pardes for Android: desktop's logger (the repository's logger/ module, io.github.kdroidfilter.seforimapp.logger) on
// android.util.Log, with its names and signatures, so that desktop files that log compile here unchanged. Desktop's
// writes to the console and Sentry, which a phone has neither of.
package io.github.kdroidfilter.seforimapp.logger

import android.util.Log

/** The tag every line is logged under: `adb logcat -s Pardes`. */
@PublishedApi internal const val TAG = "Pardes"

// Debug and verbose lines are built only when asked for (adb shell setprop log.tag.Pardes DEBUG): the search logs a
// line of timings for each query
@PublishedApi internal fun loggable(level: Int): Boolean = level >= Log.INFO || Log.isLoggable(TAG, level)

inline fun verboseln(message: () -> String) {
    if (loggable(Log.VERBOSE)) Log.v(TAG, message())
}

inline fun debugln(message: () -> String) {
    if (loggable(Log.DEBUG)) Log.d(TAG, message())
}

inline fun infoln(message: () -> String) {
    Log.i(TAG, message())
}

inline fun warnln(message: () -> String) {
    Log.w(TAG, message())
}

inline fun warnln(
    throwable: Throwable,
    message: () -> String = { throwable.message ?: "Warning" },
) {
    Log.w(TAG, message(), throwable)
}

inline fun errorln(message: () -> String) {
    Log.e(TAG, message())
}

inline fun errorln(
    throwable: Throwable,
    message: () -> String = { throwable.message ?: "Error" },
) {
    Log.e(TAG, message(), throwable)
}
