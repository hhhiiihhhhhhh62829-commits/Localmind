package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.CompatibilityTier
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.TextMuted

@Composable
fun CompatibilityBadge(
    tier: CompatibilityTier,
    modifier: Modifier = Modifier
) {
    val (label, containerColor, contentColor, icon) = when (tier) {
        CompatibilityTier.RECOMMENDED -> Quadruple(
            "Recommended",
            EmeraldContainer.copy(alpha = 0.8f),
            Emerald400,
            Icons.Rounded.CheckCircle
        )
        CompatibilityTier.MAY_BE_SLOW -> Quadruple(
            "May Be Slow",
            AmberContainer.copy(alpha = 0.85f),
            Amber400,
            Icons.Rounded.Speed
        )
        CompatibilityTier.INSUFFICIENT_RAM -> Quadruple(
            "Insufficient RAM",
            RoseContainer.copy(alpha = 0.85f),
            Rose400,
            Icons.Rounded.ErrorOutline
        )
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor
            )
        }
    }
}

@Composable
fun OfflineStatusBadge(
    isOfflineReady: Boolean,
    isPreviewMode: Boolean,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false
) {
    val bgColor by animateColorAsState(
        targetValue = when {
            isLoading -> EmeraldContainer.copy(alpha = 0.5f)
            isOfflineReady -> EmeraldContainer.copy(alpha = 0.75f)
            isPreviewMode -> AmberContainer.copy(alpha = 0.75f)
            else -> ObsidianElevated
        },
        label = "status_bg"
    )
    val dotColor = when {
        isLoading -> Emerald400
        isOfflineReady -> Emerald500
        isPreviewMode -> Amber400
        else -> TextMuted
    }
    val textColor = when {
        isLoading -> Emerald400
        isOfflineReady -> Emerald400
        isPreviewMode -> Amber400
        else -> TextMuted
    }
    val label = when {
        isLoading -> "Loading GGUF…"
        isOfflineReady -> "Offline Ready"
        isPreviewMode -> "Preview Engine"
        else -> "No Model"
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = textColor
            )
        }
    }
}

@Composable
fun TagPill(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (accent) EmeraldContainer.copy(alpha = 0.45f) else ObsidianElevated,
        border = BorderStroke(
            1.dp,
            if (accent) Emerald500.copy(alpha = 0.35f) else ObsidianBorder
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (accent) Emerald400 else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

fun formatMbOrGb(mb: Float): String {
    return if (mb >= 1024f) {
        String.format("%.2f GB", mb / 1024f)
    } else {
        String.format("%.0f MB", mb)
    }
}

fun formatMbDecimal(mb: Float): String {
    return if (mb >= 1024f) {
        String.format("%.2f GB", mb / 1024f)
    } else {
        String.format("%.1f MB", mb)
    }
}
