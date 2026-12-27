package com.kapsul.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Petites icônes dessinées (pas de police d'emoji, rendu identique sur toutes les consoles).
 * Noms : home, pad, apps, gear, display, theme, games, sound, dual, system, plus, back, search, close, check.
 */
@Composable
fun KIcon(name: String, color: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { drawIcon(name, color) }
}

private fun DrawScope.line(w: Float) = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

fun DrawScope.drawIcon(name: String, c: Color) {
    val s = size.minDimension
    val w = s * .09f
    fun p(x: Float, y: Float) = Offset(x * s, y * s)
    when (name) {
        "home" -> {
            val roof = Path().apply { moveTo(.1f * s, .5f * s); lineTo(.5f * s, .14f * s); lineTo(.9f * s, .5f * s) }
            drawPath(roof, c, style = line(w))
            val body = Path().apply {
                moveTo(.22f * s, .44f * s); lineTo(.22f * s, .86f * s); lineTo(.42f * s, .86f * s); lineTo(.42f * s, .64f * s)
                lineTo(.58f * s, .64f * s); lineTo(.58f * s, .86f * s); lineTo(.78f * s, .86f * s); lineTo(.78f * s, .44f * s)
            }
            drawPath(body, c, style = line(w))
        }
        "pad", "games" -> {
            drawRoundRect(c, p(.06f, .26f), Size(.88f * s, .5f * s), CornerRadius(.25f * s), style = line(w))
            drawLine(c, p(.27f, .4f), p(.27f, .62f), w, StrokeCap.Round)
            drawLine(c, p(.16f, .51f), p(.38f, .51f), w, StrokeCap.Round)
            drawCircle(c, .055f * s, p(.68f, .43f))
            drawCircle(c, .055f * s, p(.79f, .57f))
        }
        "apps" -> drawRoundRect(c, p(.16f, .16f), Size(.68f * s, .68f * s), CornerRadius(.17f * s), style = line(w))
        "gear" -> {
            val center = p(.5f, .5f)
            val teeth = 8
            val path = Path()
            for (i in 0 until teeth * 2) {
                val a = i * PI / teeth
                val r = if (i % 2 == 0) .44f * s else .33f * s
                val half = PI / teeth / 2
                val x1 = center.x + (r * cos(a - half)).toFloat(); val y1 = center.y + (r * sin(a - half)).toFloat()
                val x2 = center.x + (r * cos(a + half)).toFloat(); val y2 = center.y + (r * sin(a + half)).toFloat()
                if (i == 0) path.moveTo(x1, y1) else path.lineTo(x1, y1)
                path.lineTo(x2, y2)
            }
            path.close()
            path.addOval(androidx.compose.ui.geometry.Rect(center, .14f * s))
            path.fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
            drawPath(path, c)
        }
        "display" -> {
            drawRoundRect(c, p(.1f, .18f), Size(.8f * s, .52f * s), CornerRadius(.06f * s), style = line(w))
            drawLine(c, p(.5f, .7f), p(.5f, .84f), w, StrokeCap.Round)
            drawLine(c, p(.32f, .84f), p(.68f, .84f), w, StrokeCap.Round)
        }
        "theme" -> {
            drawCircle(c, .38f * s, p(.5f, .5f), style = line(w))
            drawCircle(c, .07f * s, p(.36f, .36f))
            drawCircle(c, .07f * s, p(.6f, .32f))
            drawCircle(c, .07f * s, p(.68f, .54f))
            drawCircle(c, .09f * s, p(.4f, .64f))
        }
        "sound" -> {
            val sp = Path().apply {
                moveTo(.12f * s, .4f * s); lineTo(.3f * s, .4f * s); lineTo(.5f * s, .2f * s); lineTo(.5f * s, .8f * s)
                lineTo(.3f * s, .6f * s); lineTo(.12f * s, .6f * s); close()
            }
            drawPath(sp, c, style = line(w))
            drawArc(c, -45f, 90f, false, p(.48f, .32f), Size(.26f * s, .36f * s), style = line(w))
            drawArc(c, -50f, 100f, false, p(.5f, .18f), Size(.4f * s, .64f * s), style = line(w))
        }
        "dual" -> {
            drawRoundRect(c, p(.2f, .08f), Size(.6f * s, .38f * s), CornerRadius(.05f * s), style = line(w))
            drawRoundRect(c, p(.2f, .54f), Size(.6f * s, .38f * s), CornerRadius(.05f * s), style = line(w))
        }
        "system" -> {
            drawCircle(c, .4f * s, p(.5f, .5f), style = line(w))
            drawLine(c, p(.5f, .46f), p(.5f, .72f), w, StrokeCap.Round)
            drawCircle(c, .055f * s, p(.5f, .31f))
        }
        "plus" -> {
            drawLine(c, p(.5f, .18f), p(.5f, .82f), w * 1.2f, StrokeCap.Round)
            drawLine(c, p(.18f, .5f), p(.82f, .5f), w * 1.2f, StrokeCap.Round)
        }
        "back" -> {
            val b = Path().apply { moveTo(.6f * s, .2f * s); lineTo(.3f * s, .5f * s); lineTo(.6f * s, .8f * s) }
            drawPath(b, c, style = line(w * 1.1f))
        }
        "search" -> {
            drawCircle(c, .26f * s, p(.43f, .43f), style = line(w))
            drawLine(c, p(.62f, .62f), p(.84f, .84f), w * 1.1f, StrokeCap.Round)
        }
        "close" -> {
            drawLine(c, p(.24f, .24f), p(.76f, .76f), w * 1.1f, StrokeCap.Round)
            drawLine(c, p(.76f, .24f), p(.24f, .76f), w * 1.1f, StrokeCap.Round)
        }
        "check" -> {
            val k = Path().apply { moveTo(.2f * s, .52f * s); lineTo(.42f * s, .74f * s); lineTo(.82f * s, .3f * s) }
            drawPath(k, c, style = line(w * 1.3f))
        }
    }
}
