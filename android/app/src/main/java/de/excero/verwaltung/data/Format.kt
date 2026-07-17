package de.excero.verwaltung.data

import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Zahlen-, Währungs- und Datumsformatierung (deutsch) */
object Format {

    private val euroFormat: NumberFormat = NumberFormat.getCurrencyInstance(Locale.GERMANY)

    fun euro(betrag: Double): String = euroFormat.format(betrag)

    /** Menge ohne unnötige Nachkommastellen, deutsches Komma */
    fun menge(m: Double): String {
        val gerundet = Math.round(m * 100.0) / 100.0
        return if (gerundet == Math.floor(gerundet) && !gerundet.isInfinite()) {
            gerundet.toLong().toString()
        } else {
            String.format(Locale.GERMANY, "%.2f", gerundet).trimEnd('0').trimEnd(',')
        }
    }

    /** Tolerante Zahl-Eingabe: akzeptiert "1.234,56", "1234.56", "12" … */
    fun parseZahl(text: String): Double? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val normalisiert = if (t.contains(',')) {
            t.replace(".", "").replace(',', '.')
        } else {
            t
        }
        return normalisiert.toDoubleOrNull()
    }

    fun heuteIso(): String = LocalDate.now().toString()

    fun jetztIso(): String =
        LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"))

    /** ISO-Datum (yyyy-MM-dd) → deutsch (TT.MM.JJJJ) */
    fun deDatum(iso: String?): String {
        if (iso.isNullOrBlank()) return "–"
        val teile = iso.take(10).split("-")
        return if (teile.size == 3) "${teile[2]}.${teile[1]}.${teile[0]}" else iso
    }

    /** ISO-Datum+Zeit → deutsch mit Uhrzeit */
    fun deDatumZeit(iso: String?): String {
        if (iso.isNullOrBlank()) return "–"
        val datum = deDatum(iso)
        val zeit = if (iso.length >= 16) iso.substring(11, 16) else ""
        return if (zeit.isNotEmpty()) "$datum, $zeit" else datum
    }

    /** Nächste Artikelnummer nach dem Muster A-0001 aus vorhandenen Nummern */
    fun naechsteArtikelnummer(vorhandene: List<String>): String {
        val max = vorhandene.mapNotNull { nummer ->
            Regex("^A-(\\d+)$").find(nummer.trim())?.groupValues?.get(1)?.toIntOrNull()
        }.maxOrNull() ?: 0
        return "A-" + (max + 1).toString().padStart(4, '0')
    }

    /** Dateiname-taugliche Variante eines Namens */
    fun dateiName(name: String): String =
        name.replace(Regex("[^A-Za-z0-9äöüÄÖÜß _-]"), "_").trim().ifEmpty { "unbenannt" }
}
