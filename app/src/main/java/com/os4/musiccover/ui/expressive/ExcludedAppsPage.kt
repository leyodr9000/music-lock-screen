package com.os4.musiccover.ui.expressive

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.os4.musiccover.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

private data class PlayerApp(val pkg: String, val label: String, val info: ApplicationInfo?)

// Use the existing launcher query. Multiple launcher shortcuts share one media owner.
private fun launcherApps(context: Context): List<PlayerApp> {
    val pm = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val collator = Collator.getInstance()
    return pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        .mapNotNull { it.activityInfo?.applicationInfo }
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .map { info ->
            val label = runCatching { info.loadLabel(pm).toString().trim() }.getOrNull()
            PlayerApp(info.packageName, label.orEmpty().ifBlank { info.packageName }, info)
        }.sortedWith(compareBy(collator) { it.label })
}

@Composable
internal fun ExcludedAppsPage(selected: Set<String>, choose: (String, Boolean) -> Unit,
                              back: () -> Unit, syncFailed: Boolean, retry: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val scroll = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    var onlySelected by rememberSaveable { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var apps by remember { mutableStateOf<List<PlayerApp>?>(null) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) revision++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(revision) {
        val result = withContext(Dispatchers.IO) { runCatching { launcherApps(context) } }
        failed = result.isFailure
        apps = result.getOrNull().orEmpty()
    }
    val missing = str(R.string.excluded_missing)
    val entries = remember(apps, selected, query, onlySelected, missing) {
        val installed = apps.orEmpty()
        val absent = selected - installed.map { it.pkg }.toSet()
        val term = query.trim()
        (installed + absent.sorted().map { PlayerApp(it, missing, null) }).filter {
            (!onlySelected || it.pkg in selected) &&
                (it.label.contains(term, ignoreCase = true) || it.pkg.contains(term, ignoreCase = true))
        }
    }
    LaunchedEffect(query, onlySelected) { scroll.scrollToItem(0) }
    Scaffold(containerColor = colors.surface, topBar = {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(
            WindowInsetsSides.Horizontal + WindowInsetsSides.Top)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.music_back))
            }
            Text(str(R.string.excluded_apps), Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }) { insets ->
        Box(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding(),
            contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                TextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    shape = RoundedCornerShape(32.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        focusedContainerColor = colors.surfaceContainerHigh,
                        unfocusedContainerColor = colors.surfaceContainerHigh),
                    placeholder = { Text(str(R.string.excluded_search), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = if (query.isEmpty()) null else {
                        { IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, str(R.string.excluded_clear)) } }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }))
                Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false, true).forEach { filtered ->
                        val active = onlySelected == filtered
                        FilterChip(selected = active, onClick = { onlySelected = filtered; focus.clearFocus() },
                            shape = RoundedCornerShape(20.dp),
                            leadingIcon = if (active) { { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) } } else null,
                            label = { Text(if (filtered) str(R.string.excluded_selected, selected.size)
                                else str(R.string.excluded_all)) })
                    }
                }
                LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    item {
                        Text(str(R.string.excluded_hint), Modifier.padding(start = 6.dp, end = 6.dp, bottom = 10.dp),
                            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (syncFailed || failed) item {
                        Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(str(if (failed) R.string.excluded_error else R.string.music_failed),
                                Modifier.weight(1f), color = colors.error)
                            TextButton(onClick = { if (failed) revision++ else retry() }) { Text(str(R.string.music_retry)) }
                        }
                    }
                    if (apps == null) item {
                        Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (entries.isEmpty() && !failed) item {
                        Text(str(if (onlySelected && selected.isEmpty()) R.string.excluded_empty
                            else R.string.excluded_no_match), Modifier.padding(12.dp), color = colors.onSurfaceVariant)
                    } else items(entries, key = { it.pkg }) { app ->
                        PlayerAppRow(app, app.pkg in selected) {
                            focus.clearFocus()
                            choose(app.pkg, it)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerAppRow(app: PlayerApp, checked: Boolean, choose: (Boolean) -> Unit) {
    val pm = LocalContext.current.packageManager
    val colors = MaterialTheme.colorScheme
    val icon by produceState<ImageBitmap?>(null, app.info) {
        value = withContext(Dispatchers.IO) {
            runCatching { app.info?.loadIcon(pm)?.toBitmap(120, 120)?.asImageBitmap() }.getOrNull()
        }
    }
    val bg by animateColorAsState(if (checked) colors.secondaryContainer else colors.surfaceContainer,
        label = "app selection")
    Surface(color = bg, shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).toggleable(checked, role = Role.Checkbox,
            onValueChange = choose).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            val bitmap = icon
            if (bitmap != null) Image(bitmap, null, Modifier.size(40.dp))
            else Icon(Icons.Rounded.Apps, null, Modifier.size(40.dp), tint = colors.primary)
            Column(Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(app.pkg, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Checkbox(checked, onCheckedChange = null)
        }
    }
}
