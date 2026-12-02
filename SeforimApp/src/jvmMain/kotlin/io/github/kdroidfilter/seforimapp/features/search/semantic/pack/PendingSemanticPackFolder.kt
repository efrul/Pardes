package io.github.kdroidfilter.seforimapp.features.search.semantic.pack

import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.databasesDir
import io.github.vinceglb.filekit.path
import java.io.File

/**
 * Where [PendingSemanticPack] keeps its request by default: the app's own databases folder, as
 * [io.github.kdroidfilter.seforimapp.framework.database.PendingLibraryMove]'s. Apart from it, so that Pardes for Android,
 * whose request is in its own files folder, compiles PendingSemanticPack.kt as it is.
 */
internal fun defaultMarkerDir(): File = File(FileKit.databasesDir.path).apply { mkdirs() }
