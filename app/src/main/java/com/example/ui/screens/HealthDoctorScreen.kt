package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AccountEntity
import com.example.data.local.ControlLayoutEntity
import com.example.data.local.InstalledModEntity
import com.example.data.local.InstanceEntity
import com.example.data.local.LauncherPrefs
import com.example.data.local.PlayerSkinEntity
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import java.io.File

enum class HealthSeverity { OK, WARN, ISSUE }

data class HealthCheckItem(
    val title: String,
    val detail: String,
    val severity: HealthSeverity,
    val fixLabel: String? = null,
    val fixActionKey: String? = null,
)

/**
 * Smart Crash & Log Doctor — scans active instance health, mod integrity, RAM safety,
 * controls layout, skin files, and renderer settings, offering 1-tap safe auto-fixes.
 */
@Composable
fun HealthDoctorScreen(
    activeInstance: InstanceEntity?,
    activeMods: List<InstalledModEntity>,
    activeAccount: AccountEntity?,
    activeSkin: PlayerSkinEntity?,
    activeControlLayout: ControlLayoutEntity?,
    prefs: LauncherPrefs,
    deviceMaxRamMb: Int,
    onBack: () -> Unit,
    onFixAll: () -> Unit,
    onRunSingleFix: (String) -> Unit,
) {
    val checks = remember(activeInstance, activeMods, activeAccount, activeSkin, activeControlLayout, prefs, deviceMaxRamMb) {
        buildList {
            // 1. Instance check
            if (activeInstance != null) {
                add(HealthCheckItem("Instance Profile", "${activeInstance.name} (${activeInstance.loaderType} ${activeInstance.mcVersion}) ready", HealthSeverity.OK))
            } else {
                add(HealthCheckItem("Instance Profile", "No active instance selected", HealthSeverity.ISSUE, "Create", "FIX_CACHE"))
            }

            // 2. RAM allocation check
            val ram = activeInstance?.ramMb ?: 2048
            when {
                ram > deviceMaxRamMb -> add(
                    HealthCheckItem("JVM RAM Allocation", "$ram MB exceeds recommended safe limit ($deviceMaxRamMb MB)", HealthSeverity.ISSUE, "Clamp Safe", "FIX_RAM")
                )
                ram < 1024 -> add(
                    HealthCheckItem("JVM RAM Allocation", "$ram MB may stutter on 1.20+ versions", HealthSeverity.WARN, "Raise RAM", "FIX_RAM")
                )
                else -> add(
                    HealthCheckItem("JVM RAM Allocation", "$ram MB / $deviceMaxRamMb MB safe headroom", HealthSeverity.OK)
                )
            }

            // 3. Mod duplicate / empty file check
            val brokenMods = activeMods.filter { it.isEnabled && it.fileSizeBytes <= 0L }
            val disabledMods = activeMods.count { !it.isEnabled }
            if (brokenMods.isNotEmpty()) {
                add(HealthCheckItem("Mod File Integrity", "${brokenMods.size} zero-byte or corrupt entry detected", HealthSeverity.ISSUE, "Disable", "FIX_MODS"))
            } else {
                add(HealthCheckItem("Mod File Integrity", "${activeMods.count { it.isEnabled }} active, $disabledMods disabled — all healthy", HealthSeverity.OK))
            }

            // 4. Account check
            if (activeAccount != null) {
                add(HealthCheckItem("Player Account", "${activeAccount.username} (${activeAccount.accountType}) configured", HealthSeverity.OK))
            } else {
                add(HealthCheckItem("Player Account", "No account selected — default guest will be used", HealthSeverity.WARN))
            }

            // 5. Controls Layout check
            if (activeControlLayout != null) {
                add(HealthCheckItem("Landscape Controls", "Preset '${activeControlLayout.name}' loaded", HealthSeverity.OK))
            } else {
                add(HealthCheckItem("Landscape Controls", "Using fallback built-in layout", HealthSeverity.WARN))
            }

            // 6. Skin file check
            val skinExists = activeSkin?.filePath?.let { File(it).exists() } == true
            if (skinExists) {
                add(HealthCheckItem("Skin Texture", "'${activeSkin?.name}' PNG verified on disk", HealthSeverity.OK))
            } else {
                add(HealthCheckItem("Skin Texture", "Skin file missing — will fall back to default", HealthSeverity.WARN))
            }

            // 7. Resolution & Smoothness check
            if (prefs.resolutionScalePct >= 95 && deviceMaxRamMb <= 3072) {
                add(
                    HealthCheckItem("Low-End Smoothness", "High resolution scale (${prefs.resolutionScalePct}%) may drop FPS on low-end GPUs", HealthSeverity.WARN, "Optimize 80%", "FIX_SCALE")
                )
            } else {
                add(HealthCheckItem("Renderer & Scaling", "${prefs.renderer} • ${prefs.resolutionScalePct}% • ${if (prefs.fpsCap == 0) "∞" else prefs.fpsCap} FPS cap", HealthSeverity.OK))
            }
        }
    }

    val okCount = checks.count { it.severity == HealthSeverity.OK }
    val score = ((okCount.toFloat() / checks.size.coerceAtLeast(1)) * 100).toInt()
    val hasFixes = checks.any { it.fixActionKey != null }
    val scoreColor = when {
        score >= 90 -> StatusEmerald
        score >= 65 -> StatusAmber
        else -> StatusRose
    }

    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(modifier = Modifier.fillMaxSize().widthIn(max = 680.dp)) {
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
                Icon(Icons.Rounded.Healing, contentDescription = null, tint = scoreColor)
                Spacer(Modifier.width(8.dp))
                Text("Crash & Health Doctor", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            }

            // Health Score Summary Card
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.45f)),
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Launch Readiness", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "$score% Ready",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = scoreColor,
                            )
                        }
                        if (hasFixes) {
                            Button(
                                onClick = onFixAll,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            ) {
                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Fix All")
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { score / 100f },
                        color = scoreColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(checks) { item ->
                    val tint = when (item.severity) {
                        HealthSeverity.OK -> StatusEmerald
                        HealthSeverity.WARN -> StatusAmber
                        HealthSeverity.ISSUE -> StatusRose
                    }
                    val icon = when (item.severity) {
                        HealthSeverity.OK -> Icons.Rounded.CheckCircle
                        HealthSeverity.WARN -> Icons.Rounded.WarningAmber
                        HealthSeverity.ISSUE -> Icons.Rounded.ErrorOutline
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(item.detail, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (item.fixLabel != null && item.fixActionKey != null) {
                                Surface(
                                    onClick = { onRunSingleFix(item.fixActionKey) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = tint.copy(alpha = 0.18f),
                                ) {
                                    Text(
                                        text = item.fixLabel,
                                        color = tint,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
