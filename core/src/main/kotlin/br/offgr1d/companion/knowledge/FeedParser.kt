package br.offgr1d.companion.knowledge

import br.offgr1d.companion.chat.Tool
import br.offgr1d.companion.text.Text
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray

/** Lê os JSON do 0FF-GR1D. Um item quebrado é pulado; um arquivo com formato errado dá erro. */
object FeedParser {
    const val SITE = "https://alexandre-augusto-art.github.io/0FF-GR1D_WEB/"

    /** Feeds baixados do site. chatbot e factcheck também vão embutidos no app. */
    val FEEDS = listOf("chatbot", "factcheck", "factchecks", "organize", "reflections", "motivations", "tools")

    fun feedUrl(name: String) = "${SITE}data/$name.json"

    fun parse(name: String, raw: String): List<Doc> {
        val root = Json.parseToJsonElement(raw)
        return when (name) {
            "chatbot", "extras" -> root.list("entries").mapNotNull(::tool)
            "factchecks" -> root.list("items").mapNotNull(::check)
            "organize" -> acts(raw).map(::event)
            "reflections" -> reflections(raw).map(::reflection)
            "motivations" -> quotes(raw).map(::quote)
            "guides" -> root.list("guides").mapNotNull(::guide)
            "lore" -> root.list("lore").mapNotNull { e ->
                Doc("historia:${e.str("id") ?: return@mapNotNull null}", DocKind.HISTORIA, e.str("title") ?: return@mapNotNull null,
                    e.str("text") ?: return@mapNotNull null, source = "2B", keywords = e.strings("keywords"))
            }
            "tools" -> { // aba TOOLS; o "skill" de cada uma vira conhecimento da 2B
                val tools = tools(raw)
                require(tools.isNotEmpty()) { "nenhuma ferramenta" }
                tools.filter { it.skill.isNotBlank() }.map {
                    Doc("tool:${it.id}", DocKind.FERRAMENTA, it.title, it.skill, it.url, "0FF-GR1D", keywords = it.keywords + it.about)
                }
            }
            "factcheck" -> { // configuração do analisador de links: só valida
                require(root.list("trusted").isNotEmpty()) { "lista de sites vazia" }
                emptyList()
            }
            else -> error("feed desconhecido: $name")
        }
    }

    private fun tool(e: JsonElement): Doc? {
        val id = e.str("id") ?: return null
        val link = e.str("link")
        return Doc(
            id = "site:$id", kind = DocKind.FERRAMENTA,
            title = e.str("title") ?: return null, text = e.str("answer") ?: return null,
            url = link?.let { if (it.startsWith("https://")) it else SITE + it.trimStart('/') },
            source = "0FF-GR1D", keywords = e.strings("keywords") + e.strings("examples"),
        )
    }

    private fun check(e: JsonElement): Doc? {
        val link = e.https("link") ?: return null
        val rating = e.str("rating") ?: "CHECAGEM"
        return Doc(
            id = "check:$link", kind = DocKind.CHECAGEM, title = e.str("title") ?: return null,
            text = "Classificação da agência: $rating. " + Text.stripHtml(e.str("summary").orEmpty()),
            url = link, source = e.str("source"), date = e.str("date")?.take(10), keywords = listOf(rating),
        )
    }

    // ---------- conteúdo do dia ----------

    fun acts(raw: String): List<Act> = Json.parseToJsonElement(raw).list("eventos").mapNotNull { e ->
        val fonte = (e as? JsonObject)?.get("fonte")
        Act(
            id = e.str("id") ?: return@mapNotNull null, title = e.str("titulo") ?: return@mapNotNull null,
            call = e.str("tipo") == "convocacao", uf = e.str("uf"), states = e.strings("estados"), city = e.str("cidade"),
            date = e.str("data"), hour = e.str("hora"), published = e.str("publicadoEm")?.take(10),
            source = fonte?.str("nome"), url = fonte?.https("url"),
        )
    }

    fun reflections(raw: String): List<Reflection> = Json.parseToJsonElement(raw).jsonArray.mapNotNull { e ->
        val obj = e as? JsonObject ?: return@mapNotNull null
        val news = obj["news"]
        val refl = obj["reflection"]
        val content = Text.stripHtml(refl?.str("content").orEmpty())
        val video = obj["video"]
        Reflection(
            id = e.str("id") ?: return@mapNotNull null, date = e.str("date"), title = refl?.str("title") ?: return@mapNotNull null,
            excerpt = Text.stripHtml(refl.str("excerpt") ?: content), content = content,
            newsTitle = news?.str("title"), newsSource = news?.str("source"), newsLink = news?.https("link"),
            video = video?.str("src")?.let(::siteFile), poster = video?.str("poster")?.let(::siteFile),
        )
    }.sortedByDescending { it.date.orEmpty() }

    /** Arquivo do próprio site, com endereço completo. Outro site ou caminho estranho fica de fora. */
    fun siteFile(path: String): String? = when {
        path.startsWith(SITE) -> path.takeIf { ".." !in it }
        path.contains(':') || path.contains("..") || path.startsWith("//") -> null
        else -> SITE + path.trimStart('/')
    }

    fun quotes(raw: String): List<Quote> = Json.parseToJsonElement(raw).jsonArray.mapNotNull { e ->
        val date = e.str("date") ?: return@mapNotNull null
        Quote("$date:${e.str("bankId").orEmpty()}", date, e.str("content") ?: return@mapNotNull null, e.str("author"))
    }.sortedByDescending { it.date }

    private fun event(a: Act) = Doc(
        id = "ato:${a.id}", kind = DocKind.ATO, title = a.title,
        text = "${if (a.call) "Convocação" else "Notícia sobre ato, não é convocação"}. " +
            "Local: ${listOfNotNull(a.city, a.uf).joinToString(" - ").ifBlank { "não informado" }}. " +
            "Data do ato: ${a.date ?: "não informada, confira na fonte"}. Publicado em ${a.published ?: "data desconhecida"}.",
        url = a.url, source = a.source, date = a.published, uf = a.uf,
        keywords = listOf("ato", "manifestacao", "protesto"), eventDate = a.date,
    )

    private fun reflection(r: Reflection) = Doc(
        id = "w4k3:${r.id}", kind = DocKind.REFLEXAO, title = r.title,
        text = "Notícia que motivou: ${r.newsTitle.orEmpty()} (${r.newsSource.orEmpty()}). Reflexão: ${r.content}",
        url = r.newsLink ?: (SITE + "w4k3-protocol.html"), source = "W4K3 PR0T0C0L", date = r.date, keywords = listOf("w4k3", "reflexao"),
    )

    private fun quote(q: Quote) = Doc(
        id = "frase:${q.date}", kind = DocKind.FRASE, title = "Frase do dia", text = "\"${q.content}\" (${q.author.orEmpty()})",
        url = SITE + "motivacao.html", source = "Motivação Diária", date = q.date, keywords = listOf("frase", "motivacao", "inspiracao"),
    )

    private fun guide(e: JsonElement): Doc? = Doc(
        id = "guia:${e.str("id") ?: return null}", kind = DocKind.GUIA, title = e.str("title") ?: return null,
        text = e.str("text") ?: return null, url = e.https("url"), source = e.str("source"),
        date = e.str("reviewed"), keywords = e.strings("keywords"),
    )

    private val ASK = mapOf("news" to Tool.NEWS, "quote" to Tool.QUOTE, "acts" to Tool.ACTS, "gear" to Tool.GEAR)

    /** Ferramentas da aba TOOLS. Item sem id, nome ou página válida fica de fora. */
    fun tools(raw: String): List<SiteTool> = Json.parseToJsonElement(raw).list("tools").mapNotNull { e ->
        val page = e.str("page") ?: return@mapNotNull null
        val url = if (page.startsWith("https://")) page.takeIf { ".." !in it && ' ' !in it } else siteFile(page)
        val title = e.str("title")?.take(40) ?: return@mapNotNull null
        SiteTool(
            id = e.str("id")?.take(60) ?: return@mapNotNull null, title = title, url = url ?: return@mapNotNull null,
            about = e.str("about")?.take(120).orEmpty(),
            glyph = e.str("glyph")?.take(8) ?: title.filter { it.isLetterOrDigit() }.take(5),
            code = e.str("code")?.take(2) ?: title.filter { it.isLetterOrDigit() }.take(2),
            color = e.str("color")?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { 0xFF000000L or it },
            motif = e.str("motif"), tool = e.str("ask")?.let(ASK::get),
            skill = e.str("skill")?.let { Text.cut(it, 700) }.orEmpty(),
            keywords = e.strings("keywords").map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(20),
            list = (e as? JsonObject)?.get("list")?.let(::siteList),
            run = (e as? JsonObject)?.get("run")?.takeIf { url.startsWith(SITE) }?.let(::siteRun),
        )
    }.distinctBy { it.id }

    private val FN = Regex("[A-Za-z][A-Za-z0-9_]{0,39}")
    private val INPUTS = setOf("link")

    private fun siteRun(e: JsonElement): SiteRun? = SiteRun(
        fn = e.str("fn")?.takeIf { FN.matches(it) } ?: return null,
        input = e.str("input")?.takeIf { it in INPUTS } ?: return null,
        intro = e.str("intro")?.take(120).orEmpty(),
    )

    /**
     * Resultado da função da página: { ok, title, text, items: [{ level, title, detail }], links: [{ title, url }] }.
     * Só texto e links https; o resto é ignorado. null: a função não deu resposta que sirva.
     */
    fun pageResult(raw: String): PageResult? {
        val root = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonObject ?: return null
        if ((root["ok"] as? JsonPrimitive)?.content != "true") return null
        val items = (root["items"] as? JsonArray).orEmpty().take(8).mapNotNull { i ->
            val title = i.str("title")?.let { Text.cut(it, 80) } ?: return@mapNotNull null
            PageItem(i.str("level")?.take(10) ?: "info", title, i.str("detail")?.let { Text.cut(it, 300) }.orEmpty())
        }
        val links = (root["links"] as? JsonArray).orEmpty().take(5).mapNotNull { l ->
            val url = l.str("url")?.takeIf { it.startsWith("https://") && ' ' !in it && it.length < 2000 } ?: return@mapNotNull null
            (l.str("title")?.let { Text.cut(it, 60) } ?: return@mapNotNull null) to url
        }
        val text = root.str("text")?.let { Text.cut(it, 400) } ?: return null
        return PageResult(root.str("title")?.let { Text.cut(it, 60) }, text, items, links)
    }

    private val DATA_FILE = Regex("data/[a-z0-9_-]{1,40}\\.json")

    /** Só um arquivo de data/ do próprio site; qualquer outra coisa invalida a lista. */
    private fun siteList(e: JsonElement): SiteList? {
        val file = e.str("file")?.trimStart('/')?.takeIf { DATA_FILE.matches(it) } ?: return null
        return SiteList(
            file = file, items = e.str("items") ?: return null, title = e.str("title") ?: return null,
            date = e.str("date"), end = e.str("end"), time = e.str("time"), place = e.str("place"), city = e.str("city"),
            uf = e.str("uf"), note = e.str("note"), link = e.str("link"),
            intro = e.str("intro")?.take(120).orEmpty(), empty = e.str("empty")?.take(200) ?: "Não tem nada marcado agora.",
        )
    }

    /** Itens da lista; com data, só os que ainda não passaram, do mais próximo ao mais longe. */
    fun siteItems(raw: String, spec: SiteList, today: String): List<SiteItem> {
        val items = (Json.parseToJsonElement(raw) as? JsonObject)?.get(spec.items) as? JsonArray ?: error("faltou a lista \"${spec.items}\"")
        fun JsonElement.f(k: String?) = k?.let { str(it) }
        val all = items.mapNotNull { e ->
            val title = e.f(spec.title)?.let { Text.cut(it, 120) } ?: return@mapNotNull null
            val place = listOfNotNull(e.f(spec.place), listOfNotNull(e.f(spec.city), e.f(spec.uf)).joinToString(" - ").ifEmpty { null })
                .joinToString(", ").ifEmpty { null }
            SiteItem(
                title, e.f(spec.date)?.takeIf { ISO_DAY.matches(it) }, e.f(spec.end)?.takeIf { ISO_DAY.matches(it) },
                e.f(spec.time)?.take(5), place?.let { Text.cut(it, 160) }, e.f(spec.note)?.let { Text.cut(it, 160) },
                e.f(spec.link)?.takeIf { it.startsWith("https://") && ' ' !in it },
            )
        }
        if (spec.date == null) return all
        return all.filter { (it.end ?: it.date)?.let { d -> d >= today } == true }.sortedBy { it.date }
    }

    private val ISO_DAY = Regex("\\d{4}-\\d{2}-\\d{2}")

    private fun JsonElement.list(key: String): JsonArray =
        (this as? JsonObject)?.get(key) as? JsonArray ?: error("faltou a lista \"$key\"")

    private fun JsonElement.str(key: String): String? =
        ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.ifEmpty { null }

    private fun JsonElement.https(key: String): String? = str(key)?.takeIf { it.startsWith("https://") }

    private fun JsonElement.strings(key: String): List<String> =
        ((this as? JsonObject)?.get(key) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()
}
