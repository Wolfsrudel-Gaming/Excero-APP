# Sync-API-Vertrag: Android-App ⇄ Server

**Diese Schnittstelle ist der Vertrag zwischen der KKH-Android-App**
(Repo `excero-Krankenhaus-verwaltungs-app`) **und dem Server.**
Die Weboberfläche und alles unter `/api/web/*` darf frei geändert werden —
die folgenden `/api/sync/*`-Endpunkte dürfen nur **additiv** verändert werden
(neue optionale Felder ja; umbenennen/entfernen/Pflichtfelder nein), sonst
brechen die Apps im Feld.

Auth: Header `X-Api-Key: <KKH_API_KEY aus .env>` bei allen Sync-Endpunkten.
Datumsformate: Datum `YYYY-MM-DD`, Zeitstempel `YYYY-MM-DDTHH:MM:SS` (lokal).
Konfliktlösung: last-write-wins über `updatedAt` (String-Vergleich).

## GET /api/sync/rooms
Antwort: `{ "rooms": [Room] }`
```
Room = { id, station, zimmer, lebenslauf, letztePruefung, tvTyp,
         seriennummer, freenetId, gueltigBis, inaktiv:bool, updatedAt }
```
Die App übernimmt Server-Zeilen, deren `updatedAt` neuer ist als ihr lokaler
Stand (so kommen Web-Änderungen aufs Handy).

## POST /api/sync/rooms
Body: `{ "rooms": [Room] }` (App schickt IMMER alle Zimmer).
Server übernimmt pro Zeile nur, wenn `updatedAt` neuer ist (LWW-Upsert).
Antwort: `{ "uebernommen": n }`

## POST /api/sync/inspections
Body: `{ "inspections": [ { uuid, roomId, datum,
  punkte: [ { titel, ergebnis: true|false|null, bemerkung } ],
  arbeiten: [string], bemerkungen } ] }`
App schickt immer alle; Server dedupliziert über `uuid`
(INSERT … ON CONFLICT DO NOTHING). Antwort: `{ "neu": n }`

## POST /api/sync/stundenzettel
Body: `{ "zettel": [ { station, zeitraumStart, auftragsnummer, datum,
  stunden, anfahrt, techniker, updatedAt } ] }`
Upsert über (station, zeitraumStart) mit LWW. Antwort: `{ "uebernommen": n }`

## GET /api/sync/files
Antwort: `{ "files": [ { path, size } ] }` — relative Pfade unter dem
Dateispeicher, z. B. `A4_01a/20260715/A4_01a_20260715_nah_101530.jpg`.
Die App lädt nur Dateien hoch, deren `path|size`-Kombination fehlt.

## PUT /api/sync/file?path=<urlencoded>
Body: rohe Dateibytes (`Content-Type: application/octet-stream`).
Antwort: `{ "ok": true }`. Pfade sind gegen `..`-Ausbruch abzusichern.

## Fehlerformat
Fehler immer `{ "error": "Beschreibung" }` mit passendem HTTP-Status;
die App zeigt `error` dem Nutzer an. 401 = ungültiger API-Schlüssel.

## Wichtig für den Reverse-Proxy
`client_max_body_size 300m` (Foto-Uploads) und die Sync-Pfade dürfen
NICHT hinter Basic-Auth liegen (App authentifiziert nur per X-Api-Key).

---
Änderungswünsche an diesem Vertrag bitte hier im Dokument ändern UND der
jeweils anderen Seite mitteilen (App-Seite: Claude-Session im App-Repo).
