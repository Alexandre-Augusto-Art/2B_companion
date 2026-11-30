package br.offgr1d.companion.knowledge

import br.offgr1d.companion.chat.Tool

/**
 * Ferramenta do site, lida de data/tools.json: a aba TOOLS se monta com esta lista, sem precisar de app novo.
 * @param url página no site (ou outro endereço https)
 * @param tool quando a 2B responde sozinha na conversa
 * @param color cor do destaque, em ARGB
 * @param motif desenho de fundo do bloco
 */
class SiteTool(
    val id: String,
    val title: String,
    val url: String,
    val about: String = "",
    val glyph: String = title.filter { it.isLetterOrDigit() }.take(5),
    val code: String = title.filter { it.isLetterOrDigit() }.take(2),
    val color: Long? = null,
    val motif: String? = null,
    val tool: Tool? = null,
)
