package de.excero.verwaltung.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.excero.verwaltung.data.Baustelle
import de.excero.verwaltung.data.BaustellenStatus
import de.excero.verwaltung.data.Db
import de.excero.verwaltung.data.Format
import de.excero.verwaltung.data.Taetigkeit
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Datumsauswahl: Feld mit Kalender-Dialog, Wert als ISO-Datum */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatumsFeld(isoWert: String, aendern: (String) -> Unit, label: String) {
    var zeigeDialog by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = Format.deDatum(isoWert.ifBlank { null }).takeIf { it != "–" } ?: "",
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        trailingIcon = {
            TextButton(onClick = { zeigeDialog = true }) { Text("wählen") }
        },
        modifier = Modifier.fillMaxWidth(),
    )
    if (zeigeDialog) {
        val start = runCatching { LocalDate.parse(isoWert) }.getOrNull() ?: LocalDate.now()
        val zustand = rememberDatePickerState(
            initialSelectedDateMillis = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { zeigeDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    zustand.selectedDateMillis?.let { millis ->
                        aendern(
                            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC)
                                .toLocalDate().toString()
                        )
                    }
                    zeigeDialog = false
                }) { Text("Übernehmen") }
            },
            dismissButton = { TextButton(onClick = { zeigeDialog = false }) { Text("Abbrechen") } },
        ) {
            DatePicker(state = zustand)
        }
    }
}

/** Baustelle anlegen/bearbeiten */
@Composable
fun BaustelleDialog(
    baustelle: Baustelle?,
    onSchliessen: () -> Unit,
    onGespeichert: (Long) -> Unit,
) {
    val context = LocalContext.current
    val db = Db.get(context)

    var name by remember { mutableStateOf(baustelle?.name ?: "") }
    var ort by remember { mutableStateOf(baustelle?.ort ?: "") }
    var auftraggeber by remember { mutableStateOf(baustelle?.auftraggeber ?: "") }
    var status by remember { mutableStateOf(baustelle?.status ?: BaustellenStatus.GEPLANT) }
    var beginn by remember { mutableStateOf(baustelle?.beginn ?: "") }
    var notizen by remember { mutableStateOf(baustelle?.notizen ?: "") }
    var fehler by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onSchliessen,
        title = { Text(if (baustelle == null) "Neue Baustelle" else "Baustelle bearbeiten") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Feld(name, { name = it }, "Name *")
                Feld(ort, { ort = it }, "Ort")
                Feld(auftraggeber, { auftraggeber = it }, "Auftraggeber")
                DatumsFeld(beginn, { beginn = it }, "Beginn (optional)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BaustellenStatus.ALLE.forEach { s ->
                        FilterChip(
                            selected = status == s,
                            onClick = { status = s },
                            label = { Text(s) },
                        )
                    }
                }
                OutlinedTextField(
                    value = notizen, onValueChange = { notizen = it },
                    label = { Text("Notizen") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                fehler?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.trim().isEmpty()) { fehler = "Name angeben"; return@TextButton }
                val neu = Baustelle(
                    id = baustelle?.id ?: 0,
                    name = name.trim(), ort = ort.trim(), auftraggeber = auftraggeber.trim(),
                    status = status, notizen = notizen.trim(), beginn = beginn,
                )
                val id = if (baustelle == null) db.neueBaustelle(neu)
                else { db.baustelleAktualisieren(neu); baustelle.id }
                onGespeichert(id)
            }) { Text(if (baustelle == null) "Anlegen" else "Speichern") }
        },
        dismissButton = { TextButton(onClick = onSchliessen) { Text("Abbrechen") } },
    )
}

/** Tätigkeit dokumentieren */
@Composable
fun TaetigkeitDialog(
    baustelleId: Long,
    onSchliessen: () -> Unit,
    onGespeichert: () -> Unit,
) {
    val context = LocalContext.current
    var datum by remember { mutableStateOf(Format.heuteIso()) }
    var text by remember { mutableStateOf("") }
    var stunden by remember { mutableStateOf("") }
    var fehler by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onSchliessen,
        title = { Text("Tätigkeit dokumentieren") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DatumsFeld(datum, { datum = it }, "Datum")
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    label = { Text("Ausgeführte Arbeiten *") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Feld(stunden, { stunden = it }, "Arbeitsstunden (optional)")
                fehler?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (text.trim().isEmpty()) { fehler = "Tätigkeit beschreiben"; return@TextButton }
                Db.get(context).neueTaetigkeit(
                    Taetigkeit(
                        baustelleId = baustelleId, datum = datum,
                        text = text.trim(), stunden = Format.parseZahl(stunden) ?: 0.0,
                    )
                )
                onGespeichert()
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onSchliessen) { Text("Abbrechen") } },
    )
}
