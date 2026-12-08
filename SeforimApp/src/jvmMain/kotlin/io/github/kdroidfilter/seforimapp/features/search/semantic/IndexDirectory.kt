package io.github.kdroidfilter.seforimapp.features.search.semantic

import org.apache.lucene.store.FSDirectory
import java.nio.file.Path

/** The directory of the Lucene index at [dir], as Lucene chooses it (MMapDirectory on a 64-bit JVM). */
internal fun indexDirectory(dir: Path): FSDirectory = FSDirectory.open(dir)
