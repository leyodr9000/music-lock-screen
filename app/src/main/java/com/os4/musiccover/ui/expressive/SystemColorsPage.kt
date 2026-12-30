@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.os4.musiccover.ui.expressive

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.os4.musiccover.R
import com.os4.musiccover.SystemColors as Scope

@Composable
internal fun SystemColorsPage(mask: Int, update: (Int) -> Unit, back: () -> Unit,
                              failed: Boolean, retry: () -> Unit, external: Boolean) {
    val colors = MaterialTheme.colorScheme
    Scaffold(containerColor = colors.surface, topBar = {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.music_back))
            }
            Text(str(R.string.colors_title), Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (failed) TextButton(onClick = retry) { Text(str(R.string.music_retry)) }
        }
    }) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 32.dp)) {
                ScopeSummary(mask, update)
                Section(R.string.colors_pill)
                SettingsCluster {
                    ColorOption(mask, Scope.PILL, R.string.colors_mini, Icons.Rounded.PlayCircle, update, R.string.colors_pill_hint)
                    ColorOption(mask, Scope.NOTIFICATION, R.string.colors_notification, Icons.Rounded.Notifications, update, R.string.colors_notification_hint)
                }
                Section(R.string.colors_group_music)
                SettingsCluster {
                    ColorOption(mask, Scope.PLAYER, R.string.colors_player, Icons.Rounded.ArtTrack, update, R.string.colors_player_hint)
                    ColorOption(mask, Scope.SWITCH, R.string.colors_toggle, Icons.Rounded.UnfoldMore, update)
                    ColorOption(mask, Scope.SHELF, R.string.colors_shelf, Icons.Rounded.Notifications, update)
                }
                Section(R.string.colors_group_entry)
                SettingsCluster {
                    ColorOption(mask, Scope.CLOCK, R.string.colors_clock, Icons.Rounded.Schedule, update)
                    ColorOption(mask, Scope.LOCK, R.string.colors_locked, Icons.Rounded.Lock, update)
                    ColorOption(mask, Scope.UNLOCK, R.string.colors_unlocked, Icons.Rounded.LockOpen, update)
                    ColorOption(mask, Scope.FINGERPRINT, R.string.colors_finger, Icons.Rounded.Fingerprint, update)
                }
                if (external) Text(str(R.string.colors_external), Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Section(R.string.colors_group_keys)
                SettingsCluster {
                    ColorOption(mask, Scope.LEFT, R.string.colors_left, Icons.Rounded.SouthWest, update)
                    ColorOption(mask, Scope.RIGHT, R.string.colors_right, Icons.Rounded.SouthEast, update)
                }
            }
        }
    }
}

@Composable
private fun ColorOption(mask: Int, part: Int, label: Int, icon: ImageVector, update: (Int) -> Unit, detail: Int? = null) {
    Setting(label, icon, mask and part != 0, detail) { keep ->
        update(if (keep) mask or part else mask and part.inv())
    }
}

@Composable
private fun ScopeSummary(mask: Int, update: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val count = mask.countOneBits()
    val full = mask == Scope.ALL
    val background by animateColorAsState(if (count == 0) c.surfaceContainer else c.secondaryContainer,
        motion.fastEffectsSpec(), label = "selection background")
    val ink by animateColorAsState(if (count == 0) c.onSurface else c.onSecondaryContainer,
        motion.fastEffectsSpec(), label = "selection content")
    Surface(Modifier.fillMaxWidth(), color = background, contentColor = ink, shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Palette, null, Modifier.size(24.dp))
                Text(str(R.string.colors_count, count), Modifier.weight(1f).padding(horizontal = 10.dp),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (count > 0 && !full) {
                    IconButton(onClick = { update(0) }) {
                        Icon(Icons.Rounded.ClearAll, str(R.string.colors_clear))
                    }
                }
                FilledTonalButton(onClick = { update(if (full) 0 else Scope.ALL) },
                    contentPadding = PaddingValues(horizontal = 14.dp)) {
                    Text(str(if (full) R.string.colors_clear else R.string.colors_all))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(Scope.ALL.countOneBits()) { index ->
                    val fill by animateFloatAsState(if (index < count) 1f else 0f,
                        motion.fastEffectsSpec(), label = "selection segment")
                    Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                        .background(ink.copy(alpha = .14f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(fill.coerceIn(0f, 1f)).background(c.primary))
                    }
                }
            }
            Text(str(R.string.colors_hint), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
