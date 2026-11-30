package br.offgr1d.companion.web

import br.offgr1d.companion.net.SafeHttp
import br.offgr1d.companion.text.Text
import java.net.URLEncoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Pesquisa feita na hora para a análise crítica: o artigo da Wikipédia em português e em inglês, com as partes de
 * críticas, controvérsias, processos e vigilância, e o SearXNG da pessoa, se houver. Nada fica guardado no app.
 * Sai do aparelho só o assunto da pergunta, sem as palavras de conversa.
 */
class Research(private val fetch: (url: String, purpose: String) -> String) {
    constructor(http: SafeHttp) : this({ url, purpose -> http.text(url, purpose, 4 * 1024 * 1024) })

    /** @param power o artigo fala de empresa, governo, órgão ou gente com poder. */
    class Result(val results: List<WebResult>, val power: Boolean, val topic: String)

    fun run(question: String, searxUrl: String): Result {
        val topic = topic(question)
        if (topic.isBlank()) return Result(emptyList(), false, topic)
        val pt = runCatching { article(PT, topic, "pesquisa na Wikipédia") }.getOrNull()
        val enTitle = pt?.english
        val en = runCatching {
            if (enTitle != null) page(fetch("$EN?action=query&titles=${enc(enTitle)}&$CONTENT", "pesquisa na Wikipédia em inglês"))
            else if (pt == null) article(EN, topic, "pesquisa na Wikipédia em inglês")
            else null // sem ligação entre as línguas, pode ser outro assunto
        }.getOrNull()

        val out = ArrayList<WebResult>()
        val intro = pt?.intro?.ifBlank { null }?.let { pt to it } ?: en?.intro?.ifBlank { null }?.let { en to it }
        intro?.let { (p, text) -> out += WebResult(p.title, Text.cut(text, 600), p.url, p.source) }
        pt?.critique()?.takeIf { it.length > 200 }?.let { out += WebResult("${pt.title}: críticas e controvérsias", it, pt.url, pt.source) }
        en?.critique()?.takeIf { it.length > 200 }?.let { out += WebResult("${en.title}: critics and controversies", it, en.url, en.source) }
        // Artigo sem seção de crítica: procura outro artigo que fale de protesto, greve ou denúncia sobre o assunto.
        if (out.size < 3) runCatching { related(topic, setOfNotNull(pt?.title, en?.title)) }.getOrNull()?.let { out += it }
        if (searxUrl.isNotBlank()) runCatching {
            WebSearch.parseSearx(fetch("${searxUrl.trim().trimEnd('/')}/search?q=${enc("$topic críticas denúncias")}&format=json&language=pt-BR",
                "pesquisa no SearXNG"), 2)
        }.getOrNull()?.let { out += it }

        val lead = Text.normalize(listOfNotNull(pt?.intro?.take(500), en?.intro?.take(500)).joinToString(" "))
        return Result(out.distinctBy { it.title }, POWER.containsMatchIn(lead), topic)
    }

    /**
     * Escolhe o artigo entre os primeiros resultados: pula página de desambiguação e, se houver, prefere o que fala de
     * empresa, governo ou gente com poder ("palantir" é a empresa, não a pedra do Tolkien).
     */
    private fun article(api: String, topic: String, purpose: String): Page? {
        val raw = fetch("$api?action=query&generator=search&gsrsearch=${enc(topic)}&gsrlimit=5&prop=extracts%7Cpageprops" +
            "&ppprop=disambiguation&exintro=1&explaintext=1&exlimit=5&redirects=1&format=json&formatversion=2", purpose)
        val title = pick(raw) ?: return null
        return page(fetch("$api?action=query&titles=${enc(title)}&$CONTENT${if (api == PT) "&lllang=en" else ""}", purpose))
    }

    private fun related(topic: String, skip: Set<String>): WebResult? {
        val q = "$topic (crítica OR protesto OR greve OR denúncia OR processo OR polêmica OR escândalo OR investigação)"
        val raw = fetch("$PT?action=query&generator=search&gsrsearch=${enc(q)}&gsrlimit=5&prop=extracts%7Cinfo&inprop=url" +
            "&exintro=1&explaintext=1&exlimit=5&format=json&formatversion=2", "pesquisa na Wikipédia")
        return related(raw, topic, skip)
    }

    /** Uma página da Wikipédia com o texto separado em seções. */
    class Page(val title: String, val url: String, val source: String, val intro: String, val sections: List<Section>, val english: String?) {
        /** Trechos das seções de crítica, um pouco de cada, para caber vários assuntos. */
        fun critique(max: Int = 1100): String {
            val picked = ArrayList<Section>()
            var level = Int.MAX_VALUE
            for (s in sections) {
                if (s.level <= level) level = Int.MAX_VALUE // saiu da seção escolhida
                when {
                    SKIP.containsMatchIn(Text.normalize(s.heading)) -> level = Int.MAX_VALUE
                    level != Int.MAX_VALUE -> picked += s // subseção de uma seção escolhida
                    CRITIC.containsMatchIn(Text.normalize(s.heading)) -> { picked += s; level = s.level }
                }
            }
            val withText = picked.filter { it.body.isNotBlank() }
            if (withText.isEmpty()) return ""
            val each = (max / withText.size).coerceAtLeast(260)
            return Text.cut(withText.joinToString(" ") { "[${it.heading}] ${Text.cut(it.body, each)}" }, max)
        }
    }

    class Section(val level: Int, val heading: String, val body: String)

    companion object {
        private const val PT = "https://pt.wikipedia.org/w/api.php"
        private const val EN = "https://en.wikipedia.org/w/api.php"
        private const val CONTENT = "prop=extracts%7Cinfo%7Clanglinks&explaintext=1&exsectionformat=wiki&exlimit=1&inprop=url" +
            "&redirects=1&format=json&formatversion=2"

        private fun enc(s: String) = URLEncoder.encode(Text.cut(s, 200), "UTF-8")

        /** Palavras de conversa saem: "o que você acha da Palantir?" vira "palantir". */
        private val CHAT_WORDS = ("pensa sabe diz opiniao critica critico fale fala falar conte contar diga dizer confiar confiavel " +
            "noticia noticias aconteceu acontecendo esta isso sobre ai porque por favor me nos voce quem manda controla faz fez " +
            "sao e era seria afinal mim gente disso dessa desse nisso dele dela deles delas eles elas tu ti").split(' ').toSet()

        fun topic(question: String): String =
            Text.keywords(question).split(' ').filter { it.isNotBlank() && it !in CHAT_WORDS }.joinToString(" ")

        private val HEADING = Regex("^(={2,6})\\s*(.+?)\\s*\\1\\s*$", RegexOption.MULTILINE)

        /** Título escolhido entre os resultados da busca. */
        fun pick(raw: String): String? {
            val pages = ((Json.parseToJsonElement(raw) as? JsonObject)?.get("query") as? JsonObject)?.get("pages") as? JsonArray ?: return null
            val found = pages.filterIsInstance<JsonObject>()
                .sortedBy { (it["index"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: Int.MAX_VALUE }
                .filter { (it["pageprops"] as? JsonObject)?.containsKey("disambiguation") != true && it.s("title") != null }
            val top = found.take(3)
            return (top.firstOrNull { POWER.containsMatchIn(Text.normalize(it.s("extract").orEmpty().take(400))) } ?: found.firstOrNull())?.s("title")
        }

        private val CONFLICT = Regex("critic|protest|greve|paralisac|denunc|process|condena|escandal|polemic|investiga|acusa|" +
            "multa|vazamento|abuso|precari|violac|irregular")

        /** Outro artigo que cita o assunto e fala de conflito. */
        fun related(raw: String, topic: String, skip: Set<String>): WebResult? {
            val pages = ((Json.parseToJsonElement(raw) as? JsonObject)?.get("query") as? JsonObject)?.get("pages") as? JsonArray ?: return null
            val word = topic.split(' ').maxByOrNull { it.length } ?: return null
            return pages.filterIsInstance<JsonObject>()
                .sortedBy { (it["index"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: Int.MAX_VALUE }
                .firstNotNullOfOrNull { p ->
                    val title = p.s("title")?.takeIf { it !in skip } ?: return@firstNotNullOfOrNull null
                    val text = p.s("extract") ?: return@firstNotNullOfOrNull null
                    val norm = Text.normalize(text)
                    val url = p.s("fullurl")?.takeIf { it.startsWith("https://") } ?: return@firstNotNullOfOrNull null
                    if (word !in norm || !CONFLICT.containsMatchIn(norm)) null
                    else WebResult(title, Text.cut(text.replace(Regex("\\s+"), " "), 900), url, "Wikipédia")
                }
        }

        /** Lê a resposta da API. Sem página, devolve null. */
        fun page(raw: String): Page? {
            val pages = ((Json.parseToJsonElement(raw) as? JsonObject)?.get("query") as? JsonObject)?.get("pages") as? JsonArray ?: return null
            val p = pages.filterIsInstance<JsonObject>().firstOrNull { it["missing"] == null } ?: return null
            val url = p.s("fullurl")?.takeIf { it.startsWith("https://") } ?: return null
            val text = p.s("extract") ?: return null
            val english = (p["langlinks"] as? JsonArray)?.filterIsInstance<JsonObject>()?.firstOrNull { it.s("lang") == "en" }
                ?.let { it.s("title") ?: it.s("*") }
            val marks = HEADING.findAll(text).toList()
            val intro = text.substring(0, marks.firstOrNull()?.range?.first ?: text.length).trim()
            val sections = marks.mapIndexed { i, m ->
                val end = marks.getOrNull(i + 1)?.range?.first ?: text.length
                Section(m.groupValues[1].length, m.groupValues[2], text.substring(m.range.last + 1, end).trim().replace(Regex("\\s+"), " "))
            }
            val source = if ("//en." in url) "Wikipedia (inglês)" else "Wikipédia"
            return Page(p.s("title") ?: return null, url, source, intro.replace(Regex("\\s+"), " "), sections, english)
        }

        private val CRITIC = Regex("controv|critic|polem|escand|scandal|denunc|process|litig|lawsuit|legal|judic|multa|fine|" +
            "vigil|surveil|privac|direitos|rights|trabalh|labor|union|sindic|ambient|environment|condena|investiga|etica|ethic|" +
            "militar|military|imigra|immigra|polic|abus|corrup|lobby|monopol|antitrust|antitruste|influenc|politic|protest|" +
            "seguranca|security|dados|data|vazamento|leak|acusac|allegation|impact")
        private val SKIP = Regex("^(ver tambem|referencias|notas|ligacoes externas|bibliografia|leitura adicional|see also|references|" +
            "notes|external links|further reading|bibliography|sources|citations)")

        private val POWER = Regex("\\b(empresa|companhia|corporac|company|corporation|conglomera|multinacional|multinational|" +
            "agencia|agency|governo|government|ministerio|ministry|departamento|department|politic|partido|party|militar|military|" +
            "policia|police|banco|bank|bilionari|billionaire|empresari|businessman|businesswoman|presidente|president|" +
            "organizac|organization|vigilancia|surveillance|rede social|social network|plataforma|platform|startup|" +
            "exercito|army|fabricante|manufacturer|mineradora|mining|petrolifera|oil)")

        private fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull?.trim()?.ifEmpty { null }
    }
}
