package com.stellar.musicplayer.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.stellar.musicplayer.R
import com.stellar.musicplayer.data.SettingsStore
import com.stellar.musicplayer.data.StatsDb
import com.stellar.musicplayer.data.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Apoyo al desarrollo en la versión de GITHUB: botón y aviso de Ko-fi.
 * La versión de Google Play tiene su propio archivo con los mismos nombres: app/src/play/.../ui/Support.kt.
 */

/** Página de Ko-fi para apoyar el desarrollo. */
private const val KOFI_URL = "https://ko-fi.com/stormcatrider"

/** Botón de apoyo en Ajustes → Acerca de. */
@Composable
fun SupportButton() {
    val context = LocalContext.current
    OutlinedButton(
        onClick = {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KOFI_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        },
        modifier = Modifier.padding(top = 12.dp),
    ) { Text(t("☕ Support on Ko-fi", "☕ Apoyar en Ko-fi")) }
}

/** Minutos para el primer aviso y para el segundo (y último). */
private const val FIRST_PROMPT_MIN = 1_000L
private const val LAST_PROMPT_MIN = 3_000L

/**
 * Aviso amable de Ko-fi:
 * - A los 1,000 minutos escuchados.
 * - Si eligió "Ahora no", una última vez a los 3,000 (y al menos 2,000 minutos después del primero).
 * - Si tocó "Apoyar en Ko-fi" o ya salió el segundo, no vuelve a salir.
 */
@Composable
fun DonationPrompt() {
    val settings by SettingsStore.state.collectAsState()
    val statsVersion by StatsDb.version.collectAsState()
    val context = LocalContext.current
    var showing by remember { mutableStateOf<Long?>(null) } // minutos del aviso que se muestra

    LaunchedEffect(statsVersion, settings.donationStage) {
        if (showing != null || settings.donationStage >= 2) return@LaunchedEffect
        val minutes = withContext(Dispatchers.IO) { StatsDb.totalMinutes() }
        val due = when (settings.donationStage) {
            0 -> minutes >= FIRST_PROMPT_MIN
            else -> minutes >= maxOf(LAST_PROMPT_MIN, settings.donationShownAtMin + 2_000L)
        }
        if (due) showing = minutes
    }

    val minutes = showing ?: return
    val last = settings.donationStage >= 1
    val milestone = if (last) LAST_PROMPT_MIN else FIRST_PROMPT_MIN

    fun close(support: Boolean) {
        showing = null
        SettingsStore.update {
            if (support || last) it.copy(donationStage = 2)
            else it.copy(donationStage = 1, donationShownAtMin = minutes)
        }
        if (support) runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(KOFI_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    Dialog(onDismissRequest = { close(false) }) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Column(
                Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Image(
                    painterResource(R.drawable.stellar_vinyl_cat),
                    contentDescription = null,
                    modifier = Modifier.size(96.dp).clip(RoundedCornerShape(22.dp)),
                )
                Text(
                    t("${"%,d".format(milestone)} minutes of music!", "¡Ya van ${"%,d".format(milestone)} minutos de música!"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 14.dp),
                )
                Text(
                    t("That's more than ${milestone / 60} hours together", "Eso es más de ${milestone / 60} horas juntos"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    t(
                        "Thanks for letting Stellar keep you company. It's free, ad-free and 100% offline. " +
                            "If you're enjoying it, consider buying me a coffee on Ko-fi — it helps me keep improving it.",
                        "Gracias por dejar que Stellar te acompañe. Es gratis, sin anuncios y 100 % offline. " +
                            "Si la estás disfrutando, considera invitarme un café en Ko-fi: me ayuda a seguir mejorándola.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 14.dp),
                )
                Button(onClick = { close(true) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    Text(t("Support on Ko-fi", "Apoyar en Ko-fi"))
                }
                TextButton(onClick = { close(false) }, modifier = Modifier.fillMaxWidth()) { Text(t("Not now", "Ahora no")) }
                if (last) {
                    Text(
                        t("This message won't appear again", "Este aviso ya no volverá a aparecer"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
