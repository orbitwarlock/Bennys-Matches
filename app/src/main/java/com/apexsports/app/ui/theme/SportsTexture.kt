package com.apexsports.app.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.apexsports.app.domain.model.SportsTextureStyle

/**
 * Ultra-lightweight vector sports textures drawn once via drawWithCache.
 * Zero bitmaps, zero blur shaders, zero per-frame allocations — smooth 60fps on Onn 4K TV boxes.
 */
fun Modifier.sportsTextureOverlay(style: SportsTextureStyle): Modifier {
    if (style == SportsTextureStyle.NONE) return this
    return this.drawWithCache {
        val w = size.width
        val h = size.height
        val lineCol = Color.White.copy(alpha = 0.055f)
        val stripeCol = Color.White.copy(alpha = 0.032f)
        val stroke = Stroke(width = 2.2f)

        val diamondPath = if (style == SportsTextureStyle.BASEBALL_DIAMOND) {
            Path().apply {
                val cx = w * 0.72f
                val cy = h * 0.56f
                val r = minOf(w, h) * 0.42f
                moveTo(cx, cy - r)
                lineTo(cx + r, cy)
                lineTo(cx, cy + r)
                lineTo(cx - r, cy)
                close()
            }
        } else null

        onDrawBehind {
            when (style) {
                SportsTextureStyle.SOCCER_PITCH -> {
                    val stripeCount = 8
                    val sw = w / stripeCount
                    for (i in 0 until stripeCount step 2) {
                        drawRect(stripeCol, Offset(i * sw, 0f), Size(sw, h))
                    }
                    // Halfway line & center circle
                    drawLine(lineCol, Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 2.2f)
                    drawCircle(lineCol, radius = minOf(w, h) * 0.24f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                }

                SportsTextureStyle.BASKETBALL_COURT -> {
                    // Subtle hardwood plank lines
                    val plankCount = 12
                    val ph = h / plankCount
                    for (i in 1 until plankCount) {
                        drawLine(stripeCol, Offset(0f, i * ph), Offset(w, i * ph), strokeWidth = 1.2f)
                    }
                    // Center court circle & right 3pt arc
                    val cr = minOf(w, h) * 0.22f
                    drawCircle(lineCol, radius = cr, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                    drawCircle(lineCol, radius = minOf(w, h) * 0.52f, center = Offset(w * 1.02f, h * 0.5f), style = stroke)
                }

                SportsTextureStyle.FOOTBALL_GRIDIRON -> {
                    // Yard lines + subtle hash marks
                    val lines = 10
                    val step = w / lines
                    for (i in 1 until lines) {
                        val x = i * step
                        drawLine(lineCol, Offset(x, 0f), Offset(x, h), strokeWidth = 1.8f)
                        drawLine(lineCol, Offset(x - 6f, h * 0.36f), Offset(x + 6f, h * 0.36f), strokeWidth = 1.6f)
                        drawLine(lineCol, Offset(x - 6f, h * 0.64f), Offset(x + 6f, h * 0.64f), strokeWidth = 1.6f)
                    }
                }

                SportsTextureStyle.BASEBALL_DIAMOND -> {
                    diamondPath?.let { drawPath(it, lineCol, style = stroke) }
                    drawCircle(
                        color = stripeCol,
                        radius = minOf(w, h) * 0.56f,
                        center = Offset(w * 0.72f, h * 0.56f),
                        style = Stroke(width = 3f)
                    )
                }

                SportsTextureStyle.HOCKEY_RINK -> {
                    // Faint ice blue lines + center red-ish line + faceoff circles
                    drawLine(Color(0x1438BDF8), Offset(w * 0.33f, 0f), Offset(w * 0.33f, h), strokeWidth = 6f)
                    drawLine(Color(0x1438BDF8), Offset(w * 0.67f, 0f), Offset(w * 0.67f, h), strokeWidth = 6f)
                    drawLine(Color(0x14F87171), Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 5f)
                    val fr = minOf(w, h) * 0.16f
                    drawCircle(lineCol, radius = fr, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
                }

                SportsTextureStyle.STADIUM_RAYS -> {
                    // Diagonal stadium floodlight streaks
                    for (i in -2..6) {
                        val xStart = w * (i * 0.22f)
                        drawLine(
                            color = stripeCol,
                            start = Offset(xStart, 0f),
                            end = Offset(xStart + h * 0.45f, h),
                            strokeWidth = 36f
                        )
                    }
                }

                SportsTextureStyle.NONE -> Unit
            }
        }
    }
}
