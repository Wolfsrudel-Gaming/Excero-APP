package de.excero.verwaltung.export

import android.content.Context
import de.excero.verwaltung.data.Db
import de.excero.verwaltung.data.Format
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * ZIP-Export aller Daten:
 *  - daten.json           – vollständiger, maschinenlesbarer Datenbestand
 *  - csv (Ordner)         – Tabellen für Excel/LibreOffice (Semikolon, UTF-8 mit BOM)
 *  - fotos/<Baustelle>/…  – alle Baustellenfotos
 */
object Exporter {

    fun dateiname(): String =
        "excero-export-" +
            LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm")) + ".zip"

    fun exportiereZip(context: Context, out: OutputStream) {
        val db = Db.get(context)
        val artikel = db.alleArtikel(mitInaktiven = true)
        val buchungen = db.buchungen(limit = Int.MAX_VALUE)
        val baustellen = db.alleBaustellen()
        val fotos = db.alleFotos()
        val baustellenNamen = baustellen.associate { it.id to it.name }

        ZipOutputStream(out.buffered()).use { zip ->

            // ---------- daten.json ----------
            val json = JSONObject().apply {
                put("app", "EXCERO Verwaltung (Android)")
                put("formatVersion", 1)
                put("exportiert", Format.jetztIso())
                put("artikel", JSONArray(artikel.map { a ->
                    JSONObject().apply {
                        put("id", a.id); put("artikelnummer", a.artikelnummer); put("name", a.name)
                        put("beschreibung", a.beschreibung); put("kategorie", a.kategorie)
                        put("einheit", a.einheit); put("ekPreis", a.ekPreis)
                        put("gewinnProzent", a.gewinnProzent); put("vkPreis", a.vkPreis)
                        put("bestand", a.bestand); put("minBestand", a.minBestand)
                        put("aktiv", a.aktiv); put("erstellt", a.erstellt)
                    }
                }))
                put("buchungen", JSONArray(buchungen.map { b ->
                    JSONObject().apply {
                        put("id", b.id); put("artikelId", b.artikelId)
                        put("artikelnummer", b.artikelnummer)
                        put("menge", b.menge); put("grund", b.grund)
                        put("baustelleId", b.baustelleId ?: JSONObject.NULL)
                        put("erstellt", b.erstellt)
                    }
                }))
                put("baustellen", JSONArray(baustellen.map { b ->
                    JSONObject().apply {
                        put("id", b.id); put("name", b.name); put("ort", b.ort)
                        put("auftraggeber", b.auftraggeber); put("status", b.status)
                        put("notizen", b.notizen); put("beginn", b.beginn)
                        put("erstellt", b.erstellt)
                        put("taetigkeiten", JSONArray(db.taetigkeiten(b.id).map { t ->
                            JSONObject().apply {
                                put("id", t.id); put("datum", t.datum); put("text", t.text)
                                put("stunden", t.stunden); put("erstellt", t.erstellt)
                            }
                        }))
                        put("material", JSONArray(db.materialEinsatz(b.id).map { m ->
                            JSONObject().apply {
                                put("artikelnummer", m.artikelnummer); put("name", m.name)
                                put("einheit", m.einheit); put("verbraucht", m.verbraucht)
                                put("wertVk", m.wertVk)
                            }
                        }))
                    }
                }))
                put("fotos", JSONArray(fotos.map { f ->
                    JSONObject().apply {
                        put("id", f.id); put("baustelleId", f.baustelleId)
                        put("datei", zipFotoPfad(f.baustelleId, baustellenNamen, f.pfad))
                        put("kommentar", f.kommentar); put("erstellt", f.erstellt)
                    }
                }))
            }
            zip.eintrag("daten.json", json.toString(2).toByteArray(Charsets.UTF_8))

            // ---------- CSV-Dateien ----------
            zip.eintrag("csv/artikel.csv", csv(
                listOf("Artikelnummer", "Name", "Beschreibung", "Kategorie", "Einheit",
                    "EK-Preis", "Gewinn %", "VK-Preis", "Bestand", "Mindestbestand", "Aktiv"),
                artikel.map { a ->
                    listOf(a.artikelnummer, a.name, a.beschreibung, a.kategorie, a.einheit,
                        deZahl(a.ekPreis), deZahl(a.gewinnProzent), deZahl(a.vkPreis),
                        deZahl(a.bestand), deZahl(a.minBestand), if (a.aktiv) "ja" else "nein")
                }))
            zip.eintrag("csv/buchungen.csv", csv(
                listOf("Zeitpunkt", "Artikelnummer", "Artikel", "Menge", "Einheit", "Grund", "Baustelle"),
                buchungen.map { b ->
                    listOf(b.erstellt, b.artikelnummer, b.artikelName, deZahl(b.menge),
                        b.einheit, b.grund, b.baustelleName ?: "")
                }))
            zip.eintrag("csv/baustellen.csv", csv(
                listOf("Name", "Ort", "Auftraggeber", "Status", "Beginn", "Notizen"),
                baustellen.map { b ->
                    listOf(b.name, b.ort, b.auftraggeber, b.status, b.beginn, b.notizen)
                }))
            zip.eintrag("csv/taetigkeiten.csv", csv(
                listOf("Baustelle", "Datum", "Tätigkeit", "Stunden"),
                baustellen.flatMap { b ->
                    db.taetigkeiten(b.id).map { t ->
                        listOf(b.name, t.datum, t.text, deZahl(t.stunden))
                    }
                }))
            zip.eintrag("csv/material.csv", csv(
                listOf("Baustelle", "Artikelnummer", "Artikel", "Verbraucht", "Einheit", "Wert (VK)"),
                baustellen.flatMap { b ->
                    db.materialEinsatz(b.id).map { m ->
                        listOf(b.name, m.artikelnummer, m.name, deZahl(m.verbraucht),
                            m.einheit, deZahl(m.wertVk))
                    }
                }))

            // ---------- Fotos ----------
            for (f in fotos) {
                val datei = File(f.pfad)
                if (!datei.isFile) continue
                zip.putNextEntry(ZipEntry(zipFotoPfad(f.baustelleId, baustellenNamen, f.pfad)))
                datei.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private fun zipFotoPfad(baustelleId: Long, namen: Map<Long, String>, pfad: String): String {
        val ordner = Format.dateiName(namen[baustelleId] ?: "Baustelle_$baustelleId")
        return "fotos/$ordner/${File(pfad).name}"
    }

    private fun ZipOutputStream.eintrag(name: String, inhalt: ByteArray) {
        putNextEntry(ZipEntry(name))
        write(inhalt)
        closeEntry()
    }

    /** Deutsche Dezimaldarstellung für Excel-CSV */
    private fun deZahl(d: Double): String = Format.menge(d)

    private fun csv(kopf: List<String>, zeilen: List<List<String>>): ByteArray {
        val sb = StringBuilder("\uFEFF") // BOM, damit Excel UTF-8/Umlaute erkennt
        (listOf(kopf) + zeilen).forEach { zeile ->
            sb.append(zeile.joinToString(";") { feld ->
                if (feld.contains(';') || feld.contains('"') || feld.contains('\n')) {
                    "\"" + feld.replace("\"", "\"\"") + "\""
                } else feld
            })
            sb.append("\r\n")
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }
}
