package de.excero.verwaltung.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

/**
 * Lokale, offline arbeitende Datenbank (SQLite).
 * Alle Daten bleiben auf dem Gerät; Export erfolgt über den ZIP-Export.
 */
class Db private constructor(private val appContext: Context) :
    SQLiteOpenHelper(appContext, "excero.db", null, 1) {

    companion object {
        @Volatile private var instanz: Db? = null

        fun get(context: Context): Db =
            instanz ?: synchronized(this) {
                instanz ?: Db(context.applicationContext).also { instanz = it }
            }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE artikel (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                artikelnummer TEXT NOT NULL UNIQUE,
                name TEXT NOT NULL,
                beschreibung TEXT NOT NULL DEFAULT '',
                kategorie TEXT NOT NULL DEFAULT '',
                einheit TEXT NOT NULL DEFAULT 'Stück',
                ek_preis REAL NOT NULL DEFAULT 0,
                gewinn_prozent REAL NOT NULL DEFAULT 0,
                vk_preis REAL NOT NULL DEFAULT 0,
                bestand REAL NOT NULL DEFAULT 0,
                min_bestand REAL NOT NULL DEFAULT 0,
                aktiv INTEGER NOT NULL DEFAULT 1,
                erstellt TEXT NOT NULL
            )"""
        )
        db.execSQL(
            """CREATE TABLE baustellen (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                ort TEXT NOT NULL DEFAULT '',
                auftraggeber TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL DEFAULT 'geplant',
                notizen TEXT NOT NULL DEFAULT '',
                beginn TEXT NOT NULL DEFAULT '',
                erstellt TEXT NOT NULL
            )"""
        )
        db.execSQL(
            """CREATE TABLE buchungen (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                artikel_id INTEGER NOT NULL REFERENCES artikel(id),
                menge REAL NOT NULL,
                grund TEXT NOT NULL DEFAULT '',
                baustelle_id INTEGER REFERENCES baustellen(id),
                erstellt TEXT NOT NULL
            )"""
        )
        db.execSQL("CREATE INDEX idx_buchungen_artikel ON buchungen(artikel_id)")
        db.execSQL("CREATE INDEX idx_buchungen_baustelle ON buchungen(baustelle_id)")
        db.execSQL(
            """CREATE TABLE taetigkeiten (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                baustelle_id INTEGER NOT NULL REFERENCES baustellen(id),
                datum TEXT NOT NULL,
                text TEXT NOT NULL,
                stunden REAL NOT NULL DEFAULT 0,
                erstellt TEXT NOT NULL
            )"""
        )
        db.execSQL("CREATE INDEX idx_taetigkeiten_baustelle ON taetigkeiten(baustelle_id)")
        db.execSQL(
            """CREATE TABLE fotos (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                baustelle_id INTEGER NOT NULL REFERENCES baustellen(id),
                pfad TEXT NOT NULL,
                kommentar TEXT NOT NULL DEFAULT '',
                erstellt TEXT NOT NULL
            )"""
        )
        db.execSQL("CREATE INDEX idx_fotos_baustelle ON fotos(baustelle_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 – noch keine Migrationen.
    }

    // ---------- Cursor-Helfer ----------

    private fun Cursor.text(spalte: String): String = getString(getColumnIndexOrThrow(spalte)) ?: ""
    private fun Cursor.zahl(spalte: String): Double = getDouble(getColumnIndexOrThrow(spalte))
    private fun Cursor.ganz(spalte: String): Long = getLong(getColumnIndexOrThrow(spalte))
    private fun Cursor.ganzOderNull(spalte: String): Long? {
        val i = getColumnIndexOrThrow(spalte)
        return if (isNull(i)) null else getLong(i)
    }
    private fun Cursor.textOderNull(spalte: String): String? {
        val i = getColumnIndexOrThrow(spalte)
        return if (isNull(i)) null else getString(i)
    }

    private fun Cursor.alsArtikel() = Artikel(
        id = ganz("id"), artikelnummer = text("artikelnummer"), name = text("name"),
        beschreibung = text("beschreibung"), kategorie = text("kategorie"), einheit = text("einheit"),
        ekPreis = zahl("ek_preis"), gewinnProzent = zahl("gewinn_prozent"), vkPreis = zahl("vk_preis"),
        bestand = zahl("bestand"), minBestand = zahl("min_bestand"),
        aktiv = ganz("aktiv") != 0L, erstellt = text("erstellt"),
    )

    private fun Cursor.alsBaustelle() = Baustelle(
        id = ganz("id"), name = text("name"), ort = text("ort"),
        auftraggeber = text("auftraggeber"), status = text("status"),
        notizen = text("notizen"), beginn = text("beginn"), erstellt = text("erstellt"),
    )

    private fun <T> Cursor.alleZeilen(zeile: Cursor.() -> T): List<T> = use {
        val liste = mutableListOf<T>()
        while (moveToNext()) liste.add(zeile())
        liste
    }

    // ---------- Artikel ----------

    fun alleArtikel(mitInaktiven: Boolean = false): List<Artikel> {
        val filter = if (mitInaktiven) "" else "WHERE aktiv = 1"
        return readableDatabase.rawQuery(
            "SELECT * FROM artikel $filter ORDER BY artikelnummer", null
        ).alleZeilen { alsArtikel() }
    }

    fun artikel(id: Long): Artikel? =
        readableDatabase.rawQuery("SELECT * FROM artikel WHERE id = ?", arrayOf(id.toString()))
            .alleZeilen { alsArtikel() }.firstOrNull()

    fun naechsteArtikelnummer(): String {
        val nummern = readableDatabase.rawQuery("SELECT artikelnummer FROM artikel", null)
            .alleZeilen { text("artikelnummer") }
        return Format.naechsteArtikelnummer(nummern)
    }

    /** @return Fehlermeldung oder null bei Erfolg */
    fun neuerArtikel(a: Artikel, anfangsbestand: Double): String? {
        val werte = ContentValues().apply {
            put("artikelnummer", a.artikelnummer)
            put("name", a.name)
            put("beschreibung", a.beschreibung)
            put("kategorie", a.kategorie)
            put("einheit", a.einheit)
            put("ek_preis", a.ekPreis)
            put("gewinn_prozent", a.gewinnProzent)
            put("vk_preis", a.vkPreis)
            put("bestand", anfangsbestand)
            put("min_bestand", a.minBestand)
            put("aktiv", 1)
            put("erstellt", Format.jetztIso())
        }
        val db = writableDatabase
        db.beginTransaction()
        try {
            val id = db.insertWithOnConflict("artikel", null, werte, SQLiteDatabase.CONFLICT_IGNORE)
            if (id == -1L) return "Artikelnummer ${a.artikelnummer} existiert bereits"
            if (anfangsbestand != 0.0) {
                db.insert("buchungen", null, ContentValues().apply {
                    put("artikel_id", id)
                    put("menge", anfangsbestand)
                    put("grund", "Anfangsbestand")
                    put("erstellt", Format.jetztIso())
                })
            }
            db.setTransactionSuccessful()
            return null
        } finally {
            db.endTransaction()
        }
    }

    fun artikelAktualisieren(a: Artikel) {
        writableDatabase.update("artikel", ContentValues().apply {
            put("name", a.name)
            put("beschreibung", a.beschreibung)
            put("kategorie", a.kategorie)
            put("einheit", a.einheit)
            put("ek_preis", a.ekPreis)
            put("gewinn_prozent", a.gewinnProzent)
            put("vk_preis", a.vkPreis)
            put("min_bestand", a.minBestand)
            put("aktiv", if (a.aktiv) 1 else 0)
        }, "id = ?", arrayOf(a.id.toString()))
    }

    /**
     * Ein-/Ausbuchen in einer Transaktion (Menge positiv = ein, negativ = aus).
     * @return Fehlermeldung oder null bei Erfolg
     */
    fun buchen(artikelId: Long, menge: Double, grund: String, baustelleId: Long? = null): String? {
        if (menge == 0.0) return "Menge angeben"
        val db = writableDatabase
        db.beginTransaction()
        try {
            val a = db.rawQuery("SELECT * FROM artikel WHERE id = ?", arrayOf(artikelId.toString()))
                .alleZeilen { alsArtikel() }.firstOrNull()
                ?: return "Artikel nicht gefunden"
            val neu = a.bestand + menge
            if (neu < 0) return "Bestand reicht nicht (aktuell ${Format.menge(a.bestand)} ${a.einheit})"
            db.update("artikel", ContentValues().apply { put("bestand", neu) },
                "id = ?", arrayOf(artikelId.toString()))
            db.insert("buchungen", null, ContentValues().apply {
                put("artikel_id", artikelId)
                put("menge", menge)
                put("grund", grund)
                if (baustelleId != null) put("baustelle_id", baustelleId)
                put("erstellt", Format.jetztIso())
            })
            db.setTransactionSuccessful()
            return null
        } finally {
            db.endTransaction()
        }
    }

    fun buchungen(limit: Int = 200, artikelId: Long? = null, baustelleId: Long? = null): List<Buchung> {
        val bedingungen = mutableListOf<String>()
        val argumente = mutableListOf<String>()
        if (artikelId != null) { bedingungen.add("b.artikel_id = ?"); argumente.add(artikelId.toString()) }
        if (baustelleId != null) { bedingungen.add("b.baustelle_id = ?"); argumente.add(baustelleId.toString()) }
        val filter = if (bedingungen.isEmpty()) "" else "WHERE " + bedingungen.joinToString(" AND ")
        argumente.add(limit.toString())
        return readableDatabase.rawQuery(
            """SELECT b.*, a.artikelnummer, a.name AS artikel_name, a.einheit,
                      bs.name AS baustelle_name
               FROM buchungen b
               JOIN artikel a ON a.id = b.artikel_id
               LEFT JOIN baustellen bs ON bs.id = b.baustelle_id
               $filter
               ORDER BY b.id DESC LIMIT ?""",
            argumente.toTypedArray()
        ).alleZeilen {
            Buchung(
                id = ganz("id"), artikelId = ganz("artikel_id"), menge = zahl("menge"),
                grund = text("grund"), baustelleId = ganzOderNull("baustelle_id"),
                erstellt = text("erstellt"), artikelnummer = text("artikelnummer"),
                artikelName = text("artikel_name"), einheit = text("einheit"),
                baustelleName = textOderNull("baustelle_name"),
            )
        }
    }

    // ---------- Baustellen ----------

    fun alleBaustellen(): List<Baustelle> =
        readableDatabase.rawQuery(
            """SELECT * FROM baustellen
               ORDER BY CASE status WHEN 'laufend' THEN 0 WHEN 'geplant' THEN 1 ELSE 2 END,
                        id DESC""", null
        ).alleZeilen { alsBaustelle() }

    fun baustelle(id: Long): Baustelle? =
        readableDatabase.rawQuery("SELECT * FROM baustellen WHERE id = ?", arrayOf(id.toString()))
            .alleZeilen { alsBaustelle() }.firstOrNull()

    fun neueBaustelle(b: Baustelle): Long =
        writableDatabase.insert("baustellen", null, ContentValues().apply {
            put("name", b.name)
            put("ort", b.ort)
            put("auftraggeber", b.auftraggeber)
            put("status", b.status)
            put("notizen", b.notizen)
            put("beginn", b.beginn)
            put("erstellt", Format.jetztIso())
        })

    fun baustelleAktualisieren(b: Baustelle) {
        writableDatabase.update("baustellen", ContentValues().apply {
            put("name", b.name)
            put("ort", b.ort)
            put("auftraggeber", b.auftraggeber)
            put("status", b.status)
            put("notizen", b.notizen)
            put("beginn", b.beginn)
        }, "id = ?", arrayOf(b.id.toString()))
    }

    /** Aggregierter Materialeinsatz (Entnahmen minus Rückgaben) einer Baustelle */
    fun materialEinsatz(baustelleId: Long): List<MaterialPosten> =
        readableDatabase.rawQuery(
            """SELECT a.id AS artikel_id, a.artikelnummer, a.name, a.einheit, a.vk_preis,
                      -SUM(b.menge) AS verbraucht
               FROM buchungen b JOIN artikel a ON a.id = b.artikel_id
               WHERE b.baustelle_id = ?
               GROUP BY a.id, a.artikelnummer, a.name, a.einheit, a.vk_preis
               HAVING SUM(b.menge) != 0
               ORDER BY a.artikelnummer""",
            arrayOf(baustelleId.toString())
        ).alleZeilen {
            val verbraucht = zahl("verbraucht")
            MaterialPosten(
                artikelId = ganz("artikel_id"), artikelnummer = text("artikelnummer"),
                name = text("name"), einheit = text("einheit"),
                verbraucht = verbraucht, wertVk = verbraucht * zahl("vk_preis"),
            )
        }

    // ---------- Tätigkeiten ----------

    fun taetigkeiten(baustelleId: Long): List<Taetigkeit> =
        readableDatabase.rawQuery(
            "SELECT * FROM taetigkeiten WHERE baustelle_id = ? ORDER BY datum DESC, id DESC",
            arrayOf(baustelleId.toString())
        ).alleZeilen {
            Taetigkeit(
                id = ganz("id"), baustelleId = ganz("baustelle_id"), datum = text("datum"),
                text = text("text"), stunden = zahl("stunden"), erstellt = text("erstellt"),
            )
        }

    fun neueTaetigkeit(t: Taetigkeit) {
        writableDatabase.insert("taetigkeiten", null, ContentValues().apply {
            put("baustelle_id", t.baustelleId)
            put("datum", t.datum)
            put("text", t.text)
            put("stunden", t.stunden)
            put("erstellt", Format.jetztIso())
        })
    }

    fun taetigkeitLoeschen(id: Long) {
        writableDatabase.delete("taetigkeiten", "id = ?", arrayOf(id.toString()))
    }

    // ---------- Fotos ----------

    fun fotos(baustelleId: Long): List<Foto> =
        readableDatabase.rawQuery(
            "SELECT * FROM fotos WHERE baustelle_id = ? ORDER BY id DESC",
            arrayOf(baustelleId.toString())
        ).alleZeilen {
            Foto(
                id = ganz("id"), baustelleId = ganz("baustelle_id"), pfad = text("pfad"),
                kommentar = text("kommentar"), erstellt = text("erstellt"),
            )
        }

    fun alleFotos(): List<Foto> =
        readableDatabase.rawQuery("SELECT * FROM fotos ORDER BY id", null).alleZeilen {
            Foto(
                id = ganz("id"), baustelleId = ganz("baustelle_id"), pfad = text("pfad"),
                kommentar = text("kommentar"), erstellt = text("erstellt"),
            )
        }

    fun neuesFoto(f: Foto): Long =
        writableDatabase.insert("fotos", null, ContentValues().apply {
            put("baustelle_id", f.baustelleId)
            put("pfad", f.pfad)
            put("kommentar", f.kommentar)
            put("erstellt", Format.jetztIso())
        })

    fun fotoKommentar(id: Long, kommentar: String) {
        writableDatabase.update("fotos", ContentValues().apply { put("kommentar", kommentar) },
            "id = ?", arrayOf(id.toString()))
    }

    fun fotoLoeschen(foto: Foto) {
        writableDatabase.delete("fotos", "id = ?", arrayOf(foto.id.toString()))
        runCatching { File(foto.pfad).delete() }
    }

    // ---------- Übersicht ----------

    data class Uebersicht(
        val artikelAktiv: Int,
        val unterMindestbestand: List<Artikel>,
        val lagerwertEk: Double,
        val baustellenLaufend: Int,
        val baustellenGeplant: Int,
        val letzteBuchungen: List<Buchung>,
    )

    fun uebersicht(): Uebersicht {
        val artikel = alleArtikel(mitInaktiven = false)
        val baustellen = alleBaustellen()
        return Uebersicht(
            artikelAktiv = artikel.size,
            unterMindestbestand = artikel.filter { it.unterMindestbestand },
            lagerwertEk = artikel.sumOf { it.bestand * it.ekPreis },
            baustellenLaufend = baustellen.count { it.status == BaustellenStatus.LAUFEND },
            baustellenGeplant = baustellen.count { it.status == BaustellenStatus.GEPLANT },
            letzteBuchungen = buchungen(limit = 5),
        )
    }
}
