package de.excero.verwaltung.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.excero.verwaltung.data.BaustellenStatus

/** Eingabefeld mit Beschriftung – überall gleiche Optik */
@Composable
fun Feld(
    wert: String,
    aendern: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    einzeilig: Boolean = true,
) {
    OutlinedTextField(
        value = wert,
        onValueChange = aendern,
        label = { Text(label) },
        singleLine = einzeilig,
        modifier = modifier.fillMaxWidth(),
    )
}

/** Kleine farbige Status-/Warn-Plakette */
@Composable
fun Plakette(text: String, farbe: Color, textFarbe: Color = Color.White) {
    Surface(color = farbe, contentColor = textFarbe, shape = MaterialTheme.shapes.small) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun StatusPlakette(status: String) {
    when (status) {
        BaustellenStatus.LAUFEND -> Plakette("laufend", Color(0xFF2E7D32))
        BaustellenStatus.ABGESCHLOSSEN -> Plakette("abgeschlossen", Color(0xFF757575))
        else -> Plakette("geplant", Color(0xFFF9A825))
    }
}

/** Kennzahl-Kachel für die Übersicht */
@Composable
fun KpiKachel(
    wert: String,
    label: String,
    modifier: Modifier = Modifier,
    warnung: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (warnung) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.secondaryContainer
        ),
        onClick = onClick ?: {},
    ) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                wert,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = if (warnung) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = if (warnung) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/** Zweispaltige Zeile "Beschriftung: Wert" */
@Composable
fun InfoZeile(label: String, wert: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp),
        )
        Text(wert, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
