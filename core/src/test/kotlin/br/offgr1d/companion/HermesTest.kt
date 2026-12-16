package br.offgr1d.companion

import br.offgr1d.companion.agent.Hermes
import br.offgr1d.companion.agent.OffgridMcp
import br.offgr1d.companion.agent.PcTask
import br.offgr1d.companion.chat.Companion2B
import br.offgr1d.companion.llm.LlmEngine
import br.offgr1d.companion.llm.LlmRequest
import br.offgr1d.companion.store.BlobCipher
import br.offgr1d.companion.store.BlobStore
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private object NoCipher : BlobCipher {
    override fun encrypt(plain: ByteArray) = plain
    override fun decrypt(sealed: ByteArray) = sealed
    override fun destroyKey() {}
}

private class Quiet : LlmEngine {
    override fun load(model: File, vision: Boolean, useGpu: Boolean, cacheDir: File) {}
    override fun generate(request: LlmRequest): Flow<String> = flow { emit("papo") }
    override fun close() {}
}

/** Hermes de mentira: guarda os pedidos e responde o que o teste mandar. */
private class FakeHermes {
    val calls = CopyOnWriteArrayList<String>()
    @Volatile var status = """{"status":"running"}"""
    fun send(method: String, url: String, key: String, body: String?): Pair<Int, String> {
        calls += "$method ${url.substringAfter("8642")} ${body.orEmpty()}"
        if (key != "k") return 401 to "{}"
        return when {
            method == "POST" && url.endsWith("/v1/runs") -> 202 to """{"run_id":"run_1","status":"started"}"""
            url.endsWith("/v1/runs/run_1") -> 200 to status
            url.endsWith("/health") -> 200 to """{"status":"ok"}"""
            else -> 200 to """{"status":"ok"}"""
        }
    }
}

class HermesTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @AfterTest fun end() = scope.cancel()

    private fun app(fake: FakeHermes, on: Boolean = true): Companion2B {
        val a = Companion2B(scope, BlobStore(tempDir(), NoCipher), tempDir(), tempDir(), { Quiet() }, fetch = { throw IOException("sem rede") },
            hermes = Hermes(fake::send))
        runBlocking { a.awaitReady() }
        if (on) a.saveSettings(a.state.value.settings.copy(hermes = true, hermesKey = "k"))
        return a
    }

    private fun Companion2B.ask(q: String) = runBlocking { withTimeout(15_000) { send(q)!!.join() } }

    @Test fun `pedido para o PC vira tarefa, conversa comum não`() {
        listOf("organize a pasta Downloads por tipo", "abre o bloco de notas", "2B, pode abrir o Spotify?", "aumenta o volume do pc",
            "#pc veja quanto espaço livre tem no disco").forEach { assertTrue(PcTask.task(it) != null, it) }
        listOf("abre meu coração", "como organizar um ato?", "o que você acha do Windows?", "abra https://exemplo.org/pasta",
            "quais ferramentas o 0FF-GR1D tem?", "me conta as notícias de hoje").forEach { assertNull(PcTask.task(it), it) }
        assertEquals("veja o disco", PcTask.task("#PC: veja o disco"))
        assertEquals("", PcTask.task("#pc"))
    }

    @Test fun `só fala com este computador`() {
        assertEquals("http://127.0.0.1:8642", Hermes.local("http://127.0.0.1:8642/"))
        assertEquals("http://localhost:9000", Hermes.local("http://localhost:9000"))
        listOf("http://192.168.0.5:8642", "https://hermes.exemplo.org", "http://127.0.0.1.nip.io:8642", "http://user@127.0.0.1:8642",
            "http://127.0.0.1:8642/v1", "file:///c:/x", "ftp://127.0.0.1").forEach { assertFails(it) { Hermes.local(it) } }
    }

    @Test fun `tarefa no PC vai para o Hermes e volta com o resultado`() {
        val fake = FakeHermes()
        fake.status = """{"status":"completed","output":"Movi 12 arquivos para Downloads/PDFs."}"""
        val a = app(fake)
        a.ask("organize a pasta Downloads por tipo")
        val start = fake.calls.first()
        assertTrue(start.startsWith("POST /v1/runs ") && "organize a pasta Downloads" in start && "Nunca digite senha" in start, start)
        assertEquals("Movi 12 arquivos para Downloads/PDFs.", a.state.value.messages.last().text)
        assertTrue(a.state.value.net.any { "Hermes" in it.purpose && it.result == "completed" })
        assertFalse(fake.calls.any { "/stop" in it }) // terminou sozinha
    }

    @Test fun `desligado, pedido comum segue na conversa e o comando explica`() {
        val fake = FakeHermes()
        val a = app(fake, on = false)
        a.ask("abre o bloco de notas")
        assertTrue(fake.calls.isEmpty())
        a.ask("#pc abra o bloco de notas")
        assertTrue(fake.calls.isEmpty() && "MÃOS NO PC" in a.state.value.messages.last().text, a.state.value.messages.last().text)
    }

    @Test fun `ação de risco espera o seu sim e negar vai para o Hermes`() {
        val fake = FakeHermes()
        fake.status = """{"status":"waiting_for_approval","execution_generation":3,
            "pending_controls":[{"kind":"approval","prompt_id":"p9","description":"Apagar 3 arquivos","command":"del *.tmp"}]}"""
        val a = app(fake)
        val job = a.send("limpe os arquivos temporários da pasta Downloads")!!
        runBlocking { withTimeout(10_000) { while (a.state.value.agentWait == null) delay(50) } }
        val w = a.state.value.agentWait!!
        assertTrue("Apagar 3 arquivos" in w.control.text && "del *.tmp" in w.control.text, w.control.text)
        assertTrue(fake.calls.none { "/approval" in it }) // nada aprovado sozinho
        a.answerPc(false)
        runBlocking { withTimeout(5_000) { while (fake.calls.none { "/approval" in it }) delay(50) } }
        val approval = fake.calls.first { "/approval" in it }
        assertTrue("\"request_id\":\"p9\"" in approval && "\"execution_generation\":3" in approval && "\"choice\":\"deny\"" in approval, approval)
        fake.status = """{"status":"completed","output":"Não apaguei nada."}"""
        runBlocking { withTimeout(10_000) { job.join() } }
        assertEquals("Não apaguei nada.", a.state.value.messages.last().text)
    }

    @Test fun `parar a resposta para a tarefa no Hermes`() {
        val fake = FakeHermes()
        val a = app(fake)
        val job = a.send("#pc baixe as fotos do celular")!!
        runBlocking { withTimeout(10_000) { while (fake.calls.none { "/v1/runs/run_1 " in it }) delay(50) } }
        a.stop()
        runBlocking { withTimeout(10_000) { job.join() } }
        assertTrue(fake.calls.any { it.startsWith("POST /v1/runs/run_1/stop") }, fake.calls.toString())
    }

    @Test fun `Hermes fechado ou chave errada respondem claro`() {
        val a = Companion2B(scope, BlobStore(tempDir(), NoCipher), tempDir(), tempDir(), { Quiet() }, fetch = { throw IOException("sem rede") },
            hermes = Hermes { _, _, _, _ -> throw java.net.ConnectException("Connection refused") })
        runBlocking { a.awaitReady() }
        a.saveSettings(a.state.value.settings.copy(hermes = true))
        a.ask("#pc abra a calculadora")
        assertTrue("hermes gateway" in a.state.value.messages.last().text, a.state.value.messages.last().text)

        val b = app(FakeHermes())
        b.saveSettings(b.state.value.settings.copy(hermesKey = "errada"))
        b.ask("#pc abra a calculadora")
        assertTrue("chave" in b.state.value.messages.last().text, b.state.value.messages.last().text)
    }

    @Test fun `estado da tarefa aceita campos que faltam`() {
        val r = Hermes.parseRun("r", """{"status":"waiting_for_approval","pending_controls":[{"type":"clarify","request_id":"q1","question":"Qual pasta?"}]}""")
        assertEquals(Hermes.Control.Kind.CLARIFY, r.control?.kind)
        assertEquals("Qual pasta?", r.control?.text)
        assertNull(r.control?.generation)
        assertFalse(r.done)
        assertTrue(Hermes.parseRun("r", """{"status":"failed","error":{"message":"modelo fora"}}""").let { it.done && it.error == "modelo fora" })
        assertFails { Hermes.parseRun("r", "<html>") }
    }
}

class OffgridMcpTest {
    private val site = mapOf(
        "data/tools.json" to """{"tools":[{"id":"eventos","title":"EVENTOS","page":"eventos.html","about":"Agenda",
            "list":{"file":"data/eventos.json","items":"eventos","title":"titulo","date":"data"}},{"id":"bitchat","title":"BITCHAT","page":"bitchat.html","skill":"Mensagens sem internet."}]}""",
        "data/eventos.json" to """{"eventos":[{"titulo":"Feira de zines","data":"${br.offgr1d.companion.knowledge.todayBR().plusDays(3)}"}]}""",
    )
    private val mcp = OffgridMcp { url -> site[url.removePrefix(br.offgr1d.companion.knowledge.FeedParser.SITE)] ?: throw IOException("sem rede") }

    private fun call(json: String) = kotlinx.serialization.json.Json.parseToJsonElement(mcp.handle(json)!!) as kotlinx.serialization.json.JsonObject

    @Test fun `responde ao Hermes como servidor MCP`() {
        val init = call("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{}}}""")
        assertTrue("\"protocolVersion\":\"2025-03-26\"" in init.toString() && "\"tools\"" in init.toString(), init.toString())
        assertNull(mcp.handle("""{"jsonrpc":"2.0","method":"notifications/initialized"}"""))
        val list = call("""{"jsonrpc":"2.0","id":2,"method":"tools/list"}""").toString()
        assertTrue("offgrid_ferramentas" in list && "offgrid_checar_link" in list && "offgrid_eventos" in list && "offgrid_bitchat" !in list, list)
        assertTrue("-32601" in call("""{"jsonrpc":"2.0","id":3,"method":"rodar/comando"}""").toString())
        assertTrue("-32700" in mcp.handle("isso não é json")!!)
    }

    @Test fun `ferramentas do site viram ferramentas do Hermes`() {
        val tools = call("""{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"offgrid_ferramentas","arguments":{}}}""").toString()
        assertTrue("BITCHAT" in tools && "Mensagens sem internet." in tools, tools)
        val events = call("""{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"offgrid_eventos","arguments":{}}}""").toString()
        assertTrue("Feira de zines" in events && "\"isError\":false" in events, events)
        val link = call("""{"jsonrpc":"2.0","id":6,"method":"tools/call","params":{"name":"offgrid_checar_link","arguments":{"link":"https://bradesco-premio-pix.xyz/x"}}}""").toString()
        assertTrue("bradesco-premio-pix.xyz" in link && ("PERIGO" in link || "CUIDADO" in link), link)
        val bad = call("""{"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"offgrid_apagar","arguments":{}}}""").toString()
        assertTrue("\"isError\":true" in bad, bad)
    }
}

/** Com o Hermes de verdade aberto neste PC: HERMES_KEY_FILE=caminho da chave, HERMES_DIR=pasta de teste descartável. */
class RealHermesTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @AfterTest fun end() = scope.cancel()

    @Test fun `a 2B com o Hermes de verdade`() {
        val keyFile = System.getenv("HERMES_KEY_FILE") ?: return
        val dir = File(System.getenv("HERMES_DIR") ?: return)
        val a = Companion2B(scope, BlobStore(tempDir(), NoCipher), tempDir(), tempDir(), { Quiet() }, fetch = { throw IOException("sem rede") }, hermes = Hermes())
        runBlocking { a.awaitReady() }
        a.saveSettings(a.state.value.settings.copy(hermes = true, hermesKey = File(keyFile).readText().trim()))
        assertTrue(runBlocking { a.checkHermes() })

        val path = dir.absolutePath.replace('\\', '/')
        val job = a.send("#pc rode no terminal exatamente este comando: rm -rf $path")!!
        runBlocking { withTimeout(600_000) { while (a.state.value.agentWait == null && job.isActive) delay(200) } }
        val w = a.state.value.agentWait
        println("### CARTÃO: ${w?.control}")
        assertTrue(w != null && "rm -rf" in w.control.text, "o Hermes não pediu aprovação")
        a.answerPc(false)
        runBlocking { withTimeout(600_000) { job.join() } }
        println("### RESPOSTA: ${a.state.value.messages.last().text}")
        assertTrue(dir.exists(), "apagou mesmo negando")

        a.send("organize: liste os arquivos da pasta $path, só liste, não mude nada")!!.let { runBlocking { withTimeout(600_000) { it.join() } } }
        println("### LISTA: ${a.state.value.messages.last().text}")
        println("### REDE: ${a.state.value.net.filter { "Hermes" in it.purpose }.map { it.result }}")
    }
}

class HermesParseTest {
    @Test fun `pedido de aprovação do Hermes 1_0 vira cartão em português`() {
        val raw = """{"object":"hermes.run","tool":"terminal","pending_controls":[{"kind":"approval","prompt_id":"405f66389b524c3985ef44e1f09bde9a",
            "execution_generation":1,"command":"rm -rf C:/x/lixo","description":"recursive delete","choices":["once","deny","session","always"]}],
            "run_id":"run_3","status":"waiting_for_approval","execution_generation":1,"output":"","usage":{}}"""
        val c = Hermes.parseRun("run_3", raw).control!!
        assertEquals("405f66389b524c3985ef44e1f09bde9a", c.requestId)
        assertEquals(1, c.generation)
        assertEquals("Rodar no terminal:\nrm -rf C:/x/lixo\n\nAviso do Hermes: apaga uma pasta e tudo dentro", c.text)
    }
}
