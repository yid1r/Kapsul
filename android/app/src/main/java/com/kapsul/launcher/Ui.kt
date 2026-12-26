package com.kapsul.launcher

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF0B0E12)
private val Panel = Color(0xFF131922)
private val Fg = Color(0xFFE8EDF3)
private val Mute = Color(0xFF8A97A8)
private val Focus = Color(0xFFFFC94A)

@Composable
fun KapsulApp(st: LauncherState) {
    val tint by animateColorAsState(Color(st.tint()), tween(500), label = "tint")
    Box(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(tint.copy(alpha = .32f), Color.Transparent),
                        center = Offset(size.width / 2, -size.height * .15f),
                        radius = size.width * .65f,
                    ),
                )
            }
            .safeDrawingPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            TopBar(st)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (st.section) {
                    Section.HOME -> HomeScreen(st)
                    Section.EMU -> if (st.openSys == null) Carousel(st) else GamesScreen(st)
                    Section.APPS -> AppsScreen(st)
                }
            }
            Hints(st)
        }
        if (st.settingsOpen) SettingsPanel(st)
        st.toast?.let { msg ->
            LaunchedEffect(msg) { delay(2600); st.toast = null }
            Text(
                msg,
                color = Fg,
                fontSize = 15.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 72.dp)
                    .background(Color(0xEE0D1117), RoundedCornerShape(14.dp))
                    .border(1.dp, Color(0xFF233041), RoundedCornerShape(14.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

// ---------- Barre du haut et indications ----------
@Composable
private fun TopBar(st: LauncherState) {
    val clock by produceState("") {
        val f = SimpleDateFormat("HH:mm", Locale.FRANCE)
        while (true) { value = f.format(Date()); delay(15_000) }
    }
    val (l, r) = when (st.buttons) { "ps" -> "L1" to "R1"; "nintendo" -> "L" to "R"; else -> "LB" to "RB" }
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("KAPSUL", color = Fg, fontWeight = FontWeight.Black, fontSize = 16.sp, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
        Row(
            Modifier.background(Color(0x40000000), CircleShape).padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Chip(l)
            Section.entries.forEach { s ->
                val on = s == st.section
                Text(
                    s.label,
                    color = if (on) Bg else Mute,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (on) Fg else Color.Transparent)
                        .clickable { st.section = s; st.settingsOpen = false }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            Chip(r)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            Text(clock, color = Fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.width(14.dp))
            Text(
                "Paramètres",
                color = if (st.settingsOpen) Bg else Fg,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (st.settingsOpen) Focus else Color(0x22FFFFFF))
                    .clickable { st.settingsOpen = !st.settingsOpen }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun Chip(t: String) = Text(
    t, color = Color(0xFFCFD7E1), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
    modifier = Modifier.background(Color(0x22FFFFFF), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
)

/** Lettre et couleur d'un bouton selon le style choisi. role : a, b, x, y. */
private fun glyph(st: LauncherState, role: Char): Pair<String, Color> {
    val pos = when (role) {
        'a' -> if (st.confirmRight) "right" else "bottom"
        'b' -> if (st.confirmRight) "bottom" else "right"
        'x' -> "left"
        else -> "top"
    }
    return when (st.buttons) {
        "nintendo" -> (mapOf("bottom" to "B", "right" to "A", "left" to "Y", "top" to "X")[pos]!!) to Fg
        "ps" -> mapOf("bottom" to ("✕" to Color(0xFF8FB4FF)), "right" to ("○" to Color(0xFFFF7A7A)), "left" to ("□" to Color(0xFFFF9CE0)), "top" to ("△" to Color(0xFF4FDCAE)))[pos]!!
        else -> mapOf("bottom" to ("A" to Color(0xFF5DC04A)), "right" to ("B" to Color(0xFFE2453C)), "left" to ("X" to Color(0xFF3B82E0)), "top" to ("Y" to Color(0xFFF0B91E)))[pos]!!
    }
}

@Composable
private fun Hints(st: LauncherState) {
    val list = when {
        st.settingsOpen -> listOf('a' to "Modifier", 'b' to "Fermer")
        st.section == Section.HOME -> listOf('a' to "Ouvrir", 'x' to "Retirer")
        st.section == Section.APPS -> listOf('y' to "Rechercher", 'a' to "Ouvrir", 'x' to "Épingler à l'accueil")
        st.openSys == null -> listOf('y' to "Dossier des jeux", 'a' to "Ouvrir")
        else -> listOf('y' to "Dossier des jeux", 'a' to "Jouer", 'b' to "Retour")
    }
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        list.forEach { (role, label) ->
            val (ch, col) = glyph(st, role)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).background(if (st.buttons == "ps") Color(0xFF1D2430) else col, CircleShape), contentAlignment = Alignment.Center) {
                    Text(ch, color = if (st.buttons == "ps") col else Bg, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
                Spacer(Modifier.width(8.dp))
                Text(label, color = Color(0xFFCFD7E1), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------- Tuiles ----------
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(label: String, selected: Boolean, color: Color, icon: androidx.compose.ui.graphics.ImageBitmap?, onClick: () -> Unit, onLong: () -> Unit) {
    val s by animateFloatAsState(if (selected) 1.05f else 1f, label = "s")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(6.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .scale(s)
                .clip(RoundedCornerShape(22))
                .background(if (icon != null) Panel else color)
                .then(if (selected) Modifier.border(3.dp, Focus, RoundedCornerShape(22)) else Modifier)
                .combinedClickable(onClick = onClick, onLongClick = onLong),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) Image(icon, label, Modifier.fillMaxSize(.7f))
            else Text(label.take(2), color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = if (selected) Fg else Mute, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

private suspend fun LazyGridState.ensureVisible(i: Int) {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == i }
    if (item == null || item.offset.y < 0 || item.offset.y + item.size.height > info.viewportEndOffset) animateScrollToItem(i)
}

private suspend fun LazyListState.ensureVisible(i: Int) {
    val info = layoutInfo
    val full = info.visibleItemsInfo.filter { it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }
    if (full.any { it.index == i }) return
    if (full.isEmpty() || i < full.first().index) animateScrollToItem(i) else animateScrollToItem((i - full.size + 1).coerceAtLeast(0))
}

// ---------- Accueil ----------
@Composable
private fun HomeScreen(st: LauncherState) {
    val items = st.homeItems()
    val grid = rememberLazyGridState()
    LaunchedEffect(st.homeSel) { grid.ensureVisible(st.homeSel) }
    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp)) {
        Text("Accueil", color = Fg, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        Text(
            if (st.pinned.isEmpty()) "Épinglez des applis depuis la section Applis (bouton ${glyph(st, 'x').first} ou appui long)." else "Vos raccourcis et les réglages du système.",
            color = Mute, fontSize = 13.sp,
        )
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(GridCells.Fixed(HOME_COLS), state = grid, contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(items) { i, it ->
                val app = (it as? HomeItem.App)?.app
                Tile(it.label, i == st.homeSel, if (app != null) Panel else Color(0xFF1A222D), app?.icon,
                    onClick = { if (st.homeSel == i) st.openHomeItem(it) else st.homeSel = i },
                    onLong = { st.homeSel = i; st.input(Act.LONG) })
            }
        }
    }
}

// ---------- Émulateurs ----------
@Composable
private fun Carousel(st: LauncherState) {
    val row = rememberLazyListState()
    LaunchedEffect(st.sys) { row.animateScrollToItem(st.sys) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cardW = (maxWidth * .38f).coerceAtMost(420.dp)
        val side = (maxWidth - cardW) / 2
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            LazyRow(
                state = row,
                contentPadding = PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                userScrollEnabled = true,
            ) {
                itemsIndexed(SYSTEMS) { i, s ->
                    val on = i == st.sys
                    val sc by animateFloatAsState(if (on) 1f else .88f, label = "sc")
                    val al by animateFloatAsState(if (on) 1f else .45f, label = "al")
                    Box(
                        Modifier
                            .width(cardW)
                            .aspectRatio(16f / 10f)
                            .scale(sc)
                            .alpha(al)
                            .clip(RoundedCornerShape(26.dp))
                            .background(Brush.linearGradient(listOf(Color(s.color), Color(s.color).copy(alpha = .35f).compositeOver(Bg))))
                            .then(if (on) Modifier.border(4.dp, Focus, RoundedCornerShape(26.dp)) else Modifier)
                            .clickable { if (on) st.input(Act.A) else st.sys = i },
                    ) {
                        Text(s.short, color = Color.White, fontWeight = FontWeight.Black, fontSize = 34.sp, modifier = Modifier.align(Alignment.Center))
                        Text(s.maker.uppercase(), color = Color(0xB0FFFFFF), fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 2.sp,
                            modifier = Modifier.align(Alignment.BottomStart).padding(18.dp))
                        val n = st.count(s)
                        val label = when {
                            st.scanning[s.id] == true -> "Analyse…"
                            n == null -> "À configurer"
                            else -> "$n jeux"
                        }
                        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).background(Color(0x88000000), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
            }
            Spacer(Modifier.height(26.dp))
            val s = SYSTEMS[st.sys]
            Text(s.name, color = Fg, fontWeight = FontWeight.Bold, fontSize = 26.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            val emu = if (s.id == ANDROID_ID) "Applis natives" else st.emuLabels[s.id] ?: "Émulateur choisi à l'ouverture"
            val folder = if (s.id == ANDROID_ID) "" else if (st.folder(s.id) == null) " · aucun dossier" else ""
            Text("${s.maker} · $emu$folder", color = Mute, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center)
        }
    }
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

@Composable
private fun GamesScreen(st: LauncherState) {
    val s = st.openSys ?: return
    val titles: List<Pair<String, String>> = if (s.id == ANDROID_ID) st.androidGames.map { it.label to it.pkg }
    else st.roms[s.id].orEmpty().map { it.title to it.fileName }
    val list = rememberLazyListState()
    LaunchedEffect(st.game) { list.ensureVisible(st.game) }
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(Color(s.color), CircleShape))
            Spacer(Modifier.width(12.dp))
            Text(s.name, color = Fg, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Spacer(Modifier.width(12.dp))
            Text("${titles.size} jeux", color = Mute, fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        if (titles.isEmpty()) {
            Text(
                when {
                    st.scanning[s.id] == true -> "Recherche des jeux en cours…"
                    s.id == ANDROID_ID -> "Aucun jeu Android détecté. Seules les applis déclarées comme jeux apparaissent ici."
                    else -> "Aucun jeu trouvé dans ce dossier. Extensions reconnues : ${s.extensions.joinToString(", ")}. Bouton ${glyph(st, 'y').first} pour choisir un autre dossier."
                },
                color = Mute, fontSize = 15.sp,
            )
            return
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(titles) { i, (t, _) ->
                    val on = i == st.game
                    Text(
                        t,
                        color = if (on) Color.White else Color(0xFFC6CFDA),
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (on) Color(0x22FFFFFF) else Color.Transparent)
                            .then(if (on) Modifier.border(2.dp, Focus, RoundedCornerShape(12.dp)) else Modifier)
                            .clickable { if (on) st.launchGame(i) else st.game = i }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
            val (t, sub) = titles[st.game.coerceIn(0, titles.lastIndex)]
            Column(Modifier.weight(1f)) {
                Box(
                    Modifier.width(150.dp).aspectRatio(5f / 7f).clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(Color(s.color), Color(0xFF14181F)))),
                ) {
                    Text(t, color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text(t, color = Fg, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text(sub, color = Mute, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (s.id != ANDROID_ID) {
                    Text("Émulateur : ${st.emuLabels[s.id] ?: "choisi à l'ouverture"}", color = Color(0xFFC3CCD7), fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
                }
            }
        }
    }
}

// ---------- Applis ----------
@Composable
private fun AppsScreen(st: LauncherState) {
    val list = st.filteredApps()
    val grid = rememberLazyGridState()
    val fr = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    LaunchedEffect(st.appSel) { if (list.isNotEmpty()) grid.ensureVisible(st.appSel.coerceAtMost(list.lastIndex)) }
    LaunchedEffect(st.searchRequest) { if (st.searchRequest > 0) try { fr.requestFocus() } catch (_: Exception) {} }
    LaunchedEffect(st.blurRequest) { fm.clearFocus() }
    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp)) {
        BasicTextField(
            value = st.query,
            onValueChange = { st.query = it; st.appSel = 0 },
            singleLine = true,
            textStyle = TextStyle(color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(Focus),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(fr)
                .onFocusChanged { st.searchFocused = it.isFocused }
                .background(Color(0x14FFFFFF), CircleShape)
                .then(if (st.searchFocused) Modifier.border(2.dp, Focus, CircleShape) else Modifier)
                .padding(horizontal = 18.dp, vertical = 10.dp),
            decorationBox = { inner ->
                if (st.query.isEmpty()) Text("Rechercher une appli", color = Mute, fontSize = 16.sp)
                inner()
            },
        )
        Spacer(Modifier.height(10.dp))
        if (list.isEmpty()) {
            Text(if (st.apps.isEmpty()) "Chargement des applis…" else "Aucune appli ne correspond à « ${st.query} ».", color = Mute, fontSize = 15.sp)
            return
        }
        LazyVerticalGrid(GridCells.Fixed(APP_COLS), state = grid, contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(list, key = { _, a -> a.pkg + "/" + a.activity }) { i, a ->
                Tile(a.label, i == st.appSel, Panel, a.icon,
                    onClick = { if (st.appSel == i) st.input(Act.A) else st.appSel = i },
                    onLong = { st.appSel = i; st.togglePin(a) })
            }
        }
    }
}

// ---------- Paramètres ----------
@Composable
private fun SettingsPanel(st: LauncherState) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { st.settingsOpen = false }) {
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(420.dp)
                .background(Color(0xF20B0F14))
                .clickable(enabled = false) {}
                .padding(24.dp),
        ) {
            Text("Paramètres", color = Fg, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Spacer(Modifier.height(14.dp))
            st.settingsRows.forEachIndexed { i, row ->
                val on = i == st.setSel
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) Color(0x1FFFFFFF) else Color.Transparent)
                        .then(if (on) Modifier.border(2.dp, Focus, RoundedCornerShape(12.dp)) else Modifier)
                        .clickable { st.setSel = i; row.change(1) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(row.label, color = if (on) Color.White else Color(0xFFCFD7E1), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    row.value()?.let { Text("‹ $it ›", color = if (on) Focus else Fg, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
