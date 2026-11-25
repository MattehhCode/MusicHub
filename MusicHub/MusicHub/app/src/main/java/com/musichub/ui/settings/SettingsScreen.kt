package com.musichub.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.musichub.ui.SectionTitle

@Composable
fun SettingsScreen(settings: SettingsViewModel, modifier: Modifier = Modifier) {
    var apiKey by remember { mutableStateOf(settings.currentApiKey()) }
    var saved by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Impostazioni", style = MaterialTheme.typography.headlineMedium)

        SectionTitle("Chiave API di YouTube")
        Text(
            "Serve per cercare i brani e riprodurli gratis col player ufficiale di YouTube. " +
                "Creane una gratuita in Google Cloud Console: abilita \"YouTube Data API v3\" e crea una chiave API. " +
                "Resta salvata solo su questo telefono. Quota gratuita: circa 100 ricerche al giorno.",
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedTextField(
            value = apiKey,
            onValueChange = {
                apiKey = it
                saved = false
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Chiave API") }
        )
        Button(onClick = {
            settings.saveApiKey(apiKey)
            saved = true
        }) { Text("Salva") }
        if (saved) Text("Salvata.", style = MaterialTheme.typography.bodySmall)

        SectionTitle("Dati")
        OutlinedButton(onClick = { confirmDelete = true }) { Text("Elimina cronologia e generi importati") }

        SectionTitle("Informazioni")
        Text(
            "La musica viene riprodotta dal player incorporato di YouTube (con le sue eventuali pubblicità, " +
                "e solo con l'app aperta) oppure dai file presenti sul telefono. " +
                "Spotify è usato solo per importare la tua cronologia: l'app non riproduce brani di Spotify.",
            style = MaterialTheme.typography.bodySmall
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminare i dati?") },
            text = { Text("Verranno cancellati tutti gli ascolti importati e i generi in cache. Potrai importarli di nuovo.") },
            confirmButton = {
                TextButton(onClick = {
                    settings.clearAllData()
                    confirmDelete = false
                }) { Text("Elimina") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annulla") } }
        )
    }
}
