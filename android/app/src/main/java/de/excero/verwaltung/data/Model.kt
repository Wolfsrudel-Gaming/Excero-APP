package de.excero.verwaltung.data

/** Lagerartikel */
data class Artikel(
    val id: Long = 0,
    val artikelnummer: String,
    val name: String,
    val beschreibung: String = "",
    val kategorie: String = "",
    val einheit: String = "Stück",
    val ekPreis: Double = 0.0,
    val gewinnProzent: Double = 0.0,
    val vkPreis: Double = 0.0,
    val bestand: Double = 0.0,
    val minBestand: Double = 0.0,
    val aktiv: Boolean = true,
    val erstellt: String = "",
) {
    val unterMindestbestand: Boolean get() = aktiv && bestand <= minBestand
}

/** Lagerbuchung: positiv = Einbuchung, negativ = Ausbuchung */
data class Buchung(
    val id: Long = 0,
    val artikelId: Long,
    val menge: Double,
    val grund: String = "",
    val baustelleId: Long? = null,
    val erstellt: String = "",
    // aus JOINs:
    val artikelnummer: String = "",
    val artikelName: String = "",
    val einheit: String = "",
    val baustelleName: String? = null,
)

object BaustellenStatus {
    const val GEPLANT = "geplant"
    const val LAUFEND = "laufend"
    const val ABGESCHLOSSEN = "abgeschlossen"
    val ALLE = listOf(GEPLANT, LAUFEND, ABGESCHLOSSEN)
}

data class Baustelle(
    val id: Long = 0,
    val name: String,
    val ort: String = "",
    val auftraggeber: String = "",
    val status: String = BaustellenStatus.GEPLANT,
    val notizen: String = "",
    val beginn: String = "",       // ISO-Datum, optional
    val erstellt: String = "",
)

data class Taetigkeit(
    val id: Long = 0,
    val baustelleId: Long,
    val datum: String,             // ISO-Datum
    val text: String,
    val stunden: Double = 0.0,
    val erstellt: String = "",
)

data class Foto(
    val id: Long = 0,
    val baustelleId: Long,
    val pfad: String,              // absoluter Pfad im App-Speicher
    val kommentar: String = "",
    val erstellt: String = "",
)

/** Aggregierter Materialeinsatz einer Baustelle */
data class MaterialPosten(
    val artikelId: Long,
    val artikelnummer: String,
    val name: String,
    val einheit: String,
    val verbraucht: Double,        // Summe der Entnahmen minus Rückgaben
    val wertVk: Double,            // verbraucht × VK-Preis
)
