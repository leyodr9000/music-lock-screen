@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.os4.musiccover.ui.expressive

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.os4.musiccover.BuildConfig
import com.os4.musiccover.R
import com.os4.musiccover.ui.screen.about.Credit
import com.os4.musiccover.ui.screen.about.upstreamCredits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Page(val label: String = "", val file: String = "") {
    ABOUT, CREDITS, AGPL("GNU AGPL v3", "LICENSE"), NOTICE(file = "NOTICE"),
    GPL("GNU GPL v3", "GPL-3.0.txt"), APACHE("Apache License 2.0", "Apache-2.0.txt");

    @Composable fun title() = when (this) {
        ABOUT -> str(R.string.music_about, str(R.string.app_name))
        CREDITS -> str(R.string.music_thanks)
        NOTICE -> str(R.string.music_notice)
        else -> label
    }
}

@Composable
internal fun ProjectAbout(close: () -> Unit) {
    var page by rememberSaveable { mutableStateOf(Page.ABOUT) }
    val holder = rememberSaveableStateHolder()
    fun back() { if (page == Page.ABOUT) close() else page = Page.ABOUT }
    BackHandler { back() }
    val c = MaterialTheme.colorScheme
    Scaffold(containerColor = c.surface, topBar = {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::back) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.music_back))
            }
            Text(page.title(), Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold)
        }
    }) { insets ->
        val motion = MaterialTheme.motionScheme
        AnimatedContent(page, Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter,
            transitionSpec = { motion.pageMotion(targetState != Page.ABOUT) },
            label = "project navigation") { dest ->
            holder.SaveableStateProvider(dest.name) {
                Box(Modifier.widthIn(max = 640.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                    when (dest) {
                        Page.ABOUT -> Overview { page = it }
                        Page.CREDITS -> Acknowledgements()
                        else -> Document(dest)
                    }
                }
            }
        }
    }
}

@Composable
private fun Overview(open: (Page) -> Unit) {
    val c = MaterialTheme.colorScheme
    val upstream = str(R.string.about_source_code_summary)
    val source = BuildConfig.PIXEL_SOURCE_URL
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 25.dp)) {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(30.dp), color = c.primaryContainer) {
            Column(Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(R.drawable.ic_about_logo), null,
                        Modifier.size(60.dp).clip(RoundedCornerShape(18.dp)))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(str(R.string.app_name), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                        Text(str(R.string.music_edition) + "  ·  " + BuildConfig.VERSION_NAME,
                            Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(str(R.string.music_changes), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                Text(str(R.string.music_date), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
        Section(R.string.about_source_code)
        Group {
            Repo(str(R.string.music_repo), upstream)
            Rule()
            if (source.isNotBlank()) Repo(str(R.string.music_fork), source)
            else Line(str(R.string.music_fork), str(R.string.music_unpublished), Icons.Rounded.Code)
            Rule()
            Line(str(R.string.music_thanks), "zyl6932 · HyperMusicCover", Icons.Rounded.Groups) { open(Page.CREDITS) }
        }
        Section(R.string.music_license)
        Text("Copyright © 2026 zyl6932", Modifier.padding(horizontal = 12.dp),
            style = MaterialTheme.typography.titleSmall)
        Text(str(R.string.music_terms), Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 14.dp),
            style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        Group {
            listOf(Page.AGPL, Page.NOTICE, Page.GPL, Page.APACHE).forEachIndexed { i, item ->
                if (i > 0) Rule()
                Line(item.title(), null, if (item == Page.NOTICE) Icons.Rounded.Copyright else Icons.Rounded.Description) {
                    open(item)
                }
            }
        }
    }
}

@Composable internal fun openLink(): (String) -> Unit {
    val context = LocalContext.current
    val handler = LocalUriHandler.current
    return { url ->
        try { handler.openUri(url) }
        catch (_: Exception) { Toast.makeText(context, R.string.music_link_fail, Toast.LENGTH_SHORT).show() }
    }
}

@Composable private fun Repo(title: String, url: String) {
    val context = LocalContext.current
    val open = openLink()
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open(url) }
        .padding(start = 18.dp, end = 6.dp, top = 13.dp, bottom = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.OpenInNew, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = 18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(url.removePrefix("https://"), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = {
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(title, url))
        }) { Icon(Icons.Rounded.ContentCopy, str(R.string.music_copy_url), Modifier.size(21.dp)) }
    }
}

@Composable private fun Line(title: String, summary: String?, icon: ImageVector, action: (() -> Unit)? = null) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 57.dp)
        .then(if (action != null) Modifier.clickable(role = Role.Button, onClick = action) else Modifier)
        .padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), tint = c.primary)
        Column(Modifier.weight(1f).padding(start = 18.dp, end = 6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (summary != null) Text(summary, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        }
        if (action != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.onSurfaceVariant)
    }
}

@Composable private fun Acknowledgements() {
    val entries = upstreamCredits()
    val open = openLink()
    val author = Credit("zyl6932", str(R.string.music_author), "https://github.com/zyl6932")
    val people = listOf(author) + entries.flatMap { it.second }.filter { it.name.startsWith("@") }
    val groups = listOf(
        R.string.music_people to people,
        R.string.music_support to listOf(
            Credit("Material 3 Expressive", str(R.string.music_material), "https://m3.material.io/"),
            Credit("Lyricon", str(R.string.music_bridges), "https://github.com/tomakino/lyricon"),
            Credit("LyricProvider", str(R.string.music_bridge_provider), PROVIDER_REPOSITORY),
            Credit("SuperLyric", str(R.string.music_bridges), "https://github.com/HChenX/SuperLyric")
        )
    ) + entries.map { (section, list) -> section to list.filterNot { it.name.startsWith("@") } } + listOf(
        R.string.music_extra to listOf(
            Credit("KernelSU", "GPL-3.0", "https://github.com/tiann/KernelSU"),
            Credit("Mishka", "GPL-3.0", "https://github.com/YuKongA/Mishka"),
            Credit("AutoPickupIsland", "@Maga-King", "https://github.com/Maga-King/AutoPickupIsland")
        ),
        R.string.music_library to listOf(
            Credit("Kotlin", "Apache-2.0", "https://kotlinlang.org/"),
            Credit("Kotlin Coroutines", "Apache-2.0", "https://github.com/Kotlin/kotlinx.coroutines"),
            Credit("Jetpack Compose", "Apache-2.0", "https://developer.android.com/jetpack/compose"),
            Credit("AndroidX", "Apache-2.0", "https://developer.android.com/jetpack/androidx"),
            Credit("Material Icons", "Apache-2.0", "https://github.com/google/material-design-icons")
        )
    )
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text(str(R.string.music_thanks_note), Modifier.padding(horizontal = 12.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        groups.filter { it.second.isNotEmpty() }.forEach { (label, list) ->
            item(key = label) {
                Section(label)
                Group {
                    list.forEachIndexed { index, entry ->
                        if (index > 0) Rule()
                        Line(entry.name, entry.summary, if (label == R.string.music_people) Icons.Rounded.Person
                            else Icons.Rounded.Code) { open(entry.url) }
                    }
                }
            }
        }
    }
}

@Composable private fun Document(page: Page) {
    val assets = LocalContext.current.assets
    val blocks by produceState<List<String>>(emptyList(), page) {
        value = withContext(Dispatchers.IO) {
            assets.open("licenses/" + page.file).bufferedReader().use { it.readText() }
                .replace("\r\n", "\n").split("\n\n").filter { it.isNotBlank() }
                // Reflow the pre-wrapped paragraphs for phones. Keep the packaged files verbatim.
                .map { paragraph ->
                    val rows = paragraph.lines().map { it.trim() }
                        .filterNot { it.length > 14 && it.all { ch -> ch == '-' } }
                    val header = rows.size <= 3 && rows.all { it.length < 54 }
                    rows.joinToString(if (header || rows.any { it.startsWith("Copyright") }) "\n" else " ")
                }.filter { it.isNotBlank() }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)) {
        if (page == Page.NOTICE) item {
            Text(str(R.string.music_upstream_notice), color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleSmall)
        }
        items(blocks) { paragraph ->
            val title = paragraph.length < 70 && (paragraph.startsWith("GNU ") ||
                paragraph.startsWith("Apache License") || paragraph == "Preamble" ||
                paragraph == "TERMS AND CONDITIONS" || paragraph.firstOrNull()?.isDigit() == true)
            SelectionContainer {
                Text(paragraph, style = if (title) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    color = if (title) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
