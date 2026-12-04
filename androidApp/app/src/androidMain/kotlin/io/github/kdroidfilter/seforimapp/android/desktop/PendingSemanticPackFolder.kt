// Android's side of Pardes desktop's features/search/semantic/pack/PendingSemanticPackFolder.kt, which Android compiles
// PendingSemanticPack.kt beside: the same function, in the same package.
package io.github.kdroidfilter.seforimapp.features.search.semantic.pack

import io.github.kdroidfilter.seforimapp.android.ZayitApplication
import java.io.File

/** Where [PendingSemanticPack] keeps its request by default: the app's own files folder (desktop's databases folder). */
internal fun defaultMarkerDir(): File = ZayitApplication.instance.filesDir
