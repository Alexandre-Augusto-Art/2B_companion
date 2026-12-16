package br.offgr1d.companion.agent

import br.offgr1d.companion.chat.Toolbox
import br.offgr1d.companion.knowledge.FeedParser
import br.offgr1d.companion.knowledge.SiteTool
import br.offgr1d.companion.knowledge.todayBR
import br.offgr1d.companion.links.LinkAnalyzer
import br.offgr1d.companion.links.LinkConfig
import br.offgr1d.companion.text.Text
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Servidor MCP (stdio, JSON-RPC) com as ferramentas do 0FF-GR1D, para o Hermes usar. As ferramentas vêm do
 * `data/tools.json` do site: ferramenta nova com "list" vira ferramenta nova aqui, sem atualizar o app.
 * Só lê o site e analisa links no PC. Não grava nada, não abre programas, não roda comandos.
 */
class OffgridMcp(private val fetch: (String) -> String) {

    private fun seed(name: String) = javaClass.getResourceAsStream("/seed/$name.json")?.use { it.readBytes().toString(Charsets.UTF_8) }

    private fun siteTools(): List<SiteTool> =
        runCatching { FeedParser.tools(fetch(FeedParser.SITE + "data/tools.json")) }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: seed("tools")?.let { runCatching { FeedParser.tools(it) }.getOrNull() }.orEmpty()

    private fun links(): LinkAnalyzer {
        val site = runCatching { LinkConfig.parse(fetch(FeedParser.SITE + "data/factcheck.json")) }.getOrNull()?.takeIf { it.trusted.isNotEmpty() }
        return LinkAnalyzer(site ?: LinkConfig.parse(seed("factcheck")!!))
    }

    /** @return a resposta, ou null para notificações e linhas que não são pedidos. */
    fun handle(line: String): String? {
        val msg = runCatching { Json.parseToJsonElement(line) as? JsonObject }.getOrNull()
            ?: return error(JsonNull, -32700, "JSON inválido")
        val id = msg["id"] ?: return null // notificação
        val method = (msg["method"] as? JsonPrimitive)?.contentOrNull ?: return error(id, -32600, "pedido inválido")
        val params = msg["params"] as? JsonObject
        return try {
            when (method) {
                "initialize" -> result(id, buildJsonObject {
                    put("protocolVersion", (params?.get("protocolVersion") as? JsonPrimitive)?.contentOrNull ?: PROTOCOL)
                    putJsonObject("capabilities") { putJsonObject("tools") {} }
                    putJsonObject("serverInfo") { put("name", "offgrid"); put("version", VERSION) }
                    put("instructions", "Ferramentas do 0FF-GR1D: o que o site oferece, as listas dele (eventos...) e checagem de links. Só leitura.")
                })
                "ping" -> result(id, buildJsonObject {})
                "tools/list" -> result(id, buildJsonObject { put("tools", toolList()) })
                "tools/call" -> result(id, call(params))
                else -> error(id, -32601, "método desconhecido: ${Text.cut(method, 60)}")
            }
        } catch (e: Exception) {
            error(id, -32603, e.message ?: e.javaClass.simpleName)
        }
    }

    private fun toolList() = buildJsonArray {
        add(tool("offgrid_ferramentas", "Lista as ferramentas do 0FF-GR1D (privacidade, segurança, checagem, organização), com o que cada uma faz e o link. Use para sugerir uma ferramenta."))
        add(tool("offgrid_checar_link", "Analisa um link no PC com as regras do Fact Check do 0FF-GR1D: golpe, site falso, imitação de marca. Não abre o link.") {
            putJsonObject("link") { put("type", "string"); put("description", "O link a checar (https://...)") }
        })
        siteTools().filter { it.list != null }.forEach { t ->
            add(tool("offgrid_${t.id.replace(Regex("[^a-z0-9_]"), "_")}", "Próximos itens de ${t.title} no 0FF-GR1D (lista do site, só os futuros)."))
        }
    }

    private fun tool(name: String, description: String, props: (kotlinx.serialization.json.JsonObjectBuilder.() -> Unit)? = null) = buildJsonObject {
        put("name", name)
        put("description", description)
        putJsonObject("inputSchema") {
            put("type", "object")
            putJsonObject("properties") { props?.invoke(this) }
            if (props != null) putJsonArray("required") { add("link") }
            put("additionalProperties", false)
        }
    }

    private fun call(params: JsonObject?): JsonObject {
        val name = (params?.get("name") as? JsonPrimitive)?.contentOrNull.orEmpty()
        val args = params?.get("arguments") as? JsonObject
        val text = when {
            name == "offgrid_ferramentas" -> siteTools().joinToString("\n\n") { t ->
                "${t.title} - ${t.url}\n${t.about}" + t.skill.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty()
            }.ifEmpty { "Não consegui ler as ferramentas do site." }
            name == "offgrid_checar_link" -> {
                val link = (args?.get("link") as? JsonPrimitive)?.contentOrNull.orEmpty()
                val r = links().analyze(Text.cut(link, 2000)) ?: return failure("Isso não parece um link http(s).")
                (listOf(r.summary()) + r.signals.map { "- ${it.level}: ${it.title}. ${it.detail}" }).joinToString("\n")
            }
            name.startsWith("offgrid_") -> {
                val t = siteTools().firstOrNull { it.list != null && "offgrid_${it.id.replace(Regex("[^a-z0-9_]"), "_")}" == name }
                    ?: return failure("Ferramenta desconhecida: ${Text.cut(name, 60)}")
                val raw = runCatching { fetch(FeedParser.SITE + t.list!!.file) }.getOrNull()
                val a = Toolbox.siteList(t, raw, todayBR(), stale = false)
                a.text + a.sources.joinToString("") { s -> s.url?.let { "\n${s.title}: $it" }.orEmpty() }
            }
            else -> return failure("Ferramenta desconhecida: ${Text.cut(name, 60)}")
        }
        return content(text, false)
    }

    private fun failure(text: String) = content(text, true)
    private fun content(text: String, isError: Boolean) = buildJsonObject {
        putJsonArray("content") { add(buildJsonObject { put("type", "text"); put("text", Text.cut(text, 12_000)) }) }
        put("isError", isError)
    }

    private fun result(id: JsonElement, r: JsonObject) = buildJsonObject { put("jsonrpc", "2.0"); put("id", id); put("result", r) }.toString()
    private fun error(id: JsonElement, code: Int, message: String) =
        buildJsonObject { put("jsonrpc", "2.0"); put("id", id); putJsonObject("error") { put("code", code); put("message", message) } }.toString()

    companion object {
        const val PROTOCOL = "2025-06-18"
        const val VERSION = "0.4.8"
    }
}
