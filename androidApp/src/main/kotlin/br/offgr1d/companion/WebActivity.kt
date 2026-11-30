package br.offgr1d.companion

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import br.offgr1d.companion.ui.Palette

/**
 * Página do 0FF-GR1D aberta dentro do app. Só o site do projeto carrega aqui: link para fora vai ao navegador.
 * Câmera só para o site, só quando a página pede e a pessoa deixa. Não passa pelo Tor.
 */
class WebActivity : ComponentActivity() {
    private val app get() = application as App
    private var web: WebView? = null
    private var pageTitle by mutableStateOf("0FF-GR1D")
    private var loaded by mutableIntStateOf(0)
    private var pending: PermissionRequest? = null
    private var files: ValueCallback<Array<Uri>>? = null

    private val camera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        pending?.let { r -> if (ok) r.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) else r.deny() }
        pending = null
    }

    private val chooser = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        files?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res.resultCode, res.data))
        files = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = app.companion.state.value.settings
        if (settings.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        val start = intent.getStringExtra(URL)?.takeIf(::allowed) ?: return finish()

        val view = WebView(this).apply {
            this.settings.javaScriptEnabled = true
            this.settings.domStorageEnabled = true
            this.settings.allowFileAccess = false
            this.settings.allowContentAccess = false
            this.settings.setSupportMultipleWindows(false)
            this.settings.mediaPlaybackRequiresUserGesture = true
            // O site reconhece a 2B (js/in-app.js) e esconde o que esta tela já tem: cabeçalho, voltar, rodapé, chatbot.
            this.settings.userAgentString = this.settings.userAgentString + " $APP_MARK"
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url.toString()
                    if (allowed(url)) return false
                    outside(url)
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onReceivedTitle(view: WebView, t: String?) {
                    pageTitle = t?.substringBefore(" - ")?.ifBlank { null } ?: "0FF-GR1D"
                }

                override fun onProgressChanged(view: WebView, p: Int) {
                    loaded = p
                }

                override fun onPermissionRequest(request: PermissionRequest) = runOnUiThread {
                    val site = request.origin.scheme == "https" && request.origin.host == HOST
                    if (!site || PermissionRequest.RESOURCE_VIDEO_CAPTURE !in request.resources) return@runOnUiThread request.deny()
                    if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                    } else {
                        pending?.deny()
                        pending = request
                        camera.launch(Manifest.permission.CAMERA)
                    }
                }

                override fun onPermissionRequestCanceled(request: PermissionRequest) {
                    if (pending == request) pending = null
                }

                override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                    files?.onReceiveValue(null)
                    files = callback
                    return try {
                        chooser.launch(params.createIntent())
                        true
                    } catch (e: ActivityNotFoundException) {
                        files = null
                        false
                    }
                }
            }
            loadUrl(start)
        }
        web = view

        onBackPressedDispatcher.addCallback(this) { back() }

        setContent {
            Column(Modifier.fillMaxSize().background(Palette.Bg).safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().background(Palette.Panel), verticalAlignment = Alignment.CenterVertically) {
                    Bar("‹ VOLTAR", Palette.Cyan) { back() }
                    Text(
                        pageTitle, Modifier.weight(1f), color = Palette.Text, fontSize = 13.sp, fontFamily = FontFamily.Monospace,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Bar("NAVEGADOR", Palette.Dim) { (web?.url ?: start).let(::outside) }
                    Bar("FECHAR", Palette.Dim) { finish() }
                }
                if (settings.useTor) Text(
                    "Esta página não passa pelo Tor.", Modifier.fillMaxWidth().background(Palette.Panel).padding(horizontal = 12.dp, vertical = 4.dp),
                    color = Palette.Yellow, fontSize = 12.sp,
                )
                if (loaded in 1..99) LinearProgressIndicator(progress = { loaded / 100f }, modifier = Modifier.fillMaxWidth(), color = Palette.Green)
                AndroidView({ view }, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Bar(label: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) = Text(
        label, Modifier.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 14.dp),
        color = color, fontSize = 12.sp, fontFamily = FontFamily.Monospace,
    )

    private fun back() {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else finish()
    }

    /** Fora do site do projeto: o navegador decide. */
    private fun outside(url: String) {
        if (!url.startsWith("https://") && !url.startsWith("mailto:") && !url.startsWith("tel:")) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            app.companion.notice("Nenhum app para abrir isso.")
        }
    }

    override fun onDestroy() {
        pending?.deny()
        pending = null
        files?.onReceiveValue(null)
        files = null
        web?.let { it.stopLoading(); it.destroy() }
        web = null
        super.onDestroy()
    }

    companion object {
        private const val URL = "url"
        private const val HOST = "alexandre-augusto-art.github.io"
        const val APP_MARK = "0FFGR1D-2B/1"

        /** Só páginas do próprio projeto abrem dentro do app. */
        fun allowed(url: String) = url.startsWith("https://$HOST/") && ".." !in url

        fun intent(c: Context, url: String) = Intent(c, WebActivity::class.java).putExtra(URL, url)

        /** Pânico: apaga cookies, armazenamento das páginas e cache. */
        fun wipe(c: Context) = Handler(Looper.getMainLooper()).post {
            runCatching {
                WebStorage.getInstance().deleteAllData()
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebView(c).apply { clearCache(true); clearHistory(); destroy() }
            }
        }
    }
}
