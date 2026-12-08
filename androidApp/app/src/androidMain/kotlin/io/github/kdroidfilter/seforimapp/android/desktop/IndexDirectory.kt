// Android's side of Pardes desktop's features/search/semantic/IndexDirectory.kt, which Android compiles
// IndependentSemanticSearch.kt and VectorIndexBuilder.kt beside: the same function, in the same package.
package io.github.kdroidfilter.seforimapp.features.search.semantic

import org.apache.lucene.store.FSDirectory
import org.apache.lucene.store.NIOFSDirectory
import java.nio.file.Path

/**
 * The directory of the Lucene index at [dir]: NIOFSDirectory, never the MMapDirectory FSDirectory.open picks on 64-bit,
 * which needs java.lang.foreign (absent on Android). The HNSW search reads its vectors through positional reads instead.
 */
internal fun indexDirectory(dir: Path): FSDirectory = NIOFSDirectory(dir)
