package com.kapsul.launcher

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val Bg = Color(0xFF0B0E12)
private val Panel = Color(0xFF131922)
private val Fg = Color(0xFFE8EDF3)
private val Mute = Color(0xFF8A97A8)

/** Réglages visuels courants : couleur de sélection, forme des icônes, échelle. */
class Look(val accent: Color, val shape: Shape, val k: Float)

private val LocalLook = staticCompositionLocalOf { Look(Color(0xFFFFC94A), RoundedCornerShape(22), 1f) }

private fun look(st: LauncherState) = Look(
    accent = Color(
        when (st.accent) {
            "blue" -> 0xFF5AB0FF; "pink" -> 0xFFFF6FB1; "green" -> 0xFF4FE08A; "white" -> 0xFFF2F5F8; else -> 0xFFFFC94A
        },
    ),
    shape = when (st.shape) { "square" -> RoundedCornerShape(8); "round" -> CircleShape; else -> RoundedCornerShape(22) },
    k = when (st.size) { "s" -> .82f; "l" -> 1.2f; else -> 1f },
)

private fun Modifier.ring(on: Boolean, color: Color, shape: Shape, w: Dp = 3.dp) = if (on) border(w, color, shape) else this

// ===================================================================================
// Écran principal
// ===================================================================================
@Composable
fun KapsulApp(st: LauncherState) {
    CompositionLocalProvider(LocalLook provides look(st)) {
        val tint by animateColorAsState(Color(st.tint()), tween(500), label = "tint")
        Box(Modifier.fillMaxSize().background(Bg)) {
            Backdrop(st, tint)
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                TopBar(st)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (st.section) {
                        Section.HOME -> HomeScreen(st)
                        Section.EMU -> if (st.open == null) EmuHome(st) else GamesScreen(st)
                        Section.APPS -> AppsScreen(st)
                    }
                }
                if (st.hints) Hints(st) else Spacer(Modifier.height(16.dp))
            }
            if (st.settingsOpen) SettingsPanel(st)
            st.menu?.let { MenuOverlay(st, it) }
            st.text?.let { TextOverlay(st, it) }
            ToastView(st, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun ToastView(st: LauncherState, modifier: Modifier) {
    val msg = st.toast ?: return
    LaunchedEffect(msg) { delay(2600); st.toast = null }
    Text(
        msg, color = Fg, fontSize = 15.sp,
        modifier = modifier
            .padding(bottom = 72.dp)
            .background(Color(0xEE0D1117), RoundedCornerShape(14.dp))
            .border(1.dp, Color(0xFF233041), RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 10.dp),
    )
}

// ---------- Fonds ----------
@Composable
private fun Backdrop(st: LauncherState, tint: Color) {
    if (st.bg == "image" && st.background != null) {
        Image(st.background!!, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x88000000), Color(0xCC000000)))))
        return
    }
    val pattern = st.bg == "squares" || st.bg == "dots"
    val phase = if (pattern && st.bgAnim) {
        rememberInfiniteTransition(label = "bg").animateFloat(0f, 1f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "p")
    } else null
    Canvas(Modifier.fillMaxSize()) {
        if (st.bg == "night") {
            drawRect(Brush.radialGradient(listOf(Color(0xFF1A2433), Color(0xFF0A0E14), Color(0xFF06080B)), center = Offset(size.width * .8f, 0f), radius = size.width))
        }
        if (pattern) {
            val step = 48.dp.toPx()
            val shift = (phase?.value ?: 0f) * step
            if (st.bg == "squares") {
                var x = -shift
                while (x < size.width) { drawLine(Color(0x14FFFFFF), Offset(x, 0f), Offset(x, size.height), 1.5f); x += step }
                var y = 0f
                while (y < size.height) { drawLine(Color(0x14FFFFFF), Offset(0f, y), Offset(size.width, y), 1.5f); y += step }
            } else {
                var y = step / 2
                while (y < size.height) {
                    var x = step / 2 - shift
                    while (x < size.width + step) { drawCircle(Color(0x26FFFFFF), 3.dp.toPx(), Offset(x, y)); x += step }
                    y += step
                }
            }
        }
        if (st.bg != "night") {
            drawRect(Brush.radialGradient(listOf(tint.copy(alpha = if (pattern) .22f else .32f), Color.Transparent), center = Offset(size.width / 2, -size.height * .15f), radius = size.width * .65f))
        }
    }
}

// ---------- Barre du haut et indications ----------
@Composable
private fun TopBar(st: LauncherState) {
    val lk = LocalLook.current
    val clock by produceState("") {
        val f = SimpleDateFormat("HH:mm", Locale.FRANCE)
        while (true) { value = f.format(Date()); delay(15_000) }
    }
    val (l, r) = shoulders(st)
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("KAPSUL", color = Fg, fontWeight = FontWeight.Black, fontSize = 16.sp, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
        Row(Modifier.background(Color(0x40000000), CircleShape).padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Chip(l)
            Section.entries.forEach { s ->
                val on = s == st.section
                Text(
                    s.label, color = if (on) Bg else Mute, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp,
                    modifier = Modifier.clip(CircleShape).background(if (on) Fg else Color.Transparent)
                        .clickable { st.section = s; st.settingsOpen = false }.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
            Chip(r)
        }
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (st.secondDisplay != null && st.screen2 != "off") {
                Text("2 écrans", color = Mute, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
            }
            Text(clock, color = Fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.width(14.dp))
            Text(
                "Paramètres", color = if (st.settingsOpen) Bg else Fg, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                modifier = Modifier.clip(CircleShape).background(if (st.settingsOpen) lk.accent else Color(0x22FFFFFF))
                    .clickable { st.settingsOpen = !st.settingsOpen }.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

private fun shoulders(st: LauncherState) = when (st.buttons) { "ps" -> "L1" to "R1"; "nintendo" -> "L" to "R"; else -> "LB" to "RB" }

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
private fun Glyph(st: LauncherState, role: Char) {
    val (ch, col) = glyph(st, role)
    Box(Modifier.size(24.dp).background(if (st.buttons == "ps") Color(0xFF1D2430) else col, CircleShape), contentAlignment = Alignment.Center) {
        Text(ch, color = if (st.buttons == "ps") col else Bg, fontWeight = FontWeight.Black, fontSize = 12.sp)
    }
}

@Composable
private fun Hints(st: LauncherState) {
    val list = when {
        st.text != null -> listOf('a' to "Valider", 'b' to "Annuler")
        st.menu != null -> listOf('a' to "Choisir", 'b' to "Fermer")
        st.settingsOpen -> listOf('a' to "Modifier", 'b' to "Fermer")
        st.section == Section.HOME -> listOf('a' to "Ouvrir", 'x' to "Retirer", 'a' to "maintenu : options")
        st.section == Section.APPS -> listOf('y' to "Rechercher", 'a' to "Ouvrir", 'x' to "Épingler")
        st.open != null -> listOf('y' to if (st.gamesLayout == "list") "Jaquettes" else "Liste", 'x' to "Favori", 'a' to "Jouer", 'a' to "maintenu : options", 'b' to "Retour")
        st.menuMode == "xmb" -> listOf('y' to if (st.tab == "consoles") "Dossiers" else "Consoles", 'x' to "Favori", 'a' to "Jouer", 'a' to "maintenu : options")
        else -> listOf('y' to if (st.tab == "consoles") "Dossiers" else "Consoles", 'a' to "Ouvrir", 'a' to "maintenu : options")
    }
    Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        list.forEach { (role, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(st, role)
                Spacer(Modifier.width(8.dp))
                Text(label, color = Color(0xFFCFD7E1), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------- Jaquettes ----------
private fun hue(s: String) = (abs(s.hashCode()) % 360).toFloat()

/** Jaquette d'un jeu : image trouvée ou téléchargée, icône pour un jeu Android, sinon boîte générée. */
@Composable
fun Cover(st: LauncherState, g: Game, modifier: Modifier = Modifier, selected: Boolean = false) {
    val lk = LocalLook.current
    val img = st.covers.images[g.key]
    LaunchedEffect(g.key, st.covers.version) { st.covers.request(g) }
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.aspectRatio(3f / 4f).clip(shape).background(Color(0xFF151A22)).ring(selected, lk.accent, shape), contentAlignment = Alignment.Center) {
        when {
            img != null -> Image(img, g.title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            g.app?.icon != null -> Image(g.app.icon!!, g.title, Modifier.fillMaxSize(.62f))
            else -> {
                val h = hue(g.title)
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color.hsv(h, .55f, .42f), Color.hsv((h + 50) % 360, .6f, .14f)))))
                Text(
                    g.sys.short.uppercase(), color = Color.White, fontSize = 9.sp, overflow = TextOverflow.Clip, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                    modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().background(Color(g.sys.color)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    if (maxWidth >= 64.dp) Text(
                        g.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Black, lineHeight = 15.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
                    )
                }
            }
        }
    }
}

// ---------- Tuiles ----------
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(label: String, selected: Boolean, onClick: () -> Unit, onLong: () -> Unit, content: @Composable () -> Unit) {
    val lk = LocalLook.current
    val s by animateFloatAsState(if (selected) 1.05f else 1f, label = "s")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(6.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).scale(s).clip(lk.shape).background(Panel).ring(selected, lk.accent, lk.shape)
                .combinedClickable(onClick = onClick, onLongClick = onLong),
            contentAlignment = Alignment.Center,
        ) { content() }
        Spacer(Modifier.height(6.dp))
        Text(label, color = if (selected) Fg else Mute, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun AppIcon(app: AppEntry) {
    val icon = app.icon
    if (icon != null) Image(icon, app.label, Modifier.fillMaxSize(.7f))
    else Text(app.label.take(2), color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp)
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
            if (st.pinned.isEmpty()) "Épinglez des jeux et des applis avec un appui long, ou ${glyph(st, 'x').first} dans la section Applis." else "Vos raccourcis et les réglages du système.",
            color = Mute, fontSize = 13.sp,
        )
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(GridCells.Fixed(st.cols(HOME_COLS)), state = grid, contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(items) { i, it ->
                Tile(it.label, i == st.homeSel, onClick = { st.touch(i) }, onLong = { st.homeSel = i; st.input(Act.LONG) }) {
                    when (it) {
                        is HomeItem.App -> AppIcon(it.app)
                        is HomeItem.GameItem -> Cover(st, it.game, Modifier.fillMaxHeight())
                        is HomeItem.Action -> Text(it.label, color = Color(0xFFCFD7E1), fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
                    }
                }
            }
        }
    }
}

// ---------- Émulateurs : étagères ----------
@Composable
private fun EmuHome(st: LauncherState) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 40.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("consoles" to "Consoles", "dossiers" to "Dossiers").forEach { (id, label) ->
                val on = st.tab == id
                Text(
                    label, color = if (on) Fg else Mute, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.clip(CircleShape).background(if (on) Color(0x22FFFFFF) else Color.Transparent)
                        .clickable { if (!on) st.input(Act.Y) }.padding(horizontal = 14.dp, vertical = 5.dp),
                )
            }
            Glyph(st, 'y')
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (st.menuMode) {
                "xmb" -> Xmb(st)
                "grid" -> ShelfGrid(st)
                else -> Carousel(st)
            }
        }
    }
}

private fun shelfSubtitle(st: LauncherState, s: Shelf): String = when (s) {
    is Shelf.Sys -> {
        val emu = if (s.sys.id == ANDROID_ID) "Applis natives" else st.emuLabels[s.sys.id] ?: "Émulateur choisi à l'ouverture"
        val folder = if (s.sys.id == ANDROID_ID) "" else st.folder(s.sys.id)?.let { " · " + Repo.folderLabel(it) } ?: " · aucun dossier"
        "${s.sys.maker} · $emu$folder"
    }
    is Shelf.Folder -> if (s.id == FAV_ID) "Vos jeux préférés, toutes consoles" else "Dossier personnel"
    Shelf.Recent -> "Les derniers jeux lancés"
    Shelf.NewFolder -> "Regroupez des jeux de plusieurs consoles"
}

private fun countLabel(st: LauncherState, s: Shelf): String? = when {
    s is Shelf.Sys && st.scanning[s.id] == true -> "Analyse…"
    s == Shelf.NewFolder -> null
    else -> st.count(s)?.let { "$it jeux" } ?: "À configurer"
}

@Composable
private fun ShelfCard(st: LauncherState, s: Shelf, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val lk = LocalLook.current
    val shape = RoundedCornerShape(26.dp * lk.k)
    val c = Color(s.color)
    val bgMod = when (st.cardStyle) {
        "sober" -> Modifier.background(Color(0xFF121820))
        "outline" -> Modifier.background(Color(0x55000000)).border(3.dp, c.copy(alpha = .85f), shape)
        else -> Modifier.background(Brush.linearGradient(listOf(c, mix(c, Bg, .65f))))
    }
    Box(modifier.clip(shape).then(bgMod).ring(on, lk.accent, shape, 4.dp).clickable(onClick = onClick)) {
        val titleColor = if (st.cardStyle == "outline") c.copy(alpha = 1f).let { mix(it, Color.White, .35f) } else Color.White
        Text(
            if (s == Shelf.NewFolder) "+" else s.short, color = titleColor, fontWeight = FontWeight.Black, fontSize = 32.sp * lk.k, maxLines = 2,
            textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
        )
        if (st.cardStyle == "sober") Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).width(70.dp).height(5.dp).background(c, CircleShape))
        val tag = when (s) { is Shelf.Sys -> s.sys.maker.uppercase(); is Shelf.Folder -> "DOSSIER"; Shelf.Recent -> "HISTORIQUE"; Shelf.NewFolder -> "CRÉER" }
        Text(tag, color = Color(0xB0FFFFFF), fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.sp, modifier = Modifier.align(Alignment.BottomStart).padding(16.dp))
        countLabel(st, s)?.let {
            Text(it, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).background(Color(0x88000000), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp))
        }
        if (s !is Shelf.Sys) {
            val g = st.gamesOf(s).take(3)
            Row(Modifier.align(Alignment.BottomEnd).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                g.forEach { Cover(st, it, Modifier.width(38.dp * lk.k)) }
            }
        }
    }
}

private fun mix(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)

@Composable
private fun Carousel(st: LauncherState) {
    val shelves = st.shelves()
    val sel = st.shelfSel.coerceIn(0, shelves.lastIndex)
    val row = rememberLazyListState()
    LaunchedEffect(sel, st.tab) { row.animateScrollToItem(sel) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val cardW = (maxWidth * .38f * LocalLook.current.k).coerceAtMost(520.dp)
        val side = (maxWidth - cardW) / 2
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            LazyRow(state = row, contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                itemsIndexed(shelves, key = { _, s -> s.id }) { i, s ->
                    val on = i == sel
                    val sc by animateFloatAsState(if (on) 1f else .88f, label = "sc")
                    val al by animateFloatAsState(if (on) 1f else .45f, label = "al")
                    ShelfCard(st, s, on, Modifier.width(cardW).aspectRatio(16f / 10f).scale(sc).alpha(al)) { st.touch(i) }
                }
            }
            Spacer(Modifier.height(24.dp))
            val s = shelves[sel]
            Text(s.name, color = Fg, fontWeight = FontWeight.Bold, fontSize = 26.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Text(shelfSubtitle(st, s), color = Mute, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ShelfGrid(st: LauncherState) {
    val shelves = st.shelves()
    val grid = rememberLazyGridState()
    LaunchedEffect(st.shelfSel) { grid.ensureVisible(st.shelfSel) }
    LazyVerticalGrid(
        GridCells.Fixed(st.cols(4)), state = grid, modifier = Modifier.fillMaxSize().padding(horizontal = 36.dp),
        contentPadding = PaddingValues(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(shelves, key = { _, s -> s.id }) { i, s ->
            ShelfCard(st, s, i == st.shelfSel, Modifier.fillMaxWidth().aspectRatio(16f / 10f)) { st.touch(i) }
        }
    }
}

/** Mode PSP : consoles et dossiers en ligne, jeux en colonne sous l'icône choisie. */
@Composable
private fun Xmb(st: LauncherState) {
    val lk = LocalLook.current
    val shelves = st.shelves()
    val sel = st.shelfSel.coerceIn(0, shelves.lastIndex)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val iconW = 78.dp * lk.k
        val gap = 30.dp
        val anchor = maxWidth * .22f
        val off by animateDpAsState(anchor - (iconW + gap) * sel - iconW / 2, tween(320), label = "x")
        Row(
            Modifier.offset(x = off, y = maxHeight * .06f).wrapContentWidth(Alignment.Start, unbounded = true),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            shelves.forEachIndexed { i, s ->
                val on = i == sel
                val sc by animateFloatAsState(if (on) 1.25f else 1f, label = "i")
                Column(Modifier.width(iconW).alpha(if (on) 1f else .45f).clickable { st.shelfSel = i }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(iconW).scale(sc).clip(lk.shape).background(Brush.linearGradient(listOf(Color(s.color), mix(Color(s.color), Bg, .6f)))), contentAlignment = Alignment.Center) {
                        Text(if (s == Shelf.NewFolder) "+" else s.short.take(4), color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp * lk.k, maxLines = 1)
                    }
                    Spacer(Modifier.height(14.dp))
                    if (on) Text(s.short, color = Fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        val s = shelves[sel]
        val games = st.gamesOf(s)
        val cur = (st.xmbSel[s.id] ?: 0).coerceIn(0, (games.size - 1).coerceAtLeast(0))
        Column(
            Modifier.offset(x = anchor - iconW / 2, y = maxHeight * .40f).width(maxWidth * .62f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (games.isEmpty()) {
                Text(
                    when {
                        s == Shelf.NewFolder -> "${glyph(st, 'a').first} : créer un dossier"
                        s is Shelf.Sys && s.sys.id != ANDROID_ID && st.folder(s.id) == null -> "${glyph(st, 'a').first} : choisir le dossier des jeux ${s.short}"
                        st.scanning[s.id] == true -> "Recherche des jeux…"
                        else -> "Aucun jeu ici. Appui long sur un jeu pour l'ajouter à un dossier."
                    },
                    color = Mute, fontSize = 15.sp,
                )
            }
            games.drop(cur).take(6).forEachIndexed { j, g ->
                val on = j == 0
                Row(Modifier.alpha(if (on) 1f else .6f).clickable { st.touch(cur + j) }, verticalAlignment = Alignment.CenterVertically) {
                    Cover(st, g, Modifier.width((if (on) 74.dp else 44.dp) * lk.k), selected = on)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(g.title, color = Fg, fontSize = if (on) 19.sp else 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (s !is Shelf.Sys) g.sys.short + " · " else "") + (if (st.isFav(g.key)) "★ Favori" else g.fileName),
                            color = Mute, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ---------- Émulateurs : liste des jeux ----------
@Composable
private fun GamesScreen(st: LauncherState) {
    val lk = LocalLook.current
    val s = st.open ?: return
    val games = st.gamesOf(s)
    val sel = st.game.coerceIn(0, (games.size - 1).coerceAtLeast(0))
    val solo = st.secondDisplay != null && st.screen2 == "details"
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).background(Color(s.color), CircleShape))
            Spacer(Modifier.width(12.dp))
            Text(s.name, color = Fg, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Spacer(Modifier.width(12.dp))
            Text("${games.size} jeux", color = Mute, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            Text(shelfSubtitle(st, s), color = Mute, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 420.dp))
        }
        Spacer(Modifier.height(12.dp))
        if (games.isEmpty()) {
            Text(
                when {
                    s is Shelf.Sys && st.scanning[s.id] == true -> "Recherche des jeux en cours…"
                    s is Shelf.Sys && s.sys.id == ANDROID_ID -> "Aucun jeu Android détecté. Seules les applis déclarées comme jeux apparaissent ici."
                    s is Shelf.Sys -> "Aucun jeu trouvé dans ce dossier. Extensions reconnues : ${s.sys.extensions.joinToString(", ")}. Appui long pour choisir un autre dossier."
                    else -> "Ce dossier est vide. Appui long sur un jeu, puis « Ajouter à un dossier »."
                },
                color = Mute, fontSize = 15.sp,
            )
            return
        }
        if (st.gamesLayout == "covers") {
            val grid = rememberLazyGridState()
            LaunchedEffect(sel) { grid.ensureVisible(sel) }
            LazyVerticalGrid(GridCells.Fixed(st.cols(6)), state = grid, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 16.dp, top = 4.dp)) {
                itemsIndexed(games, key = { _, g -> g.key }) { i, g ->
                    val on = i == sel
                    val sc by animateFloatAsState(if (on) 1.05f else 1f, label = "c")
                    Column(Modifier.scale(sc).clickable { st.touch(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Cover(st, g, Modifier.fillMaxWidth(), selected = on)
                        Text(g.title, color = if (on) Fg else Mute, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            return
        }
        val list = rememberLazyListState()
        LaunchedEffect(sel) { list.ensureVisible(sel) }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(games, key = { _, g -> g.key }) { i, g ->
                    val on = i == sel
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape).background(if (on) Color(0x22FFFFFF) else Color.Transparent).ring(on, lk.accent, shape, 2.dp)
                            .clickable { st.touch(i) }.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(st, g, Modifier.width(30.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(g.title, color = if (on) Color.White else Color(0xFFC6CFDA), fontSize = 17.sp * lk.k, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (s !is Shelf.Sys) Text(g.sys.short, color = Mute, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
                        if (st.isFav(g.key)) Text("★", color = lk.accent, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
            if (!solo) Box(Modifier.weight(1f)) { GameSheet(st, games[sel], compact = true) }
        }
    }
}

/** Fiche d'un jeu (à droite de la liste, ou en grand sur l'écran 2). */
@Composable
private fun GameSheet(st: LauncherState, g: Game, compact: Boolean) {
    val lk = LocalLook.current
    val inFolders = st.folders.filter { g.key in it.keys }.map { it.name }
    val emu = if (g.app != null) "Jeu Android" else st.emuLabels[g.sys.id] ?: "Émulateur choisi à l'ouverture"
    val recentPos = st.recent.indexOf(g.key)
    val info: @Composable () -> Unit = {
        Column {
            Text(g.title, color = Fg, fontWeight = FontWeight.Bold, fontSize = if (compact) 22.sp else 30.sp, lineHeight = if (compact) 26.sp else 34.sp)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOfNotNull(g.sys.short, if (st.isFav(g.key)) "★ Favori" else null, if (recentPos == 0) "Dernier joué" else null).forEach {
                    Text(it, color = Color(0xFFD5DDE7), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.background(Color(0x1FFFFFFF), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
            Text("Émulateur : $emu", color = Color(0xFFC3CCD7), fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
            Text(g.fileName, color = Mute, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (inFolders.isNotEmpty()) Text("Dans : " + inFolders.joinToString(", "), color = Mute, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            if (!compact) {
                Row(Modifier.padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallButton("Jouer", lk.accent, Bg) { st.launch(g) }
                    SmallButton(if (st.isFav(g.key)) "Retirer des favoris" else "Favori", Color(0x22FFFFFF), Fg) { st.toggleIn(FAV_ID, g.key) }
                }
            }
        }
    }
    if (compact) {
        Column {
            Cover(st, g, Modifier.width(170.dp * lk.k))
            Spacer(Modifier.height(16.dp))
            info()
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Cover(st, g, Modifier.fillMaxHeight().widthIn(max = 260.dp))
            info()
        }
    }
}

@Composable
private fun SmallButton(label: String, bg: Color, fg: Color, onClick: () -> Unit) = Text(
    label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
    modifier = Modifier.clip(CircleShape).background(bg).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
)

// ---------- Applis ----------
@Composable
private fun AppsScreen(st: LauncherState) {
    val lk = LocalLook.current
    val list = st.filteredApps()
    val grid = rememberLazyGridState()
    val fr = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    LaunchedEffect(st.appSel) { if (list.isNotEmpty()) grid.ensureVisible(st.appSel.coerceAtMost(list.lastIndex)) }
    LaunchedEffect(st.searchRequest) { if (st.searchRequest > 0) try { fr.requestFocus() } catch (_: Exception) {} }
    LaunchedEffect(st.blurRequest) { fm.clearFocus() }
    DisposableEffect(Unit) { onDispose { st.searchFocused = false } }
    Column(Modifier.fillMaxSize().padding(horizontal = 40.dp)) {
        BasicTextField(
            value = st.query,
            onValueChange = { st.query = it; st.appSel = 0 },
            singleLine = true,
            textStyle = TextStyle(color = Fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            cursorBrush = SolidColor(lk.accent),
            modifier = Modifier.fillMaxWidth().focusRequester(fr).onFocusChanged { st.searchFocused = it.isFocused }
                .background(Color(0x14FFFFFF), CircleShape).ring(st.searchFocused, lk.accent, CircleShape, 2.dp)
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
                Tile(a.label, i == st.appSel, onClick = { st.touch(i) }, onLong = { st.appSel = i; st.input(Act.LONG) }) { AppIcon(a) }
            }
        }
    }
}

// ---------- Paramètres ----------
@Composable
private fun SettingsPanel(st: LauncherState) {
    val lk = LocalLook.current
    val list = rememberLazyListState()
    LaunchedEffect(st.setSel) { list.ensureVisible(st.setSel) }
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { st.settingsOpen = false }) {
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(460.dp).background(Color(0xF50B0F14)).clickable(enabled = false) {}
                .safeDrawingPadding().padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Text("Paramètres", color = Fg, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Spacer(Modifier.height(8.dp))
            LazyColumn(state = list, modifier = Modifier.weight(1f)) {
                itemsIndexed(st.settingsRows) { i, row ->
                    if (row is SRow.Header) {
                        Text(row.label.uppercase(), color = Mute, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 4.dp))
                        return@itemsIndexed
                    }
                    val on = i == st.setSel
                    val shape = RoundedCornerShape(12.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape).background(if (on) Color(0x1FFFFFFF) else Color.Transparent).ring(on, lk.accent, shape, 2.dp)
                            .clickable { st.setSel = i; st.changeRow(row, 1, true) }.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(row.label, color = if (on) Color.White else Color(0xFFCFD7E1), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        when (row) {
                            is SRow.Choice -> Text("‹ ${row.opts.firstOrNull { it.first == row.get() }?.second ?: row.get()} ›", color = if (on) lk.accent else Fg, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            is SRow.Toggle -> Box(Modifier.width(40.dp).height(22.dp).background(if (row.get()) lk.accent else Color(0xFF2A3442), CircleShape)) {
                                Box(Modifier.padding(3.dp).size(16.dp).align(if (row.get()) Alignment.CenterEnd else Alignment.CenterStart).background(if (row.get()) Bg else Mute, CircleShape))
                            }
                            is SRow.Level -> Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                repeat(10) { k -> Box(Modifier.width(6.dp).height(16.dp).background(if (k < row.get()) lk.accent else Color(0xFF2A3442), RoundedCornerShape(2.dp))) }
                            }
                            is SRow.Action -> Text(row.value() ?: "›", color = if (on) lk.accent else Mute, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp))
                            is SRow.Header -> {}
                        }
                    }
                }
            }
        }
    }
}

// ---------- Menus et saisie ----------
@Composable
private fun MenuOverlay(st: LauncherState, m: Menu) {
    val lk = LocalLook.current
    Box(Modifier.fillMaxSize().background(Color(0xCC05070A)).clickable { st.menu = null }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(440.dp).background(Color(0xFF121821), RoundedCornerShape(20.dp)).border(1.dp, Color(0xFF233041), RoundedCornerShape(20.dp))
                .clickable(enabled = false) {}.padding(20.dp),
        ) {
            Text(m.title, color = Fg, fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            m.items.forEachIndexed { i, it ->
                val on = i == st.menuSel
                val shape = RoundedCornerShape(12.dp)
                Text(
                    it.label, color = if (on) Color.White else Color(0xFFD5DDE7), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth().clip(shape).background(if (on) Color(0x22FFFFFF) else Color.Transparent).ring(on, lk.accent, shape, 2.dp)
                        .clickable { st.touch(i) }.padding(horizontal = 14.dp, vertical = 11.dp),
                )
            }
        }
    }
}

@Composable
private fun TextOverlay(st: LauncherState, t: TextDialog) {
    val lk = LocalLook.current
    var value by remember(t) { mutableStateOf(t.initial) }
    val fr = remember { FocusRequester() }
    val start = remember(t) { st.textSubmit }
    LaunchedEffect(t) { try { fr.requestFocus() } catch (_: Exception) {} }
    LaunchedEffect(st.textSubmit) { if (st.textSubmit != start) st.submitText(value) }
    DisposableEffect(t) { onDispose { st.textFocused = false } }
    Box(Modifier.fillMaxSize().background(Color(0xCC05070A)), contentAlignment = Alignment.Center) {
        Column(Modifier.width(460.dp).background(Color(0xFF121821), RoundedCornerShape(20.dp)).padding(22.dp)) {
            Text(t.title, color = Fg, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Spacer(Modifier.height(14.dp))
            BasicTextField(
                value = value, onValueChange = { value = it.take(40) }, singleLine = true,
                textStyle = TextStyle(color = Fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(lk.accent),
                modifier = Modifier.fillMaxWidth().focusRequester(fr).onFocusChanged { st.textFocused = it.isFocused }
                    .background(Color(0xFF0B0F14), RoundedCornerShape(12.dp)).border(2.dp, lk.accent, RoundedCornerShape(12.dp)).padding(14.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Annuler", Color(0x22FFFFFF), Fg) { st.text = null }
                SmallButton("Valider", lk.accent, Bg) { st.submitText(value) }
            }
        }
    }
}

// ===================================================================================
// Second écran
// ===================================================================================
@Composable
fun SecondScreenUi(st: LauncherState) {
    CompositionLocalProvider(LocalLook provides look(st)) {
        val tint by animateColorAsState(Color(st.tint()), tween(500), label = "t2")
        Box(
            Modifier.fillMaxSize().background(Bg).drawBehind {
                drawRect(Brush.radialGradient(listOf(tint.copy(alpha = .25f), Color.Transparent), center = Offset(size.width * .85f, 0f), radius = size.width * .8f))
            }.safeDrawingPadding().padding(24.dp),
        ) {
            if (st.screen2 == "nav") NavPanel(st) else DetailsPanel(st)
        }
    }
}

@Composable
private fun Label2(t: String) = Text(t.uppercase(), color = Mute, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)

@Composable
private fun DetailsPanel(st: LauncherState) {
    val g = st.selectedGame()
    Column(Modifier.fillMaxSize()) {
        when {
            st.settingsOpen -> {
                Label2("Paramètres")
                Spacer(Modifier.height(12.dp))
                Text(st.settingsRows[st.setSel].label, color = Fg, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Text("Gauche / droite pour changer, ${glyph(st, 'b').first} pour fermer.", color = Mute, fontSize = 16.sp, modifier = Modifier.padding(top = 8.dp))
            }
            g != null -> {
                Label2(if (st.section == Section.HOME) "Raccourci · jeu" else "Fiche du jeu")
                Spacer(Modifier.height(14.dp))
                GameSheet(st, g, compact = false)
            }
            st.section == Section.EMU -> {
                val s = st.open ?: st.currentShelf()
                val games = st.gamesOf(s)
                Label2(if (s is Shelf.Sys) "Console" else "Dossier")
                Spacer(Modifier.height(10.dp))
                Text(s.name, color = Fg, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text(shelfSubtitle(st, s), color = Mute, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                Text(countLabel(st, s) ?: "", color = Color(0xFFC3CCD7), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
                Spacer(Modifier.height(18.dp))
                val recentHere = st.recent.mapNotNull { k -> games.firstOrNull { it.key == k } }.take(6).ifEmpty { games.take(6) }
                if (recentHere.isNotEmpty()) {
                    Label2(if (st.recent.any { k -> games.any { it.key == k } }) "Joués récemment" else "Jeux")
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { recentHere.forEach { Cover(st, it, Modifier.width(92.dp).clickable { st.launch(it) }) } }
                }
            }
            st.section == Section.APPS -> {
                val a = st.filteredApps().getOrNull(st.appSel)
                Label2("Application")
                if (a != null) {
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(96.dp).clip(LocalLook.current.shape).background(Panel), contentAlignment = Alignment.Center) { AppIcon(a) }
                        Spacer(Modifier.width(20.dp))
                        Column {
                            Text(a.label, color = Fg, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                            Text(a.pkg, color = Mute, fontSize = 13.sp)
                            if (a.pkg + "/" + a.activity in st.pinned) Text("Épinglée à l'accueil", color = Color(0xFFC3CCD7), fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
            else -> {
                val item = st.homeItems().getOrNull(st.homeSel)
                Label2("Accueil")
                Spacer(Modifier.height(12.dp))
                Text(item?.label ?: "", color = Fg, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text(
                    when (item) { is HomeItem.Action -> "Ouvre les réglages d'Android"; is HomeItem.App -> "Appli épinglée"; else -> "" },
                    color = Mute, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** Écran 2 en mode tactile : la liste affichée en haut, en gros boutons, et les touches principales. */
@Composable
private fun NavPanel(st: LauncherState) {
    val lk = LocalLook.current
    val (title, items, sel) = navModel(st)
    val grid = rememberLazyGridState()
    LaunchedEffect(sel) { if (items.isNotEmpty()) grid.ensureVisible(sel.coerceIn(0, items.lastIndex)) }
    Column(Modifier.fillMaxSize()) {
        Label2(title)
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(GridCells.Fixed(3), state = grid, modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(items) { i, (label, color) ->
                val on = i == sel
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier.fillMaxWidth().height(58.dp).clip(shape).background(if (on) Color(0x26FFFFFF) else Color(0x10FFFFFF)).ring(on, lk.accent, shape)
                        .clickable { st.touch(i) }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (color != null) { Box(Modifier.size(12.dp).background(Color(color), CircleShape)); Spacer(Modifier.width(10.dp)) }
                    Text(label, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        val (l, r) = shoulders(st)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("‹ $l" to Act.L, "Retour" to Act.B, "Options" to Act.LONG, "Paramètres" to Act.START, "$r ›" to Act.R).forEach { (label, act) ->
                Text(
                    label, color = Fg, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color(0x1AFFFFFF)).clickable { st.input(act) }.padding(vertical = 14.dp),
                )
            }
        }
    }
}

/** Titre, éléments (libellé, couleur) et sélection de ce qui est affiché sur l'écran 1. */
private fun navModel(st: LauncherState): Triple<String, List<Pair<String, Long?>>, Int> = when {
    st.menu != null -> Triple(st.menu!!.title, st.menu!!.items.map { it.label to null }, st.menuSel)
    st.settingsOpen -> Triple("Paramètres", st.settingsRows.map { (if (it is SRow.Header) "— ${it.label}" else it.label) to null }, st.setSel)
    st.section == Section.HOME -> Triple("Accueil", st.homeItems().map { it.label to (it as? HomeItem.GameItem)?.game?.sys?.color }, st.homeSel)
    st.section == Section.APPS -> Triple("Applis", st.filteredApps().map { it.label to null }, st.appSel)
    st.open != null -> Triple(st.open!!.name, st.gamesOf(st.open!!).map { it.title to it.sys.color }, st.game)
    st.menuMode == "xmb" -> st.currentShelf().let { s -> Triple(s.name, st.gamesOf(s).map { it.title to it.sys.color }, st.xmbSel[s.id] ?: 0) }
    else -> Triple(if (st.tab == "consoles") "Consoles" else "Dossiers", st.shelves().map { it.name to it.color }, st.shelfSel)
}
