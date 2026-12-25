package com.os4.musiccover.ui.expressive

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.os4.musiccover.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val PROVIDER_REPOSITORY = "https://github.com/tomakino/LyricProvider"
private const val NERI_PACKAGE = "moe.ouom.neriplayer"

private data class Provider(
    val pkg: String, val label: String, val version: String, val author: String,
    val description: String, val tags: List<String>, val icon: Bitmap?,
)

// Read only advertised metadata. Providers can be standalone modules or built into players.
private fun discover(context: Context): List<Provider> {
    val pm = context.packageManager
    val flags = PackageManager.ApplicationInfoFlags.of(PackageManager.GET_META_DATA.toLong())
    return pm.getInstalledApplications(flags).mapNotNull { app ->
        val meta = app.metaData ?: return@mapNotNull null
        if (!meta.getBoolean("lyricon_module")) return@mapNotNull null
        val pkg = app.packageName
        runCatching {
            val resources = pm.getResourcesForApplication(app)
            fun text(key: String): String = meta.getString(key)?.trim().orEmpty()
            val tags = runCatching {
                resources.getStringArray(meta.getInt("lyricon_module_tags")).toList()
            }.getOrDefault(emptyList()).filter { it.isNotBlank() }.distinct().take(8)
            val version = pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0)).versionName.orEmpty()
            val icon = runCatching { app.loadIcon(pm).toBitmap(160, 160) }.getOrNull()
            Provider(pkg, app.loadLabel(pm).toString(), version, text("lyricon_module_author"),
                text("lyricon_module_description"), tags, icon)
        }.getOrNull()
    }.sortedWith(compareByDescending<Provider> { it.pkg.startsWith("io.github.proify.lyricon.") }
        .thenBy { it.label })
}

@Composable
internal fun LyricProviders(back: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val colors = MaterialTheme.colorScheme
    val open = openLink()
    var revision by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<Provider>?>(null) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) revision++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(revision) {
        val result = withContext(Dispatchers.IO) { runCatching { discover(context) } }
        failed = result.isFailure
        entries = result.getOrNull().orEmpty()
    }
    Scaffold(containerColor = colors.surface, topBar = {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.music_back))
            }
            Text(str(R.string.music_provider_title), Modifier.weight(1f).padding(horizontal = 8.dp),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            FilledTonalButton(onClick = { open(PROVIDER_REPOSITORY) },
                contentPadding = PaddingValues(horizontal = 14.dp)) {
                Text("GitHub")
                Spacer(Modifier.width(5.dp))
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
            }
        }
    }) { insets ->
        val list = entries
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            if (list == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
                return@Box
            }
            LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(str(R.string.provider_installed, list.size), Modifier.weight(1f),
                            color = colors.primary, style = MaterialTheme.typography.titleSmall)
                        IconButton(onClick = { revision++ }) {
                            Icon(Icons.Rounded.Refresh, str(R.string.provider_refresh))
                        }
                    }
                }
                if (list.isEmpty()) item {
                    Surface(shape = RoundedCornerShape(26.dp), color = colors.surfaceContainer) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Extension, null, Modifier.size(36.dp), tint = colors.primary)
                            Text(str(if (failed) R.string.provider_error else R.string.provider_empty),
                                style = MaterialTheme.typography.titleMedium)
                            Text(str(R.string.provider_get), color = colors.onSurfaceVariant)
                        }
                    }
                }
                items(list, key = { it.pkg }) { provider -> ProviderCard(provider) }
                if (list.isNotEmpty()) item {
                    Text(str(R.string.provider_hint), Modifier.padding(8.dp),
                        style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ProviderCard(provider: Provider) {
    val c = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(26.dp), color = c.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (provider.icon != null) Image(provider.icon.asImageBitmap(), null, Modifier.size(48.dp))
                else Icon(Icons.Rounded.Extension, null, Modifier.size(44.dp), tint = c.primary)
                Column {
                    Text(provider.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(listOf(provider.version, provider.author).filter(String::isNotBlank).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
            }
            if (provider.description.isNotBlank()) {
                HorizontalDivider(color = c.outlineVariant.copy(alpha = .55f))
                Text(provider.description, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            if (provider.tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                provider.tags.forEach { tag ->
                    val timing = tag == "\$syllable"
                    val translated = tag == "\$translation"
                    Surface(shape = RoundedCornerShape(16.dp),
                        color = if (timing) c.primaryContainer else c.secondaryContainer,
                        contentColor = if (timing) c.onPrimaryContainer else c.onSecondaryContainer) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (timing || translated) Icon(if (timing) Icons.Rounded.GraphicEq else Icons.Rounded.Translate,
                                null, Modifier.size(16.dp))
                            Text(when {
                                timing -> str(R.string.provider_syllable)
                                translated -> str(R.string.provider_translation)
                                else -> tag.take(36)
                            }, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            if (provider.pkg == NERI_PACKAGE) NeriLyricsTip()
        }
    }
}

@Composable
private fun NeriLyricsTip() {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(18.dp), color = c.surface) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Lightbulb, null, Modifier.size(20.dp), tint = c.primary)
                Text(str(R.string.provider_neri_title), color = c.primary,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Text(str(R.string.provider_neri_steps), style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant)
            Button(onClick = { openNeriPlayer(context) }, contentPadding = PaddingValues(horizontal = 18.dp)) {
                Text(str(R.string.provider_neri_open))
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(16.dp))
            }
        }
    }
}

private fun openNeriPlayer(context: Context) {
    try {
        val intent = context.packageManager.getLaunchIntentForPackage(NERI_PACKAGE)
        if (intent != null) {
            context.startActivity(intent)
            return
        }
    } catch (_: Exception) {
        // The player may have been disabled or removed since the last scan.
    }
    Toast.makeText(context, R.string.provider_neri_unavailable, Toast.LENGTH_SHORT).show()
}
