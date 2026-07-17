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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import de.excero.verwaltung.data.Baustelle
import de.excero.verwaltung.data.BaustellenStatus
import de.excero.verwaltung.data.Db
import de.excero.verwaltung.data.Format

@Composable
fun BaustellenScreen(nav: NavController) {
    val context = LocalContext.current
    val db = Db.get(context)

    var version by remember { mutableIntStateOf(0) }
    var statusFilter by remember { mutableStateOf<String?>(null) }
    var zeigeNeuDialog by remember { mutableStateOf(false) }

    val alle = remember(version) { db.alleBaustellen() }
    val gefiltert = remember(alle, statusFilter) {
        statusFilter?.let { f -> alle.filter { it.status == f } } ?: alle
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Column(Modifier.padding(top = 12.dp)) {
                Text("Baustellen", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold)
                Text(
                    "${alle.count { it.status == BaustellenStatus.LAUFEND }} laufend · " +
                        "${alle.count { it.status == BaustellenStatus.GEPLANT }} geplant · " +
                        "${alle.count { it.status == BaustellenStatus.ABGESCHLOSSEN }} abgeschlossen",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("alle") },
                )
                BaustellenStatus.ALLE.forEach { s ->
                    FilterChip(
                        selected = statusFilter == s,
                        onClick = { statusFilter = if (statusFilter == s) null else s },
                        label = { Text(s) },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (gefiltert.isEmpty()) {
                    item {
                        Text(
                            if (alle.isEmpty()) "Noch keine Baustellen – über „+ Baustelle“ anlegen."
                            else "Keine Baustellen mit diesem Status.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                }
                items(gefiltert, key = { it.id }) { b ->
                    Card(onClick = { nav.navigate("baustelle/${b.id}") }) {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(b.name, style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f))
                                StatusPlakette(b.status)
                            }
                            val untertitel = listOf(
                                b.ort,
                                b.auftraggeber,
                                if (b.beginn.isNotBlank()) "ab ${Format.deDatum(b.beginn)}" else "",
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                            if (untertitel.isNotEmpty()) {
                                Text(untertitel, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (b.notizen.isNotBlank()) {
                                Text(b.notizen, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { zeigeNeuDialog = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            icon = { Icon(Icons.Outlined.Add, null) },
            text = { Text("Baustelle") },
        )
    }

    if (zeigeNeuDialog) {
        BaustelleDialog(
            baustelle = null,
            onSchliessen = { zeigeNeuDialog = false },
            onGespeichert = { id ->
                zeigeNeuDialog = false
                version++
                nav.navigate("baustelle/$id")
            },
        )
    }
}
