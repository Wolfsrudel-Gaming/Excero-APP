/* KKH TV-Wartung – Weboberfläche (Single-Page-App, Hash-Routing) */
(() => {
  const $ = (sel, el = document) => el.querySelector(sel);
  const content = () => $('#content');

  // ---------- API ----------
  async function api(pfad, optionen = {}) {
    const res = await fetch(`api/${pfad}`, {
      headers: optionen.body ? { 'Content-Type': 'application/json' } : {},
      ...optionen,
      body: optionen.body ? JSON.stringify(optionen.body) : undefined,
    });
    if (res.status === 401) { zeigeLogin(); throw new Error('Nicht angemeldet'); }
    const daten = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(daten.error || `Fehler ${res.status}`);
    return daten;
  }

  const esc = (s) => String(s ?? '').replace(/[&<>"']/g,
    (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const deDatum = (iso) => {
    if (!iso) return '–';
    const [j, m, t] = String(iso).slice(0, 10).split('-');
    return (t && m && j) ? `${t}.${m}.${j}` : iso;
  };
  const dateiUrl = (pfad) => `api/web/file?path=${encodeURIComponent(pfad)}`;

  function freenetBadge(gueltigBis) {
    if (!gueltigBis) return '<span class="badge grau">kein Datum</span>';
    const heute = new Date().toISOString().slice(0, 10);
    const bald = new Date(Date.now() + 92 * 864e5).toISOString().slice(0, 10);
    if (gueltigBis < heute) return `<span class="badge err">abgelaufen ${deDatum(gueltigBis)}</span>`;
    if (gueltigBis <= bald) return `<span class="badge warn">bis ${deDatum(gueltigBis)}</span>`;
    return `<span class="badge ok">bis ${deDatum(gueltigBis)}</span>`;
  }

  // Stationen wie in der App sortieren: A2, B2, A3, B3 …, Rest ans Ende
  function stationsSchluessel(s) {
    const m = /^([AB])(\d+)$/.exec(String(s).trim().toUpperCase());
    if (m) return [0, Number(m[2]) * 2 + (m[1] === 'A' ? 0 : 1), ''];
    return [1, 0, String(s).toUpperCase()];
  }
  const stationsVergleich = (a, b) => {
    const [x1, y1, z1] = stationsSchluessel(a), [x2, y2, z2] = stationsSchluessel(b);
    return x1 - x2 || y1 - y2 || z1.localeCompare(z2);
  };

  // ---------- Login ----------
  function zeigeLogin() {
    $('#main-view').hidden = true;
    $('#login-view').hidden = false;
    $('#login-pw').focus();
  }
  async function zeigeApp() {
    $('#login-view').hidden = true;
    $('#main-view').hidden = false;
    route();
  }

  $('#login-btn').addEventListener('click', anmelden);
  $('#login-pw').addEventListener('keydown', (e) => { if (e.key === 'Enter') anmelden(); });
  async function anmelden() {
    const fehler = $('#login-fehler');
    fehler.hidden = true;
    try {
      await api('login', { method: 'POST', body: { password: $('#login-pw').value } });
      $('#login-pw').value = '';
      zeigeApp();
    } catch (e) {
      fehler.textContent = e.message;
      fehler.hidden = false;
    }
  }
  $('#logout-btn').addEventListener('click', async () => {
    await api('logout', { method: 'POST' }).catch(() => {});
    zeigeLogin();
  });

  // ---------- Routing ----------
  window.addEventListener('hashchange', route);
  async function route() {
    const hash = location.hash || '#/dashboard';
    document.querySelectorAll('[data-nav]').forEach((a) => {
      a.classList.toggle('aktiv', hash.startsWith(`#/${a.dataset.nav}`));
    });
    const teile = hash.slice(2).split('/');
    try {
      if (teile[0] === 'lager') await zeigeLager();
      else if (teile[0] === 'baustellen') await zeigeBaustellen();
      else if (teile[0] === 'zimmer' && teile[1]) await zeigeZimmerDetail(decodeURIComponent(teile[1]));
      else if (teile[0] === 'zimmer') await zeigeZimmer();
      else if (teile[0] === 'pruefungen') await zeigePruefungen();
      else if (teile[0] === 'stundenzettel') await zeigeStundenzettel();
      else await zeigeDashboard();
    } catch (e) {
      if (e.message !== 'Nicht angemeldet') {
        content().innerHTML = `<div class="card fehler">Fehler: ${esc(e.message)}</div>`;
      }
    }
  }

  // ---------- Dashboard ----------
  async function zeigeDashboard() {
    const d = await api('web/overview');
    content().innerHTML = `
      <div class="seitentitel">Dashboard</div>
      <div class="seitensub">Überblick über die TV-Wartung im Kinderkrankenhaus</div>
      <div class="kpi-grid">
        <div class="kpi"><div class="wert">${d.zimmerAktiv}</div><div class="label">aktive Zimmer (${d.zimmerGesamt} gesamt)</div></div>
        <div class="kpi"><div class="wert">${d.pruefungen7}</div><div class="label">Prüfungen letzte 7 Tage</div></div>
        <div class="kpi"><div class="wert">${d.pruefungen30}</div><div class="label">Prüfungen letzte 30 Tage</div></div>
        <div class="kpi warn"><div class="wert">${d.freenetBald}</div><div class="label">Freenet läuft in &lt; 3 Monaten ab</div></div>
        <div class="kpi err"><div class="wert">${d.freenetAbgelaufen}</div><div class="label">Freenet abgelaufen</div></div>
      </div>
      <div class="card">
        <h3>Letzte Prüfungen</h3>
        ${d.letztePruefungen.length === 0 ? '<div class="hinweis">Noch keine Prüfungen synchronisiert. Sobald die App synchronisiert, erscheinen die Daten hier.</div>' : `
        <table><thead><tr><th>Datum</th><th>Zimmer</th><th>Ergebnis</th><th>Arbeiten</th></tr></thead><tbody>
          ${d.letztePruefungen.map((p) => pruefungsZeile(p)).join('')}
        </tbody></table>`}
      </div>`;
    bindePruefungsZeilen();
  }

  function pruefungsZeile(p) {
    const daten = p.daten || {};
    const nio = (daten.punkte || []).filter((x) => x.ergebnis === false).length;
    return `<tr class="klickbar" data-zimmer="${esc(p.room_id)}">
      <td>${deDatum(p.datum)}</td>
      <td><b>${esc(p.station || '')} / ${esc(p.zimmer || p.room_id)}</b></td>
      <td>${nio === 0 ? '<span class="badge ok">alles i.O.</span>' : `<span class="badge err">${nio}× n.i.O.</span>`}</td>
      <td>${(daten.arbeiten || []).map((a) => `<span class="chip">${esc(a)}</span>`).join(' ') || '–'}</td>
    </tr>`;
  }
  function bindePruefungsZeilen() {
    document.querySelectorAll('tr[data-zimmer]').forEach((tr) => {
      tr.addEventListener('click', () => { location.hash = `#/zimmer/${encodeURIComponent(tr.dataset.zimmer)}`; });
    });
  }

  // ---------- Zimmer ----------
  async function zeigeZimmer() {
    const { rooms } = await api('web/rooms');
    const stationen = [...new Set(rooms.map((r) => r.station))].sort(stationsVergleich);
    content().innerHTML = `
      <div class="seitentitel">Zimmer &amp; Stationen</div>
      <div class="seitensub">${rooms.filter((r) => !r.inaktiv).length} aktive Zimmer in ${stationen.length} Stationen</div>
      <div class="werkzeuge">
        <input type="search" id="suche" placeholder="Zimmer, Station, Seriennummer, Freenet-ID suchen …">
        <label><input type="checkbox" id="zeige-inaktive"> inaktive anzeigen</label>
        <button class="btn primary" id="neu-btn">+ Neues Zimmer</button>
      </div>
      <div id="zimmer-liste"></div>`;

    function render() {
      const q = $('#suche').value.toLowerCase();
      const mitInaktiven = $('#zeige-inaktive').checked;
      const gefiltert = rooms.filter((r) =>
        (mitInaktiven || !r.inaktiv) &&
        (!q || [r.id, r.station, r.zimmer, r.seriennummer, r.freenetId]
          .some((f) => String(f).toLowerCase().includes(q))));
      $('#zimmer-liste').innerHTML = stationen.map((st) => {
        const zimmer = gefiltert.filter((r) => r.station === st);
        if (zimmer.length === 0) return '';
        return `<div class="stations-titel">Station ${esc(st)}</div>
          <div class="zimmer-grid">${zimmer.map((r) => `
            <div class="zimmer-card ${r.inaktiv ? 'inaktiv' : ''}" data-id="${esc(r.id)}">
              <div class="zname">Zimmer ${esc(r.zimmer)} ${r.inaktiv ? '<span class="badge grau">INAKTIV</span>' : ''}</div>
              <div class="zinfo">${esc(r.tvTyp || 'TV-Typ unbekannt')} · SN ${esc(r.seriennummer || '–')}<br>
                letzte Prüfung: ${deDatum(r.letztePruefung)}</div>
              ${freenetBadge(r.gueltigBis)}
            </div>`).join('')}
          </div>`;
      }).join('') || '<div class="card hinweis">Keine Treffer.</div>';
      document.querySelectorAll('.zimmer-card').forEach((c) => {
        c.addEventListener('click', () => { location.hash = `#/zimmer/${encodeURIComponent(c.dataset.id)}`; });
      });
    }
    $('#suche').addEventListener('input', render);
    $('#zeige-inaktive').addEventListener('change', render);
    $('#neu-btn').addEventListener('click', () => neuesZimmerModal(stationen));
    render();
  }

  function neuesZimmerModal(stationen) {
    modal(`
      <h3>Neues Zimmer anlegen</h3>
      <div class="felder">
        <div class="feld"><label>Station (neuer Name legt eine Station an)</label>
          <input id="m-station" list="stationsliste">
          <datalist id="stationsliste">${stationen.map((s) => `<option value="${esc(s)}">`).join('')}</datalist></div>
        <div class="feld"><label>Zimmer (z. B. 01a, 05, SZ)</label><input id="m-zimmer"></div>
        <div class="feld"><label>TV-Typ (optional)</label><input id="m-tvtyp"></div>
        <div class="feld"><label>TV Seriennummer (optional)</label><input id="m-sn"></div>
        <div class="feld"><label>Freenet-ID (optional)</label><input id="m-fid"></div>
        <div class="feld"><label>Freenet gültig bis (JJJJ-MM-TT, optional)</label><input id="m-gueltig" type="date"></div>
      </div>
      <div id="m-fehler" class="fehler" hidden></div>
      <div class="modal-aktionen">
        <button class="btn outline" data-schliessen>Abbrechen</button>
        <button class="btn primary" id="m-anlegen">Anlegen</button>
      </div>`);
    $('#m-anlegen').addEventListener('click', async () => {
      try {
        const { id } = await api('web/rooms', { method: 'POST', body: {
          station: $('#m-station').value, zimmer: $('#m-zimmer').value,
          tvTyp: $('#m-tvtyp').value, seriennummer: $('#m-sn').value,
          freenetId: $('#m-fid').value, gueltigBis: $('#m-gueltig').value,
        }});
        schliesseModal();
        location.hash = `#/zimmer/${encodeURIComponent(id)}`;
      } catch (e) {
        $('#m-fehler').textContent = e.message;
        $('#m-fehler').hidden = false;
      }
    });
  }

  // ---------- Zimmerdetail ----------
  async function zeigeZimmerDetail(id) {
    const { room, inspections, files } = await api(`web/rooms/${encodeURIComponent(id)}`);
    const fotos = files.filter((f) => /\.(jpe?g|png)$/i.test(f.path));
    const pdfs = files.filter((f) => /\.pdf$/i.test(f.path));
    content().innerHTML = `
      <div class="detail-kopf">
        <a href="#/zimmer">← Zimmer</a>
        <h2>Station ${esc(room.station)} · Zimmer ${esc(room.zimmer)}</h2>
        ${room.inaktiv ? '<span class="badge grau">INAKTIV</span>' : ''}
        ${freenetBadge(room.gueltigBis)}
      </div>
      <div class="seitensub">letzte Prüfung: ${deDatum(room.letztePruefung)} · ${inspections.length} Prüfberichte · ${fotos.length} Fotos</div>

      <div class="card">
        <h3>Stammdaten</h3>
        <div class="felder">
          <div class="feld"><label>TV-Typ</label><input id="d-tvtyp" value="${esc(room.tvTyp)}"></div>
          <div class="feld"><label>TV Seriennummer</label><input id="d-sn" value="${esc(room.seriennummer)}"></div>
          <div class="feld"><label>Freenet-ID</label><input id="d-fid" value="${esc(room.freenetId)}"></div>
          <div class="feld"><label>Freenet gültig bis</label><input id="d-gueltig" type="date" value="${esc(room.gueltigBis)}"></div>
        </div>
        <div class="modal-aktionen" style="justify-content:flex-start">
          <button class="btn primary klein" id="d-speichern">Speichern</button>
          <button class="btn outline klein" id="d-inaktiv">${room.inaktiv ? 'Reaktivieren' : 'Inaktiv setzen'}</button>
          <span id="d-status" class="hinweis"></span>
        </div>
      </div>

      <div class="card"><h3>Prüfberichte</h3>
        ${inspections.length === 0 ? '<div class="hinweis">Noch keine Prüfberichte synchronisiert.</div>'
          : inspections.map((i) => pruefungsBlock(i)).join('')}
      </div>

      ${pdfs.length ? `<div class="card"><h3>PDF-Dokumente</h3><div class="pdf-liste">
        ${pdfs.map((f) => `<a href="${dateiUrl(f.path)}" target="_blank">📄 ${esc(f.path.split('/').pop())}</a>`).join('')}
      </div></div>` : ''}

      <div class="card"><h3>Fotos (${fotos.length})</h3>
        ${fotos.length === 0 ? '<div class="hinweis">Keine Fotos synchronisiert.</div>' : `
        <div class="foto-grid">${fotos.map((f) => `
          <a href="${dateiUrl(f.path)}" target="_blank">
            <img loading="lazy" src="${dateiUrl(f.path)}" alt="">
            <div class="datei-label">${esc(f.path.split('/').slice(1).join(' / '))}</div>
          </a>`).join('')}
        </div>`}
      </div>

      <div class="card"><h3>Lebenslauf</h3>
        <div class="lebenslauf">${esc([...room.lebenslauf.split('\n')].reverse().join('\n')) || '–'}</div>
      </div>`;

    $('#d-speichern').addEventListener('click', async () => {
      await api(`web/rooms/${encodeURIComponent(id)}`, { method: 'PATCH', body: {
        tvTyp: $('#d-tvtyp').value, seriennummer: $('#d-sn').value,
        freenetId: $('#d-fid').value, gueltigBis: $('#d-gueltig').value,
      }});
      $('#d-status').textContent = 'Gespeichert – wird beim nächsten Sync an die App übertragen.';
    });
    $('#d-inaktiv').addEventListener('click', async () => {
      await api(`web/rooms/${encodeURIComponent(id)}`, { method: 'PATCH', body: { inaktiv: !room.inaktiv } });
      zeigeZimmerDetail(id);
    });
  }

  function pruefungsBlock(i) {
    const d = i.daten || {};
    const punkte = d.punkte || [];
    const nio = punkte.filter((p) => p.ergebnis === false).length;
    return `<details class="pruefung-block">
      <summary>${deDatum(i.datum)} — ${nio === 0 ? '<span class="badge ok">alles i.O.</span>' : `<span class="badge err">${nio}× n.i.O.</span>`}</summary>
      <table class="punkte-tabelle"><tbody>
        ${punkte.map((p) => `<tr>
          <td>${esc(p.titel)}</td>
          <td>${p.ergebnis === true ? '<span class="badge ok">i.O.</span>' : p.ergebnis === false ? '<span class="badge err">n.i.O.</span>' : '<span class="badge grau">–</span>'}</td>
          <td>${esc(p.bemerkung || '')}</td>
        </tr>`).join('')}
      </tbody></table>
      ${(d.arbeiten || []).length ? `<div class="chip-zeile">${d.arbeiten.map((a) => `<span class="chip">${esc(a)}</span>`).join('')}</div>` : ''}
      ${d.bemerkungen ? `<p class="hinweis" style="margin-top:8px">Bemerkungen: ${esc(d.bemerkungen)}</p>` : ''}
    </details>`;
  }

  // ---------- Prüfungen ----------
  async function zeigePruefungen() {
    const { inspections } = await api('web/inspections?limit=500');
    const stationen = [...new Set(inspections.map((i) => i.station).filter(Boolean))].sort(stationsVergleich);
    content().innerHTML = `
      <div class="seitentitel">Prüfungen</div>
      <div class="seitensub">${inspections.length} synchronisierte Prüfberichte</div>
      <div class="werkzeuge">
        <select id="f-station"><option value="">Alle Stationen</option>
          ${stationen.map((s) => `<option>${esc(s)}</option>`).join('')}</select>
        <input type="date" id="f-von"> bis <input type="date" id="f-bis">
      </div>
      <div class="card" id="p-liste"></div>`;
    function render() {
      const st = $('#f-station').value, von = $('#f-von').value, bis = $('#f-bis').value;
      const gefiltert = inspections.filter((i) =>
        (!st || i.station === st) && (!von || i.datum >= von) && (!bis || i.datum <= bis));
      $('#p-liste').innerHTML = gefiltert.length === 0 ? '<div class="hinweis">Keine Prüfungen im Zeitraum.</div>' : `
        <table><thead><tr><th>Datum</th><th>Zimmer</th><th>Ergebnis</th><th>Arbeiten</th></tr></thead>
        <tbody>${gefiltert.map((p) => pruefungsZeile(p)).join('')}</tbody></table>`;
      bindePruefungsZeilen();
    }
    ['f-station', 'f-von', 'f-bis'].forEach((f) => $(`#${f}`).addEventListener('change', render));
    render();
  }

  // ---------- Stundenzettel ----------
  async function zeigeStundenzettel() {
    const { zettel } = await api('web/stundenzettel');
    content().innerHTML = `
      <div class="seitentitel">Stundenzettel</div>
      <div class="seitensub">${zettel.length} synchronisierte Leistungsnachweise</div>
      <div class="card">
        ${zettel.length === 0 ? '<div class="hinweis">Noch keine Stundenzettel synchronisiert.</div>' : `
        <table><thead><tr><th>Auftrag</th><th>Station</th><th>Zeitraum ab</th><th>Datum</th><th>Stunden</th><th>Anfahrt</th><th>Techniker</th></tr></thead>
        <tbody>${zettel.map((z) => `<tr>
          <td><b>${esc(z.auftragsnummer || '–')}</b></td>
          <td>${esc(z.station)}</td>
          <td>${deDatum(z.zeitraum_start)}</td>
          <td>${esc(z.datum || '–')}</td>
          <td>${z.stunden ? esc(z.stunden) + ' Std.' : '<span class="badge warn">offen</span>'}</td>
          <td>${z.anfahrt ? esc(z.anfahrt) + ' Std.' : '–'}</td>
          <td>${esc(z.techniker || '–')}</td>
        </tr>`).join('')}</tbody></table>`}
      </div>`;
  }


  // ---------- Lager ----------
  const euro = (n) => Number(n || 0).toLocaleString('de-DE', { style: 'currency', currency: 'EUR' });

  async function zeigeLager() {
    const [{ artikel }, { buchungen }] = await Promise.all([
      api('web/artikel'), api('web/buchungen?limit=30')]);
    content().innerHTML = `
      <div class="seitentitel">Lager</div>
      <div class="seitensub">${artikel.filter((a) => a.aktiv).length} Artikel ·
        ${artikel.filter((a) => a.aktiv && a.bestand <= a.minBestand).length} unter Mindestbestand</div>
      <div class="werkzeuge">
        <input type="search" id="l-suche" placeholder="Artikelnummer, Name, Kategorie suchen …">
        <label><input type="checkbox" id="l-inaktive"> inaktive anzeigen</label>
        <button class="btn primary" id="l-neu">+ Neuer Artikel</button>
      </div>
      <div class="card" id="l-tabelle"></div>
      <div class="card"><h3>Letzte Buchungen</h3><div id="l-buchungen"></div></div>`;

    function renderTabelle() {
      const q = $('#l-suche').value.toLowerCase();
      const mitInaktiven = $('#l-inaktive').checked;
      const liste = artikel.filter((a) => (mitInaktiven || a.aktiv) &&
        (!q || [a.artikelnummer, a.name, a.kategorie].some((f) => String(f).toLowerCase().includes(q))));
      $('#l-tabelle').innerHTML = liste.length === 0 ? '<div class="hinweis">Keine Artikel. Über „+ Neuer Artikel" anlegen.</div>' : `
        <table><thead><tr><th>Nr.</th><th>Artikel</th><th>Kategorie</th><th>Bestand</th>
          <th>EK</th><th>VK</th><th>Gewinn</th><th></th></tr></thead><tbody>
        ${liste.map((a) => `<tr ${a.aktiv ? '' : 'style="opacity:.5"'}>
          <td><b>${esc(a.artikelnummer)}</b></td>
          <td>${esc(a.name)}${a.beschreibung ? `<br><span class="hinweis">${esc(a.beschreibung)}</span>` : ''}</td>
          <td>${esc(a.kategorie || '–')}</td>
          <td>${a.bestand <= a.minBestand ? `<span class="badge err">${a.bestand} ${esc(a.einheit)}</span>`
              : `<b>${a.bestand}</b> ${esc(a.einheit)}`}</td>
          <td>${euro(a.ekPreis)}</td>
          <td>${euro(a.vkPreis)}</td>
          <td>${a.gewinnProzent} %</td>
          <td style="white-space:nowrap">
            <button class="btn klein primary" data-buchen="${a.id}" data-richtung="1">+ Ein</button>
            <button class="btn klein outline" data-buchen="${a.id}" data-richtung="-1">− Aus</button>
            <button class="btn klein outline" data-edit="${a.id}">✎</button>
          </td></tr>`).join('')}
        </tbody></table>`;
      document.querySelectorAll('[data-buchen]').forEach((b) => b.addEventListener('click', () => {
        const a = artikel.find((x) => x.id === Number(b.dataset.buchen));
        buchenModal(a, Number(b.dataset.richtung));
      }));
      document.querySelectorAll('[data-edit]').forEach((b) => b.addEventListener('click', () => {
        artikelModal(artikel.find((x) => x.id === Number(b.dataset.edit)));
      }));
    }
    $('#l-buchungen').innerHTML = buchungen.length === 0 ? '<div class="hinweis">Noch keine Buchungen.</div>' : `
      <table><thead><tr><th>Zeitpunkt</th><th>Artikel</th><th>Menge</th><th>Grund</th></tr></thead><tbody>
      ${buchungen.map((b) => `<tr>
        <td>${new Date(b.erstellt).toLocaleString('de-DE')}</td>
        <td>${esc(b.artikelnummer)} · ${esc(b.name)}</td>
        <td>${Number(b.menge) > 0 ? `<span class="badge ok">+${b.menge}</span>` : `<span class="badge err">${b.menge}</span>`} ${esc(b.einheit)}</td>
        <td>${esc(b.grund || '–')}</td></tr>`).join('')}
      </tbody></table>`;
    $('#l-suche').addEventListener('input', renderTabelle);
    $('#l-inaktive').addEventListener('change', renderTabelle);
    $('#l-neu').addEventListener('click', () => artikelModal(null));
    renderTabelle();
  }

  function artikelModal(a) {
    modal(`
      <h3>${a ? `Artikel ${esc(a.artikelnummer)} bearbeiten` : 'Neuer Artikel'}</h3>
      <div class="felder">
        ${a ? '' : '<div class="feld"><label>Artikelnummer (leer = automatisch A-XXXX)</label><input id="a-nr"></div>'}
        <div class="feld"><label>Name*</label><input id="a-name" value="${esc(a?.name || '')}"></div>
        <div class="feld"><label>Beschreibung</label><input id="a-beschr" value="${esc(a?.beschreibung || '')}"></div>
        <div class="feld"><label>Kategorie</label><input id="a-kat" value="${esc(a?.kategorie || '')}"></div>
        <div class="feld"><label>Einheit</label><input id="a-einheit" value="${esc(a?.einheit || 'Stück')}"></div>
        <div class="feld"><label>Einkaufspreis (€)</label><input id="a-ek" type="number" step="0.01" value="${a?.ekPreis ?? 0}"></div>
        <div class="feld"><label>Gewinn (%)</label><input id="a-gewinn" type="number" step="0.1" value="${a?.gewinnProzent ?? 0}"></div>
        <div class="feld"><label>Verkaufspreis (€) – wird aus EK + Gewinn berechnet, manuell überschreibbar</label>
          <input id="a-vk" type="number" step="0.01" value="${a?.vkPreis ?? 0}"></div>
        <div class="feld"><label>Mindestbestand (Warnung bei Unterschreitung)</label>
          <input id="a-min" type="number" step="1" value="${a?.minBestand ?? 0}"></div>
        ${a ? '' : '<div class="feld"><label>Anfangsbestand</label><input id="a-bestand" type="number" step="1" value="0"></div>'}
        ${a ? `<div class="feld"><label><input type="checkbox" id="a-aktiv" ${a.aktiv ? 'checked' : ''}> Artikel aktiv</label></div>` : ''}
      </div>
      <div id="a-fehler" class="fehler" hidden></div>
      <div class="modal-aktionen">
        <button class="btn outline" data-schliessen>Abbrechen</button>
        <button class="btn primary" id="a-speichern">${a ? 'Speichern' : 'Anlegen'}</button>
      </div>`);
    // VK live aus EK + Gewinn% berechnen (solange nicht manuell geändert)
    let vkManuell = !!a;
    const berechne = () => {
      if (vkManuell) return;
      const ek = Number($('#a-ek').value || 0), g = Number($('#a-gewinn').value || 0);
      $('#a-vk').value = (ek * (1 + g / 100)).toFixed(2);
    };
    $('#a-ek').addEventListener('input', berechne);
    $('#a-gewinn').addEventListener('input', () => { vkManuell = false; berechne(); });
    $('#a-vk').addEventListener('input', () => { vkManuell = true; });
    $('#a-speichern').addEventListener('click', async () => {
      const body = {
        name: $('#a-name').value, beschreibung: $('#a-beschr').value,
        kategorie: $('#a-kat').value, einheit: $('#a-einheit').value,
        ekPreis: Number($('#a-ek').value || 0), gewinnProzent: Number($('#a-gewinn').value || 0),
        vkPreis: Number($('#a-vk').value || 0), minBestand: Number($('#a-min').value || 0),
      };
      try {
        if (a) {
          body.aktiv = $('#a-aktiv').checked;
          await api(`web/artikel/${a.id}`, { method: 'PATCH', body });
        } else {
          body.artikelnummer = $('#a-nr').value;
          body.bestand = Number($('#a-bestand').value || 0);
          await api('web/artikel', { method: 'POST', body });
        }
        schliesseModal();
        zeigeLager();
      } catch (e) { $('#a-fehler').textContent = e.message; $('#a-fehler').hidden = false; }
    });
  }

  function buchenModal(a, richtung) {
    modal(`
      <h3>${richtung > 0 ? 'Einbuchen' : 'Ausbuchen'}: ${esc(a.artikelnummer)} · ${esc(a.name)}</h3>
      <p class="hinweis">Aktueller Bestand: <b>${a.bestand} ${esc(a.einheit)}</b></p>
      <div class="felder">
        <div class="feld"><label>Menge (${esc(a.einheit)})</label>
          <input id="b-menge" type="number" step="1" min="0" value="1"></div>
        <div class="feld"><label>Grund / Verwendung (optional)</label><input id="b-grund"></div>
      </div>
      <div id="b-fehler" class="fehler" hidden></div>
      <div class="modal-aktionen">
        <button class="btn outline" data-schliessen>Abbrechen</button>
        <button class="btn primary" id="b-buchen">${richtung > 0 ? 'Einbuchen' : 'Ausbuchen'}</button>
      </div>`);
    $('#b-buchen').addEventListener('click', async () => {
      try {
        await api(`web/artikel/${a.id}/buchen`, { method: 'POST', body: {
          menge: richtung * Math.abs(Number($('#b-menge').value || 0)),
          grund: $('#b-grund').value,
        }});
        schliesseModal();
        zeigeLager();
      } catch (e) { $('#b-fehler').textContent = e.message; $('#b-fehler').hidden = false; }
    });
  }

  // ---------- Baustellen ----------
  async function zeigeBaustellen() {
    const { baustellen } = await api('web/baustellen');
    const statusBadge = (s) => s === 'laufend' ? '<span class="badge ok">laufend</span>'
      : s === 'abgeschlossen' ? '<span class="badge grau">abgeschlossen</span>'
      : '<span class="badge warn">geplant</span>';
    content().innerHTML = `
      <div class="seitentitel">Baustellen</div>
      <div class="seitensub">Planung und Dokumentation – Materialzuweisung und Foto-Doku folgen im nächsten Ausbau</div>
      <div class="werkzeuge"><button class="btn primary" id="bs-neu">+ Neue Baustelle</button></div>
      <div class="card">
        ${baustellen.length === 0 ? '<div class="hinweis">Noch keine Baustellen angelegt.</div>' : `
        <table><thead><tr><th>Name</th><th>Ort</th><th>Status</th><th>Notizen</th><th></th></tr></thead><tbody>
        ${baustellen.map((b) => `<tr>
          <td><b>${esc(b.name)}</b></td><td>${esc(b.ort || '–')}</td>
          <td>${statusBadge(b.status)}</td><td>${esc(b.notizen || '–')}</td>
          <td><select data-status="${b.id}">
            ${['geplant', 'laufend', 'abgeschlossen'].map((s) =>
              `<option ${s === b.status ? 'selected' : ''}>${s}</option>`).join('')}
          </select></td></tr>`).join('')}
        </tbody></table>`}
      </div>`;
    document.querySelectorAll('[data-status]').forEach((sel) => sel.addEventListener('change', async () => {
      await api(`web/baustellen/${sel.dataset.status}`, { method: 'PATCH', body: { status: sel.value } });
      zeigeBaustellen();
    }));
    $('#bs-neu').addEventListener('click', () => {
      modal(`
        <h3>Neue Baustelle</h3>
        <div class="felder">
          <div class="feld"><label>Name*</label><input id="bs-name"></div>
          <div class="feld"><label>Ort</label><input id="bs-ort"></div>
          <div class="feld"><label>Notizen</label><input id="bs-notizen"></div>
        </div>
        <div id="bs-fehler" class="fehler" hidden></div>
        <div class="modal-aktionen">
          <button class="btn outline" data-schliessen>Abbrechen</button>
          <button class="btn primary" id="bs-anlegen">Anlegen</button>
        </div>`);
      $('#bs-anlegen').addEventListener('click', async () => {
        try {
          await api('web/baustellen', { method: 'POST', body: {
            name: $('#bs-name').value, ort: $('#bs-ort').value, notizen: $('#bs-notizen').value,
          }});
          schliesseModal();
          zeigeBaustellen();
        } catch (e) { $('#bs-fehler').textContent = e.message; $('#bs-fehler').hidden = false; }
      });
    });
  }

  // ---------- Modal ----------
  function modal(html) {
    schliesseModal();
    const wrap = document.createElement('div');
    wrap.className = 'modal-hintergrund';
    wrap.id = 'modal';
    wrap.innerHTML = `<div class="modal">${html}</div>`;
    wrap.addEventListener('click', (e) => { if (e.target === wrap) schliesseModal(); });
    document.body.appendChild(wrap);
    wrap.querySelectorAll('[data-schliessen]').forEach((b) => b.addEventListener('click', schliesseModal));
  }
  function schliesseModal() { $('#modal')?.remove(); }

  // ---------- Start ----------
  api('web/me').then(zeigeApp).catch(() => {});
})();
