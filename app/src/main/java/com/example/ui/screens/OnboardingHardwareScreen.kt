package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.CompatibilityTier
import com.example.domain.DeviceHardwareInfo
import com.example.domain.HardwareTier
import com.example.domain.ModelCatalog
import com.example.ui.components.CompatibilityBadge
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.Rose400
import com.example.ui.theme.TextSecondary

@Composable
fun OnboardingHardwareScreen(
    hardware: DeviceHardwareInfo,
    onRefreshHardware: () -> Unit,
    onExploreModelHub: () -> Unit,
    onOpenChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tierRows = listOf(
        ModelTierCheck(
            label = "Ultra-Light (360M – 500M Q4)",
            requirement = "~1.2 GB RAM • ~270 MB disk",
            tier = ModelCatalog.evaluateTierCompatibility(1.2f, 2.0f, hardware)
        ),
        ModelTierCheck(
            label = "Compact Edge (1.5B – 2B Q4)",
            requirement = "~2.5 GB RAM • ~1.1–1.6 GB disk",
            tier = ModelCatalog.evaluateTierCompatibility(2.5f, 4.0f, hardware)
        ),
        ModelTierCheck(
            label = "Balanced Pro (3B – 3.8B Q4)",
            requirement = "~4.2 GB RAM • ~2.0–2.4 GB disk",
            tier = ModelCatalog.evaluateTierCompatibility(4.2f, 6.0f, hardware)
        ),
        ModelTierCheck(
            label = "Flagship 7B (Mistral / Llama 7B Q4)",
            requirement = "~7.5 GB RAM • ~4.4 GB disk",
            tier = ModelCatalog.evaluateTierCompatibility(7.5f, 11.5f, hardware)
        )
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HeroHardwareBanner(hardware = hardware)
            }

            item {
                HardwareSpecsCard(
                    hardware = hardware,
                    onRefreshHardware = onRefreshHardware
                )
            }

            item {
                CompatibilityMatrixCard(tierRows = tierRows, hardware = hardware)
            }

            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onExploreModelHub,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("explore_model_hub_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Emerald500,
                            contentColor = Color(0xFF042218)
                        )
                    ) {
                        Text(
                            text = "Browse Model Hub & Download",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open Model Hub",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenChat,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("onboarding_open_chat_button"),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onBackground
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChatBubbleOutline,
                            contentDescription = "Open Chat",
                            modifier = Modifier.size(18.dp),
                            tint = Emerald400
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Jump to Offline Chat",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun HeroHardwareBanner(hardware: DeviceHardwareInfo) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_neural_core_1796275108732),
                contentDescription = "LocalMind on-device neural core illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                ObsidianBg.copy(alpha = 0.25f),
                                ObsidianCard.copy(alpha = 0.82f),
                                ObsidianCard
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Emerald500.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Emerald500.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = "Offline private execution",
                            tint = Emerald400,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "100% OFFLINE • ZERO TELEMETRY",
                            style = MaterialTheme.typography.labelSmall,
                            color = Emerald400
                        )
                    }
                }

                Spacer(modifier = Modifier.height(52.dp))

                Text(
                    text = "LocalMind",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Run open-weights GGUF language models privately on ${hardware.deviceName} with unlimited offline usage.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun HardwareSpecsCard(
    hardware: DeviceHardwareInfo,
    onRefreshHardware: () -> Unit
) {
    val ramUsedFraction = if (hardware.totalRamBytes > 0) {
        ((hardware.totalRamBytes - hardware.availableRamBytes).toFloat() / hardware.totalRamBytes.toFloat())
            .coerceIn(0.05f, 1f)
    } else 0.5f

    val storageUsedFraction = if (hardware.totalStorageBytes > 0) {
        ((hardware.totalStorageBytes - hardware.freeStorageBytes).toFloat() / hardware.totalStorageBytes.toFloat())
            .coerceIn(0.05f, 1f)
    } else 0.5f

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Device Hardware Scan",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${hardware.primaryAbi} • ${hardware.cpuCores} CPU cores (${hardware.socOrHardware})",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                OutlinedButton(
                    onClick = onRefreshHardware,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("refresh_hardware_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ObsidianBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Re-scan device hardware",
                        tint = Emerald400,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Scan",
                        style = MaterialTheme.typography.labelMedium,
                        color = Emerald400
                    )
                }
            }

            HardwareMetricMeter(
                icon = Icons.Rounded.Memory,
                title = "Available RAM",
                primaryValue = "${"%.2f".format(hardware.availableRamGb)} GB free",
                secondaryValue = "of ${"%.2f".format(hardware.totalRamGb)} GB total",
                usedFraction = ramUsedFraction,
                accentColor = if (hardware.isLowMemory) Rose400 else Emerald500
            )

            HardwareMetricMeter(
                icon = Icons.Rounded.Storage,
                title = "Free Storage Space",
                primaryValue = "${"%.1f".format(hardware.freeStorageGb)} GB free",
                secondaryValue = "of ${"%.1f".format(hardware.totalStorageGb)} GB internal",
                usedFraction = storageUsedFraction,
                accentColor = if (hardware.freeStorageGb < 2.5f) Amber400 else Emerald400
            )

            val tierSummary = when (hardware.hardwareTier) {
                HardwareTier.HIGH -> "High-Memory Tier — Suitable for 1.5B to 7B quantized models."
                HardwareTier.MID -> "Mid-Tier Device — Smooth performance on 360M to 3B Q4_K_M models."
                HardwareTier.LOW -> "Compact RAM Tier — Best with 360M–1.5B low-RAM models."
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianElevated,
                border = BorderStroke(1.dp, ObsidianBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeveloperBoard,
                        contentDescription = "Hardware tier",
                        tint = Emerald400,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tierSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun HardwareMetricMeter(
    icon: ImageVector,
    title: String,
    primaryValue: String,
    secondaryValue: String,
    usedFraction: Float,
    accentColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = primaryValue,
                    style = MaterialTheme.typography.labelMedium,
                    color = accentColor
                )
                Text(
                    text = secondaryValue,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        LinearProgressIndicator(
            progress = { usedFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = accentColor,
            trackColor = ObsidianElevated,
            strokeCap = StrokeCap.Round
        )
    }
}

private data class ModelTierCheck(
    val label: String,
    val requirement: String,
    val tier: CompatibilityTier
)

@Composable
private fun CompatibilityMatrixCard(
    tierRows: List<ModelTierCheck>,
    hardware: DeviceHardwareInfo
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Model Size Compatibility",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Calculated from ${"%.1f".format(hardware.totalRamGb)} GB physical RAM and current memory headroom.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            tierRows.forEach { row ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianElevated,
                    border = BorderStroke(1.dp, ObsidianBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = row.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = row.requirement,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        CompatibilityBadge(tier = row.tier)
                    }
                }
            }
        }
    }
}
