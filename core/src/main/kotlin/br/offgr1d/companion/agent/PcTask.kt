package br.offgr1d.companion.agent

import br.offgr1d.companion.text.Text

/**
 * Pedido para fazer algo neste PC, que vai para o Hermes. "#pc tarefa" sempre conta. Sem o comando, precisa de um
 * verbo de ação no começo e de algo do computador (pasta, programa, janela...), para conversa comum não virar tarefa.
 */
object PcTask {
    private val COMMAND = Regex("^#pc\\b[:\\s]*(.*)$", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val VERB = Regex(
        "^(?:(?:oi |ei )?2b )?(?:por favor )?(?:(?:voce|vc|tu) )?(?:pode |poderia |consegue |da pra |quero que (?:voce |vc )?|preciso que (?:voce |vc )?)?" +
            "(?:abr[ae]|abrir|fech[ae]|fechar|organiz[ae]|organizar|arrum[ae]|arrumar|mov[ae]|mover|cri[ae]|criar|renomei[ae]|renomear|" +
            "procur[ae]|procurar|ach[ae]|achar|encontr[ae]|encontrar|list[ae]|listar|limp[ae]|limpar|copi[ae]|copiar|" +
            "aument[ae]|aumentar|diminu[ai]|diminuir|abaix[ae]|abaixar|minimiz[ae]|minimizar|maximiz[ae]|maximizar|" +
            "toc[ae]|tocar|paus[ae]|pausar|inici[ae]|iniciar|execut[ae]|executar|rod[ae]|rodar)\\b",
    )
    private val PLACE = Regex(
        "\\b(?:pc|computador|windows|pastas?|arquivos?|programas?|aplicativos?|apps?|janelas?|area de trabalho|desktop|downloads|" +
            "documentos|explorador|bloco de notas|notepad|calculadora|navegador|chrome|firefox|edge|spotify|steam|discord|obs|" +
            "volume|som|lixeira|planilhas?|pdfs?|fotos? do pc|prints?)\\b",
    )

    /** @return a tarefa para o Hermes, ou null se não for pedido para o PC. "#pc" sem texto devolve "". */
    fun task(question: String): String? {
        COMMAND.matchEntire(question.trim())?.let { return it.groupValues[1].trim() }
        val q = Text.normalize(question)
        if ("http" in question || "www." in question) return null
        return question.trim().takeIf { VERB.containsMatchIn(q) && PLACE.containsMatchIn(q) }
    }
}
