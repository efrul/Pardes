// Android's side of Nucleus's UpdaterConfig (dev.nucleusframework:nucleus.updater-runtime, desktop's updater), for
// Pardes desktop's files that Android compiles as they are (FeedbackSender): the same class, in the same package, with
// the version Android has, its package's.
package dev.nucleusframework.updater

import io.github.kdroidfilter.seforimapp.android.BuildConfig

/** The updater's settings, of which Android has only the app's version. */
class UpdaterConfig {
    /** The app's version: its package's versionName. */
    val currentVersion: String get() = BuildConfig.VERSION_NAME
}
