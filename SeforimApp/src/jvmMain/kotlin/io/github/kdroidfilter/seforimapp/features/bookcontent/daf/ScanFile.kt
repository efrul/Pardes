package io.github.kdroidfilter.seforimapp.features.bookcontent.daf

import java.io.File

/**
 * A scan's file ([ScanSource]): on desktop, a PDF's path. Apart from ScanSource.kt, so that Pardes for Android, whose
 * scans are documents of the folder the user picked, compiles it as it is with a ScanFile of its own.
 */
typealias ScanFile = File
