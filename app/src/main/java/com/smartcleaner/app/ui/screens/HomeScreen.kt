package com.smartcleaner.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartcleaner.app.Routes
import com.smartcleaner.app.UiState
import com.smartcleaner.app.data.PermissionUtil
import com.smartcleaner.app.data.StorageStats
import com.smartcleaner.app.data.formatCount
import com.smartcleaner.app.data.formatSize
import com.smartcleaner.app.ui.components.FeatureCard
import com.smartcleaner.app.ui.components.IconBadge
import com.smartcleaner.app.ui.components.Pill
import com.smartcleaner.app.ui.components.ScanProgressBlock
import com.smartcleaner.app.ui.components.UsageRing
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: UiState,
    onScan: () -> Unit,
    onCancel: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && state.settings.autoCleanEnabled &&
            !PermissionUtil.hasNotificationPermission(context)
        ) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val result = state.result
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Smart Cleaner", fontWeight = FontWeight.Bold)
                        Text(
                            "Keep your phone light and fast",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { onNavigate(Routes.SETTINGS) }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            StorageCard(state.storage)
            ScanCard(state, onScan, onCancel, onNavigate)

            Text("Tools", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FeatureCard(
                    Icons.Outlined.CleaningServices, "Junk files",
                    value = result?.let { formatSize(it.junkSize) } ?: "—",
                    subtitle = result?.let { "${formatCount(it.junk.size)} items" } ?: "Tap to scan",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                ) { onNavigate(Routes.JUNK) }
                FeatureCard(
                    Icons.Outlined.FileCopy, "Duplicates",
                    value = result?.let { formatSize(it.duplicateWaste) } ?: "—",
                    subtitle = result?.let { "${formatCount(it.duplicates.size)} groups" } ?: "Tap to scan",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f),
                ) { onNavigate(Routes.DUPLICATES) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FeatureCard(
                    Icons.Outlined.SdStorage, "Large files",
                    value = result?.let { formatSize(it.largeSize) } ?: "—",
                    subtitle = result?.let { "${formatCount(it.largeFiles.size)} files" } ?: "Tap to scan",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f),
                ) { onNavigate(Routes.LARGE) }
                FeatureCard(
                    Icons.Outlined.RocketLaunch, "Phone boost",
                    value = "${(state.ram.usedFraction * 100).toInt()}% RAM",
                    subtitle = "${formatSize(state.ram.free)} free",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f),
                ) { onNavigate(Routes.BOOST) }
            }

            FreedCard(state.totalFreed)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StorageCard(storage: StorageStats) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            UsageRing(storage.usedFraction, diameter = 120.dp, stroke = 12.dp) {
                Text(
                    "${(storage.usedFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text("used", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(20.dp))
            Column {
                Text("Internal storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${formatSize(storage.used)} of ${formatSize(storage.total)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                val freeFraction = 1f - storage.usedFraction
                when {
                    freeFraction < 0.10f -> Pill("Almost full — clean now", MaterialTheme.colorScheme.error)
                    freeFraction < 0.20f -> Pill("${formatSize(storage.free)} free", MaterialTheme.colorScheme.tertiary)
                    else -> Pill("${formatSize(storage.free)} free")
                }
            }
        }
    }
}

@Composable
private fun ScanCard(state: UiState, onScan: () -> Unit, onCancel: () -> Unit, onNavigate: (String) -> Unit) {
    val result = state.result
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            when {
                state.isScanning -> {
                    ScanProgressBlock(state)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(12.dp)) { Text("Cancel") }
                }

                result != null -> {
                    val cleanable = result.junkSize + result.duplicateWaste
                    Text("Can be freed", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    Text(
                        formatSize(cleanable),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "Junk ${formatSize(result.junkSize)} • Duplicates ${formatSize(result.duplicateWaste)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { onNavigate(Routes.JUNK) }, shape = RoundedCornerShape(12.dp)) { Text("Review & clean") }
                        OutlinedButton(onClick = onScan, shape = RoundedCornerShape(12.dp)) { Text("Rescan") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Checked ${formatCount(result.filesScanned)} files in " +
                            String.format(Locale.US, "%.1fs", result.durationMs / 1000f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                    )
                }

                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Outlined.AutoAwesome, MaterialTheme.colorScheme.primary, size = 48.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("Smart Scan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Finds junk, duplicates and large files in one go",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onScan,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Start Smart Scan", fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@Composable
private fun FreedCard(totalFreed: Long) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Total space freed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatSize(totalFreed), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}
