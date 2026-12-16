package br.offgr1d.companion.store

import br.offgr1d.companion.alerts.AlertState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Padrões de privacidade: nada é guardado nem sai do aparelho sem a pessoa ligar. */
@Serializable
data class Settings(
    val modelId: String = "gemma-4-e2b",
    val useGpu: Boolean = false,
    val useTor: Boolean = false,
    val searxUrl: String = "",
    val saveHistory: Boolean = false,
    val blockScreenshots: Boolean = true,
    /** Opções que ficam ligadas até a pessoa desligar. */
    val web: Boolean = false,
    /** Pesquisa na web antes de responder sobre empresas, governos, gente pública e notícias, e faz a análise crítica. */
    val research: Boolean = false,
    /** Já respondeu se a 2B pode pesquisar. */
    val researchAsked: Boolean = false,
    val autoScreen: Boolean = false,
    val autoClear: Boolean = false,
    val alertW4k3: Boolean = false,
    val alertQuote: Boolean = false,
    val alertActs: Boolean = false,
    /** Ferramenta nova no site. */
    val alertTools: Boolean = false,
    /** Páginas do 0FF-GR1D abrem dentro do app, onde houver. */
    val pagesInApp: Boolean = true,
    /** Vazio = todos os estados. */
    val alertUfs: List<String> = emptyList(),
    /** Já respondeu se quer avisos. */
    val alertsAsked: Boolean = false,
    /** Modo namorada virtual, ligado e desligado pelo comando #AIGF no chat. */
    val aigf: Boolean = false,
    /** Como a 2B fala com você: "f", "m" ou vazio (sem marcar gênero). */
    val address: String = "",
    /** Confirmou ter 18 anos ou mais. */
    val adult: Boolean = false,
    /** Mãos no PC: pedidos para o computador vão para o Hermes Agent local (Windows). */
    val hermes: Boolean = false,
    val hermesUrl: String = "http://127.0.0.1:8642",
    /** A API_SERVER_KEY do Hermes. Fica cifrada com os ajustes. */
    val hermesKey: String = "",
) {
    val anyAlert get() = alertW4k3 || alertQuote || alertActs || alertTools
}

@Serializable
data class SavedMessage(val fromUser: Boolean, val text: String)

class AppData(private val store: BlobStore) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun settings(): Settings = store.read("settings")?.let { json.decodeFromString<Settings>(it.toString(Charsets.UTF_8)) } ?: Settings()
    fun save(s: Settings) = store.write("settings", json.encodeToString(Settings.serializer(), s).toByteArray())

    fun memories(): List<String> = store.read("memories")?.let { json.decodeFromString<List<String>>(it.toString(Charsets.UTF_8)) }.orEmpty()
    fun saveMemories(m: List<String>) =
        if (m.isEmpty()) store.delete("memories") else store.write("memories", json.encodeToString(m).toByteArray())

    fun alerts(): AlertState = store.read("alerts")?.let { json.decodeFromString<AlertState>(it.toString(Charsets.UTF_8)) } ?: AlertState()
    fun saveAlerts(a: AlertState) = store.write("alerts", json.encodeToString(AlertState.serializer(), a).toByteArray())

    fun history(): List<SavedMessage> =
        store.read("history")?.let { json.decodeFromString<List<SavedMessage>>(it.toString(Charsets.UTF_8)) }.orEmpty()
    fun saveHistory(m: List<SavedMessage>) =
        if (m.isEmpty()) store.delete("history") else store.write("history", json.encodeToString(m.takeLast(100)).toByteArray())
}
