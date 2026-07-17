package de.excero.verwaltung.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import de.excero.verwaltung.data.Db
import de.excero.verwaltung.data.Format
import de.excero.verwaltung.export.Exporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(nav: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var daten by remember { mutableStateOf<Db.Uebersicht?>(null) }

    LaunchedEffect(Unit) {
        daten = withContext(Dispatchers.IO) { Db.get(context).uebersicht() }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val fehler = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        Exporter.exportiereZip(context, out)
                    } ?: error("Datei konnte nicht geöffnet werden")
                }.exceptionOrNull()
            }
            Toast.makeText(
                context,
                if (fehler == null) "Export erfolgreich gespeichert"
                else "Export fehlgeschlagen: ${fehler.message}",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    val d = daten ?: return
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text("EXCERO Verwaltung", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold)
                Text("Lager & Baustellen – offline", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KpiKachel(
                    wert = "${d.artikelAktiv}", label = "aktive Artikel",
                    modifier = Modifier.weight(1f),
                    onClick = { nav.navigate("lager") },
                )
                KpiKachel(
                    wert = "${d.unterMindestbestand.size}", label = "unter Mindestbestand",
                    modifier = Modifier.weight(1f),
                    warnung = d.unterMindestbestand.isNotEmpty(),
                    onClick = { nav.navigate("lager") },
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KpiKachel(
                    wert = Format.euro(d.lagerwertEk), label = "Lagerwert (EK)",
                    modifier = Modifier.weight(1f),
                )
                KpiKachel(
                    wert = "${d.baustellenLaufend}", label = "laufende Baustellen" +
                        if (d.baustellenGeplant > 0) " (${d.baustellenGeplant} geplant)" else "",
                    modifier = Modifier.weight(1f),
                    onClick = { nav.navigate("baustellen") },
                )
            }
        }

        if (d.unterMindestbestand.isNotEmpty()) {
            item {
                Card {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("⚠️ Mindestbestand unterschritten",
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        d.unterMindestbestand.take(8).forEach { a ->
                            Row(
                                Modifier.fillMaxWidth().clickable { nav.navigate("lager") },
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("${a.artikelnummer} · ${a.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f))
                                Text(
                                    "${Format.menge(a.bestand)} / min. ${Format.menge(a.minBestand)} ${a.einheit}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Letzte Lagerbuchungen", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold)
                    if (d.letzteBuchungen.isEmpty()) {
                        Text("Noch keine Buchungen.", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    d.letzteBuchungen.forEachIndexed { i, b ->
                        if (i > 0) HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${b.artikelnummer} · ${b.artikelName}",
                                    style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    Format.deDatumZeit(b.erstellt) +
                                        (b.baustelleName?.let { " · $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                (if (b.menge > 0) "+" else "") + Format.menge(b.menge) + " " + b.einheit,
                                color = if (b.menge > 0) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        item {
            Card {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Datensicherung", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold)
                    Text(
                        "Exportiert alle Artikel, Buchungen, Baustellen, Tätigkeiten und Fotos " +
                            "als ZIP-Datei (JSON + CSV + Fotos).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = { exportLauncher.launch(Exporter.dateiname()) }) {
                        Icon(Icons.Outlined.IosShare, null)
                        Text("  ZIP-Export erstellen")
                    }
                }
            }
        }
    }
}
