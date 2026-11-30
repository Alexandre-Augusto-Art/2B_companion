package br.offgr1d.companion.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.offgr1d.companion.chat.Companion2B
import br.offgr1d.companion.chat.Media
import br.offgr1d.companion.chat.Tool
import br.offgr1d.companion.chat.Toolbox
import br.offgr1d.companion.chat.UiState
import br.offgr1d.companion.knowledge.brDate
import br.offgr1d.companion.knowledge.todayBR
import br.offgr1d.companion.screen.Attachment

/**
 * Página de uma ferramenta dentro da aba TOOLS: o conteúdo aparece aqui, sem ir para a conversa.
 * Na conversa, só quando a pessoa pede por lá.
 */
@Composable
internal fun ToolPage(tool: Tool, app: Companion2B, state: UiState, platform: PlatformActions, site: String?) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tool.feed != null) Action(if (state.status.isEmpty()) "ATUALIZAR" else state.status.uppercase(), Palette.Cyan, state.status.isEmpty()) { app.updateContent() }
        site?.let { url -> Action("ABRIR NO SITE", Palette.Text) { platform.openUrl(url) } }
    }
    when (tool) {
        Tool.NEWS -> News(app, state, platform)
        Tool.QUOTE -> Quotes(state)
        Tool.ACTS -> Acts(app, state, platform)
        Tool.GEAR -> Gear(state, platform)
        Tool.TOOLS -> {}
    }
}

@Composable
private fun Label(text: String, color: Color = Palette.Green, size: Int = 13) =
    Text(text, color = color, fontSize = size.sp, fontFamily = FontFamily.Monospace)

@Composable
private fun Action(label: String, color: Color, enabled: Boolean = true, onClick: () -> Unit) = Box(
    Modifier.border(1.dp, if (enabled) color else Palette.Line, RoundedCornerShape(6.dp))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
) { Label(label, if (enabled) color else Palette.Dim, 12) }

@Composable
private fun Link(label: String, url: String, platform: PlatformActions) =
    Box(Modifier.fillMaxWidth().clickable(role = Role.Button) { platform.openUrl(url) }.padding(vertical = 6.dp)) { Label(label, Palette.Cyan, 12) }

private fun day(date: String?): String = when (date) {
    null -> ""
    todayBR().toString() -> "HOJE"
    else -> brDate(date)
}

@Composable
private fun Empty() = Text("Ainda não baixei isso do site. Toque em ATUALIZAR.", color = Palette.Dim)

@Composable
private fun ColumnScope.News(app: Companion2B, state: UiState, platform: PlatformActions) {
    val all = state.daily.reflections
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val r = all.firstOrNull { it.id == picked } ?: all.firstOrNull() ?: return Empty()
    Label("W4K3 PR0T0C0L · ${day(r.date)}", Palette.Dim, 11)
    Text(r.title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
    r.video?.let { MediaView(Media(Attachment.VIDEO, url = it, posterUrl = r.poster), app, platform) }
    r.newsTitle?.let { t ->
        val link = r.newsLink
        if (link != null) Link("A notícia por trás: $t (${r.newsSource ?: "fonte"})", link, platform)
        else Text("A notícia por trás: $t (${r.newsSource ?: "fonte no site"})", color = Palette.Dim, fontSize = 13.sp)
    }
    SelectionContainer { Text(r.content.ifBlank { r.excerpt }, fontSize = 15.sp, lineHeight = 22.sp) }
    Text("A reflexão é opinião e usa ficção como metáfora.", color = Palette.Dim, fontSize = 12.sp)
    val others = all.filter { it.id != r.id }.take(6)
    if (others.isNotEmpty()) {
        Label("ANTES")
        others.forEach { o ->
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { picked = o.id }.padding(vertical = 4.dp)) {
                Label(day(o.date), Palette.Dim, 11)
                Text(o.title, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun ColumnScope.Quotes(state: UiState) {
    val all = state.daily.quotes
    val q = all.firstOrNull() ?: return Empty()
    Label("MENSAGEM DO DIA · ${day(q.date)}", Palette.Dim, 11)
    SelectionContainer { Text("\"${q.content}\"", fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold) }
    q.author?.let { Text(it, color = Palette.Dim, fontSize = 14.sp) }
    val others = all.drop(1).take(6)
    if (others.isNotEmpty()) {
        Label("ANTES")
        others.forEach { o ->
            Column {
                Label(day(o.date), Palette.Dim, 11)
                Text("\"${o.content}\"${o.author?.let { " · $it" }.orEmpty()}", fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun ColumnScope.Acts(app: Companion2B, state: UiState, platform: PlatformActions) {
    val d = state.daily
    if (d.acts.isEmpty()) return Empty()
    val mine = state.settings.alertUfs
    var onlyMine by rememberSaveable { mutableStateOf(mine.isNotEmpty()) }
    val today = todayBR()
    val ufs = if (onlyMine) mine else emptyList()
    val acts = remember(d, ufs) { d.upcoming(ufs, today) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (mine.isNotEmpty()) Action("MEU ESTADO: ${mine.sorted().joinToString(", ")}", if (onlyMine) Palette.Green else Palette.Dim) { onlyMine = true }
        Action("TODOS", if (!onlyMine) Palette.Green else Palette.Dim) { onlyMine = false }
    }
    if (mine.isEmpty()) Text("Escolha seu estado em OTHERS › AJUSTES para filtrar.", color = Palette.Dim, fontSize = 12.sp)
    if (acts.isEmpty()) Text("Nenhum ato convocado na lista${if (onlyMine) " no seu estado" else ""}.", color = Palette.Dim)
    acts.take(30).forEach { a ->
        Column(Modifier.fillMaxWidth().border(1.dp, Palette.Line, RoundedCornerShape(8.dp)).padding(10.dp)) {
            Label("${a.place()} · ${a.whenText(today)}", if (a.date == today.toString()) Palette.Yellow else Palette.Text, 12)
            Text(a.title, fontSize = 14.sp)
            a.url?.let { Link("Fonte: ${a.source ?: "ver"}", it, platform) }
        }
    }
    if (acts.size > 30) Text("Tem mais ${acts.size - 30} no site.", color = Palette.Dim, fontSize = 13.sp)
    Text("A lista vem das notícias e pode faltar algo. Confirme data e local na fonte antes de ir.", color = Palette.Dim, fontSize = 12.sp)
}

@Composable
private fun ColumnScope.Gear(state: UiState, platform: PlatformActions) {
    val a = remember { Toolbox.answer(Tool.GEAR, "", state.daily, emptyList(), emptyList(), todayBR(), false) }
    SelectionContainer { Text(a.text, fontSize = 15.sp, lineHeight = 22.sp) }
    a.sources.forEach { s -> s.url?.let { Link(s.title, it, platform) } }
}
