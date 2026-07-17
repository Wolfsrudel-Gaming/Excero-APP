package de.excero.verwaltung.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.excero.verwaltung.data.Artikel
import de.excero.verwaltung.data.Baustelle
import de.excero.verwaltung.data.Db
import de.excero.verwaltung.data.Format

/** Artikel anlegen/bearbeiten. VK wird live aus EK + Gewinn% berechnet, solange nicht manuell geändert. */
@Composable
fun ArtikelDialog(
    artikel: Artikel?,
    vorschlagNummer: String,
    onSchliessen: () -> Unit,
    onGespeichert: () -> Unit,
) {
    val context = LocalContext.current
    val db = Db.get(context)

    var nummer by remember { mutableStateOf(artikel?.artikelnummer ?: vorschlagNummer) }
    var name by remember { mutableStateOf(artikel?.name ?: "") }
    var beschreibung by remember { mutableStateOf(artikel?.beschreibung ?: "") }
    var kategorie by remember { mutableStateOf(artikel?.kategorie ?: "") }
    var einheit by remember { mutableStateOf(artikel?.einheit ?: "Stück") }
    var ek by remember { mutableStateOf(artikel?.let { Format.menge(it.ekPreis) } ?: "") }
    var gewinn by remember { mutableStateOf(artikel?.let { Format.menge(it.gewinnProzent) } ?: "") }
    var vk by remember { mutableStateOf(artikel?.let { Format.menge(it.vkPreis) } ?: "") }
    var vkManuell by remember { mutableStateOf(artikel != null) }
    var minBestand by remember { mutableStateOf(artikel?.let { Format.menge(it.minBestand) } ?: "") }
    var anfangsbestand by remember { mutableStateOf("") }
    var aktiv by remember { mutableStateOf(artikel?.aktiv ?: true) }
    var fehler by remember { mutableStateOf<String?>(null) }

    fun vkBerechnen() {
        if (vkManuell) return
        val e = Format.parseZahl(ek) ?: 0.0
        val g = Format.parseZahl(gewinn) ?: 0.0
        vk = Format.menge(e * (1 + g / 100))
    }

    AlertDialog(
        onDismissRequest = onSchliessen,
        title = { Text(if (artikel == null) "Neuer Artikel" else "Artikel ${artikel.artikelnummer}") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (artikel == null) {
                    Feld(nummer, { nummer = it }, "Artikelnummer")
                }
                Feld(name, { name = it }, "Name *")
                Feld(beschreibung, { beschreibung = it }, "Beschreibung")
                Feld(kategorie, { kategorie = it }, "Kategorie")
                Feld(einheit, { einheit = it }, "Einheit (Stück, m, kg …)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ek, onValueChange = { ek = it; vkBerechnen() },
                        label = { Text("EK-Preis €") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = gewinn,
                        onValueChange = { gewinn = it; vkManuell = false; vkBerechnen() },
                        label = { Text("Gewinn %") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = vk, onValueChange = { vk = it; vkManuell = true },
                    label = { Text("VK-Preis € (auto aus EK + Gewinn)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Feld(minBestand, { minBestand = it }, "Mindestbestand (Warnung)")
                if (artikel == null) {
                    Feld(anfangsbestand, { anfangsbestand = it }, "Anfangsbestand")
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = aktiv, onCheckedChange = { aktiv = it })
                        Text("Artikel aktiv")
                    }
                }
                fehler?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.trim().isEmpty()) { fehler = "Name angeben"; return@TextButton }
                if (artikel == null && nummer.trim().isEmpty()) {
                    fehler = "Artikelnummer angeben"; return@TextButton
                }
                val neu = Artikel(
                    id = artikel?.id ?: 0,
                    artikelnummer = nummer.trim(),
                    name = name.trim(),
                    beschreibung = beschreibung.trim(),
                    kategorie = kategorie.trim(),
                    einheit = einheit.trim().ifEmpty { "Stück" },
                    ekPreis = Format.parseZahl(ek) ?: 0.0,
                    gewinnProzent = Format.parseZahl(gewinn) ?: 0.0,
                    vkPreis = Format.parseZahl(vk) ?: 0.0,
                    minBestand = Format.parseZahl(minBestand) ?: 0.0,
                    aktiv = aktiv,
                )
                if (artikel == null) {
                    val f = db.neuerArtikel(neu, Format.parseZahl(anfangsbestand) ?: 0.0)
                    if (f != null) { fehler = f; return@TextButton }
                } else {
                    db.artikelAktualisieren(neu)
                }
                onGespeichert()
            }) { Text(if (artikel == null) "Anlegen" else "Speichern") }
        },
        dismissButton = { TextButton(onClick = onSchliessen) { Text("Abbrechen") } },
    )
}

/** Ein-/Ausbuchen mit optionaler Baustellen-Zuordnung */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuchenDialog(
    artikel: Artikel,
    richtung: Int,                    // +1 = Einbuchen, −1 = Ausbuchen
    onSchliessen: () -> Unit,
    onGebucht: () -> Unit,
    festeBaustelle: Baustelle? = null,
) {
    val context = LocalContext.current
    val db = Db.get(context)
    val baustellen = remember { db.alleBaustellen().filter { it.status != "abgeschlossen" } }

    var menge by remember { mutableStateOf("1") }
    var grund by remember { mutableStateOf("") }
    var baustelle by remember { mutableStateOf(festeBaustelle) }
    var menueOffen by remember { mutableStateOf(false) }
    var fehler by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onSchliessen,
        title = { Text(if (richtung > 0) "Einbuchen" else "Ausbuchen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${artikel.artikelnummer} · ${artikel.name}",
                    style = MaterialTheme.typography.titleSmall)
                Text("Aktueller Bestand: ${Format.menge(artikel.bestand)} ${artikel.einheit}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Feld(menge, { menge = it }, "Menge (${artikel.einheit})")
                Feld(grund, { grund = it }, "Grund / Verwendung (optional)")
                if (festeBaustelle == null && baustellen.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = menueOffen,
                        onExpandedChange = { menueOffen = it },
                    ) {
                        OutlinedTextField(
                            value = baustelle?.name ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Baustelle (optional)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menueOffen) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(),
                        )
                        ExposedDropdownMenu(
                            expanded = menueOffen,
                            onDismissRequest = { menueOffen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("— keine —") },
                                onClick = { baustelle = null; menueOffen = false },
                            )
                            baustellen.forEach { b ->
                                DropdownMenuItem(
                                    text = { Text(b.name + if (b.ort.isNotBlank()) " (${b.ort})" else "") },
                                    onClick = { baustelle = b; menueOffen = false },
                                )
                            }
                        }
                    }
                }
                fehler?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val m = Format.parseZahl(menge)
                if (m == null || m <= 0) { fehler = "Gültige Menge angeben"; return@TextButton }
                val f = db.buchen(
                    artikelId = artikel.id,
                    menge = richtung * m,
                    grund = grund.trim(),
                    baustelleId = baustelle?.id,
                )
                if (f != null) { fehler = f; return@TextButton }
                onGebucht()
            }) { Text(if (richtung > 0) "Einbuchen" else "Ausbuchen") }
        },
        dismissButton = { TextButton(onClick = onSchliessen) { Text("Abbrechen") } },
    )
}

/** Artikel-Auswahl (Suche + Liste) – z. B. für Materialbuchung von der Baustelle aus */
@Composable
fun ArtikelWahlDialog(
    onSchliessen: () -> Unit,
    onGewaehlt: (Artikel) -> Unit,
) {
    val context = LocalContext.current
    val artikel = remember { Db.get(context).alleArtikel(mitInaktiven = false) }
    var suche by remember { mutableStateOf("") }
    val gefiltert = remember(suche) {
        val q = suche.trim().lowercase()
        if (q.isEmpty()) artikel
        else artikel.filter {
            listOf(it.artikelnummer, it.name, it.kategorie).any { f -> f.lowercase().contains(q) }
        }
    }

    AlertDialog(
        onDismissRequest = onSchliessen,
        title = { Text("Artikel wählen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Feld(suche, { suche = it }, "Suchen")
                Column(
                    Modifier.verticalScroll(rememberScrollState()).heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (gefiltert.isEmpty()) {
                        Text("Keine Artikel gefunden.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    gefiltert.forEach { a ->
                        TextButton(onClick = { onGewaehlt(a) }, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                Text("${a.artikelnummer} · ${a.name}")
                                Text(
                                    "Bestand: ${Format.menge(a.bestand)} ${a.einheit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onSchliessen) { Text("Abbrechen") } },
    )
}
