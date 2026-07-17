package de.excero.verwaltung

import de.excero.verwaltung.data.Format
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatTest {

    @Test
    fun artikelnummerBeginntBeiEins() {
        assertEquals("A-0001", Format.naechsteArtikelnummer(emptyList()))
    }

    @Test
    fun artikelnummerZaehltHoch() {
        assertEquals("A-0004", Format.naechsteArtikelnummer(listOf("A-0001", "A-0003", "B-9999")))
    }

    @Test
    fun artikelnummerIgnoriertFremdeFormate() {
        assertEquals("A-0001", Format.naechsteArtikelnummer(listOf("X123", "Schraube")))
    }

    @Test
    fun parseZahlDeutsch() {
        assertEquals(1234.56, Format.parseZahl("1.234,56")!!, 0.0001)
        assertEquals(12.5, Format.parseZahl("12,5")!!, 0.0001)
    }

    @Test
    fun parseZahlEnglischUndGanz() {
        assertEquals(1234.56, Format.parseZahl("1234.56")!!, 0.0001)
        assertEquals(7.0, Format.parseZahl("7")!!, 0.0001)
    }

    @Test
    fun parseZahlLeerIstNull() {
        assertNull(Format.parseZahl(""))
        assertNull(Format.parseZahl("abc"))
    }

    @Test
    fun mengeOhneNachkommastellen() {
        assertEquals("5", Format.menge(5.0))
        assertEquals("2,5", Format.menge(2.5))
        assertEquals("0,25", Format.menge(0.25))
    }

    @Test
    fun datumDeutsch() {
        assertEquals("17.07.2026", Format.deDatum("2026-07-17"))
        assertEquals("–", Format.deDatum(null))
        assertEquals("17.07.2026, 09:30", Format.deDatumZeit("2026-07-17T09:30:12"))
    }

    @Test
    fun dateiNameBereinigt() {
        assertEquals("Baustelle Müller_", Format.dateiName("Baustelle Müller/"))
        assertEquals("unbenannt", Format.dateiName(""))
    }
}
