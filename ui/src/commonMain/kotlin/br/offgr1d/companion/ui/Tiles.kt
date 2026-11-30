package br.offgr1d.companion.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.offgr1d.companion.chat.Tool
import br.offgr1d.companion.knowledge.SiteTool
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Desenho de fundo de cada bloco, em pontilhado. */
enum class Motif { ORBS, RINGS, STRIPES, WAVES, FLOOR, RAYS, STATIC }

/**
 * Um bloco da grade. [tool] pergunta à 2B na conversa; sem ele, [page] abre no navegador.
 * [glyph] é o texto grande desenhado na arte, [code] o do ícone na barra.
 */
class Tile(
    val title: String,
    val glyph: String,
    val code: String,
    val accent: Color,
    val motif: Motif,
    val page: String? = null,
    val tool: Tool? = null,
    val about: String = "",
)

/** Bloco de uma ferramenta lida do site. Cor e desenho que faltarem saem do id, sempre os mesmos. */
fun SiteTool.tile(): Tile {
    val motif = Motif.entries.firstOrNull { it.name.equals(motif, ignoreCase = true) } ?: Motif.entries[Math.floorMod(id.hashCode(), Motif.entries.size)]
    val accent = color?.let { Color(it.toInt()) } ?: ACCENTS[Math.floorMod(id.hashCode(), ACCENTS.size)]
    return Tile(title, glyph, code, accent, motif, url, tool, about)
}

private val ACCENTS = listOf(Color(0xFF00FF84), Color(0xFF22D3EE), Color(0xFFF43F5E), Color(0xFFFACC15), Color(0xFFD946EF), Color(0xFFFF6B00))

private val BAYER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
private val Ink = Color(0xFFD8D8D8)
private val Void = Color(0xFF0B0B0C)
private val TilePanel = Color(0xFF47474B)
private val TileLabel = Color(0xFFE4E4E4)
private val Magenta = Color(0xFFD946EF)

/** Arte em pontilhado (Bayer 4x4), feita uma vez por bloco. Mesmo título, mesma arte. */
fun ditherArt(seed: Int, motif: Motif, accent: Color, w: Int = 96, h: Int = 54): ImageBitmap {
    val rnd = Random(seed)
    val orbs = List(7) { Triple(rnd.nextFloat() * w, rnd.nextFloat() * h, 5f + rnd.nextFloat() * 11f) }
    val cx = w * (0.3f + rnd.nextFloat() * 0.4f)
    val cy = h * (0.3f + rnd.nextFloat() * 0.4f)
    val k = 0.35f + rnd.nextFloat() * 0.3f
    val phase = (seed % 7).toFloat()
    fun field(x: Float, y: Float): Float {
        val d = hypot(x - cx, y - cy)
        return when (motif) {
            Motif.ORBS -> orbs.maxOf { (ox, oy, r) ->
                val q = hypot(x - ox, y - oy) / r
                if (q >= 1f) 0f else {
                    val pupil = hypot(x - ox - r * 0.15f, y - oy) / (r * 0.35f)
                    if (pupil < 1f) 0.05f else sqrt(1 - q * q) * (1.1f - 0.5f * hypot(x - ox + r * 0.4f, y - oy + r * 0.4f) / r)
                }
            }
            Motif.RINGS -> 0.5f + 0.5f * sin(d * k * 1.6f) * (1f - d / (w * 0.8f)).coerceAtLeast(0f)
            Motif.STRIPES -> 0.5f + 0.45f * sin((x + y * 1.7f) * k * 0.7f) + (rnd.nextFloat() - 0.5f) * 0.25f
            Motif.WAVES -> 0.5f + 0.5f * sin(x * k * 0.5f + 3f * sin(y * 0.18f + phase)) * (y / h)
            Motif.FLOOR -> {
                val horizon = h * 0.35f
                if (y < horizon) 0.1f + 0.2f * (1 - y / horizon) else {
                    val z = (y - horizon + 1) / (h - horizon)
                    val gx = abs(((x - w / 2f) / z * 0.12f) % 1f)
                    val gy = abs((1f / z * 2f) % 1f)
                    if (gx < 0.12f || gy < 0.15f) 0.9f else 0.15f * z
                }
            }
            Motif.RAYS -> {
                val a = atan2(y - cy, x - cx)
                (0.5f + 0.5f * cos(a * 9f + phase)) * (1f - d / w).coerceAtLeast(0f) + 0.1f
            }
            Motif.STATIC -> (if (sin(y * 0.9f + phase) > 0.6f) 0.8f else 0.25f) + (rnd.nextFloat() - 0.5f) * 0.6f
        }
    }
    val img = ImageBitmap(w, h)
    val canvas = androidx.compose.ui.graphics.Canvas(img)
    val paint = Paint()
    val glow = accent.copy(alpha = 0.8f)
    val dim = accent.copy(alpha = 0.35f)
    for (y in 0 until h) for (x in 0 until w) {
        // Mais escuro no meio, onde vai o texto grande.
        val center = 1f - 0.35f * (1f - (abs(y - h / 2f) / (h / 2f))).coerceIn(0f, 1f) * (1f - abs(x - w / 2f) / (w / 2f)).coerceIn(0f, 1f)
        val v = (field(x + 0.5f, y + 0.5f) * 0.85f * center).coerceIn(0f, 1f)
        val t = (BAYER[(y % 4) * 4 + x % 4] + 0.5f) / 16f
        // Mancha de cor perto do centro, como tinta borrifada sobre a foto.
        val tint = hypot(x - cx, y - cy) < w * 0.24f && (x * 7 + y * 13 + seed).mod(4) == 0
        paint.color = when {
            v > t && tint -> glow
            v > t -> Ink
            tint && v > t * 0.5f -> dim
            else -> Void
        }
        canvas.drawRect(x.toFloat(), y.toFloat(), x + 1f, y + 1f, paint)
    }
    return img
}

/** Bloco no estilo de painel de app hacker: arte pontilhada em cima, barra cinza com ícone e nome embaixo. */
@Composable
fun TileCard(tile: Tile, index: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val art = remember(tile.title) { ditherArt(tile.title.hashCode(), tile.motif, tile.accent) }
    val measurer = rememberTextMeasurer()
    // Leve desalinho entre os blocos, como cartões colados à mão.
    val tilt = ((index * 37) % 5 - 2) * 0.35f
    val shift = ((index * 53) % 5 - 2).dp
    Column(
        modifier.offset(x = shift).graphicsLayer { rotationZ = tilt }
            .clip(RoundedCornerShape(4.dp)).background(TilePanel)
            .border(1.dp, Color(0xFF5E5E62), RoundedCornerShape(4.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${tile.title}. ${tile.about}" }
            .padding(5.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(2.dp))) {
            Canvas(Modifier.fillMaxSize()) {
                drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None)
                val base = size.height * 0.42f
                val laid = measurer.measure(tile.glyph, TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = base.toSp()))
                val scale = minOf(1f, size.width * 0.9f / laid.size.width)
                val fitted = if (scale < 1f) measurer.measure(tile.glyph, TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Black, fontSize = (base * scale).toSp())) else laid
                val at = Offset((size.width - fitted.size.width) / 2, (size.height - fitted.size.height) / 2)
                val jitter = size.height * 0.025f
                val pad = size.height * 0.06f
                drawRect(Color(0x8C000000), at - Offset(pad * 2, pad), Size(fitted.size.width + pad * 4, fitted.size.height + pad * 2))
                drawText(fitted, Color(0xFFFF2D55).copy(alpha = 0.55f), at + Offset(-jitter, 0f))
                drawText(fitted, Color(0xFF22D3EE).copy(alpha = 0.55f), at + Offset(jitter, jitter * 0.5f))
                drawText(fitted, tile.accent, at)
            }
            val badge = if (tile.tool != null) "APP" else if (tile.page != null) "SITE" else null
            if (badge != null) Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).background(Color(0xCC000000), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
            ) { Text(badge, color = if (tile.tool != null) Palette.Green else TileLabel, fontSize = 9.sp, fontFamily = FontFamily.Monospace) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            TileIcon(tile.code)
            Text(
                tile.title, color = TileLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, letterSpacing = 0.3.sp,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
private fun TileIcon(code: String) = Box(
    Modifier.size(22.dp).border(1.5.dp, TileLabel, RoundedCornerShape(5.dp)),
    contentAlignment = Alignment.Center,
) { Text(code, color = TileLabel, fontSize = 8.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }

/** Grade de 2 colunas no celular, 3 em tela larga. */
@Composable
fun TileGrid(tiles: List<Tile>, onClick: (Tile) -> Unit, header: @Composable ColumnScope.() -> Unit = {}) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val cols = if (maxWidth > 700.dp) 3 else 2
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        header()
        tiles.chunked(cols).forEachIndexed { r, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEachIndexed { c, t -> TileCard(t, r * cols + c, { onClick(t) }, Modifier.weight(1f)) }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** Topo da aba de ferramentas: contador e barra de sinal em cima, a 2B no meio de um fundo pontilhado. */
@Composable
fun SignalHeader(count: Int, fresh: Float, caption: String, onClick: () -> Unit, face: @Composable (Modifier) -> Unit) {
    val back = remember { ditherArt(2_000_002, Motif.RAYS, Palette.Green, 120, 50) }
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Sinal do site: $caption. Toque para atualizar." }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$count/$count", color = Magenta, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.width(8.dp))
            Text("◉◉◉", color = TileLabel, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text("T00LS", color = Magenta, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
        Canvas(Modifier.fillMaxWidth().height(14.dp).padding(top = 3.dp)) {
            drawRect(Color(0xFF1A1A1A))
            drawRect(Palette.Green, size = Size(size.width * fresh.coerceIn(0f, 1f), size.height))
            drawRect(Color(0xFF6B6B6B), style = Stroke(1.dp.toPx()))
        }
        Text(caption, color = Palette.Dim, fontSize = 11.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 2.dp))
        Box(Modifier.fillMaxWidth().height(130.dp).padding(top = 6.dp).clip(RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawImage(back, IntOffset.Zero, IntSize(back.width, back.height), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.None)
                drawRect(Color(0x99000000))
            }
            face(Modifier.size(140.dp, 113.dp))
        }
    }
}
