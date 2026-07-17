package de.excero.verwaltung.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import de.excero.verwaltung.data.Artikel
import de.excero.verwaltung.data.Db
import de.excero.verwaltung.data.Format

@Composable
fun LagerScreen(nav: NavController) {
    val context = LocalContext.current
    val db = Db.get(context)

    var version by remember { mutableIntStateOf(0) }
    var suche by remember { mutableStateOf("") }
    var mitInaktiven by remember { mutableStateOf(false) }

    var bearbeiteArtikel by remember { mutableStateOf<Artikel?>(null) }
    var zeigeNeuDialog by remember { mutableStateOf(false) }
    var buchenFuer by remember { mutableStateOf<Pair<Artikel, Int>?>(null) } // Artikel + Richtung

    val artikel = remember(version, mitInaktiven) { db.alleArtikel(mitInaktiven) }
    val gefiltert = remember(artikel, suche) {
        val q = suche.trim().lowercase()
        if (q.isEmpty()) artikel
        else artikel.filter {
            listOf(it.artikelnummer, it.name, it.kategorie, it.beschreibung)
                .any { f -> f.lowercase().contains(q) }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Lager", style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold)
                    Text(
                        "${artikel.count { it.aktiv }} Artikel · " +
                            "${artikel.count { it.unterMindestbestand }} unter Mindestbestand",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { nav.navigate("buchungen") }) {
                    Icon(Icons.AutoMirrored.Outlined.ReceiptLong, contentDescription = "Buchungshistorie")
                }
            }

            OutlinedTextField(
                value = suche, onValueChange = { suche = it },
                label = { Text("Suchen (Nummer, Name, Kategorie)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mitInaktiven,
                    onClick = { mitInaktiven = !mitInaktiven },
                    label = { Text("inaktive anzeigen") },
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (gefiltert.isEmpty()) {
                    item {
                        Text(
                            if (artikel.isEmpty()) "Noch keine Artikel – über „+ Artikel“ anlegen."
                            else "Keine Treffer.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                }
                items(gefiltert, key = { it.id }) { a ->
                    ArtikelKarte(
                        a,
                        onBearbeiten = { bearbeiteArtikel = a },
                        onBuchen = { richtung -> buchenFuer = a to richtung },
                    )
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { zeigeNeuDialog = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            icon = { Icon(Icons.Outlined.Add, null) },
            text = { Text("Artikel") },
        )
    }

    if (zeigeNeuDialog) {
        ArtikelDialog(
            artikel = null,
            vorschlagNummer = db.naechsteArtikelnummer(),
            onSchliessen = { zeigeNeuDialog = false },
            onGespeichert = { zeigeNeuDialog = false; version++ },
        )
    }
    bearbeiteArtikel?.let { a ->
        ArtikelDialog(
            artikel = a,
            vorschlagNummer = a.artikelnummer,
            onSchliessen = { bearbeiteArtikel = null },
            onGespeichert = { bearbeiteArtikel = null; version++ },
        )
    }
    buchenFuer?.let { (a, richtung) ->
        BuchenDialog(
            artikel = a,
            richtung = richtung,
            onSchliessen = { buchenFuer = null },
            onGebucht = { buchenFuer = null; version++ },
        )
    }
}

@Composable
private fun ArtikelKarte(a: Artikel, onBearbeiten: () -> Unit, onBuchen: (Int) -> Unit) {
    Card {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(a.artikelnummer, style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        if (!a.aktiv) Plakette("inaktiv", Color(0xFF757575))
                        if (a.kategorie.isNotBlank()) {
                            Text(a.kategorie, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(a.name, style = MaterialTheme.typography.titleMedium)
                    if (a.beschreibung.isNotBlank()) {
                        Text(a.beschreibung, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = onBearbeiten) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Bearbeiten")
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        "Bestand: ${Format.menge(a.bestand)} ${a.einheit}",
                        fontWeight = FontWeight.SemiBold,
                        color = if (a.unterMindestbestand) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "EK ${Format.euro(a.ekPreis)} · VK ${Format.euro(a.vkPreis)} · ${Format.menge(a.gewinnProzent)} %",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onBuchen(1) }) { Text("+ Ein") }
                    OutlinedButton(onClick = { onBuchen(-1) }) { Text("− Aus") }
                }
            }
        }
    }
}
