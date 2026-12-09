package io.github.kdroidfilter.seforimapp.features.biographies

import kotlinx.serialization.json.Json
import java.io.File

/**
 * A bundle of made-up cards in abaye's format (Biographies.kt), for the tests whose screens show the biographies: none of
 * his cards go in, and the tests have no file of them beside a library.
 */
internal object SyntheticBiographies {
    private val ERAS = listOf("tannaim" to "תנאים", "amoraim" to "אמוראים", "rishonim" to "ראשונים", "acharonim" to "אחרונים")
    private val NAMES = listOf("ראובן", "שמעון", "לוי", "יהודה", "יששכר", "זבולון", "דן", "נפתלי", "גד", "אשר")
    private val FATHERS = listOf("יוסף", "בנימין", "אפרים", "מנשה")

    /** The bundle's file, its JSON as it is: written once, for every test that shows or imports it. */
    val file: File by lazy {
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
        File.createTempFile("biographies", ".json").also {
            it.deleteOnExit()
            it.writeText(Json.encodeToString(BiographiesBundle.serializer(), bundle))
        }
    }

    /** The app's screens shown these cards (BiographiesData), until [hide]. */
    fun show() {
        BiographiesData.close()
        BiographiesData.locate = { file }
    }

    /** The app's screens back to the cards beside the library, which the tests have none of. */
    fun hide() {
        BiographiesData.close()
        BiographiesData.locate = { null }
    }
}
