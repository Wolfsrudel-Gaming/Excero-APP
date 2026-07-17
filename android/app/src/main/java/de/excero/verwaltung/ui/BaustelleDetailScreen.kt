package de.excero.verwaltung.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.navigation.NavController
import coil.compose.AsyncImage
import de.excero.verwaltung.data.Artikel
import de.excero.verwaltung.data.Db
import de.excero.verwaltung.data.Foto
import de.excero.verwaltung.data.Format
import java.io.File

private fun neueFotoDatei(context: Context, baustelleId: Long): File {
    val ordner = File(context.filesDir, "fotos")
    ordner.mkdirs()
    return File(ordner, "b${baustelleId}_${System.currentTimeMillis()}.jpg")
}

@Composable
fun BaustelleDetailScreen(nav: NavController, id: Long) {
    val context = LocalContext.current
    val db = Db.get(context)

    var version by remember { mutableIntStateOf(0) }
    val baustelle = remember(version) { db.baustelle(id) }
    if (baustelle == null) {
        Text("Baustelle nicht gefunden.", modifier = Modifier.padding(24.dp))
        return
    }

    var tab by remember { mutableIntStateOf(0) }
    var zeigeBearbeiten by remember { mutableStateOf(false) }
    var zeigeArtikelwahl by remember { mutableStateOf(false) }
    var buchenArtikel by remember { mutableStateOf<Artikel?>(null) }
    var zeigeTaetigkeit by remember { mutableStateOf(false) }
    var fotoDetail by remember { mutableStateOf<Foto?>(null) }

    val material = remember(version) { db.materialEinsatz(id) }
    val buchungen = remember(version) { db.buchungen(limit = 500, baustelleId = id) }
    val taetigkeiten = remember(version) { db.taetigkeiten(id) }
    val fotos = remember(version) { db.fotos(id) }

    // Kamera – Pfad übersteht per rememberSaveable auch eine Activity-Neuerstellung
    var kameraPfad by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf<String?>(null)
    }
    val kameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { erfolgreich ->
        val datei = kameraPfad?.let { File(it) }
        if (erfolgreich && datei != null && datei.isFile) {
            db.neuesFoto(Foto(baustelleId = id, pfad = datei.absolutePath))
            version++
        } else {
            datei?.delete()
        }
        kameraPfad = null
    }

    // Galerie
    val galerieLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val ziel = neueFotoDatei(context, id)
                context.contentResolver.openInputStream(uri)?.use { eingabe ->
                    ziel.outputStream().use { ausgabe -> eingabe.copyTo(ausgabe) }
                }
                db.neuesFoto(Foto(baustelleId = id, pfad = ziel.absolutePath))
                version++
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Kopf
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { nav.popBackStack() }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zurück")
            }
            Column(Modifier.weight(1f)) {
                Text(baustelle.name, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
                val untertitel = listOf(
                    baustelle.ort, baustelle.auftraggeber,
                    if (baustelle.beginn.isNotBlank()) "ab ${Format.deDatum(baustelle.beginn)}" else "",
                ).filter { it.isNotBlank() }.joinToString(" · ")
                if (untertitel.isNotEmpty()) {
                    Text(untertitel, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = { zeigeBearbeiten = true }) {
                Icon(Icons.Outlined.Edit, contentDescription = "Bearbeiten")
            }
        }

        // Status schnell umschalten
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            de.excero.verwaltung.data.BaustellenStatus.ALLE.forEach { s ->
                FilterChip(
                    selected = baustelle.status == s,
                    onClick = {
                        db.baustelleAktualisieren(baustelle.copy(status = s))
                        version++
                    },
                    label = { Text(s) },
                )
            }
        }

        if (baustelle.notizen.isNotBlank()) {
            Text(
                baustelle.notizen,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        TabRow(selectedTabIndex = tab) {
            listOf("Material", "Tätigkeiten", "Fotos (${fotos.size})").forEachIndexed { i, titel ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(titel) })
            }
        }

        when (tab) {
            0 -> MaterialTab(
                material = material,
                buchungen = buchungen,
                onMaterialBuchen = { zeigeArtikelwahl = true },
            )
            1 -> TaetigkeitenTab(
                taetigkeiten = taetigkeiten,
                onNeu = { zeigeTaetigkeit = true },
                onLoeschen = { db.taetigkeitLoeschen(it.id); version++ },
            )
            else -> FotosTab(
                fotos = fotos,
                onKamera = {
                    val datei = neueFotoDatei(context, id)
                    kameraPfad = datei.absolutePath
                    val uri = FileProvider.getUriForFile(
                        context, context.packageName + ".fileprovider", datei
                    )
                    kameraLauncher.launch(uri)
                },
                onGalerie = {
                    galerieLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onOeffnen = { fotoDetail = it },
            )
        }
    }

    if (zeigeBearbeiten) {
        BaustelleDialog(
            baustelle = baustelle,
            onSchliessen = { zeigeBearbeiten = false },
            onGespeichert = { zeigeBearbeiten = false; version++ },
        )
    }
    if (zeigeArtikelwahl) {
        ArtikelWahlDialog(
            onSchliessen = { zeigeArtikelwahl = false },
            onGewaehlt = { a -> zeigeArtikelwahl = false; buchenArtikel = a },
        )
    }
    buchenArtikel?.let { a ->
        BuchenDialog(
            artikel = a,
            richtung = -1,
            festeBaustelle = baustelle,
            onSchliessen = { buchenArtikel = null },
            onGebucht = { buchenArtikel = null; version++ },
        )
    }
    if (zeigeTaetigkeit) {
        TaetigkeitDialog(
            baustelleId = id,
            onSchliessen = { zeigeTaetigkeit = false },
            onGespeichert = { zeigeTaetigkeit = false; version++ },
        )
    }
    fotoDetail?.let { f ->
        FotoDialog(
            foto = f,
            onSchliessen = { fotoDetail = null },
            onGeaendert = { fotoDetail = null; version++ },
        )
    }
}

@Composable
private fun MaterialTab(
    material: List<de.excero.verwaltung.data.MaterialPosten>,
    buchungen: List<de.excero.verwaltung.data.Buchung>,
    onMaterialBuchen: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Button(onClick = onMaterialBuchen) { Text("Material aus dem Lager buchen") }
        }
        item {
            Card {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Materialeinsatz", style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold)
                    if (material.isEmpty()) {
                        Text("Noch kein Material gebucht.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    material.forEachIndexed { i, m ->
                        if (i > 0) HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${m.artikelnummer} · ${m.name}",
                                    style = MaterialTheme.typography.bodyMedium)
                                Text(Format.euro(m.wertVk) + " (VK)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${Format.menge(m.verbraucht)} ${m.einheit}",
                                fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (material.isNotEmpty()) {
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Gesamt (VK)", fontWeight = FontWeight.Bold)
                            Text(Format.euro(material.sumOf { it.wertVk }),
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        if (buchungen.isNotEmpty()) {
            item {
                Text("Einzelne Buchungen", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            }
            items(buchungen, key = { it.id }) { b ->
                Card {
                    Row(
                        Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${b.artikelnummer} · ${b.artikelName}",
                                style = MaterialTheme.typography.bodyMedium)
                            Text(
                                Format.deDatumZeit(b.erstellt) +
                                    (if (b.grund.isNotBlank()) " · ${b.grund}" else ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        // Aus Sicht der Baustelle: Entnahme = Verbrauch (positiv anzeigen)
                        Text(
                            Format.menge(-b.menge) + " " + b.einheit,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TaetigkeitenTab(
    taetigkeiten: List<de.excero.verwaltung.data.Taetigkeit>,
    onNeu: () -> Unit,
    onLoeschen: (de.excero.verwaltung.data.Taetigkeit) -> Unit,
) {
    var loeschBestaetigung by remember { mutableStateOf<de.excero.verwaltung.data.Taetigkeit?>(null) }
    val summe = taetigkeiten.sumOf { it.stunden }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onNeu) { Text("+ Tätigkeit") }
                if (summe > 0) {
                    Text("Σ ${Format.menge(summe)} Stunden",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (taetigkeiten.isEmpty()) {
            item {
                Text("Noch keine Tätigkeiten dokumentiert.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(taetigkeiten, key = { it.id }) { t ->
            Card {
                Row(
                    Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(Format.deDatum(t.datum), fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium)
                            if (t.stunden > 0) {
                                Text("${Format.menge(t.stunden)} Std.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text(t.text, style = MaterialTheme.typography.bodyMedium)
                    }
                    IconButton(onClick = { loeschBestaetigung = t }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Löschen")
                    }
                }
            }
        }
    }

    loeschBestaetigung?.let { t ->
        AlertDialog(
            onDismissRequest = { loeschBestaetigung = null },
            title = { Text("Tätigkeit löschen?") },
            text = { Text("${Format.deDatum(t.datum)}: ${t.text}") },
            confirmButton = {
                TextButton(onClick = { onLoeschen(t); loeschBestaetigung = null }) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { loeschBestaetigung = null }) { Text("Abbrechen") }
            },
        )
    }
}

@Composable
private fun FotosTab(
    fotos: List<Foto>,
    onKamera: () -> Unit,
    onGalerie: () -> Unit,
    onOeffnen: (Foto) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onKamera) {
                Icon(Icons.Outlined.PhotoCamera, null)
                Text("  Kamera")
            }
            OutlinedButton(onClick = onGalerie) {
                Icon(Icons.Outlined.PhotoLibrary, null)
                Text("  Galerie")
            }
        }
        if (fotos.isEmpty()) {
            Text("Noch keine Fotos.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 110.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(fotos, key = { it.id }) { f ->
                    Column {
                        AsyncImage(
                            model = File(f.pfad),
                            contentDescription = f.kommentar,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clickable { onOeffnen(f) },
                        )
                        if (f.kommentar.isNotBlank()) {
                            Text(f.kommentar, style = MaterialTheme.typography.labelSmall,
                                maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** Foto groß anzeigen, Kommentar bearbeiten, löschen */
@Composable
private fun FotoDialog(foto: Foto, onSchliessen: () -> Unit, onGeaendert: () -> Unit) {
    val context = LocalContext.current
    var kommentar by remember { mutableStateOf(foto.kommentar) }
    var loeschen by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onSchliessen,
        title = { Text("Foto vom ${Format.deDatumZeit(foto.erstellt)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AsyncImage(
                    model = File(foto.pfad),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                )
                Feld(kommentar, { kommentar = it }, "Kommentar")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Db.get(context).fotoKommentar(foto.id, kommentar.trim())
                onGeaendert()
            }) { Text("Speichern") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { loeschen = true }) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onSchliessen) { Text("Schließen") }
            }
        },
    )

    if (loeschen) {
        AlertDialog(
            onDismissRequest = { loeschen = false },
            title = { Text("Foto löschen?") },
            text = { Text("Das Foto wird dauerhaft entfernt.") },
            confirmButton = {
                TextButton(onClick = {
                    Db.get(context).fotoLoeschen(foto)
                    loeschen = false
                    onGeaendert()
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { loeschen = false }) { Text("Abbrechen") }
            },
        )
    }
}
