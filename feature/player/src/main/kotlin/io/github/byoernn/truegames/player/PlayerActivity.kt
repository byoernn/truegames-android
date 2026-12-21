package io.github.byoernn.truegames.player

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.ProfileStore
import org.json.JSONArray

/**
 * Plays one web/PWA game in a hardened WebView (spec FR-4). Runs in process ":player".
 * No ads, no JavaScript interface, no file/content access, foreign hosts in a Custom Tab.
 */
class PlayerActivity : ComponentActivity() {

    private lateinit var request: PlayerRequest
    private var webView: WebView? = null
    private lateinit var fullscreenHost: FrameLayout
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private val machine = PlayerStateMachine()
    private val timer = ActiveTimer { SystemClock.elapsedRealtime() }
    private var resumed = false
    private var lastProgress: String? = null
    private var loadStartedAt = 0L

    // Compose-observed UI state
    private var phase by mutableStateOf(PlayerStateMachine.Phase.LOADING)
    private var slowLoad by mutableStateOf(false)
    private var awayFromStart by mutableStateOf(false)
    private var pendingExternal by mutableStateOf<String?>(null)
    private var reportOpen by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        request = readRequest(intent) ?: run { finish(); return }
        requestedOrientation = when (request.orientation) {
            "portrait" -> ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
            "landscape" -> ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
        enterImmersive()

        fullscreenHost = FrameLayout(this)
        val wv = createWebView()
        webView = wv
        fullscreenHost.addView(wv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = onBack()
        })

        setContent {
            PlayerScreen(
                title = request.title,
                phase = phase,
                slowLoad = slowLoad,
                showHome = awayFromStart,
                canReport = request.reportEmail.isNotBlank(),
                pendingExternal = pendingExternal,
                reportOpen = reportOpen,
                game = { AndroidView(factory = { fullscreenHost }) },
                onHandle = { openMenu() },
                onResume = { resumeFromMenu() },
                onReload = { reload() },
                onHome = { webView?.loadUrl(request.url) ; resumeFromMenu() },
                onReport = { reportOpen = true },
                onReportSend = { reason -> sendReport(reason); reportOpen = false },
                onReportDismiss = { reportOpen = false },
                onQuit = { endSession() },
                onCancelLoad = { endSession() },
                onRetry = { reload() },
                onOpenInBrowser = { openCustomTab(request.url) },
                onConfirmExternal = { url -> pendingExternal = null; openExternal(url) },
                onDismissExternal = { pendingExternal = null },
            )
        }

        if (savedInstanceState == null) load() else wv.restoreState(savedInstanceState)
    }

    // ---- WebView setup (FR-4.4/4.5) ----

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView {
        val wv = WebView(this)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            // Must be set before the WebView is used for anything else.
            ProfileStore.getInstance().getOrCreateProfile(request.profile)
            WebViewCompat.setProfile(wv, request.profile)
        }
        wv.setBackgroundColor(android.graphics.Color.BLACK)
        with(wv.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false) // window.open → shouldOverrideUrlLoading
            javaScriptCanOpenWindowsAutomatically = false
            setGeolocationEnabled(false)
            builtInZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(wv.settings, true)
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, false)
        wv.setDownloadListener { _, _, _, _, _ ->
            Toast.makeText(this, R.string.player_download_blocked, Toast.LENGTH_SHORT).show()
        }
        wv.webViewClient = Client()
        wv.webChromeClient = Chrome()
        return wv
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
            val url = req.url.toString()
            return when (UrlPolicy.decide(url, request.allowedHosts)) {
                UrlDecision.LOAD_IN_PLAYER -> false
                UrlDecision.CUSTOM_TAB -> { if (req.isForMainFrame) openCustomTab(url); true }
                UrlDecision.CONFIRM_EXTERNAL -> { pendingExternal = url; pause(); true }
                UrlDecision.BLOCK -> true
            }
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            awayFromStart = !sameDocument(url, request.url)
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (machine.phase == PlayerStateMachine.Phase.LOADING) {
                machine.loaded(); sync()
            }
        }

        override fun onReceivedError(view: WebView, req: WebResourceRequest, error: WebResourceError) {
            if (req.isForMainFrame) { machine.loadFailed(); sync() }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // Never crash the app (FR-4 AK): drop the dead WebView and show the crash screen.
            fullscreenHost.removeView(view)
            view.destroy()
            if (webView === view) webView = null
            machine.crashed(); sync()
            return true
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onPermissionRequest(request: PermissionRequest) = request.deny()
        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) =
            callback.invoke(origin, false, false)
        override fun onShowFileChooser(view: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
            cb.onReceiveValue(null); return true
        }

        // requestFullscreen() of the game (FR-4 AK)
        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            customView?.let { callback.onCustomViewHidden(); return }
            customView = view; customViewCallback = callback
            fullscreenHost.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }

        override fun onHideCustomView() {
            customView?.let { fullscreenHost.removeView(it) }
            customView = null
            customViewCallback?.onCustomViewHidden(); customViewCallback = null
        }
    }

    // ---- Session flow ----

    private fun load() {
        loadStartedAt = SystemClock.elapsedRealtime()
        slowLoad = false
        sync()
        webView?.loadUrl(request.url)
        fullscreenHost.postDelayed({
            if (machine.phase == PlayerStateMachine.Phase.LOADING && SystemClock.elapsedRealtime() - loadStartedAt >= SLOW_MS) slowLoad = true
        }, SLOW_MS)
    }

    private fun reload() {
        machine.reload()
        if (webView == null) {
            val wv = createWebView()
            webView = wv
            fullscreenHost.addView(wv, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            load()
        } else {
            webView?.onResume(); webView?.resumeTimers()
            loadStartedAt = SystemClock.elapsedRealtime(); slowLoad = false
            webView?.reload()
            sync()
        }
    }

    private fun onBack() {
        if (customView != null) { webView?.webChromeClient?.onHideCustomView(); return }
        if (reportOpen) { reportOpen = false; return }
        val ended = machine.back()
        if (machine.phase == PlayerStateMachine.Phase.MENU) pause()
        sync()
        if (ended) finishWithResult()
    }

    private fun openMenu() { machine.openMenu(); pause(); sync() }

    private fun resumeFromMenu() {
        machine.resume(); sync()
        if (resumed) { webView?.onResume(); webView?.resumeTimers() }
    }

    private fun endSession() { machine.quit(); sync(); finishWithResult() }

    /** Pauses JS timers and media (audio stops on app switch, FR-4 AK). Also reads progress (19.3). */
    private fun pause() {
        webView?.evaluateJavascript(PAUSE_MEDIA_JS, null)
        webView?.onPause()
        webView?.pauseTimers()
        readProgress(null)
    }

    private fun sync() {
        phase = machine.phase
        timer.update(resumed && machine.phase == PlayerStateMachine.Phase.PLAYING)
    }

    private fun readProgress(then: (() -> Unit)?) {
        val wv = webView
        val sameOrigin = wv?.url?.let { UrlPolicy.hostOf(it) } == UrlPolicy.hostOf(request.url)
        if (!request.readProgress || wv == null || !sameOrigin) { then?.invoke(); return }
        wv.evaluateJavascript(READ_PROGRESS_JS) { raw ->
            // evaluateJavascript returns a JSON-encoded string literal or "null".
            val value = runCatching { if (raw == null || raw == "null") null else JSONArray("[$raw]").getString(0) }.getOrNull()
            if (value != null && value.toByteArray().size <= MAX_PROGRESS_BYTES) lastProgress = value
            then?.invoke()
        }
    }

    private var finishing = false
    private fun finishWithResult() {
        if (finishing) return
        finishing = true
        timer.update(false)
        readProgress {
            setResult(RESULT_OK, Intent()
                .putExtra(PlayerContract.RESULT_ENTRY_ID, request.entryId)
                .putExtra(PlayerContract.RESULT_ACTIVE_MS, timer.totalMs)
                .putExtra(PlayerContract.RESULT_END_REASON, (machine.endReason ?: EndReason.USER).wire)
                .putExtra(PlayerContract.RESULT_PROGRESS, lastProgress))
            finish()
        }
    }

    // ---- Outside links ----

    private fun openCustomTab(url: String) {
        runCatching { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, Uri.parse(url)) }
    }

    private fun openExternal(url: String) {
        runCatching {
            val intent = if (url.startsWith("intent:")) Intent.parseUri(url, Intent.URI_INTENT_SCHEME).apply {
                addCategory(Intent.CATEGORY_BROWSABLE); component = null; selector = null
            } else Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        }.onFailure { Toast.makeText(this, R.string.player_no_app, Toast.LENGTH_SHORT).show() }
    }

    private fun sendReport(reason: String) {
        val subject = getString(R.string.player_report_subject, request.title)
        val body = getString(R.string.player_report_body, reason, request.entryId, webView?.url ?: request.url)
        runCatching {
            startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_EMAIL, arrayOf(request.reportEmail))
                .putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, body))
        }
    }

    // ---- Lifecycle ----

    override fun onResume() {
        super.onResume()
        resumed = true
        enterImmersive()
        if (machine.phase == PlayerStateMachine.Phase.PLAYING || machine.phase == PlayerStateMachine.Phase.LOADING) {
            webView?.onResume(); webView?.resumeTimers()
        }
        sync()
    }

    override fun onPause() {
        resumed = false
        sync()
        if (!isFinishing) pause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView?.saveState(outState)
    }

    override fun onDestroy() {
        webView?.let { fullscreenHost.removeView(it); it.stopLoading(); it.destroy() }
        webView = null
        super.onDestroy()
    }

    private fun enterImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun readRequest(i: Intent): PlayerRequest? {
        val id = i.getStringExtra(PlayerContract.EXTRA_ENTRY_ID) ?: return null
        val url = i.getStringExtra(PlayerContract.EXTRA_URL) ?: return null
        val hosts = i.getStringArrayExtra(PlayerContract.EXTRA_HOSTS)?.toList().orEmpty()
        if (UrlPolicy.decide(url, hosts) != UrlDecision.LOAD_IN_PLAYER) return null
        return PlayerRequest(
            entryId = id,
            title = i.getStringExtra(PlayerContract.EXTRA_TITLE).orEmpty(),
            url = url,
            allowedHosts = hosts,
            orientation = i.getStringExtra(PlayerContract.EXTRA_ORIENTATION) ?: "any",
            profile = i.getStringExtra(PlayerContract.EXTRA_PROFILE) ?: "default",
            readProgress = i.getBooleanExtra(PlayerContract.EXTRA_READ_PROGRESS, false),
            reportEmail = i.getStringExtra(PlayerContract.EXTRA_REPORT_EMAIL).orEmpty(),
        )
    }

    private fun sameDocument(a: String, b: String) = a.substringBefore('#').trimEnd('/') == b.substringBefore('#').trimEnd('/')

    companion object {
        private const val SLOW_MS = 10_000L
        private const val MAX_PROGRESS_BYTES = 64 * 1024
        private const val READ_PROGRESS_JS = "(function(){try{return localStorage.getItem('truegames.progress');}catch(e){return null;}})()"
        private const val PAUSE_MEDIA_JS =
            "(function(){try{document.querySelectorAll('audio,video').forEach(function(m){m.pause();});}catch(e){}})()"
    }
}
