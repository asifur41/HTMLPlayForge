package com.htmlplayforge.app.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.htmlplayforge.app.preview.ConsoleParser
import com.htmlplayforge.app.preview.Diagnostic
import com.htmlplayforge.app.preview.ErrorHints
import com.htmlplayforge.app.preview.PreviewSecurity
import com.htmlplayforge.app.preview.ProjectPathHandler
import com.htmlplayforge.app.settings.AppTheme
import com.htmlplayforge.app.settings.ThemeManager
import com.htmlplayforge.app.utils.LinkOpener
import com.htmlplayforge.app.utils.Prefs
import com.htmlplayforge.app.utils.Ui
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File

/**
 * The preview: a locked-down WebView, filling 100% of the space it is given, plus the
 * error/tip panel underneath it (empty and invisible when there is nothing to report).
 */
class PreviewView(private val activity: Activity) : LinearLayout(activity) {
    private val pathHandler = ProjectPathHandler()
    private val loader = WebViewAssetLoader.Builder()
        .setDomain(PreviewSecurity.HOST)
        .addPathHandler("/", pathHandler)
        .build()

    private val webHost = FrameLayout(activity)
    val diagnosticsPanel = DiagnosticsPanel(activity)
    private var webView: WebView? = null
    private var lastUrl: String? = null
    private var theme: AppTheme = ThemeManager.current()

    /** True while a page is loading (Run button shows Reload when false). */
    var onLoadingChanged: (Boolean) -> Unit = {}
    /** The person tapped an error header in the diagnostics panel. */
    var onDiagnosticClick: (Diagnostic) -> Unit = {}
    /** A runtime JS error or an intercepted console.error arrived from the page. */
    var onRuntimeDiagnostic: (Diagnostic) -> Unit = {}

    init {
        orientation = VERTICAL
        addView(webHost, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(diagnosticsPanel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        diagnosticsPanel.onEntryClick = { onDiagnosticClick(it) }
        createWebView()
        applyTheme(theme)
    }

    // ----------------------------------------------------- web view
    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView() {
        val wv = WebView(activity)
        wv.setBackgroundColor(Color.WHITE)
        val s = wv.settings
        s.javaScriptEnabled = Prefs.runJavaScript
        s.domStorageEnabled = true
        s.allowFileAccess = false
        s.allowContentAccess = false
        @Suppress("DEPRECATION")
        s.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        s.allowUniversalAccessFromFileURLs = false
        s.setGeolocationEnabled(false)
        s.setSupportMultipleWindows(false)
        s.javaScriptCanOpenWindowsAutomatically = false
        s.mediaPlaybackRequiresUserGesture = true
        s.cacheMode = WebSettings.LOAD_NO_CACHE
        s.setSupportZoom(true)
        s.builtInZoomControls = false
        WebView.setWebContentsDebuggingEnabled(false)

        installErrorBridge(wv)

        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val r = loader.shouldInterceptRequest(request.url)
                if (r != null) return r
                // anything that is not our own address: empty 403
                return WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (PreviewSecurity.isProjectUrl(url)) return false
                if (PreviewSecurity.isWebLink(url)) askOpenInBrowser(url)
                return true // never leave the project
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { onLoadingChanged(true) }
            override fun onPageFinished(view: WebView, url: String?) { onLoadingChanged(false) }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                post { recreateWebView() }
                return true
            }
        }

        wv.webChromeClient = object : WebChromeClient() {
            // Deliberately no onConsoleMessage handling here: the injected bridge below is the
            // single source for errors, so nothing is reported twice.
            override fun onConsoleMessage(m: ConsoleMessage): Boolean = true

            override fun onJsAlert(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
                return showDialog(message, null, result, null, false)
            }

            override fun onJsConfirm(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
                return showDialog(message, null, result, null, true)
            }

            override fun onJsPrompt(view: WebView, url: String?, message: String?, defaultValue: String?, result: JsPromptResult): Boolean {
                return showDialog(message, defaultValue ?: "", result, result, true)
            }
        }

        webHost.removeAllViews()
        webHost.addView(wv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        webView = wv
    }

    /**
     * Runs before any script on the page (no text is inserted into the HTML, so there is never
     * any line-number drift to correct for). Forwards window.onerror, unhandledrejection and
     * console.error to [RuntimeBridge], which turns each into one Diagnostic.
     */
    private fun installErrorBridge(wv: WebView) {
        wv.addJavascriptInterface(RuntimeBridge(), BRIDGE_NAME)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(wv, BRIDGE_SCRIPT, setOf("*"))
        }
    }

    private inner class RuntimeBridge {
        @JavascriptInterface
        fun report(json: String) {
            post {
                try {
                    val o = JSONObject(json)
                    val source = if (o.optString("source") == "console") Diagnostic.Source.CONSOLE else Diagnostic.Source.RUNTIME
                    val rawMessage = o.optString("message", "Script error.")
                    val rawFile = o.optString("file", "")
                    var line = o.optInt("line", 0)
                    val external = rawMessage.contains("Script error") || (rawFile.isNotEmpty() && ConsoleParser.fileFromSource(rawFile) == null)
                    if (line <= 0) line = 1 // clamp: an unknown or 0 line still has to point somewhere
                    val file = ConsoleParser.fileFromSource(rawFile) ?: currentFileHint
                    val tip = ErrorHints.hintFor(rawMessage)
                        ?: if (external) "This error came from a script loaded from outside your project, so the browser hides its details."
                        else "Check the message above for the exact name or line that is causing this."
                    onRuntimeDiagnostic(Diagnostic(file, line, o.optInt("column", 1).coerceAtLeast(1), rawMessage, tip, source))
                } catch (t: Throwable) { /* a malformed report must never crash the app */ }
            }
        }
    }

    /** Set by MainActivity before each load, so a bridge report with no resolvable file still lands somewhere. */
    var currentFileHint: String = "index.html"

    /** Shows alert, confirm or prompt as a Material dialog. Always answers the page. */
    private fun showDialog(message: String?, promptDefault: String?, result: JsResult, prompt: JsPromptResult?, hasCancel: Boolean): Boolean {
        if (activity.isFinishing) { result.cancel(); return true }
        try {
            val b = MaterialAlertDialogBuilder(activity).setMessage(message ?: "")
            val input: EditText? = if (promptDefault != null && prompt != null) EditText(activity) else null
            if (input != null) {
                input.setText(promptDefault)
                val box = LinearLayout(activity)
                val p = Ui.dp(activity, 20)
                box.setPadding(p, 0, p, 0)
                box.addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                b.setView(box)
            }
            b.setPositiveButton("OK") { _, _ ->
                if (prompt != null && input != null) prompt.confirm(input.text.toString()) else result.confirm()
            }
            if (hasCancel) b.setNegativeButton("Cancel") { _, _ -> result.cancel() }
            b.setOnCancelListener { result.cancel() }
            b.show()
        } catch (t: Throwable) {
            result.cancel()
        }
        return true
    }

    private fun askOpenInBrowser(url: String) {
        if (!Prefs.askBeforeLink) { LinkOpener.open(activity, url); return }
        MaterialAlertDialogBuilder(activity)
            .setTitle("Open in your browser?")
            .setMessage(url)
            .setPositiveButton("Open") { _, _ -> LinkOpener.open(activity, url) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun recreateWebView() {
        val old = webView
        webView = null
        try { old?.destroy() } catch (t: Throwable) { }
        createWebView()
        lastUrl?.let { webView?.loadUrl(it) }
    }

    // -------------------------------------------------------- public
    fun setProjectRoot(root: File?) { pathHandler.projectRoot = root }
    fun setOverride(path: String, text: String) { pathHandler.overrides[path] = text }
    fun clearOverrides() { pathHandler.overrides.clear() }

    /** Loads a page of the project. [path] is relative to the project folder. */
    fun load(path: String) {
        val url = "https://${PreviewSecurity.HOST}/" + Uri.encode(path, "/")
        lastUrl = url
        currentFileHint = path
        applySettings()
        webView?.loadUrl(url)
    }

    fun showMessage(html: String) {
        pathHandler.overrides["__message__.html"] = html
        load("__message__.html")
    }

    fun reload() {
        val u = lastUrl
        if (u != null) { applySettings(); webView?.loadUrl(u) }
    }

    fun applySettings() {
        webView?.settings?.javaScriptEnabled = Prefs.runJavaScript
    }

    fun showDiagnostics(list: List<Diagnostic>) { diagnosticsPanel.show(list) }

    fun clearPreviewData() {
        try {
            WebStorage.getInstance().deleteAllData()
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        } catch (t: Throwable) { }
    }

    fun onPause() { webView?.onPause(); webView?.pauseTimers() }
    fun onResume() { webView?.onResume(); webView?.resumeTimers() }

    fun destroy() {
        val old = webView
        webView = null
        try {
            webHost.removeAllViews()
            old?.stopLoading()
            old?.destroy()
        } catch (t: Throwable) { }
    }

    fun applyTheme(t: AppTheme) {
        theme = t
        setBackgroundColor(t.bg)
        webHost.setBackgroundColor(if (t.dark) 0xFF111111.toInt() else 0xFFE0E0E0.toInt())
        diagnosticsPanel.applyTheme(t)
    }

    companion object {
        private const val BRIDGE_NAME = "__hpfBridge"
        private val BRIDGE_SCRIPT = """
            (function () {
              function send(payload) {
                try { window.$BRIDGE_NAME && window.$BRIDGE_NAME.report(JSON.stringify(payload)); } catch (e) {}
              }
              window.addEventListener('error', function (e) {
                send({
                  source: 'runtime',
                  message: e.message || 'Script error.',
                  file: e.filename || location.href,
                  line: (typeof e.lineno === 'number') ? e.lineno : 0,
                  column: (typeof e.colno === 'number') ? e.colno : 1
                });
              });
              window.addEventListener('unhandledrejection', function (e) {
                var reason = e.reason;
                var msg = (reason && reason.message) ? reason.message : String(reason);
                send({ source: 'runtime', message: 'Uncaught (in promise) ' + msg, file: location.href, line: 0, column: 1 });
              });
              var originalError = console.error;
              console.error = function () {
                try {
                  var parts = Array.prototype.slice.call(arguments).map(function (a) {
                    try { return (typeof a === 'string') ? a : JSON.stringify(a); } catch (e) { return String(a); }
                  });
                  send({ source: 'console', message: parts.join(' '), file: location.href, line: 0, column: 1 });
                } catch (e) {}
                if (originalError) originalError.apply(console, arguments);
              };
            })();
        """.trimIndent()
    }
}
