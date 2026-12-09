package pl.arenapilot.app

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

const val ARENA_URL = "https://arena.ai/agent"

/** Methods exposed to the injected observer as window.ArenaPilot. */
class ArenaBridge {
    @JavascriptInterface
    fun onEvent(json: String) = AppRepository.ingest(json)

    @JavascriptInterface
    fun heartbeat() = AppRepository.heartbeat()

    @JavascriptInterface
    fun log(message: String) = AppRepository.log(message)
}

/** Kept only so a queued reply can reach the active WebView. Cleared on release. */
object WebViewHolder {
    @Volatile
    var webView: WebView? = null
        private set

    private val _ready = MutableStateFlow(0)
    val ready: StateFlow<Int> = _ready.asStateFlow()

    fun attach(view: WebView) {
        // AndroidView.update runs on every recomposition — stay idempotent or the
        // ready counter would cause an infinite recomposition loop.
        if (webView === view) return
        webView = view
        _ready.value = _ready.value + 1
    }

    fun detach(view: WebView) {
        if (webView == view) webView = null
    }
}

private fun injectReply(view: WebView?, text: String) {
    if (view == null || text.isBlank()) return
    val quoted = JSONObject.quote(text)
    view.evaluateJavascript("window.__ArenaPilotReply && window.__ArenaPilotReply($quoted)") { result ->
        if (result == null || result == "false" || result == "null") {
            AppRepository.log(T.s("Odpowiedź odroczona: obserwator niegotowy", "Reply deferred: observer not ready"))
        } else {
            AppRepository.consumeReply(result)
        }
    }
}

private fun injectObserver(view: WebView?, context: Context) {
    if (view == null) return
    val script = runCatching {
        context.assets.open("arena_observer.js").bufferedReader().use { it.readText() }
    }.getOrNull() ?: return
    view.evaluateJavascript(script) { result ->
        AppRepository.log("observer injected: $result")
        // A reply may have been queued from a notification while the page was loading.
        val pending = AppRepository.pendingReply.value
        if (!pending.isNullOrBlank()) injectReply(view, pending)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ArenaBrowser(
    modifier: Modifier = Modifier,
    url: String = ARENA_URL
) {
    val pending by AppRepository.pendingReply.collectAsState()
    val ready by WebViewHolder.ready.collectAsState()

    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = false
                settings.userAgentString = settings.userAgentString + " ArenaPilot/0.1"

                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        injectObserver(view, context)
                        AppRepository.log("page loaded: $url")
                    }

                    override fun doUpdateVisitedHistory(
                        view: WebView?,
                        url: String?,
                        isReload: Boolean
                    ) {
                        // SPA navigation inside arena.ai does not trigger onPageFinished.
                        injectObserver(view, context)
                    }
                }
                webChromeClient = WebChromeClient()
                addJavascriptInterface(ArenaBridge(), "ArenaPilot")
                WebViewHolder.attach(this)
                loadUrl(url)
            }
        },
        update = { view -> WebViewHolder.attach(view) },
        onRelease = { view ->
            WebViewHolder.detach(view)
            view.destroy()
        }
    )

    LaunchedEffect(pending, ready) {
        if (!pending.isNullOrBlank()) injectReply(WebViewHolder.webView, pending!!)
    }
}
