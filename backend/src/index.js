/**
 * EXCERO Verwaltung – Plattform-Server:
 *  - KKH TV-Wartung (Sync-API für die Android-App + Web-Modul)
 *  - Lagerlogistik (Artikel, EK/VK, Ein-/Ausbuchen)
 *  - Baustellen (Grundgerüst)
 * Läuft unter BASE_PATH (Standard /excero) hinter dem vorhandenen Reverse-Proxy.
 */
const express = require('express');
const crypto = require('crypto');
const fs = require('fs');
const path = require('path');
const { pool, init } = require('./db');

const BASE_PATH = (process.env.BASE_PATH || '/excero').replace(/\/$/, '');
const PORT = Number(process.env.PORT || 8090);
const API_KEY = process.env.KKH_API_KEY || '';
const ADMIN_PASSWORD = process.env.KKH_ADMIN_PASSWORD || '';
const SECRET = process.env.KKH_SECRET || crypto.randomBytes(32).toString('hex');
const FILES_DIR = process.env.FILES_DIR || '/data/files';

if (!API_KEY || !ADMIN_PASSWORD) {
  console.error('KKH_API_KEY und KKH_ADMIN_PASSWORD müssen gesetzt sein (.env).');
  process.exit(1);
}
fs.mkdirSync(FILES_DIR, { recursive: true });

const app = express();
app.set('trust proxy', true);
const router = express.Router();

// ---------- Hilfsfunktionen ----------

const nowIso = () => new Date().toISOString().slice(0, 19);

function signSession(expiresMs) {
  const payload = String(expiresMs);
  const mac = crypto.createHmac('sha256', SECRET).update(payload).digest('hex');
  return `${payload}.${mac}`;
}

function checkSession(token) {
  if (!token) return false;
  const [payload, mac] = token.split('.');
  if (!payload || !mac) return false;
  const expected = crypto.createHmac('sha256', SECRET).update(payload).digest('hex');
  try {
    if (!crypto.timingSafeEqual(Buffer.from(mac), Buffer.from(expected))) return false;
  } catch {
    return false;
  }
  return Number(payload) > Date.now();
}

function parseCookies(req) {
  const raw = req.headers.cookie || '';
  return Object.fromEntries(
    raw.split(';').map((c) => c.trim().split('=').map(decodeURIComponent)).filter((p) => p[0])
  );
}

// App-Sync: fester API-Schlüssel
function requireApiKey(req, res, next) {
  const key = req.get('X-Api-Key') || '';
  try {
    if (key.length === API_KEY.length &&
        crypto.timingSafeEqual(Buffer.from(key), Buffer.from(API_KEY))) return next();
  } catch { /* Längen ungleich */ }
  res.status(401).json({ error: 'Ungültiger API-Schlüssel' });
}

// Weboberfläche: Session-Cookie
function requireWebAuth(req, res, next) {
  if (checkSession(parseCookies(req).kkh_session)) return next();
  res.status(401).json({ error: 'Nicht angemeldet' });
}

// Pfade im Dateispeicher absichern (kein Ausbruch aus FILES_DIR)
function safeFilePath(rel) {
  const ziel = path.normalize(path.join(FILES_DIR, rel));
  if (!ziel.startsWith(path.normalize(FILES_DIR) + path.sep)) return null;
  return ziel;
}

function listFiles(dir, base) {
  const ergebnis = [];
  if (!fs.existsSync(dir)) return ergebnis;
  for (const eintrag of fs.readdirSync(dir, { withFileTypes: true })) {
    const voll = path.join(dir, eintrag.name);
    if (eintrag.isDirectory()) ergebnis.push(...listFiles(voll, base));
    else {
      const st = fs.statSync(voll);
      ergebnis.push({ path: path.relative(base, voll).split(path.sep).join('/'), size: st.size });
    }
  }
  return ergebnis;
}

const roomToJson = (r) => ({
  id: r.id, station: r.station, zimmer: r.zimmer, lebenslauf: r.lebenslauf,
  letztePruefung: r.letzte_pruefung, tvTyp: r.tv_typ, seriennummer: r.seriennummer,
  freenetId: r.freenet_id, gueltigBis: r.gueltig_bis, inaktiv: r.inaktiv,
  updatedAt: r.updated_at,
});

async function upsertRoomLww(r) {
  // Nur übernehmen, wenn neuer als der vorhandene Stand (last-write-wins)
  const res = await pool.query(
    `INSERT INTO rooms (id, station, zimmer, lebenslauf, letzte_pruefung, tv_typ,
                        seriennummer, freenet_id, gueltig_bis, inaktiv, updated_at)
     VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11)
     ON CONFLICT (id) DO UPDATE SET
       station=EXCLUDED.station, zimmer=EXCLUDED.zimmer, lebenslauf=EXCLUDED.lebenslauf,
       letzte_pruefung=EXCLUDED.letzte_pruefung, tv_typ=EXCLUDED.tv_typ,
       seriennummer=EXCLUDED.seriennummer, freenet_id=EXCLUDED.freenet_id,
       gueltig_bis=EXCLUDED.gueltig_bis, inaktiv=EXCLUDED.inaktiv,
       updated_at=EXCLUDED.updated_at
     WHERE rooms.updated_at < EXCLUDED.updated_at
     RETURNING id`,
    [r.id, r.station || '', r.zimmer || '', r.lebenslauf || '', r.letztePruefung || '',
     r.tvTyp || '', r.seriennummer || '', r.freenetId || '', r.gueltigBis || '',
     !!r.inaktiv, r.updatedAt || '']
  );
  return res.rowCount > 0;
}

// ---------- App-Sync-API ----------

router.get('/api/sync/rooms', requireApiKey, async (req, res) => {
  const { rows } = await pool.query('SELECT * FROM rooms');
  res.json({ rooms: rows.map(roomToJson) });
});

router.post('/api/sync/rooms', requireApiKey, express.json({ limit: '50mb' }), async (req, res) => {
  let uebernommen = 0;
  for (const r of req.body.rooms || []) {
    if (!r.id) continue;
    if (await upsertRoomLww(r)) uebernommen++;
  }
  res.json({ uebernommen });
});

router.post('/api/sync/inspections', requireApiKey, express.json({ limit: '50mb' }), async (req, res) => {
  let neu = 0;
  for (const i of req.body.inspections || []) {
    if (!i.uuid || !i.roomId) continue;
    const daten = { punkte: i.punkte || [], arbeiten: i.arbeiten || [], bemerkungen: i.bemerkungen || '' };
    const r = await pool.query(
      `INSERT INTO inspections (uuid, room_id, datum, daten)
       VALUES ($1,$2,$3,$4) ON CONFLICT (uuid) DO NOTHING RETURNING uuid`,
      [i.uuid, i.roomId, i.datum || '', JSON.stringify(daten)]
    );
    if (r.rowCount > 0) neu++;
  }
  res.json({ neu });
});

router.post('/api/sync/stundenzettel', requireApiKey, express.json({ limit: '10mb' }), async (req, res) => {
  let uebernommen = 0;
  for (const z of req.body.zettel || []) {
    if (!z.station || !z.zeitraumStart) continue;
    const r = await pool.query(
      `INSERT INTO stundenzettel (station, zeitraum_start, auftragsnummer, datum,
                                  stunden, anfahrt, techniker, updated_at)
       VALUES ($1,$2,$3,$4,$5,$6,$7,$8)
       ON CONFLICT (station, zeitraum_start) DO UPDATE SET
         auftragsnummer=EXCLUDED.auftragsnummer, datum=EXCLUDED.datum,
         stunden=EXCLUDED.stunden, anfahrt=EXCLUDED.anfahrt,
         techniker=EXCLUDED.techniker, updated_at=EXCLUDED.updated_at
       WHERE stundenzettel.updated_at < EXCLUDED.updated_at
       RETURNING station`,
      [z.station, z.zeitraumStart, z.auftragsnummer || '', z.datum || '',
       z.stunden || '', z.anfahrt || '', z.techniker || '', z.updatedAt || '']
    );
    if (r.rowCount > 0) uebernommen++;
  }
  res.json({ uebernommen });
});

router.get('/api/sync/files', requireApiKey, (req, res) => {
  res.json({ files: listFiles(FILES_DIR, FILES_DIR) });
});

router.put('/api/sync/file', requireApiKey,
  express.raw({ type: () => true, limit: '300mb' }), (req, res) => {
    const ziel = safeFilePath(String(req.query.path || ''));
    if (!ziel || !req.query.path) return res.status(400).json({ error: 'Ungültiger Pfad' });
    fs.mkdirSync(path.dirname(ziel), { recursive: true });
    fs.writeFileSync(ziel, req.body);
    res.json({ ok: true });
  });

// ---------- Web-API (Session) ----------

router.post('/api/login', express.json(), (req, res) => {
  const pw = String(req.body.password || '');
  const ok = pw.length === ADMIN_PASSWORD.length &&
    crypto.timingSafeEqual(Buffer.from(pw), Buffer.from(ADMIN_PASSWORD.padEnd(pw.length)));
  if (!ok) return res.status(401).json({ error: 'Falsches Passwort' });
  const token = signSession(Date.now() + 12 * 60 * 60 * 1000); // 12 Stunden
  res.setHeader('Set-Cookie',
    `kkh_session=${encodeURIComponent(token)}; Path=${BASE_PATH || '/'}; HttpOnly; SameSite=Lax; Max-Age=43200`);
  res.json({ ok: true });
});

router.post('/api/logout', (req, res) => {
  res.setHeader('Set-Cookie', `kkh_session=; Path=${BASE_PATH || '/'}; HttpOnly; Max-Age=0`);
  res.json({ ok: true });
});

router.get('/api/web/me', requireWebAuth, (req, res) => res.json({ ok: true }));

router.get('/api/web/overview', requireWebAuth, async (req, res) => {
  const rooms = (await pool.query('SELECT * FROM rooms')).rows;
  const heute = new Date().toISOString().slice(0, 10);
  const tage7 = new Date(Date.now() - 7 * 86400e3).toISOString().slice(0, 10);
  const tage30 = new Date(Date.now() - 30 * 86400e3).toISOString().slice(0, 10);
  const monat3 = new Date(Date.now() + 92 * 86400e3).toISOString().slice(0, 10);
  const aktiv = rooms.filter((r) => !r.inaktiv);
  const inspAgg = (await pool.query(
    `SELECT count(*) FILTER (WHERE datum >= $1) AS d7,
            count(*) FILTER (WHERE datum >= $2) AS d30, count(*) AS gesamt
     FROM inspections`, [tage7, tage30])).rows[0];
  const letzte = (await pool.query(
    `SELECT i.uuid, i.room_id, i.datum, i.daten, r.station, r.zimmer
     FROM inspections i LEFT JOIN rooms r ON r.id = i.room_id
     ORDER BY i.datum DESC, i.created_at DESC LIMIT 15`)).rows;
  res.json({
    zimmerGesamt: rooms.length,
    zimmerAktiv: aktiv.length,
    freenetAbgelaufen: aktiv.filter((r) => r.gueltig_bis && r.gueltig_bis < heute).length,
    freenetBald: aktiv.filter((r) => r.gueltig_bis && r.gueltig_bis >= heute && r.gueltig_bis <= monat3).length,
    pruefungen7: Number(inspAgg.d7), pruefungen30: Number(inspAgg.d30),
    pruefungenGesamt: Number(inspAgg.gesamt),
    letztePruefungen: letzte,
  });
});

router.get('/api/web/rooms', requireWebAuth, async (req, res) => {
  const { rows } = await pool.query('SELECT * FROM rooms ORDER BY station, zimmer');
  res.json({ rooms: rows.map(roomToJson) });
});

router.post('/api/web/rooms', requireWebAuth, express.json(), async (req, res) => {
  const b = req.body || {};
  const station = String(b.station || '').trim();
  const zimmer = String(b.zimmer || '').trim();
  if (!station || !zimmer) return res.status(400).json({ error: 'Station und Zimmer angeben' });
  const id = `${station}_${zimmer}`;
  const existiert = await pool.query('SELECT 1 FROM rooms WHERE id=$1', [id]);
  if (existiert.rowCount > 0) return res.status(409).json({ error: `${id} existiert bereits` });
  const heute = new Date().toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' });
  await upsertRoomLww({
    id, station, zimmer,
    lebenslauf: `${heute}: Zimmer über die Weboberfläche angelegt`,
    tvTyp: b.tvTyp || '', seriennummer: b.seriennummer || '',
    freenetId: b.freenetId || '', gueltigBis: b.gueltigBis || '',
    inaktiv: false, updatedAt: nowIso(),
  });
  res.json({ ok: true, id });
});

router.patch('/api/web/rooms/:id', requireWebAuth, express.json(), async (req, res) => {
  const { rows } = await pool.query('SELECT * FROM rooms WHERE id=$1', [req.params.id]);
  if (rows.length === 0) return res.status(404).json({ error: 'Zimmer nicht gefunden' });
  const alt = roomToJson(rows[0]);
  const b = req.body || {};
  let lebenslauf = b.lebenslauf !== undefined ? b.lebenslauf : alt.lebenslauf;
  if (b.inaktiv !== undefined && b.inaktiv !== alt.inaktiv) {
    const heute = new Date().toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' });
    const vermerk = b.inaktiv
      ? `${heute}: Zimmer inaktiv gesetzt (Weboberfläche)`
      : `${heute}: Zimmer reaktiviert (Weboberfläche)`;
    lebenslauf = lebenslauf ? `${lebenslauf.trimEnd()}\n${vermerk}` : vermerk;
  }
  await upsertRoomLww({
    ...alt,
    tvTyp: b.tvTyp !== undefined ? b.tvTyp : alt.tvTyp,
    seriennummer: b.seriennummer !== undefined ? b.seriennummer : alt.seriennummer,
    freenetId: b.freenetId !== undefined ? b.freenetId : alt.freenetId,
    gueltigBis: b.gueltigBis !== undefined ? b.gueltigBis : alt.gueltigBis,
    inaktiv: b.inaktiv !== undefined ? !!b.inaktiv : alt.inaktiv,
    lebenslauf,
    updatedAt: nowIso(),
  });
  res.json({ ok: true });
});

router.get('/api/web/rooms/:id', requireWebAuth, async (req, res) => {
  const { rows } = await pool.query('SELECT * FROM rooms WHERE id=$1', [req.params.id]);
  if (rows.length === 0) return res.status(404).json({ error: 'Zimmer nicht gefunden' });
  const inspections = (await pool.query(
    'SELECT uuid, datum, daten FROM inspections WHERE room_id=$1 ORDER BY datum DESC', [req.params.id])).rows;
  const dateien = listFiles(path.join(FILES_DIR, req.params.id), FILES_DIR);
  res.json({ room: roomToJson(rows[0]), inspections, files: dateien });
});

router.get('/api/web/inspections', requireWebAuth, async (req, res) => {
  const limit = Math.min(Number(req.query.limit || 300), 1000);
  const { rows } = await pool.query(
    `SELECT i.uuid, i.room_id, i.datum, i.daten, r.station, r.zimmer
     FROM inspections i LEFT JOIN rooms r ON r.id = i.room_id
     ORDER BY i.datum DESC, i.created_at DESC LIMIT $1`, [limit]);
  res.json({ inspections: rows });
});

router.get('/api/web/stundenzettel', requireWebAuth, async (req, res) => {
  const { rows } = await pool.query(
    'SELECT * FROM stundenzettel ORDER BY zeitraum_start DESC, station');
  res.json({ zettel: rows });
});

router.get('/api/web/file', requireWebAuth, (req, res) => {
  const ziel = safeFilePath(String(req.query.path || ''));
  if (!ziel || !fs.existsSync(ziel)) return res.status(404).json({ error: 'Datei nicht gefunden' });
  res.sendFile(ziel);
});


// ---------- Lagerlogistik ----------

const artikelToJson = (a) => ({
  id: a.id, artikelnummer: a.artikelnummer, name: a.name, beschreibung: a.beschreibung,
  kategorie: a.kategorie, einheit: a.einheit, ekPreis: Number(a.ek_preis),
  gewinnProzent: Number(a.gewinn_prozent), vkPreis: Number(a.vk_preis),
  bestand: Number(a.bestand), minBestand: Number(a.min_bestand), aktiv: a.aktiv,
});

router.get('/api/web/artikel', requireWebAuth, async (req, res) => {
  const { rows } = await pool.query('SELECT * FROM artikel ORDER BY artikelnummer');
  res.json({ artikel: rows.map(artikelToJson) });
});

router.post('/api/web/artikel', requireWebAuth, express.json(), async (req, res) => {
  const b = req.body || {};
  if (!String(b.name || '').trim()) return res.status(400).json({ error: 'Name angeben' });
  let nummer = String(b.artikelnummer || '').trim();
  if (!nummer) {
    const max = await pool.query(
      `SELECT max((regexp_match(artikelnummer, '^A-(\\d+)$'))[1]::int) AS n
       FROM artikel WHERE artikelnummer ~ '^A-\\d+$'`);
    nummer = 'A-' + String((max.rows[0].n || 0) + 1).padStart(4, '0');
  }
  try {
    const { rows } = await pool.query(
      `INSERT INTO artikel (artikelnummer, name, beschreibung, kategorie, einheit,
                            ek_preis, gewinn_prozent, vk_preis, bestand, min_bestand)
       VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10) RETURNING *`,
      [nummer, b.name.trim(), b.beschreibung || '', b.kategorie || '',
       b.einheit || 'Stück', b.ekPreis || 0, b.gewinnProzent || 0, b.vkPreis || 0,
       b.bestand || 0, b.minBestand || 0]);
    res.json({ ok: true, artikel: artikelToJson(rows[0]) });
  } catch (e) {
    if (e.code === '23505') return res.status(409).json({ error: `Artikelnummer ${nummer} existiert bereits` });
    throw e;
  }
});

router.patch('/api/web/artikel/:id', requireWebAuth, express.json(), async (req, res) => {
  const b = req.body || {};
  const { rows } = await pool.query('SELECT * FROM artikel WHERE id=$1', [req.params.id]);
  if (rows.length === 0) return res.status(404).json({ error: 'Artikel nicht gefunden' });
  const alt = rows[0];
  await pool.query(
    `UPDATE artikel SET name=$1, beschreibung=$2, kategorie=$3, einheit=$4,
       ek_preis=$5, gewinn_prozent=$6, vk_preis=$7, min_bestand=$8, aktiv=$9
     WHERE id=$10`,
    [b.name ?? alt.name, b.beschreibung ?? alt.beschreibung, b.kategorie ?? alt.kategorie,
     b.einheit ?? alt.einheit, b.ekPreis ?? alt.ek_preis, b.gewinnProzent ?? alt.gewinn_prozent,
     b.vkPreis ?? alt.vk_preis, b.minBestand ?? alt.min_bestand,
     b.aktiv !== undefined ? !!b.aktiv : alt.aktiv, req.params.id]);
  res.json({ ok: true });
});

// Ein-/Ausbuchen: Buchung anlegen und Bestand in einer Transaktion anpassen
router.post('/api/web/artikel/:id/buchen', requireWebAuth, express.json(), async (req, res) => {
  const menge = Number(req.body?.menge);
  if (!menge || Number.isNaN(menge)) return res.status(400).json({ error: 'Menge angeben (positiv = Einbuchung, negativ = Ausbuchung)' });
  const client = await pool.connect();
  try {
    await client.query('BEGIN');
    const { rows } = await client.query('SELECT * FROM artikel WHERE id=$1 FOR UPDATE', [req.params.id]);
    if (rows.length === 0) { await client.query('ROLLBACK'); return res.status(404).json({ error: 'Artikel nicht gefunden' }); }
    const neu = Number(rows[0].bestand) + menge;
    if (neu < 0) { await client.query('ROLLBACK'); return res.status(400).json({ error: `Bestand reicht nicht (aktuell ${rows[0].bestand})` }); }
    await client.query('UPDATE artikel SET bestand=$1 WHERE id=$2', [neu, req.params.id]);
    await client.query(
      'INSERT INTO lager_buchungen (artikel_id, menge, grund, referenz) VALUES ($1,$2,$3,$4)',
      [req.params.id, menge, req.body?.grund || '', req.body?.referenz || '']);
    await client.query('COMMIT');
    res.json({ ok: true, bestand: neu });
  } catch (e) {
    await client.query('ROLLBACK');
    throw e;
  } finally {
    client.release();
  }
});

router.get('/api/web/buchungen', requireWebAuth, async (req, res) => {
  const limit = Math.min(Number(req.query.limit || 100), 500);
  const params = [limit];
  let filter = '';
  if (req.query.artikelId) { params.push(req.query.artikelId); filter = 'WHERE b.artikel_id = $2'; }
  const { rows } = await pool.query(
    `SELECT b.*, a.artikelnummer, a.name, a.einheit FROM lager_buchungen b
     JOIN artikel a ON a.id = b.artikel_id ${filter}
     ORDER BY b.erstellt DESC LIMIT $1`, params);
  res.json({ buchungen: rows });
});

// ---------- Baustellen (Grundgerüst) ----------

router.get('/api/web/baustellen', requireWebAuth, async (req, res) => {
  const { rows } = await pool.query('SELECT * FROM baustellen ORDER BY created_at DESC');
  res.json({ baustellen: rows });
});

router.post('/api/web/baustellen', requireWebAuth, express.json(), async (req, res) => {
  const b = req.body || {};
  if (!String(b.name || '').trim()) return res.status(400).json({ error: 'Name angeben' });
  const { rows } = await pool.query(
    'INSERT INTO baustellen (name, ort, notizen) VALUES ($1,$2,$3) RETURNING *',
    [b.name.trim(), b.ort || '', b.notizen || '']);
  res.json({ ok: true, baustelle: rows[0] });
});

router.patch('/api/web/baustellen/:id', requireWebAuth, express.json(), async (req, res) => {
  const b = req.body || {};
  const { rows } = await pool.query('SELECT * FROM baustellen WHERE id=$1', [req.params.id]);
  if (rows.length === 0) return res.status(404).json({ error: 'Baustelle nicht gefunden' });
  const alt = rows[0];
  await pool.query('UPDATE baustellen SET name=$1, ort=$2, status=$3, notizen=$4 WHERE id=$5',
    [b.name ?? alt.name, b.ort ?? alt.ort, b.status ?? alt.status, b.notizen ?? alt.notizen, req.params.id]);
  res.json({ ok: true });
});

// ---------- Statische Weboberfläche ----------

router.use(express.static(path.join(__dirname, '..', 'public')));

app.use(BASE_PATH || '/', router);
if (BASE_PATH) app.get(BASE_PATH, (req, res) => res.redirect(`${BASE_PATH}/`));
app.get('/', (req, res) => res.redirect(`${BASE_PATH}/`));

init().then(() => {
  app.listen(PORT, () => console.log(`EXCERO-Server läuft auf Port ${PORT} unter ${BASE_PATH}/`));
}).catch((e) => {
  console.error('Start fehlgeschlagen:', e);
  process.exit(1);
});
