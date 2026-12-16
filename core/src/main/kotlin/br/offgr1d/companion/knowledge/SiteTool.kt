package br.offgr1d.companion.knowledge

import br.offgr1d.companion.chat.Tool

/**
 * Ferramenta do site, lida de data/tools.json: a aba TOOLS e o que a 2B sabe fazer com ela vêm daqui, sem precisar de app novo.
 * @param url página no site (ou outro endereço https)
 * @param tool quando a 2B responde com uma resposta pronta do app
 * @param color cor do destaque, em ARGB
 * @param motif desenho de fundo do bloco
 * @param skill o que a 2B precisa saber para explicar e sugerir a ferramenta
 * @param keywords palavras que fazem a 2B lembrar da ferramenta
 * @param list lista de dados do site que a 2B mostra na conversa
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
    val skill: String = "",
    val keywords: List<String> = emptyList(),
    val list: SiteList? = null,
    val run: SiteRun? = null,
)

/**
 * Função que a página oferece à 2B em window.OFFGRID_2B: o app abre a página escondida, chama a função com o que a
 * pessoa mandou e mostra o resultado. Só páginas do próprio site.
 * @param input o que a 2B passa: "link" é o endereço que a pessoa mandou
 */
class SiteRun(val fn: String, val input: String, val intro: String = "")

class PageItem(val level: String, val title: String, val detail: String)

class PageResult(val title: String?, val text: String, val items: List<PageItem>, val links: List<Pair<String, String>>)

/** Abre uma página do site escondida e chama a função dela. Só existe onde o app tem navegador embutido (Android). */
fun interface PageRunner {
    /** @return o resultado da função em JSON; erro ou demora demais lançam exceção */
    suspend fun run(url: String, fn: String, input: String): String
}

/**
 * Como ler uma lista num arquivo do site (data/nome.json) e mostrar na conversa. Os valores são os nomes dos campos de
 * cada item. Só arquivos do próprio site: a lista nunca manda a 2B fazer outra coisa além de ler e mostrar.
 * @param date AAAA-MM-DD: com data, a 2B mostra só o que ainda vai acontecer, em ordem
 */
class SiteList(
    val file: String,
    val items: String,
    val title: String,
    val date: String? = null,
    val end: String? = null,
    val time: String? = null,
    val place: String? = null,
    val city: String? = null,
    val uf: String? = null,
    val note: String? = null,
    val link: String? = null,
    val intro: String = "",
    val empty: String = "Não tem nada marcado agora.",
)

/** Um item da lista, já com os campos que a 2B mostra. */
class SiteItem(val title: String, val date: String?, val end: String?, val time: String?, val place: String?, val note: String?, val link: String?)
