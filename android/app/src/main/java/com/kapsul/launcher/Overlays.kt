package com.kapsul.launcher

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ===================================================================================
// Paramètres : d'abord les grandes sections, puis les réglages de la section choisie
// ===================================================================================
@Composable
internal fun SettingsScreen(st: LauncherState) {
    if (st.previewBg) {
        Box(Modifier.fillMaxSize().clickable { st.previewBg = false }, contentAlignment = Alignment.BottomCenter) {
            Text(
                "Aperçu du fond · toucher ou appuyer sur un bouton pour revenir", color = Fg, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 28.dp).inked(pill(1)).background(if (Theme.light) Sheet else Color(0xCC0D1117), pill(1)).padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
        return
    }
    // Le fond reste celui de l'écran principal (dessiné dessous) : une animation continue, sans redémarrer.
    Box(Modifier.fillMaxSize().background(if (Theme.punk) Color(0x33FFFFFF) else if (Theme.aero) Color(0x59FFFFFF) else if (Theme.light) Color(0x66FFFFFF) else Color(0xC70B0E12)).clickable(enabled = false) {}) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            // Même hauteur et mêmes marges que la barre du haut : le bouton ← est exactement à la place de l'engrenage.
            Row(TopBarModifier(st), verticalAlignment = Alignment.CenterVertically) {
                val cat = st.settingsCats[st.setCat]
                KIcon(if (st.setInRows) cat.icon else "gear", Fg, 26.dp)
                Spacer(Modifier.width(12.dp))
                if (Theme.punk) Box(Modifier.weight(1f)) { CutTitle(if (st.setInRows) cat.name else "Paramètres", 22, LocalLook.current.accent) }
                else Text(
                    if (st.setInRows) cat.name else "Paramètres", color = Fg, fontWeight = FontWeight.Bold, fontSize = 22.sp,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                CornerButton("back", false) { st.settingsBack() }
            }
            Column(Modifier.weight(1f).padding(horizontal = if (st.portrait) 14.dp else 32.dp).padding(top = 6.dp)) {
                Box(Modifier.weight(1f)) {
                    if (st.setInRows) SettingsRows(st) else SettingsCategories(st)
                }
                Text("Kapsul $VERSION", color = Mute.copy(alpha = .6f), fontSize = 11.sp, modifier = Modifier.align(Alignment.End))
            }
            if (st.hints) Hints(st)
        }
    }
}

@Composable
private fun RoundButton(icon: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).padding(if (Theme.punk) 3.dp else 0.dp).inked(pill(5), if (Theme.punk) 2.5.dp else 2.dp, if (Theme.punk) 2.dp else 3.dp).clip(pill(5)).background(paper(0x22)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        KIcon(icon, Fg, 24.dp)
    }
}

@Composable
private fun SettingsCategories(st: LauncherState) {
    val lk = LocalLook.current
    val grid = rememberLazyGridState()
    LaunchedEffect(st.setCat) { grid.ensureVisible(st.setCat) }
    val shape = soft(20.dp)
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Fixed(st.catCols()), state = grid, modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = if (Theme.punk) PaddingValues(8.dp) else PaddingValues(bottom = 8.dp),
        ) {
            itemsIndexed(st.settingsCats) { i, c ->
                Column(
                    Modifier.fillMaxWidth().aspectRatio(1.35f).inked(shape, 2.5.dp, 5.dp).clip(shape).background(if (Theme.light && i == st.setCat) lk.accent else paper(0x14)).clickable { st.touch(i) }.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    KIcon(c.icon, if (i == st.setCat) lk.value else Fg, 44.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(c.name, color = if (Theme.light && i == st.setCat) lk.onRow else Fg, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
                }
            }
        }
        GridFrame(grid, st.setCat, shape, lk.accent, tone(if (Theme.light) 0 else 0x14))
    }
}

@Composable
private fun SettingsRows(st: LauncherState) {
    val lk = LocalLook.current
    val list = rememberLazyListState()
    val rows = st.settingsRows
    LaunchedEffect(st.setSel, st.setCat) { list.ensureVisible(st.setSel) }
    Box(Modifier.fillMaxSize()) {
        ListFrame(list, st.setSel, soft(14.dp), lk.accent, lk.row(0x1A))
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (Theme.punk) 9.dp else 2.dp), contentPadding = PaddingValues(if (Theme.punk) 6.dp else 0.dp)) {
            itemsIndexed(rows, key = { i, r -> "${st.setCat}/$i/${r.label}" }) { i, row -> SettingRow(st, row, i) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingRow(st: LauncherState, row: SRow, i: Int) {
    val lk = LocalLook.current
    val on = i == st.setSel
    val labelColor = if (on) lk.onRow else Fg.copy(alpha = .88f)
    if (row is SRow.Header) {
        Text(
            row.label.uppercase(), color = if (Theme.punk) Color.White else Mute, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp,
            modifier = Modifier.padding(start = if (Theme.punk) 6.dp else 18.dp, top = 16.dp, bottom = 4.dp).then(if (Theme.punk) Modifier.slab(false, i).padding(horizontal = 14.dp, vertical = 3.dp) else Modifier),
        )
        return
    }
    if (row is SRow.Note) {
        Text(
            row.label + " : " + row.text, color = Mute, fontSize = 14.sp, lineHeight = 19.sp,
            modifier = Modifier.fillMaxWidth().slab(false, i, Color.White).padding(horizontal = 18.dp, vertical = 12.dp),
        )
        return
    }
    val tap = Modifier.fillMaxWidth().slab(on, i, Color.White).clip(soft(14.dp)).clickable { st.touch(i) }.padding(horizontal = 18.dp, vertical = 12.dp)
    if (row is SRow.Colors) {
        Column(Modifier.fillMaxWidth().slab(on, i, Color.White).clip(soft(14.dp)).clickable { st.touch(i) }.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(row.label, color = labelColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Swatches(st, row, i)
        }
        return
    }
    Row(tap, verticalAlignment = Alignment.CenterVertically) {
        if (row is SRow.Opt) {
            val sel = row.selected()
            Box(Modifier.size(22.dp).border(2.dp, if (sel) (if (Theme.light) (if (on) lk.onRow else Ink) else lk.accent) else Mute, CircleShape), contentAlignment = Alignment.Center) {
                if (sel) Box(Modifier.size(11.dp).background(lk.accent, CircleShape))
            }
            Spacer(Modifier.width(14.dp))
        }
        Text(row.label, color = labelColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        when (row) {
            is SRow.Choice -> Text(
                "‹ ${row.opts.firstOrNull { it.first == row.get() }?.second ?: row.get()} ›", color = if (on) lk.value else Fg, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, modifier = Modifier.padding(start = 10.dp),
            )
            is SRow.Toggle -> {
                val pos by animateFloatAsState(if (row.get()) 1f else 0f, ease(300), label = "tg")
                Box(Modifier.width(44.dp).height(24.dp).inked(CircleShape, 2.dp, 0.dp).background(if (row.get()) (if (Theme.light) Color(0xFF63D471) else lk.accent) else if (Theme.light) Color(0xFFD9DBE4) else Color(0xFF2A3442), CircleShape)) {
                    Box(Modifier.offset(x = 3.dp + 20.dp * pos, y = 3.dp).size(18.dp).background(if (row.get()) OnAccent else Mute, CircleShape))
                }
            }
            is SRow.Level -> LevelBar(st, row, i, on)
            is SRow.Action -> Text(
                row.value() ?: "›", color = if (on) lk.value else Mute, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 300.dp).padding(start = 10.dp),
            )
            else -> {}
        }
    }
}

/** Nuancier : un carré par couleur proposée, plus la roue pour une couleur à soi. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Swatches(st: LauncherState, row: SRow.Colors, rowIndex: Int) {
    val sel = st.colorIndex(row)
    val custom = parseColor(row.get())
    val shape = RoundedCornerShape(9.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        row.opts.forEachIndexed { k, (id, c) ->
            Box(
                Modifier.size(36.dp).clip(shape).background(Color(c)).border(if (k == sel) 3.dp else 1.dp, if (k == sel) Strong else tone(0x55), shape)
                    .clickable { if (st.setSel != rowIndex) st.setSel = rowIndex else row.set(id) },
                contentAlignment = Alignment.Center,
            ) { if (k == sel) KIcon("check", if (Color(c).luminance() > .5f) OnAccent else Color.White, 20.dp) }
        }
        Box(
            Modifier.size(36.dp).clip(shape)
                .background(if (custom != null) SolidColor(Color(custom)) else Brush.sweepGradient(WHEEL))
                .border(if (sel == row.opts.size) 3.dp else 1.dp, if (sel == row.opts.size) Strong else tone(0x55), shape)
                .clickable { if (st.setSel != rowIndex) st.setSel = rowIndex else row.custom() },
            contentAlignment = Alignment.Center,
        ) { KIcon("plus", Color.White, 18.dp) }
    }
}

/**
 * Niveau de 0 à 10 : flèches ‹ › au toucher, ou glisser le doigt sur les barres ; croix gauche / droite à la manette.
 * Comme partout dans les paramètres, le premier toucher sélectionne seulement la ligne.
 */
@Composable
private fun LevelBar(st: LauncherState, row: SRow.Level, i: Int, on: Boolean) {
    val lk = LocalLook.current
    val set by rememberUpdatedState(row.set)
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("‹") { if (!on) st.setSel = i else row.set((row.get() - 1).coerceAtLeast(0)) }
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.pointerInput(i) {
                fun at(x: Float) = ((x / size.width) * 10f + .5f).toInt().coerceIn(0, 10)
                detectTapGestures { o -> if (st.setSel != i) st.setSel = i else set(at(o.x)) }
            }.pointerInput(i) {
                fun at(x: Float) = ((x / size.width) * 10f + .5f).toInt().coerceIn(0, 10)
                detectHorizontalDragGestures(onDragStart = { o -> st.setSel = i; set(at(o.x)) }) { ch, _ -> ch.consume(); set(at(ch.position.x)) }
            }.padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            repeat(10) { k -> Box(Modifier.width(9.dp).height(20.dp).background(if (k < row.get()) (if (Theme.light) (if (on) lk.onRow else Ink) else lk.accent) else if (Theme.light) Ink.copy(alpha = .18f) else Color(0xFF2A3442), RoundedCornerShape(2.dp))) }
        }
        Spacer(Modifier.width(8.dp))
        StepButton("›") { if (!on) st.setSel = i else row.set((row.get() + 1).coerceAtMost(10)) }
    }
}

@Composable
private fun StepButton(t: String, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).inked(CircleShape, 2.dp, 0.dp).clip(CircleShape).background(paper(0x22)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, color = Fg, fontSize = 20.sp, fontWeight = FontWeight.Black)
    }
}

private val WHEEL = listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)

// ===================================================================================
// Roue des couleurs
// ===================================================================================
/** Couleurs prédéfinies au-dessus de la roue (X / Y à la manette pour les parcourir). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaletteRow(st: LauncherState) {
    val cur = st.pickPaletteIndex()
    val shape = RoundedCornerShape(8.dp)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PALETTE.forEachIndexed { k, (_, c) ->
            Box(
                Modifier.size(32.dp).clip(shape).background(Color(c)).border(if (k == cur) 3.dp else 1.dp, if (k == cur) Strong else tone(0x55), shape)
                    .clickable { st.setPickColor(c) },
                contentAlignment = Alignment.Center,
            ) { if (k == cur) KIcon("check", if (Color(c).luminance() > .5f) OnAccent else Color.White, 18.dp) }
        }
    }
}

/** Teinte autour, intensité vers le bord, luminosité en dessous. Doigt ou manette. */
@Composable
internal fun ColorPicker(st: LauncherState, p: ColorPick) {
    val lk = LocalLook.current
    val picked = Color(st.pickedColor())
    Box(Modifier.fillMaxSize().background(Scrim).clickable { st.colorPick = null }, contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.padding(12.dp).inked(soft(22.dp), 3.dp, 7.dp).background(Sheet, soft(22.dp)).clickable(enabled = false) {}.padding(20.dp)) {
            val wheel = min(240f, (if (st.portrait) maxWidth.value else maxHeight.value * .75f)).dp
            val body: @Composable () -> Unit = {
                Canvas(
                    Modifier.size(wheel).pointerInput(Unit) {
                        fun set(o: Offset) {
                            val c = Offset(size.width / 2f, size.height / 2f); val d = o - c
                            st.pickH = ((Math.toDegrees(atan2(d.y, d.x).toDouble()).toFloat() + 360f) % 360f)
                            st.pickS = (hypot(d.x, d.y) / (size.width / 2f)).coerceIn(0f, 1f)
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(); set(down.position); down.consume()
                            drag(down.id) { set(it.position); it.consume() }
                        }
                    },
                ) {
                    val r = size.minDimension / 2
                    drawCircle(Brush.sweepGradient(WHEEL), r)
                    drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), radius = r), r)
                    drawCircle(Color.Black.copy(alpha = 1f - st.pickV), r)
                    val a = Math.toRadians(st.pickH.toDouble())
                    val m = Offset(center.x + (cos(a) * st.pickS * r).toFloat(), center.y + (sin(a) * st.pickS * r).toFloat())
                    drawCircle(Color.White, 11.dp.toPx(), m, style = Stroke(3.dp.toPx()))
                }
            }
            val side: @Composable () -> Unit = {
                Column(Modifier.width(220.dp)) {
                    Box(Modifier.fillMaxWidth().height(60.dp).background(picked, soft(14.dp)))
                    Text(hexColor(st.pickedColor()), color = Mute, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    Spacer(Modifier.height(14.dp))
                    Text("Luminosité", color = Fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    BoxWithConstraints(
                        Modifier.fillMaxWidth().height(28.dp).clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(Color.Black, Color(android.graphics.Color.HSVToColor(floatArrayOf(st.pickH, st.pickS, 1f))))))
                            .pointerInput(Unit) {
                                fun set(o: Offset) { st.pickV = (o.x / size.width).coerceIn(0f, 1f) }
                                awaitEachGesture {
                                    val down = awaitFirstDown(); set(down.position); down.consume()
                                    drag(down.id) { set(it.position); it.consume() }
                                }
                            },
                    ) {
                        Box(Modifier.offset(x = (maxWidth - 24.dp) * st.pickV + 2.dp, y = 2.dp).size(24.dp).border(3.dp, Color.White, CircleShape))
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SmallButton("Annuler", paper(0x22), Fg) { st.colorPick = null }
                        SmallButton("Valider", lk.accent, if (Theme.light) textOn(lk.accent) else OnAccent) { st.colorPick = null; p.ok(st.pickedColor()) }
                    }
                }
            }
            Column {
                Text(p.title, color = Fg, fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Spacer(Modifier.height(12.dp))
                PaletteRow(st)
                Spacer(Modifier.height(14.dp))
                if (st.portrait) Column(horizontalAlignment = Alignment.CenterHorizontally) { body(); Spacer(Modifier.height(16.dp)); side() }
                else Row(verticalAlignment = Alignment.CenterVertically) { body(); Spacer(Modifier.width(26.dp)); side() }
            }
        }
    }
}

// ===================================================================================
// Menus et saisie
// ===================================================================================
@Composable
internal fun MenuOverlay(st: LauncherState, m: Menu) {
    val lk = LocalLook.current
    val list = rememberLazyListState()
    LaunchedEffect(m, st.menuSel) { list.ensureVisible(st.menuSel) }
    Box(Modifier.fillMaxSize().background(if (Theme.punk) mix(Color(st.tint()), Ink, .45f).copy(alpha = .86f) else Scrim).clickable { st.menu = null }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(14.dp).widthIn(max = 480.dp).fillMaxWidth().then(if (Theme.punk) Modifier.graphicsLayer { rotationZ = -2.2f } else Modifier.inked(soft(20.dp), 3.dp, 7.dp).background(Sheet, soft(20.dp))).border(1.dp, if (Theme.light) Color.Transparent else Color(0xFF233041), soft(20.dp))
                .clickable(enabled = false) {}.padding(18.dp),
        ) {
            if (Theme.punk && m.title.length <= 30) CutTitle(m.title, 25, lk.accent) else Text(m.title, color = if (Theme.punk) Color.White else Fg, fontWeight = FontWeight.Bold, fontSize = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.heightIn(max = 440.dp)) {
                ListFrame(list, st.menuSel, soft(12.dp), lk.accent, lk.row(0x22))
                LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(if (Theme.punk) 8.dp else 0.dp), contentPadding = PaddingValues(if (Theme.punk) 7.dp else 0.dp)) {
                    itemsIndexed(m.items) { i, it ->
                        Text(
                            it.label, color = if (i == st.menuSel) lk.onRow else if (Theme.punk) Color.White else Fg.copy(alpha = .88f), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().padding(start = if (Theme.punk && i != st.menuSel) (10 + i % 3 * 7).dp else 0.dp).slab(i == st.menuSel, i).clip(soft(12.dp)).clickable { st.touch(i) }.padding(horizontal = if (Theme.punk) 22.dp else 14.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TextOverlay(st: LauncherState, t: TextDialog) {
    val lk = LocalLook.current
    var value by remember(t) { mutableStateOf(t.initial) }
    val fr = remember { FocusRequester() }
    val start = remember(t) { st.textSubmit }
    LaunchedEffect(t) { try { fr.requestFocus() } catch (_: Exception) {} }
    LaunchedEffect(st.textSubmit) { if (st.textSubmit != start) st.submitText(value) }
    DisposableEffect(t) { onDispose { st.textFocused = false } }
    Box(Modifier.fillMaxSize().background(Scrim), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(14.dp).widthIn(max = 500.dp).fillMaxWidth().inked(soft(20.dp), 3.dp, 7.dp).background(Sheet, soft(20.dp)).padding(22.dp)) {
            Text(t.title, color = Fg, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Spacer(Modifier.height(14.dp))
            BasicTextField(
                value = value, onValueChange = { value = it.take(60) }, singleLine = true,
                textStyle = LocalTextStyle.current.copy(color = Fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(lk.accent),
                modifier = Modifier.fillMaxWidth().focusRequester(fr).onFocusChanged { st.textFocused = it.isFocused }
                    .background(if (Theme.light) Color(0xFFF1F2F7) else Color(0xFF0B0F14), soft(12.dp)).border(2.dp, if (Theme.light) Ink else lk.accent, soft(12.dp)).padding(14.dp),
            )
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Annuler", paper(0x22), Fg) { st.text = null }
                SmallButton("Valider", lk.accent, if (Theme.light) textOn(lk.accent) else OnAccent) { st.submitText(value) }
            }
        }
    }
}

// ===================================================================================
// Sélecteur avec recherche (applis, jeux, consoles, widgets…)
// ===================================================================================
@Composable
internal fun PickerOverlay(st: LauncherState, p: Picker) {
    val lk = LocalLook.current
    val items = st.pickItems()
    val grid = rememberLazyGridState()
    LaunchedEffect(st.pickSel, items.size) { if (items.isNotEmpty()) grid.ensureVisible(st.pickSel.coerceIn(0, items.lastIndex)) }
    Box(Modifier.fillMaxSize().clickable(enabled = false) {}) {
        val accent = LocalLook.current.accent; val tint = Color(st.tint())
        if (Theme.punk) Canvas(Modifier.fillMaxSize()) { comic(tint, accent) } else if (Theme.aero) Canvas(Modifier.fillMaxSize()) { sky(tint) } else Box(Modifier.fillMaxSize().background(Bg))
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = if (st.portrait) 12.dp else 32.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.title, color = Fg, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (p.multi) SmallButton("Terminé", lk.accent, if (Theme.light) textOn(lk.accent) else OnAccent) { st.picker = null }
                else RoundButton("close") { st.picker = null }
            }
            Spacer(Modifier.height(10.dp))
            SearchField(st, st.pickQuery, { st.pickQuery = it; st.pickSel = 0 }, "Rechercher", st.pickSearchRequest)
            Spacer(Modifier.height(8.dp))
            if (items.isEmpty()) {
                Text("Rien ne correspond à « ${st.pickQuery} ».", color = Mute, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp))
                return@Column
            }
            Box(Modifier.weight(1f)) {
                val px = with(LocalDensity.current) { tilePad.toPx() }
                LazyVerticalGrid(GridCells.Fixed(st.pickCols()), state = grid, contentPadding = PaddingValues(bottom = 12.dp)) {
                    itemsIndexed(items, key = { _, it -> it.key }) { i, it ->
                        Tile(it.label, i == st.pickSel, onClick = { st.touch(i) }, onLong = { st.touch(i) }, bg = it.color?.let { c -> Color(c) } ?: Panel) {
                            when {
                                it.app != null -> AppIcon(it.app)
                                it.game != null -> Cover(st, it.game, Modifier.fillMaxSize())
                                it.icon != null -> Image(it.icon, it.label, Modifier.fillMaxSize(.7f), contentScale = ContentScale.Fit)
                                it.color != null -> Text(it.label.take(5), color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1)
                                else -> Text(it.label.take(2), color = Fg, fontWeight = FontWeight.Black, fontSize = 20.sp)
                            }
                            if (it.checked()) Box(
                                Modifier.align(Alignment.TopEnd).padding(5.dp).size(24.dp).background(lk.accent, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { KIcon("check", OnAccent, 16.dp) }
                        }
                    }
                }
                if (!st.searchFocused) GridFrame(grid, st.pickSel, lk.shape, lk.accent, inner = tileArea(px))
            }
            if (st.hints) Hints(st)
        }
    }
}

// ===================================================================================
// Recadrage d'image
// ===================================================================================
/** Lit l'image choisie, réduite à ~2048 px au plus. */
private fun decodeForCrop(ctx: android.content.Context, job: CropJob): Bitmap? = try {
    val cr = ctx.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    cr.openInputStream(job.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0) null else {
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2048) sample *= 2
        cr.openInputStream(job.uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
    }
} catch (_: Exception) { null }

/**
 * Cadre fixe au format voulu ; l'image se déplace et se zoome dessous (doigt : glisser et pincer,
 * manette : croix et L / R). « Image entière » garde l'image sans la couper.
 */
@Composable
internal fun CropOverlay(st: LauncherState, job: CropJob) {
    val lk = LocalLook.current
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, job) { value = withContext(Dispatchers.IO) { decodeForCrop(ctx, job) } }
    var zoom by remember(job) { mutableFloatStateOf(1f) }
    var ox by remember(job) { mutableFloatStateOf(0f) }
    var oy by remember(job) { mutableFloatStateOf(0f) }
    var area by remember { mutableStateOf(IntSize.Zero) }

    var rot by remember(job) { mutableIntStateOf(0) }
    // Image tournée par quarts de tour ; tout le cadrage se fait sur elle.
    val b = remember(bmp, rot) {
        bmp?.let { src -> if (rot == 0) src else Bitmap.createBitmap(src, 0, 0, src.width, src.height, android.graphics.Matrix().apply { postRotate(rot * 90f) }, true) }
    }
    fun rotate(d: Int) { rot = (rot + d + 4) % 4; ox = 0f; oy = 0f; zoom = 1f }
    // Géométrie : cadre centré, image qui le couvre toujours.
    fun frame(): Rect {
        val w = area.width.toFloat(); val h = area.height.toFloat()
        val fw = min(w * .82f, h * .82f * job.ratio); val fh = fw / job.ratio
        return Rect((w - fw) / 2, (h - fh) / 2, (w + fw) / 2, (h + fh) / 2)
    }
    fun scale(): Float {
        val bb = b ?: return 1f
        val f = frame()
        return max(f.width / bb.width, f.height / bb.height) * zoom
    }
    fun clamp() {
        val bb = b ?: return
        val f = frame(); val s = scale()
        val mx = ((bb.width * s - f.width) / 2).coerceAtLeast(0f)
        val my = ((bb.height * s - f.height) / 2).coerceAtLeast(0f)
        ox = ox.coerceIn(-mx, mx); oy = oy.coerceIn(-my, my)
    }
    fun validate() {
        val bb = b ?: run { st.crop = null; return }
        val f = frame(); val s = scale()
        val left = area.width / 2f + ox - bb.width * s / 2
        val top = area.height / 2f + oy - bb.height * s / 2
        val cw = (f.width / s).roundToInt().coerceIn(1, bb.width)
        val ch = (f.height / s).roundToInt().coerceIn(1, bb.height)
        val bx = ((f.left - left) / s).roundToInt().coerceIn(0, bb.width - cw)
        val by = ((f.top - top) / s).roundToInt().coerceIn(0, bb.height - ch)
        val out = Bitmap.createBitmap(bb, bx, by, cw, ch)
        val maxSide = if (job.key.startsWith("bg:")) 1600 else 720
        val k = min(1f, maxSide.toFloat() / max(cw, ch))
        st.finishCrop(if (k < 1f) Bitmap.createScaledBitmap(out, (cw * k).roundToInt().coerceAtLeast(1), (ch * k).roundToInt().coerceAtLeast(1), true) else out)
    }
    fun whole() {
        val bb = b
        if (rot == 0 || bb == null) { st.finishCrop(null); return }
        val maxSide = if (job.key.startsWith("bg:")) 1600 else 720
        val k = min(1f, maxSide.toFloat() / max(bb.width, bb.height))
        st.finishCrop(Bitmap.createScaledBitmap(bb, (bb.width * k).roundToInt().coerceAtLeast(1), (bb.height * k).roundToInt().coerceAtLeast(1), true))
    }
    // Manette : joystick gauche pour déplacer, joystick droit (haut / bas) pour dézoomer / zoomer,
    // croix gauche / droite ou L / R pour pivoter, croix haut / bas pour zoomer sans joystick droit.
    DisposableEffect(job, b, area) {
        st.cropInput = { a ->
            when (a) {
                Act.LEFT, Act.L -> rotate(-1)
                Act.RIGHT, Act.R -> rotate(1)
                Act.UP -> zoom = (zoom / 1.15f).coerceAtLeast(1f)
                Act.DOWN -> zoom = (zoom * 1.15f).coerceAtMost(6f)
                Act.A, Act.START -> validate()
                Act.X -> whole()
                else -> {}
            }
            clamp()
        }
        onDispose { st.cropInput = null }
    }
    LaunchedEffect(job) {
        st.stickL = Offset.Zero; st.stickR = Offset.Zero
        var last = 0L
        while (true) withFrameNanos { t ->
            val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(.05f)
            last = t
            val l = st.stickL; val r = st.stickR
            fun dz(v: Float) = if (kotlin.math.abs(v) < .18f) 0f else v
            val speed = 900f * dt
            if (dz(l.x) != 0f || dz(l.y) != 0f) { ox -= dz(l.x) * speed; oy -= dz(l.y) * speed }
            if (dz(r.y) != 0f) zoom = (zoom * (1f + dz(r.y) * 1.6f * dt)).coerceIn(1f, 6f)
            if (dz(l.x) != 0f || dz(l.y) != 0f || dz(r.y) != 0f) clamp()
        }
    }
    val image = remember(b) { b?.asImageBitmap() }
    Box(Modifier.fillMaxSize().background(Bg).clickable(enabled = false) {}) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            Text(job.title, color = Fg, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(
                "Doigt : glisser et pincer. Manette : joystick gauche pour déplacer, joystick droit pour zoomer, croix ou L / R pour pivoter.",
                color = Mute, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.weight(1f).fillMaxWidth().clip(soft(12.dp)).onSizeChanged { area = it }
                    .pointerInput(job, b) {
                        detectTransformGestures { _, pan, z, _ ->
                            zoom = (zoom * z).coerceIn(1f, 6f); ox += pan.x; oy += pan.y; clamp()
                        }
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val img = image ?: return@Canvas
                    val f = frame(); val s = scale()
                    val dw = img.width * s; val dh = img.height * s
                    val left = size.width / 2 + ox - dw / 2; val top = size.height / 2 + oy - dh / 2
                    drawImage(img, dstOffset = androidx.compose.ui.unit.IntOffset(left.roundToInt(), top.roundToInt()), dstSize = IntSize(dw.roundToInt(), dh.roundToInt()))
                    val hole = Path().apply {
                        if (job.round) addOval(f) else addRoundRect(androidx.compose.ui.geometry.RoundRect(f, CornerRadius(8.dp.toPx())))
                    }
                    clipPath(hole, ClipOp.Difference) { drawRect(Color(0xB3000000)) }
                    if (job.round) drawOval(Color.White, f.topLeft, Size(f.width, f.height), style = Stroke(2.dp.toPx()))
                    else drawRoundRect(Color.White, f.topLeft, Size(f.width, f.height), CornerRadius(8.dp.toPx()), style = Stroke(2.dp.toPx()))
                }
                if (b == null) Text("Chargement de l'image…", color = Mute, fontSize = 15.sp, modifier = Modifier.align(Alignment.Center))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                SmallButton("Annuler", paper(0x22), Fg) { st.crop = null }
                SmallButton("Pivoter à gauche", paper(0x22), Fg) { rotate(-1) }
                SmallButton("Pivoter à droite", paper(0x22), Fg) { rotate(1) }
                Spacer(Modifier.weight(1f))
                SmallButton("Image entière", paper(0x22), Fg) { whole() }
                SmallButton("Valider", lk.accent, if (Theme.light) textOn(lk.accent) else OnAccent) { validate() }
            }
        }
    }
}

// ===================================================================================
// Reconfiguration des touches
// ===================================================================================
/** Une action à la fois : on appuie sur la touche voulue ; les icônes à l'écran suivent ensuite. */
@Composable
internal fun RemapOverlay(st: LauncherState, step: Int) {
    val lk = LocalLook.current
    val (role, label) = REMAP_ROLES[step]
    Box(Modifier.fillMaxSize().background(Scrim).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(14.dp).widthIn(max = 520.dp).fillMaxWidth().inked(soft(20.dp), 3.dp, 7.dp).background(Sheet, soft(20.dp)).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Reconfigurer les touches · ${step + 1} / ${REMAP_ROLES.size}", color = Mute, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Text("Appuyez sur la touche pour :", color = Fg, fontSize = 17.sp)
            Text(label, color = if (Theme.light) Ink else lk.accent, fontSize = 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Text("Actuellement : ${keyName(st.keyFor(role))}", color = Mute, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            if (st.remapDraft.isNotEmpty()) Text(
                st.remapDraft.entries.joinToString("   ") { (r, c) -> "${r.uppercase()} → ${keyName(c)}" },
                color = Mute, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp),
            )
            Text("Retour du téléphone : annuler", color = Mute.copy(alpha = .7f), fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallButton("Annuler", paper(0x22), Fg) { st.remapStep = null }
                SmallButton("Garder la touche actuelle", paper(0x22), Fg) { st.skipRemap() }
            }
        }
    }
}
