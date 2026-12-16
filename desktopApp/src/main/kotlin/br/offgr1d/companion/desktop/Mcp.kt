package br.offgr1d.companion.desktop

import br.offgr1d.companion.agent.OffgridMcp
import br.offgr1d.companion.net.NetLog
import br.offgr1d.companion.net.SafeHttp
import br.offgr1d.companion.store.AppData
import br.offgr1d.companion.store.BlobStore
import java.io.File
import java.io.PrintStream

/**
 * Ferramentas do 0FF-GR1D para o Hermes, por MCP (stdio). O Hermes abre este processo; uma mensagem JSON por linha.
 * Respeita o Tor dos ajustes da 2B. Só lê o site: não grava, não abre programas, não roda comandos.
 */
fun mcp() {
    val out = PrintStream(System.out, true, Charsets.UTF_8)
    System.setOut(System.err) // qualquer outro texto vai para o erro, não quebra o protocolo
    val root = dataRoot()
    val tor = runCatching {
        File(root, "key.bin").exists() && AppData(BlobStore(File(root, "data"), DpapiCipher(File(root, "key.bin")))).settings().useTor
    }.getOrDefault(false)
    val http = SafeHttp(NetLog()) { tor }
    val server = OffgridMcp { url -> http.text(url, "ferramentas do 0FF-GR1D para o Hermes", maxBytes = 2 * 1024 * 1024) }
    System.`in`.bufferedReader(Charsets.UTF_8).lineSequence().forEach { line ->
        if (line.isNotBlank()) server.handle(line.take(1_000_000))?.let(out::println)
    }
}
