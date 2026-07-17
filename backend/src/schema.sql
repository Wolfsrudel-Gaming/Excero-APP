-- KKH TV-Wartung – Serverdatenbank (PostgreSQL)
-- Phase 1: Zimmer/Stationen, Prüfbögen, Stundenzettel, Dateien-Metadaten.
-- (Das Schema ist bewusst so angelegt, dass später Lager/Artikel/Baustellen
--  als weitere Tabellen ergänzt werden können.)

CREATE TABLE IF NOT EXISTS rooms (
    id              TEXT PRIMARY KEY,          -- z. B. A4_01a
    station         TEXT NOT NULL,
    zimmer          TEXT NOT NULL,
    lebenslauf      TEXT NOT NULL DEFAULT '',
    letzte_pruefung TEXT NOT NULL DEFAULT '',  -- ISO-Datum
    tv_typ          TEXT NOT NULL DEFAULT '',
    seriennummer    TEXT NOT NULL DEFAULT '',
    freenet_id      TEXT NOT NULL DEFAULT '',
    gueltig_bis     TEXT NOT NULL DEFAULT '',  -- ISO-Datum
    inaktiv         BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at      TEXT NOT NULL DEFAULT ''   -- ISO-Datum+Zeit (LWW-Sync)
);

CREATE TABLE IF NOT EXISTS inspections (
    uuid       TEXT PRIMARY KEY,               -- geräteübergreifend eindeutig
    room_id    TEXT NOT NULL,
    datum      TEXT NOT NULL,                  -- ISO-Datum
    daten      JSONB NOT NULL,                 -- punkte, arbeiten, bemerkungen
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_inspections_room ON inspections(room_id, datum);

CREATE TABLE IF NOT EXISTS stundenzettel (
    station        TEXT NOT NULL,
    zeitraum_start TEXT NOT NULL,
    auftragsnummer TEXT NOT NULL DEFAULT '',
    datum          TEXT NOT NULL DEFAULT '',
    stunden        TEXT NOT NULL DEFAULT '',
    anfahrt        TEXT NOT NULL DEFAULT '',
    techniker      TEXT NOT NULL DEFAULT '',
    updated_at     TEXT NOT NULL DEFAULT '',
    PRIMARY KEY (station, zeitraum_start)
);

-- ===== EXCERO Lagerlogistik =====

CREATE TABLE IF NOT EXISTS artikel (
    id             SERIAL PRIMARY KEY,
    artikelnummer  TEXT UNIQUE NOT NULL,       -- z. B. A-0001
    name           TEXT NOT NULL,
    beschreibung   TEXT NOT NULL DEFAULT '',
    kategorie      TEXT NOT NULL DEFAULT '',
    einheit        TEXT NOT NULL DEFAULT 'Stück',
    ek_preis       NUMERIC(12,2) NOT NULL DEFAULT 0,   -- Einkaufspreis
    gewinn_prozent NUMERIC(8,2)  NOT NULL DEFAULT 0,   -- anpassbarer Gewinnsatz
    vk_preis       NUMERIC(12,2) NOT NULL DEFAULT 0,   -- Verkaufspreis (auto oder manuell)
    bestand        NUMERIC(14,2) NOT NULL DEFAULT 0,
    min_bestand    NUMERIC(14,2) NOT NULL DEFAULT 0,
    aktiv          BOOLEAN NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS lager_buchungen (
    id         SERIAL PRIMARY KEY,
    artikel_id INTEGER NOT NULL REFERENCES artikel(id),
    menge      NUMERIC(14,2) NOT NULL,        -- positiv = Einbuchung, negativ = Ausbuchung
    grund      TEXT NOT NULL DEFAULT '',
    referenz   TEXT NOT NULL DEFAULT '',      -- später z. B. Baustelle
    erstellt   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_buchungen_artikel ON lager_buchungen(artikel_id, erstellt DESC);

-- ===== EXCERO Baustellen (Grundgerüst, Ausbau folgt) =====

CREATE TABLE IF NOT EXISTS baustellen (
    id         SERIAL PRIMARY KEY,
    name       TEXT NOT NULL,
    ort        TEXT NOT NULL DEFAULT '',
    status     TEXT NOT NULL DEFAULT 'geplant',   -- geplant | laufend | abgeschlossen
    notizen    TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
