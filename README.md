# EXCERO Verwaltung – Plattform

Zentrale Webplattform der EXCERO GmbH auf dem Rootserver, parallel zu den
bestehenden DRK-Anwendungen.

**Android-App:** Im Ordner [`android/`](android/) liegt die offline
arbeitende Android-App für Lagerverwaltung und Baustellenmanagement mit
ZIP-Export (Details in [`android/README.md`](android/README.md)).

Module der Webplattform:

- **KKH TV-Wartung:** Verwaltung dessen, was die Mitarbeiter mit der
  Handy-App im Kinderkrankenhaus dokumentieren – Dashboard/Auswertungen,
  Zimmer & Stationen (anlegen/bearbeiten/inaktiv), Prüfberichte mit Fotos
  und PDFs, Stundenzettel. Die App synchronisiert automatisch gegen diesen
  Server (bidirektional für Stammdaten, last-write-wins).
- **Lager:** Artikel mit Artikelnummern (automatisch A-0001 …), EK-/VK-Preisen
  und anpassbarem Gewinnsatz (VK wird live berechnet, manuell überschreibbar),
  Mindestbestand mit Warnung, Ein-/Ausbuchen über eine Maske mit
  automatischer Bestandsführung und Buchungshistorie (PostgreSQL,
  transaktionssicher).
- **Baustellen:** Grundgerüst (anlegen, Status geplant/laufend/abgeschlossen,
  Notizen). Ausbau folgt: Materialzuweisung/-reservierung aus dem Lager,
  Tätigkeitsdokumentation, Fotos.

## Installation auf dem Rootserver (Ubuntu/Debian)

```bash
git clone https://DEIN_TOKEN@github.com/Wolfsrudel-Gaming/Excero-APP.git
cd Excero-APP
./deploy.sh
```

`deploy.sh` installiert bei Bedarf Docker, erzeugt einmalig `server/.env`
mit zufälligen Zugangsdaten und startet PostgreSQL + Backend. Der Dienst
lauscht nur lokal auf `127.0.0.1:8091`; öffentlich wird er über den
vorhandenen Reverse-Proxy unter dem Pfad **/excero**:

- **nginx:** Inhalt von `nginx-snippet.conf` in den `server {}`-Block der
  Domain einfügen, dann `nginx -t && nginx -s reload`
- **Apache:** `ProxyPass /excero http://127.0.0.1:8091/excero`

## Danach

- **Weboberfläche:** `https://DEINE-DOMAIN/excero/` – Login mit
  `KKH_ADMIN_PASSWORD` aus `.env`
- **App verbinden:** In der KKH-App unter Einstellungen →
  Server-Synchronisation: URL `https://DEINE-DOMAIN/excero` und den
  `KKH_API_KEY` aus `.env` eintragen. Die App befüllt den Server beim
  ersten Sync komplett (Zimmer, Prüfberichte, Fotos, PDFs, Stundenzettel).

## Betrieb

```bash
docker compose logs -f backend    # Logs
docker compose up -d --build      # Update nach git pull
docker compose down               # Stoppen (Daten bleiben in den Volumes)
```

Hinweis: Falls vorher der reine KKH-Stack (Pfad /kkh, Port 8090) lief,
kann er nach dem Umstieg gestoppt werden (`docker compose down` im alten
Verzeichnis) – die App einfach auf die neue URL /excero umstellen und
einmal synchronisieren.
