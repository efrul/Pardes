package io.github.kdroidfilter.seforimapp.features.biographies

import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/**
 * A bundle of made-up cards in abaye's format (Biographies.kt), which the tests' pack of Sefaria's data carries in place
 * of his (SefariaPackBuilder), for the tests whose screens show the biographies: none of his cards go in, and the
 * repository has no file of them.
 */
internal object SyntheticBiographies {
    private val ERAS = listOf("tannaim" to "תנאים", "amoraim" to "אמוראים", "rishonim" to "ראשונים", "acharonim" to "אחרונים")
    private val NAMES = listOf("ראובן", "שמעון", "לוי", "יהודה", "יששכר", "זבולון", "דן", "נפתלי", "גד", "אשר")
    private val FATHERS = listOf("יוסף", "בנימין", "אפרים", "מנשה")

    /** The bundle's file, gzipped as his release's is: made once, for every test that shows it. */
    val gzipped: ByteArray by lazy {
        val entries =
            FATHERS.flatMapIndexed { at, father ->
                NAMES.mapIndexed { index, name ->
                    Biography(
                        id = "p${at * NAMES.size + index}",
                        era = ERAS[at].first,
                        name = "רבי $name בן $father",
                        generation = "דור ${index + 1}",
                    )
                }
            }
        val bundle =
            BiographiesBundle(
                format = Biographies.FORMAT,
                version = Biographies.VERSION,
                eras = ERAS.map { (key, label) -> BiographyEra(key, label) },
                entries = entries,
            )
        val json = Json.encodeToString(BiographiesBundle.serializer(), bundle).encodeToByteArray()
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(json) } }.toByteArray()
    }
}
