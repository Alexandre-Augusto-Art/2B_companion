package br.offgr1d.companion

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import br.offgr1d.companion.knowledge.PageRunner
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Página do site aberta fora da tela para a 2B usar uma ferramenta: carrega a página, chama
 * window.OFFGRID_2B[fn](input) e devolve o resultado em JSON. Mesmas regras das páginas dentro do app: só o site do
 * projeto, sem acesso a arquivos. A página não tem ponte com o app: recebe só o texto de entrada.
 */
class HiddenPage(private val context: Context) : PageRunner {
    private val lock = Mutex()

    @SuppressLint("SetJavaScriptEnabled")
    override suspend fun run(url: String, fn: String, input: String): String = lock.withLock {
        require(WebActivity.allowed(url)) { "página fora do site" }
        withContext(Dispatchers.Main) {
            val web = WebView(context.applicationContext)
            try {
                web.settings.javaScriptEnabled = true
                web.settings.domStorageEnabled = true
                web.settings.allowFileAccess = false
                web.settings.allowContentAccess = false
                web.settings.setSupportMultipleWindows(false)
                web.settings.mediaPlaybackRequiresUserGesture = true
                web.settings.userAgentString = web.settings.userAgentString + " ${WebActivity.APP_MARK}"
                val loaded = CompletableDeferred<Unit>()
                web.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true // fica na página
                    override fun onPageFinished(view: WebView, url: String) { loaded.complete(Unit) }
                }
                web.loadUrl(url)
                loaded.await()
                val q = { s: String -> JSONObject.quote(s) }
                web.eval(
                    "(function(){window.__offgrid2b=null;var f=window.OFFGRID_2B&&window.OFFGRID_2B[${q(fn)}];" +
                        "if(typeof f!=='function'){window.__offgrid2b='{\"ok\":false}';return}" +
                        "Promise.resolve(f(${q(input)})).then(function(r){window.__offgrid2b=JSON.stringify(r)}," +
                        "function(){window.__offgrid2b='{\"ok\":false}'})})()",
                )
                // A função pode esperar a página carregar dados: confere até ter resposta (quem chama põe o limite de tempo).
                var v = web.eval("window.__offgrid2b")
                while (v == "null" || v.isEmpty()) {
                    delay(150)
                    v = web.eval("window.__offgrid2b")
                }
                JSONArray("[$v]").getString(0)
            } finally {
                web.stopLoading()
                web.destroy()
            }
        }
    }

    private suspend fun WebView.eval(js: String): String = suspendCancellableCoroutine { c ->
        evaluateJavascript(js) { c.resume(it ?: "null") }
    }
}
