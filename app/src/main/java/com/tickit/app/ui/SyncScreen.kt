package com.tickit.app.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tickit.app.sync.FileShare
import com.tickit.app.sync.NearbySync
import com.tickit.app.sync.SyncState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(vm: TodoViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by vm.sync.state.collectAsStateWithLifecycle()
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) pendingAction?.invoke()
        else Toast.makeText(context, "Tickit needs Nearby devices permission to find the other phone", Toast.LENGTH_LONG).show()
        pendingAction = null
    }
    fun withPermissions(action: () -> Unit) {
        pendingAction = action
        permissions.launch(NearbySync.requiredPermissions())
    }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val s = FileShare.import(context, vm.repo, uri)
                Toast.makeText(context, "Imported: ${s.added} new, ${s.changed} updated", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "That file isn't a Tickit list", Toast.LENGTH_LONG).show()
            }
        }
    }

    DisposableEffect(Unit) { onDispose { vm.sync.reset() } }
    val partner by com.tickit.app.sync.PairStore.partner.collectAsState()

    Backdrop {
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Sync with another phone") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            partner?.let { p -> AutoSyncCard(vm, p, onFixPermissions = { withPermissions { vm.autoSync?.refresh(); com.tickit.app.sync.SyncService.startIfWanted(context) } }) }
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text(if (partner == null) "Pair your phones" else "Sync now with a code",
                        style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (partner == null) "Do this once. After the first sync, the two phones keep each other up to date by themselves " +
                            "whenever they're near each other, no internet needed. Both phones end up with everything: new tasks are added, " +
                            "and the newest change to each task wins."
                        else "Only needed to pair with a different phone. Your paired phones update each other by themselves.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(10.dp))
                    Step(1, "Open Tickit on both phones and turn on Bluetooth and Wi-Fi.")
                    Step(2, "On one phone tap Make visible.")
                    Step(3, "On the other phone tap Find phone, then pick it.")
                    Step(4, "Check both phones show the same code and tap Accept.")
                }
            }

            when (val s = state) {
                SyncState.Idle -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BigButton(Icons.Rounded.Visibility, "Make visible", "Let the other phone find this one", Modifier.weight(1f)) {
                            withPermissions { vm.sync.makeVisible() }
                        }
                        BigButton(Icons.Rounded.Search, "Find phone", "Look for the other phone", Modifier.weight(1f)) {
                            withPermissions { vm.sync.findPhones() }
                        }
                    }
                }
                SyncState.Waiting -> StatusCard(
                    "Waiting for the other phone…",
                    "On the other phone, open Sync and tap Find phone.",
                    busy = true, onCancel = { vm.sync.reset() },
                )
                is SyncState.Searching -> {
                    StatusCard(
                        if (s.found.isEmpty()) "Looking for phones…" else "Tap the phone to sync with",
                        "Make sure the other phone has tapped Make visible.",
                        busy = true, onCancel = { vm.sync.reset() },
                    )
                    s.found.forEach { phone ->
                        Surface(onClick = { vm.sync.connectTo(phone) }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.PhoneAndroid, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(12.dp))
                                Text(phone.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Icon(Icons.Rounded.ChevronRight, null)
                            }
                        }
                    }
                }
                is SyncState.Confirm -> {
                    AlertDialog(
                        onDismissRequest = { vm.sync.reject(s.endpointId) },
                        icon = { Icon(Icons.Rounded.PhoneAndroid, null) },
                        title = { Text("Sync with ${s.name}?") },
                        text = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Text("Check the other phone shows this code:", textAlign = TextAlign.Center)
                                Spacer(Modifier.height(12.dp))
                                Text(s.code, fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = 8.sp, color = MaterialTheme.colorScheme.primary)
                            }
                        },
                        confirmButton = { Button(onClick = { vm.sync.accept(s.endpointId) }) { Text("Accept") } },
                        dismissButton = { TextButton(onClick = { vm.sync.reject(s.endpointId) }) { Text("No") } },
                    )
                    StatusCard("Confirm the code", "Tap Accept on both phones.", busy = true, onCancel = { vm.sync.reset() })
                }
                is SyncState.Syncing -> StatusCard("Syncing with ${s.name}…", "Keep both phones close. If it sits here, tap Accept on the other phone too.", busy = true, onCancel = { vm.sync.reset() })
                is SyncState.Done -> ResultCard(
                    Icons.Rounded.CheckCircle, MaterialTheme.colorScheme.secondary,
                    "Synced and paired with ${s.name}",
                    "${s.added} new task${if (s.added == 1) "" else "s"} added, ${s.changed} updated.\n\n" +
                        "From now on the two phones update each other by themselves whenever they're near.",
                    onDone = { vm.sync.reset(); onBack() }, doneLabel = "Done",
                )
                is SyncState.Failed -> ResultCard(
                    Icons.Rounded.ErrorOutline, MaterialTheme.colorScheme.error,
                    "Sync didn't work", s.message + "\n\nCheck Bluetooth, Wi-Fi and Location are on, then try again.",
                    onDone = { vm.sync.reset() }, doneLabel = "Try again",
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            Text("Other ways", style = MaterialTheme.typography.titleMedium)
            Text(
                "Send your tasks as a file with Quick Share, Bluetooth, WhatsApp or email. " +
                    "On the other phone, tap Import from file and pick it.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { context.startActivity(FileShare.shareIntent(context, vm.repo)) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Send file")
                }
                OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Import from file")
                }
            }
            Text(
                "Tickit version ${com.tickit.app.BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            )
        }
    }
    }
}

@Composable
private fun Step(n: Int, text: String) {
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
            Text("$n", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun BigButton(icon: ImageVector, title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp, modifier = modifier) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(10.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StatusCard(title: String, subtitle: String, busy: Boolean, onCancel: (() -> Unit)?) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (busy) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onCancel != null) TextButton(onClick = onCancel) { Text("Stop") }
        }
    }
}

@Composable
private fun ResultCard(icon: ImageVector, tint: androidx.compose.ui.graphics.Color, title: String, text: String, onDone: () -> Unit, doneLabel: String) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onDone) { Text(doneLabel) }
        }
    }
}

/** The paired phone: is it connected, when did it last sync, and the switches. */
@Composable
fun AutoSyncCard(
    vm: TodoViewModel, partner: com.tickit.app.sync.Partner, onFixPermissions: () -> Unit,
    previewState: com.tickit.app.sync.AutoState = com.tickit.app.sync.AutoState.Looking,
    previewNote: com.tickit.app.sync.SyncNote? = null,
) {
    val context = LocalContext.current
    val state by (vm.autoSync?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(previewState) }).collectAsState()
    val note by (vm.autoSync?.lastResult ?: remember { kotlinx.coroutines.flow.MutableStateFlow(previewNote) }).collectAsState()
    val last by com.tickit.app.sync.PairStore.lastSync.collectAsState()
    val autoOn by com.tickit.app.sync.PairStore.autoSync.collectAsState()
    val bgOn by com.tickit.app.sync.PairStore.background.collectAsState()
    val now by vm.now.collectAsState()
    var askUnpair by remember { mutableStateOf(false) }
    val connected = state is com.tickit.app.sync.AutoState.Connected
    val good = MaterialTheme.colorScheme.secondary
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
        Column(Modifier.fillMaxWidth().padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center) {
                    if (connected && !com.tickit.app.ui.theme.LocalReduceMotion.current) PulseRing(good)
                    Box(Modifier.size(48.dp).clip(CircleShape).background(if (connected) good else MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PhoneAndroid, null, tint = if (connected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Paired with ${partner.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        when (val s = state) {
                            is com.tickit.app.sync.AutoState.Connected -> "Connected · changes go across by themselves"
                            com.tickit.app.sync.AutoState.Looking -> "Will update when it's nearby"
                            is com.tickit.app.sync.AutoState.Blocked -> s.why
                            com.tickit.app.sync.AutoState.Off -> if (autoOn) "Starting…" else "Automatic sync is off"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (connected) good else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (last > 0) {
                        Text(
                            "Last synced ${com.tickit.app.logic.Format.ago(last, now)}" + (note?.let { " · ${it.text}" } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (state is com.tickit.app.sync.AutoState.Blocked) {
                FilledTonalButton(onClick = onFixPermissions) { Text("Fix it") }
            } else if (autoOn) {
                Button(onClick = { vm.autoSync?.syncNow() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Sync, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Sync now")
                }
            }
            Spacer(Modifier.height(8.dp))
            SwitchLine("Keep in sync automatically", "Update each other whenever the phones are near", autoOn) {
                com.tickit.app.sync.PairStore.setAutoSync(it); vm.autoSync?.refresh(); com.tickit.app.sync.SyncService.startIfWanted(context)
            }
            SwitchLine("Even when Tickit is closed", "Shows a quiet notification while it's on", bgOn && autoOn, enabled = autoOn) {
                com.tickit.app.sync.PairStore.setBackground(it); vm.autoSync?.refresh(); com.tickit.app.sync.SyncService.startIfWanted(context)
            }
            Text(
                "Tip for Samsung: so syncing isn't stopped to save battery, set Settings › Apps › Tickit › Battery to Unrestricted.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            Row {
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            android.net.Uri.parse("package:${context.packageName}")))
                    }
                }) { Text("Allow in battery settings") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { askUnpair = true }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Unpair") }
            }
        }
    }
    if (askUnpair) {
        AlertDialog(
            onDismissRequest = { askUnpair = false },
            title = { Text("Unpair ${partner.name}?") },
            text = { Text("The phones stop updating each other. Your tasks stay on both phones.") },
            confirmButton = {
                TextButton(onClick = {
                    askUnpair = false
                    vm.autoSync?.unpair() ?: com.tickit.app.sync.PairStore.unpair()
                    com.tickit.app.sync.SyncService.startIfWanted(context)
                }) { Text("Unpair") }
            },
            dismissButton = { TextButton(onClick = { askUnpair = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun SwitchLine(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** A soft ring that keeps growing out from the phone icon while connected. */
@Composable
private fun PulseRing(color: androidx.compose.ui.graphics.Color) {
    val t by androidx.compose.animation.core.rememberInfiniteTransition(label = "pulse").animateFloat(
        0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1600)), label = "p",
    )
    Box(Modifier.size(48.dp).scale(1f + t * 0.6f).clip(CircleShape).background(color.copy(alpha = 0.35f * (1f - t))))
}
