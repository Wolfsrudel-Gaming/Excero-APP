# EXCERO Verwaltung – Android-App (Lager & Baustellen)

Offline arbeitende Android-App der EXCERO GmbH für **Lagerverwaltung** und
**Baustellenmanagement**. Alle Daten liegen lokal auf dem Gerät (SQLite);
ein Server oder Internet ist nicht erforderlich. Zur Datensicherung/Übergabe
gibt es einen **ZIP-Export**.

## Funktionen

### Übersicht (Dashboard)
- Kennzahlen: aktive Artikel, Artikel unter Mindestbestand, Lagerwert (EK),
  laufende/geplante Baustellen
- Warnliste bei unterschrittenem Mindestbestand
- Letzte Lagerbuchungen
- ZIP-Export (siehe unten)

### Lager
- Artikel mit automatischer Artikelnummer (`A-0001`, `A-0002`, …) oder
  eigener Nummer
- EK-Preis, Gewinnsatz in %, VK-Preis (wird live aus EK + Gewinn berechnet,
  manuell überschreibbar), Einheit, Kategorie, Beschreibung
- Mindestbestand mit Warnung (rot in Liste, Kachel + Warnliste im Dashboard)
- Ein-/Ausbuchen mit Grund und optionaler Baustellen-Zuordnung;
  Bestandsführung transaktionssicher, negativer Bestand wird verhindert
- Buchungshistorie mit Suche
- Artikel inaktiv setzen statt löschen (Historie bleibt erhalten)

### Baustellen
- Anlegen mit Name, Ort, Auftraggeber, Beginn, Notizen,
  Status **geplant / laufend / abgeschlossen** (auf der Detailseite per
  Chip umschaltbar)
- **Material:** Entnahmen aus dem Lager direkt von der Baustelle aus buchen;
  aggregierter Materialeinsatz mit VK-Wert und Summen sowie Einzelbuchungen
- **Tätigkeiten:** Arbeitsdokumentation mit Datum, Beschreibung und Stunden
  (inkl. Stundensumme)
- **Fotos:** Baustellenfotos per Kamera oder aus der Galerie, mit Kommentar;
  Speicherung im App-Speicher

### ZIP-Export
Über „Datensicherung“ im Dashboard. Die ZIP-Datei wird über den
Android-Dateidialog gespeichert (lokal, SD-Karte, Cloud-Ordner …) und enthält:

- `daten.json` – vollständiger, maschinenlesbarer Datenbestand
  (für spätere Importe/Server-Synchronisation vorbereitet, `formatVersion: 1`)
- `csv/artikel.csv`, `csv/buchungen.csv`, `csv/baustellen.csv`,
  `csv/taetigkeiten.csv`, `csv/material.csv` – für Excel/LibreOffice
  (Semikolon-getrennt, UTF-8 mit BOM, deutsche Dezimalkommas)
- `fotos/<Baustelle>/…` – alle Baustellenfotos

## Technik

- Kotlin, Jetpack Compose (Material 3), minSdk 26 (Android 8.0), targetSdk 34
- Lokale SQLite-Datenbank ohne weitere Laufzeit-Abhängigkeiten
- Keine Berechtigungen für Speicher/Kamera nötig (Storage Access Framework,
  System-Kamera über FileProvider, Photo Picker)

## Bauen

```bash
cd android
# einmalig: Pfad zum Android-SDK hinterlegen
echo "sdk.dir=/pfad/zum/android-sdk" > local.properties
./gradlew :app:assembleDebug          # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest      # Unit-Tests
```

Für einen signierten Release-Build (`assembleRelease`) muss in
`app/build.gradle.kts` eine Signing-Konfiguration ergänzt werden.
