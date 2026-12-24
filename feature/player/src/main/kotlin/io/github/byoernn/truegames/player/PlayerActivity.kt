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
import android.view.textclassifier.TextClassifier
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceResponse
import android.net.http.SslError
import android.os.Build
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ServiceWorkerController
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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.webkit.JavaScriptReplyProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.ProfileStore
import org.json.JSONArray
import io.github.byoernn.truegames.model.DiagOtlp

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
    private lateinit var diag: DiagLog
    private lateinit var authGate: AuthGate
    private lateinit var guard: RequestGuard

    // Compose-observed UI state
    private var phase by mutableStateOf(PlayerStateMachine.Phase.LOADING)
    private var slowLoad by mutableStateOf(false)
    private var awayFromStart by mutableStateOf(false)
    private var pendingExternal by mutableStateOf<String?>(null)
    private var reportOpen by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        request = readRequest(intent) ?: run { finish(); return }
        if (rulesChanged()) { finish(); return }
        diag = DiagLog.of(this, request.diagnose)
        authGate = AuthGate(AuthLink.catalogIdOf(request.entryId))
        guard = RequestGuard(request.allowedHosts, strict = AuthLink.catalogIdOf(request.entryId) != null)
        activeEntryId = request.entryId
        activeDiag = diag
        if (diag.enabled) logSessionStart(savedInstanceState != null)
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
                canReport = request.reportEmail.isNotBlank() && !request.locked,
                pendingExternal = pendingExternal,
                reportOpen = reportOpen,
                game = fullscreenHost,
                onHandle = { openMenu() },
                onResume = { resumeFromMenu() },
                onReload = { reload() },
                onHome = { clearHistoryOnLoad = true; webView?.loadUrl(request.url) ; resumeFromMenu() },
                onReport = { reportOpen = true },
                onReportSend = { reason -> sendReport(reason); reportOpen = false },
                onReportDismiss = { reportOpen = false },
                onQuit = { endSession() },
                onCancelLoad = { endSession() },
                onRetry = { reload() },
                onOpenInBrowser = if (request.locked) null else ({ openCustomTab(request.url) }),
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
            val profile = ProfileStore.getInstance().getOrCreateProfile(request.profile)
            WebViewCompat.setProfile(wv, request.profile)
            profile.serviceWorkerController.setServiceWorkerClient(GuardedServiceWorkerClient(guard))
        } else {
            // One controller for all games: replaced at every game start.
            ServiceWorkerController.getInstance().setServiceWorkerClient(GuardedServiceWorkerClient(guard))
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
            if (request.locked) {
                // Marked text must not offer "Web search" or "Share": both leave the app.
                disabledActionModeMenuItems = WebSettings.MENU_ITEM_SHARE or WebSettings.MENU_ITEM_WEB_SEARCH or WebSettings.MENU_ITEM_PROCESS_TEXT
            }
            // Lets games recognise the TrueGames player, e.g. to start sign-in with app=1 (AuthLink).
            userAgentString = AuthLink.markUserAgent(userAgentString,
                runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull())
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(wv.settings, true)
        }
        // No "Open" or "Call" for marked addresses and numbers either.
        if (request.locked && android.os.Build.VERSION.SDK_INT >= 27) wv.setTextClassifier(TextClassifier.NO_OP)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, false)
        // Passkeys (way B) only for entries that load truegames-id pages in the player themselves.
        // Other games get no access to the app's sign-in credentials.
        if (request.allowedHosts.any { it.equals(AuthLink.ID_HOST, ignoreCase = true) }) {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)) {
                WebSettingsCompat.setWebAuthenticationSupport(wv.settings, WebSettingsCompat.WEB_AUTHENTICATION_SUPPORT_FOR_APP)
                diag.line("anmeldung", "Passkeys in der WebView eingeschaltet")
            } else diag.line("anmeldung", "Passkeys: WebView unterstützt WebAuthn nicht")
        }
        wv.setDownloadListener { _, _, _, _, _ ->
            Toast.makeText(this, R.string.player_download_blocked, Toast.LENGTH_SHORT).show()
        }
        wv.webViewClient = Client()
        wv.webChromeClient = Chrome()
        if (diag.enabled && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            // Diagnose only: report script errors, failed resources and rejected promises to the console log.
            val origins = request.allowedHosts.map { "https://$it" }.toSet()
            runCatching { WebViewCompat.addDocumentStartJavaScript(wv, DIAG_CAPTURE_JS, origins) }
                .onFailure { diag.line("diag", "Fehler-Erfassung nicht möglich: $it") }
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            // window.TrueGames (truegames-core architektur.md 8.9, diagnose.md 7): only for the entry's own origins.
            // The WebView enforces the origins and tells us the verified sender. "diag" only while diagnose mode is on.
            val origins = request.allowedHosts.map { "https://$it" }.toSet()
            runCatching {
                WebViewCompat.addWebMessageListener(wv, "TrueGames", origins) { _, message, sourceOrigin, isMainFrame, reply ->
                    onGameMessage(message.data, sourceOrigin, isMainFrame, reply)
                }
                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    WebViewCompat.addDocumentStartJavaScript(wv, API_VERSION_JS, origins)
                }
                diag.line("diag", "window.TrueGames bereit für ${origins.joinToString()}")
            }.onFailure { diag.line("diag", "window.TrueGames nicht möglich: $it") }
        }
        return wv
    }

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
            val url = req.url.toString()
            val decision = if (request.locked) UrlPolicy.decideLocked(url, request.allowedHosts, request.loginAllowed)
                else UrlPolicy.decide(url, request.allowedHosts)
            diag.line("nav", "$decision ${if (req.isForMainFrame) "main" else "sub"} ${DiagLog.safeUrl(url)}")
            return when (decision) {
                UrlDecision.LOAD_IN_PLAYER -> false
                UrlDecision.CUSTOM_TAB -> {
                    if (req.isForMainFrame) {
                        val login = AuthLink.isLoginStart(url)
                        if (login) authGate.started(SystemClock.elapsedRealtime())
                        val browser = openCustomTab(url, preferPasskeyBrowser = login)
                        if (login) diag.line("anmeldung", "gestartet im Custom Tab, Browser ${browser ?: "Standard"}")
                    }
                    true
                }
                UrlDecision.CONFIRM_EXTERNAL -> { pendingExternal = url; pause(); true }
                UrlDecision.BLOCK -> {
                    if (request.locked && req.isForMainFrame) Toast.makeText(this@PlayerActivity, R.string.player_locked, Toast.LENGTH_SHORT).show()
                    true
                }
            }
        }

        /** Runs on a WebView thread. Also sees POST forms and iframes, which skip shouldOverrideUrlLoading. */
        override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
            val url = req.url.toString()
            if (guard.allows(url, req.isForMainFrame)) return null
            runOnUiThread { diag.line("sperre", "${req.method} ${if (req.isForMainFrame) "main" else "sub"} ${DiagLog.safeUrl(url)}") }
            return RequestGuard.blocked()
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (!guard.pageAllowed(url)) {
                // Last line of defence, e.g. a POST form to a foreign address: back to the start of the game.
                diag.line("sperre", "fremde Seite verlassen ${DiagLog.safeUrl(url)}")
                Toast.makeText(this@PlayerActivity, R.string.player_foreign_blocked, Toast.LENGTH_SHORT).show()
                clearHistoryOnLoad = true
                view.stopLoading()
                view.loadUrl(request.url)
                return
            }
            diag.line("page", "start ${DiagLog.safeUrl(url)}")
            awayFromStart = !sameDocument(url, request.url)
        }

        // After "Startseite" or the sign-in return the game starts fresh: back must not lead to the pages before.
        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
            // Not for a blocked foreign page: it must disappear from the history, too.
            if (clearHistoryOnLoad && url != null && guard.pageAllowed(url)) { clearHistoryOnLoad = false; view.post { view.clearHistory() } }
        }

        override fun onPageFinished(view: WebView, url: String) {
            diag.line("page", "fertig nach ${SystemClock.elapsedRealtime() - loadStartedAt} ms: ${DiagLog.safeUrl(url)}")
            if (diag.enabled) {
                fullscreenHost.postDelayed({ probe("3 s nach Laden") }, 3_000)
                fullscreenHost.postDelayed({ probe("10 s nach Laden") }, 10_000)
            }
            if (machine.phase == PlayerStateMachine.Phase.LOADING) {
                machine.loaded(); sync()
            }
        }

        override fun onReceivedError(view: WebView, req: WebResourceRequest, error: WebResourceError) {
            diag.line("netz", "Fehler ${error.errorCode} \"${error.description}\" ${if (req.isForMainFrame) "HAUPTSEITE " else ""}${DiagLog.safeUrl(req.url.toString())}")
            if (req.isForMainFrame) { machine.loadFailed(); sync() }
        }

        override fun onReceivedHttpError(view: WebView, req: WebResourceRequest, resp: WebResourceResponse) {
            diag.line("http", "${resp.statusCode} ${resp.reasonPhrase.orEmpty()} ${if (req.isForMainFrame) "HAUPTSEITE " else ""}${DiagLog.safeUrl(req.url.toString())}")
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            diag.line("ssl", "Zertifikatsfehler ${error.primaryError} ${DiagLog.safeUrl(error.url)}")
            handler.cancel()
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            diag.line("absturz", "Render-Prozess beendet, didCrash=${detail.didCrash()}, Priorität=${detail.rendererPriorityAtExit()}")
            // Never crash the app (FR-4 AK): drop the dead WebView and show the crash screen.
            fullscreenHost.removeView(view)
            view.destroy()
            if (webView === view) webView = null
            machine.crashed(); sync()
            return true
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onConsoleMessage(m: ConsoleMessage): Boolean {
            if (diag.enabled) diag.line("js-${m.messageLevel().name.lowercase()}", "${m.message()} (${m.sourceId().substringAfterLast('/')}:${m.lineNumber()})")
            return diag.enabled
        }
        override fun onPermissionRequest(request: PermissionRequest) = request.deny()
        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) =
            callback.invoke(origin, false, false)
        // <input type=file> of the game: Android file picker, one file, only for the entry's own https pages.
        override fun onShowFileChooser(view: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
            val page = view.url?.let(Uri::parse)
            val own = page?.scheme == "https" && request.allowedHosts.any { it.equals(page.host, ignoreCase = true) }
            if (!own || fileDialogOpen) {
                diag.line("datei", if (!own) "Dateiauswahl abgelehnt (fremde Seite)" else "Dateiauswahl abgelehnt (Dialog offen)")
                cb.onReceiveValue(null); return true
            }
            val types = GameFiles.pickerTypes(p.acceptTypes) { android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).apply {
                type = if (types.size == 1) types[0] else "*/*"
                if (types.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, types)
            }
            pendingChooser = cb; fileDialogOpen = true
            diag.line("datei", "Dateiauswahl geöffnet, Typen ${types.joinToString()}")
            runCatching { openLauncher.launch(intent) }.onFailure {
                diag.line("datei", "Dateiauswahl nicht möglich: $it")
                pendingChooser = null; fileDialogOpen = false; cb.onReceiveValue(null)
            }
            return true
        }

        // requestFullscreen() of the game (FR-4 AK)
        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            diag.line("vollbild", "Spiel fordert Vollbild an")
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
        val wv = webView ?: return
        // Start loading only once the WebView has its real size: games that size their canvas once at
        // start-up would otherwise see a 0×0 window.
        if (wv.width > 0 && wv.height > 0) startLoading(wv)
        else {
            var started = false
            val listener = object : View.OnLayoutChangeListener {
                override fun onLayoutChange(v: View, left: Int, top: Int, right: Int, bottom: Int, oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int) {
                    if (v.width == 0 || v.height == 0 || started) return
                    started = true
                    v.removeOnLayoutChangeListener(this)
                    if (webView === v) startLoading(v as WebView)
                }
            }
            wv.addOnLayoutChangeListener(listener)
            // Never hang in LOADING if the view does not get a size for some reason.
            fullscreenHost.postDelayed({
                if (started || webView !== wv) return@postDelayed
                started = true
                wv.removeOnLayoutChangeListener(listener)
                diag.line("page", "WebView hat nach ${LAYOUT_WAIT_MS} ms noch keine Größe – lade trotzdem")
                startLoading(wv)
            }, LAYOUT_WAIT_MS)
        }
        fullscreenHost.postDelayed({
            if (machine.phase == PlayerStateMachine.Phase.LOADING && SystemClock.elapsedRealtime() - loadStartedAt >= SLOW_MS) slowLoad = true
        }, SLOW_MS)
    }

    private fun startLoading(wv: WebView) {
        diag.line("page", "lade ${DiagLog.safeUrl(request.url)} (WebView ${wv.width}×${wv.height} px)")
        wv.loadUrl(request.url)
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

    /** Set before a fresh start of the game page; the next history update clears the back stack. */
    private var clearHistoryOnLoad = false

    private fun onBack() {
        if (customView != null) { webView?.webChromeClient?.onHideCustomView(); return }
        if (reportOpen) { reportOpen = false; return }
        val wv = webView
        if (wv != null && machine.backStaysInGame(wv.canGoBack())) { diag.line("ui", "Zurück im Spiel"); wv.goBack(); return }
        val ended = machine.back()
        if (machine.phase == PlayerStateMachine.Phase.MENU) pause()
        sync()
        if (ended) finishWithResult()
    }

    private fun openMenu() { diag.line("ui", "Menü geöffnet"); machine.openMenu(); pause(); sync() }

    private fun resumeFromMenu() {
        diag.line("ui", "Weiterspielen")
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

    /**
     * Öffnet [url] im Custom Tab. Bei der Anmeldung ([preferPasskeyBrowser]) nimmt die
     * Funktion Chrome, wenn installiert: Manche Browser (z. B. Ecosia) bieten im Custom Tab
     * keine Passkeys an. Sonst der Standardbrowser. Gibt das gewählte Paket zurück, null = Standard.
     */
    private fun openCustomTab(url: String, preferPasskeyBrowser: Boolean = false): String? {
        val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
        val pkg = if (preferPasskeyBrowser) AuthLink.passkeyBrowser(this) else null
        if (pkg != null) tab.intent.setPackage(pkg)
        runCatching { tab.launchUrl(this, Uri.parse(url)) }.onFailure {
            if (pkg != null) runCatching { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, Uri.parse(url)) }
        }
        return pkg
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

    /** The parents switched the parental mode on or changed it since this game was started. */
    private fun rulesChanged(): Boolean =
        runCatching { PlayerContract.epochFile(this).readText() }.getOrDefault("") != request.epoch

    override fun onStart() {
        super.onStart()
        if (!isFinishing && rulesChanged()) endSession()
    }

    override fun onResume() {
        super.onResume()
        diag.line("app", "im Vordergrund, Phase ${machine.phase}")
        resumed = true
        enterImmersive()
        if (machine.phase == PlayerStateMachine.Phase.PLAYING || machine.phase == PlayerStateMachine.Phase.LOADING) {
            webView?.onResume(); webView?.resumeTimers()
        }
        sync()
    }

    override fun onPause() {
        diag.line("app", "pausiert${if (isFinishing) " (wird beendet)" else ""}")
        resumed = false
        sync()
        if (!isFinishing) pause()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView?.saveState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val client = intent.getStringExtra(EXTRA_AUTH_CLIENT) ?: return
        val code = intent.getStringExtra(EXTRA_AUTH_CODE) ?: return
        val state = intent.getStringExtra(EXTRA_AUTH_STATE) ?: return
        val rejected = authGate.accept(client, SystemClock.elapsedRealtime())
        if (rejected != null) { diag.line("anmeldung", "Rücksprung abgelehnt: ${rejected.text}"); return }
        val url = runCatching { AuthLink.returnUrl(request.url, code, state) }.getOrNull() ?: return
        val wv = webView ?: return
        diag.line("anmeldung", "Rücksprung angenommen, gebe Code an das Spiel")
        if (machine.phase == PlayerStateMachine.Phase.MENU) resumeFromMenu()
        clearHistoryOnLoad = true
        wv.loadUrl(url)
    }

    override fun onDestroy() {
        if (activeEntryId == request.entryId) { activeEntryId = null; activeDiag = null }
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
            diagnose = i.getBooleanExtra(PlayerContract.EXTRA_DIAGNOSE, false),
            locked = i.getBooleanExtra(PlayerContract.EXTRA_LOCKED, false),
            loginAllowed = i.getBooleanExtra(PlayerContract.EXTRA_LOGIN_ALLOWED, false),
            epoch = i.getStringExtra(PlayerContract.EXTRA_EPOCH).orEmpty(),
        )
    }

    // ---- Files for games (window.TrueGames saveFile, <input type=file>) ----

    /** A save or open dialog is showing; a second request is refused with "busy". */
    private var fileDialogOpen = false
    private var pendingSave: Pair<GameFiles.SaveRequest, JavaScriptReplyProxy>? = null
    private var pendingChooser: ValueCallback<Array<Uri>>? = null

    private val saveLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val (save, reply) = pendingSave ?: run { fileDialogOpen = false; return@registerForActivityResult }
        pendingSave = null
        val uri = result.data?.data
        if (result.resultCode != RESULT_OK || uri == null) {
            fileDialogOpen = false
            diag.line("datei", "Speichern abgebrochen")
            answer(reply, save.id, GameFiles.CANCELLED); return@registerForActivityResult
        }
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(save.bytes) } }.isSuccess
            }
            fileDialogOpen = false
            diag.line("datei", if (ok) "gespeichert, ${save.bytes.size} Bytes, ${save.mime}" else "Speichern fehlgeschlagen")
            answer(reply, save.id, if (ok) null else GameFiles.WRITE_FAILED)
        }
    }

    private val openLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val cb = pendingChooser
        pendingChooser = null; fileDialogOpen = false
        val uri = result.data?.data?.takeIf { result.resultCode == RESULT_OK }
        diag.line("datei", if (uri != null) "Datei gewählt" else "Dateiauswahl abgebrochen")
        cb?.onReceiveValue(uri?.let { arrayOf(it) })
    }

    private fun answer(reply: JavaScriptReplyProxy, id: String, error: String?) {
        runCatching { reply.postMessage(GameFiles.result(id, error)) }
    }

    private fun onSaveFile(data: String, reply: JavaScriptReplyProxy) {
        when (val parsed = GameFiles.parseSave(data)) {
            is GameFiles.Parsed.Rejected -> {
                diag.line("datei", "Speichern abgelehnt: ${parsed.error}")
                parsed.id?.let { answer(reply, it, parsed.error) }
            }
            is GameFiles.Parsed.Ok -> {
                val save = parsed.request
                if (fileDialogOpen) { diag.line("datei", "Speichern abgelehnt: Dialog offen"); answer(reply, save.id, GameFiles.BUSY); return }
                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(save.mime).putExtra(Intent.EXTRA_TITLE, save.name)
                pendingSave = save to reply; fileDialogOpen = true
                diag.line("datei", "Speichern-Dialog geöffnet, ${save.bytes.size} Bytes, ${save.mime}")
                runCatching { saveLauncher.launch(intent) }.onFailure {
                    diag.line("datei", "Speichern-Dialog nicht möglich: $it")
                    pendingSave = null; fileDialogOpen = false
                    answer(reply, save.id, GameFiles.WRITE_FAILED)
                }
            }
        }
    }

    // ---- Diagnose mode ----

    private val gameMessageTimes = ArrayDeque<Long>()

    /**
     * A message from the game via window.TrueGames, at most 10 per second. "saveFile" opens the save dialog,
     * "diag" is appended to the diagnose log while diagnose mode is on. Anything else is ignored.
     */
    private fun onGameMessage(data: String?, sourceOrigin: Uri, isMainFrame: Boolean, reply: JavaScriptReplyProxy) {
        if (!isMainFrame || data == null) return
        val host = sourceOrigin.host ?: return
        if (sourceOrigin.scheme != "https" || request.allowedHosts.none { it.equals(host, ignoreCase = true) }) return
        val now = SystemClock.elapsedRealtime()
        while (gameMessageTimes.isNotEmpty() && now - gameMessageTimes.first() > 1_000) gameMessageTimes.removeFirst()
        if (gameMessageTimes.size >= MAX_GAME_MESSAGES_PER_S) return
        gameMessageTimes.addLast(now)
        when (GameFiles.typeOf(data)) {
            "saveFile" -> { onSaveFile(data, reply); return }
            "diag" -> if (!diag.enabled) return
            else -> return
        }
        val lines = DiagOtlp.gameLines(data)
        if (lines == null) { diag.line("diag", "Nachricht vom Spiel ignoriert (kein gültiges diag-Format)"); return }
        lines.forEach { (tag, text) -> diag.line(tag, text) }
    }

    private fun logSessionStart(recreated: Boolean) {
        diag.section("Spielstart ${request.title} (${request.entryId})${if (recreated) " – nach Neuaufbau der Ansicht" else ""}")
        val app = runCatching { packageManager.getPackageInfo(packageName, 0) }.getOrNull()
        val web = WebViewCompat.getCurrentWebViewPackage(this)
        val dm = resources.displayMetrics
        diag.line("gerät", "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        diag.line("app", "$packageName ${app?.versionName}")
        diag.line("webview", "${web?.packageName} ${web?.versionName}, Profile: ${WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)}, Startskript: ${WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)}, WebAuthn: ${WebViewFeature.isFeatureSupported(WebViewFeature.WEB_AUTHENTICATION)}")
        diag.line("bild", "${dm.widthPixels}×${dm.heightPixels} px, Dichte ${dm.density}")
        diag.line("spiel", "url=${request.url} hosts=${request.allowedHosts} ausrichtung=${request.orientation} profil=${request.profile} fortschritt=${request.readProgress}")
    }

    /** Snapshot of the page: is anything drawn, and why might it be black? */
    private fun probe(label: String) {
        val wv = webView ?: return
        diag.line("view", "$label: WebView ${wv.width}×${wv.height}, sichtbar=${wv.isShown}, hardware=${wv.isHardwareAccelerated}, Phase ${machine.phase}")
        wv.evaluateJavascript(DIAG_PROBE_JS) { raw ->
            val text = runCatching { if (raw == null || raw == "null") "keine Antwort" else JSONArray("[$raw]").getString(0) }.getOrDefault(raw ?: "keine Antwort")
            diag.line("seite", "$label: $text")
        }
    }

    private fun sameDocument(a: String, b: String) = a.substringBefore('#').trimEnd('/') == b.substringBefore('#').trimEnd('/')

    companion object {
        /** Entry of the player in this process, for [AuthCallbackActivity]. */
        @Volatile var activeEntryId: String? = null
            internal set
        /** Diagnose log of the running player, so the callback can log rejections. */
        @Volatile internal var activeDiag: DiagLog? = null
        internal const val EXTRA_AUTH_CLIENT = "authClient"
        internal const val EXTRA_AUTH_CODE = "authCode"
        internal const val EXTRA_AUTH_STATE = "authState"

        private const val DIAG_CAPTURE_JS = """(function(){
  addEventListener('error', function(e){
    var t = e.target;
    if (t && t !== window && (t.src || t.href)) console.error('[Ressource fehlt] ' + (t.tagName || '') + ' ' + (t.src || t.href));
    else console.error('[Skriptfehler] ' + e.message + ' @ ' + e.filename + ':' + e.lineno + ':' + e.colno);
  }, true);
  addEventListener('unhandledrejection', function(e){
    var r = e.reason; console.error('[Promise abgelehnt] ' + (r && (r.stack || r.message) || r));
  });
})();"""
        private const val DIAG_PROBE_JS = """(function(){try{
  var d=document, b=d.body, cs=b?getComputedStyle(b):null;
  var cv=[].slice.call(d.querySelectorAll('canvas')).map(function(c){var r=c.getBoundingClientRect();
    return c.width+'x'+c.height+'@'+Math.round(r.width)+'x'+Math.round(r.height)+(getComputedStyle(c).display==='none'?' versteckt':'');});
  var mid=d.elementFromPoint(innerWidth/2, innerHeight/2);
  var midS=mid?(mid.tagName+(mid.id?'#'+mid.id:'')+(mid.className&&mid.className.baseVal===undefined?'.'+String(mid.className).trim().split(/\s+/).join('.'):'')):'-';
  var vis=[].slice.call(b?b.children:[]).filter(function(e){var s=getComputedStyle(e);return s.display!=='none'&&s.visibility!=='hidden'&&+s.opacity>0&&e.getBoundingClientRect().height>0;}).length;
  return 'readyState='+d.readyState+' sichtbar='+d.visibilityState+' fenster='+innerWidth+'x'+innerHeight+' dpr='+devicePixelRatio
    +' body-kinder='+(b?b.children.length:0)+' davon-sichtbar='+vis+' text='+(b?b.innerText.length:0)+' "'+(b?b.innerText.slice(0,80).replace(/\s+/g,' '):'')+'"'
    +' hintergrund='+(cs?cs.backgroundColor:'-')+' mitte='+midS+' canvas=['+cv.join(', ')+']'
    +' sw='+(navigator.serviceWorker&&navigator.serviceWorker.controller?navigator.serviceWorker.controller.scriptURL:'keiner')
    +' sprache='+navigator.language+' ua="'+navigator.userAgent+'"';
}catch(e){return 'Probe-Fehler: '+e;}})()"""
        private const val MAX_GAME_MESSAGES_PER_S = 10
        private const val API_VERSION_JS = "(function(){try{if(window.TrueGames&&!window.TrueGames.apiVersion)window.TrueGames.apiVersion=2;}catch(e){}})();"
        private const val SLOW_MS = 10_000L
        private const val LAYOUT_WAIT_MS = 2_000L
        private const val MAX_PROGRESS_BYTES = 64 * 1024
        private const val READ_PROGRESS_JS = "(function(){try{return localStorage.getItem('truegames.progress');}catch(e){return null;}})()"
        private const val PAUSE_MEDIA_JS =
            "(function(){try{document.querySelectorAll('audio,video').forEach(function(m){m.pause();});}catch(e){}})()"
    }
}
