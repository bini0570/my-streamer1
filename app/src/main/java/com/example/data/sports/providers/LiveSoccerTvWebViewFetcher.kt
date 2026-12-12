package com.example.data.sports.providers

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

sealed class LiveSoccerTvFetchOutcome {
    data class Loaded(val html: String) : LiveSoccerTvFetchOutcome()
    data class ChallengeDetected(val url: String) : LiveSoccerTvFetchOutcome()
    data object Unavailable : LiveSoccerTvFetchOutcome()
    data object Failed : LiveSoccerTvFetchOutcome()
}

/**
 * Abstraction for fetching rendered HTML from LiveSoccerTV so JVM unit tests can run
 * without requiring an Android WebView runtime.
 */
interface LiveSoccerTvPageFetcher {
    suspend fun fetchRenderedHtml(url: String, requireChannels: Boolean = false): String?

    suspend fun fetchRenderedPage(
        url: String,
        requireChannels: Boolean = false
    ): LiveSoccerTvFetchOutcome {
        val html = fetchRenderedHtml(url = url, requireChannels = requireChannels)
        return when {
            html.isNullOrBlank() -> LiveSoccerTvFetchOutcome.Failed
            LiveSoccerTvClient.looksLikeCloudflareChallenge(html) ->
                LiveSoccerTvFetchOutcome.ChallengeDetected(url)
            else -> LiveSoccerTvFetchOutcome.Loaded(html)
        }
    }
}

/**
 * Background Android WebView session fetcher for `livesoccertv.com`.
 *
 * Uses Android's genuine WebView runtime (no User-Agent/fingerprint spoofing) and shares the
 * local on-device [CookieManager] session established after user-assisted verification.
 * Whenever an interactive Cloudflare CAPTCHA or access-denied screen is encountered, returns
 * [LiveSoccerTvFetchOutcome.ChallengeDetected] immediately rather than attempting automatic bypass.
 */
class LiveSoccerTvWebViewFetcher(
    context: Context
) : LiveSoccerTvPageFetcher {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val fetchMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var webView: WebView? = null

    @Volatile
    private var webViewUnavailable = false

    override suspend fun fetchRenderedHtml(
        url: String,
        requireChannels: Boolean
    ): String? {
        return when (val outcome = fetchRenderedPage(url = url, requireChannels = requireChannels)) {
            is LiveSoccerTvFetchOutcome.Loaded -> outcome.html
            else -> null
        }
    }

    override suspend fun fetchRenderedPage(
        url: String,
        requireChannels: Boolean
    ): LiveSoccerTvFetchOutcome {
        if (!CloudflareVerificationManager.isAllowedTargetUrl(url)) {
            return LiveSoccerTvFetchOutcome.Failed
        }
        if (webViewUnavailable) return LiveSoccerTvFetchOutcome.Unavailable
        return fetchMutex.withLock {
            if (webViewUnavailable) return@withLock LiveSoccerTvFetchOutcome.Unavailable
            withTimeoutOrNull(TOTAL_PAGE_TIMEOUT_MS) {
                loadAndExtract(url = url, requireChannels = requireChannels)
            }.also {
                clearIdlePage()
            } ?: LiveSoccerTvFetchOutcome.Failed
        }
    }

    private suspend fun loadAndExtract(
        url: String,
        requireChannels: Boolean
    ): LiveSoccerTvFetchOutcome {
        if (webView == null) {
            val cacheReady = withContext(Dispatchers.IO) { prepareWebViewCacheDirectories(appContext) }
            if (!cacheReady) {
                webViewUnavailable = true
                return LiveSoccerTvFetchOutcome.Unavailable
            }
        }
        val wv = withContext(Dispatchers.Main) { getOrCreateWebView() }
            ?: return LiveSoccerTvFetchOutcome.Unavailable

        val loadResult = loadUrlWaitingForFinish(wv, url)
        if (loadResult == InitialLoadStatus.FAILED) {
            return LiveSoccerTvFetchOutcome.Failed
        }

        val deadlineMs = System.currentTimeMillis() + DOM_POLL_BUDGET_MS
        var clickedIntlTab = false
        var nonChallengeSettledPolls = 0
        var challengePolls = 0

        while (System.currentTimeMillis() < deadlineMs) {
            val probe = evaluateJsonString(wv, if (requireChannels) MATCH_PROBE_JS else SCHEDULE_PROBE_JS)
                ?.trim()
                .orEmpty()

            if (probe == "CHALLENGE" || probe == "ACCESS_DENIED") {
                challengePolls++
                // Report ChallengeDetected promptly so the visible user-assisted CAPTCHA dialog opens
                if (challengePolls >= MAX_CHALLENGE_POLLS || loadResult == InitialLoadStatus.HTTP_CHALLENGE_STATUS) {
                    return LiveSoccerTvFetchOutcome.ChallengeDetected(url)
                }
                delay(POLL_INTERVAL_MS)
                continue
            }

            if (requireChannels) {
                if (probe == "READY") {
                    if (!clickedIntlTab) {
                        clickedIntlTab = true
                        evaluateJsonString(wv, EXPAND_INTL_TAB_JS)
                        delay(500L)
                    }
                    val html = evaluateJsonString(wv, EXTRACT_FULL_HTML_JS).orEmpty()
                    return classifyExtractedHtml(url, html, sawHttpChallenge = loadResult == InitialLoadStatus.HTTP_CHALLENGE_STATUS)
                }
                if (loadResult == InitialLoadStatus.HTTP_CHALLENGE_STATUS && nonChallengeSettledPolls >= 2) {
                    return LiveSoccerTvFetchOutcome.ChallengeDetected(url)
                }
                if (!clickedIntlTab && nonChallengeSettledPolls == 1) {
                    clickedIntlTab = true
                    evaluateJsonString(wv, EXPAND_INTL_TAB_JS)
                }
                nonChallengeSettledPolls++
                if (nonChallengeSettledPolls >= 5) {
                    val html = evaluateJsonString(wv, EXTRACT_FULL_HTML_JS).orEmpty()
                    return classifyExtractedHtml(url, html, sawHttpChallenge = loadResult == InitialLoadStatus.HTTP_CHALLENGE_STATUS)
                }
            } else {
                if (probe == "READY") {
                    val html = evaluateJsonString(wv, EXTRACT_FULL_HTML_JS).orEmpty()
                    return classifyExtractedHtml(url, html, sawHttpChallenge = loadResult == InitialLoadStatus.HTTP_CHALLENGE_STATUS)
                }
                if (loadResult == InitialLoadStatus.HTTP_CHALLENGE_STATUS && nonChallengeSettledPolls >= 2) {
                    return LiveSoccerTvFetchOutcome.ChallengeDetected(url)
                }
                nonChallengeSettledPolls++
                if (nonChallengeSettledPolls >= 5) {
                    val html = evaluateJsonString(wv, EXTRACT_FULL_HTML_JS).orEmpty()
                    return classifyExtractedHtml(url, html, sawHttpChallenge = loadResult == InitialLoadStatus.HTTP_CHALLENGE_STATUS)
                }
            }

            delay(POLL_INTERVAL_MS)
        }

        if (loadResult == InitialLoadStatus.HTTP_CHALLENGE_STATUS) {
            return LiveSoccerTvFetchOutcome.ChallengeDetected(url)
        }
        val finalHtml = evaluateJsonString(wv, EXTRACT_FULL_HTML_JS).orEmpty()
        return classifyExtractedHtml(url, finalHtml, sawHttpChallenge = false)
    }

    private fun classifyExtractedHtml(
        url: String,
        html: String,
        sawHttpChallenge: Boolean
    ): LiveSoccerTvFetchOutcome {
        if (html.length <= 200) {
            return if (sawHttpChallenge) {
                LiveSoccerTvFetchOutcome.ChallengeDetected(url)
            } else {
                LiveSoccerTvFetchOutcome.Failed
            }
        }
        if (sawHttpChallenge || LiveSoccerTvClient.looksLikeCloudflareChallenge(html)) {
            return LiveSoccerTvFetchOutcome.ChallengeDetected(url)
        }
        return LiveSoccerTvFetchOutcome.Loaded(html)
    }

    private enum class InitialLoadStatus {
        FINISHED,
        HTTP_CHALLENGE_STATUS,
        FAILED
    }

    private suspend fun loadUrlWaitingForFinish(wv: WebView, url: String): InitialLoadStatus {
        var sawHttpChallengeStatus = false
        return withTimeoutOrNull(INITIAL_LOAD_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont: CancellableContinuation<InitialLoadStatus> ->
                var completed = false

                fun finishOnce(status: InitialLoadStatus) {
                    if (!completed && cont.isActive) {
                        completed = true
                        cont.resume(status)
                    }
                }

                mainHandler.post {
                    if (!cont.isActive) return@post
                    wv.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val target = request?.url?.toString()
                            return !CloudflareVerificationManager.isAllowedWebViewNavigation(target)
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url ?: return null
                            if (shouldBlockRequest(reqUrl, request.isForMainFrame)) {
                                return emptyWebResourceResponse()
                            }
                            return null
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: WebResourceResponse?
                        ) {
                            if (request?.isForMainFrame == true) {
                                val code = errorResponse?.statusCode ?: 0
                                if (code == 403 || code == 429 || code == 503) {
                                    sawHttpChallengeStatus = true
                                }
                            }
                        }

                        override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                            if (loadedUrl != null && loadedUrl != "about:blank") {
                                finishOnce(
                                    if (sawHttpChallengeStatus) {
                                        InitialLoadStatus.HTTP_CHALLENGE_STATUS
                                    } else {
                                        InitialLoadStatus.FINISHED
                                    }
                                )
                            }
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            if (request?.isForMainFrame == true) {
                                finishOnce(
                                    if (sawHttpChallengeStatus) {
                                        InitialLoadStatus.HTTP_CHALLENGE_STATUS
                                    } else {
                                        InitialLoadStatus.FAILED
                                    }
                                )
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?
                        ): Boolean {
                            val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                detail?.didCrash() ?: true
                            } else {
                                true
                            }
                            Log.w(TAG, "Background WebView renderer exited (didCrash=$didCrash); recovering safely")
                            if (webView === view) {
                                webView = null
                            }
                            webViewUnavailable = true
                            safelyDestroyWebView(view)
                            finishOnce(InitialLoadStatus.FAILED)
                            return true
                        }
                    }

                    cont.invokeOnCancellation {
                        mainHandler.post {
                            runCatching { wv.stopLoading() }
                        }
                    }

                    runCatching {
                        wv.loadUrl(
                            url,
                            mapOf(
                                "Accept-Language" to "en-US,en;q=0.9",
                                "Referer" to "https://www.livesoccertv.com/"
                            )
                        )
                    }.onFailure {
                        finishOnce(InitialLoadStatus.FAILED)
                    }
                }
            }
        } ?: if (sawHttpChallengeStatus) {
            InitialLoadStatus.HTTP_CHALLENGE_STATUS
        } else {
            InitialLoadStatus.FAILED
        }
    }

    private suspend fun evaluateJsonString(wv: WebView, script: String): String? {
        return withTimeoutOrNull(JS_EVAL_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                mainHandler.post {
                    if (!cont.isActive) return@post
                    runCatching {
                        wv.evaluateJavascript(script) { rawResult ->
                            if (cont.isActive) {
                                cont.resume(decodeJsString(rawResult))
                            }
                        }
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }
    }

    private fun decodeJsString(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null" || raw == "undefined") return null
        return runCatching {
            val el = json.parseToJsonElement(raw)
            (el as? JsonPrimitive)?.contentOrNull
        }.getOrNull() ?: raw.trim('"')
    }

    private suspend fun clearIdlePage() {
        withContext(Dispatchers.Main) {
            runCatching {
                webView?.stopLoading()
                webView?.loadUrl("about:blank")
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun getOrCreateWebView(): WebView? {
        webView?.let { return it }
        return try {
            val wv = WebView(appContext)
            // Keep headless off-screen WebView off the GPU compositor and allow safe OOM reclaim
            wv.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
            }
            wv.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                loadsImagesAutomatically = false
                blockNetworkImage = true
                mediaPlaybackRequiresUserGesture = true
                cacheMode = WebSettings.LOAD_NO_CACHE
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    safeBrowsingEnabled = false
                }
                // Preserve genuine Android WebView User-Agent (no fingerprint spoofing)
            }
            runCatching {
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                cm.setAcceptThirdPartyCookies(wv, true)
            }
            webView = wv
            wv
        } catch (t: Throwable) {
            Log.w(TAG, "Android WebView unavailable for LiveSoccerTV fallback: ${t.message}")
            webViewUnavailable = true
            null
        }
    }

    private fun safelyDestroyWebView(wv: WebView?) {
        if (wv == null) return
        if (wv.tag == WEBVIEW_DESTROYED_TAG) return
        wv.tag = WEBVIEW_DESTROYED_TAG
        runCatching {
            wv.stopLoading()
            wv.webChromeClient = null
            wv.webViewClient = WebViewClient()
            wv.onPause()
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.removeAllViews()
            wv.destroy()
        }
    }

    private fun shouldBlockRequest(uri: Uri, isMainFrame: Boolean): Boolean {
        if (isMainFrame) return false
        val host = uri.host?.lowercase(Locale.US).orEmpty()
        if (host.isEmpty()) return false

        // Always allow Cloudflare / Turnstile / CAPTCHA / CDN helper assets so pages render accurately
        if (host.contains("cloudflare") ||
            host.contains("turnstile") ||
            host.contains("hcaptcha") ||
            host.contains("recaptcha") ||
            host.endsWith("gstatic.com") ||
            host.contains("jsdelivr") ||
            host.contains("jquery")
        ) {
            return false
        }

        // Block known ad/analytics trackers
        if (BLOCKED_HOST_SUBSTRINGS.any { it in host }) {
            return true
        }

        val path = uri.path?.lowercase(Locale.US).orEmpty()
        if (BLOCKED_EXTENSIONS.any { path.endsWith(it) }) {
            return true
        }

        // Block unrelated third-party subresources outside LiveSoccerTV
        if (!host.endsWith("livesoccertv.com")) {
            return true
        }
        return false
    }

    private fun emptyWebResourceResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    companion object {
        private const val TAG = "LiveSoccerTvWebView"
        private const val WEBVIEW_DESTROYED_TAG = "sportsky_bg_webview_destroyed"
        private const val TOTAL_PAGE_TIMEOUT_MS = 14_000L
        private const val INITIAL_LOAD_TIMEOUT_MS = 9_000L
        private const val DOM_POLL_BUDGET_MS = 6_500L
        private const val POLL_INTERVAL_MS = 450L
        private const val MAX_CHALLENGE_POLLS = 3
        private const val JS_EVAL_TIMEOUT_MS = 2_500L

        /**
         * Ensures Android's Chromium WebView cache directories exist and are writable before
         * WebView initializes its Simple Cache Backend.
         */
        fun prepareWebViewCacheDirectories(context: Context): Boolean {
            return runCatching {
                val baseCacheDir = context.applicationContext.cacheDir ?: return false
                if (!baseCacheDir.exists()) {
                    baseCacheDir.mkdirs()
                }
                val requiredDirs = listOf(
                    File(baseCacheDir, "WebView/Default/HTTP Cache"),
                    File(baseCacheDir, "WebView/Default/HTTP Cache/Code Cache/js"),
                    File(baseCacheDir, "WebView/Default/HTTP Cache/Code Cache/wasm")
                )
                for (dir in requiredDirs) {
                    if (dir.exists() && !dir.isDirectory) {
                        dir.delete()
                    }
                    if (!dir.exists()) {
                        dir.mkdirs()
                    }
                    dir.setReadable(true, true)
                    dir.setWritable(true, true)
                    dir.setExecutable(true, true)
                    if (!dir.exists() || !dir.isDirectory || !dir.canWrite()) {
                        return false
                    }
                }
                true
            }.getOrDefault(false)
        }

        private val BLOCKED_EXTENSIONS = listOf(
            ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg", ".ico",
            ".woff", ".woff2", ".ttf", ".eot", ".otf",
            ".mp4", ".webm", ".mp3", ".ogg", ".pdf"
        )

        private val BLOCKED_HOST_SUBSTRINGS = listOf(
            "doubleclick", "googlesyndication", "google-analytics", "googletagmanager",
            "googleadservices", "facebook.", "fbcdn", "twitter.", "tiktok",
            "taboola", "outbrain", "criteo", "pubmatic", "adnxs", "amazon-adsystem",
            "rubiconproject", "openx", "casalemedia", "quantserve", "scorecardresearch",
            "hotjar", "clarity.ms", "onesignal", "newrelic"
        )

        internal fun isBlockedTrackerHost(host: String): Boolean {
            val lower = host.lowercase(Locale.US)
            if (lower.isEmpty()) return false
            if (lower.contains("cloudflare") ||
                lower.contains("turnstile") ||
                lower.contains("hcaptcha") ||
                lower.contains("recaptcha") ||
                lower.endsWith("gstatic.com") ||
                lower.contains("jsdelivr") ||
                lower.contains("jquery") ||
                lower.endsWith("livesoccertv.com")
            ) {
                return false
            }
            return BLOCKED_HOST_SUBSTRINGS.any { it in lower }
        }

        internal const val SCHEDULE_PROBE_JS = """
            (function() {
              try {
                var t = (document.title || '').toLowerCase();
                var bodyText = (document.body && document.body.innerText ? document.body.innerText.slice(0, 1200) : '').toLowerCase();
                if (t.indexOf('attention required') >= 0 ||
                    bodyText.indexOf('sorry, you have been blocked') >= 0 ||
                    bodyText.indexOf('error 1020') >= 0 ||
                    bodyText.indexOf('403 forbidden') >= 0 ||
                    (bodyText.indexOf('access denied') >= 0 && bodyText.indexOf('cloudflare') >= 0)) {
                  return 'ACCESS_DENIED';
                }
                if (t.indexOf('just a moment') >= 0 ||
                    bodyText.indexOf('checking your browser') >= 0 ||
                    bodyText.indexOf('verify you are human') >= 0 ||
                    bodyText.indexOf('performing security verification') >= 0 ||
                    bodyText.indexOf('enable javascript and cookies to continue') >= 0 ||
                    (bodyText.indexOf('ray id') >= 0 && bodyText.indexOf('cloudflare') >= 0) ||
                    document.querySelector('#cf-wrapper, .cf-browser-verification, #challenge-running, #challenge-stage, #turnstile-wrapper, .cf-turnstile, input[name="cf-turnstile-response"], iframe[src*="challenges.cloudflare.com"], iframe[src*="turnstile"], iframe[src*="hcaptcha"]')) {
                  return 'CHALLENGE';
                }
                var links = document.querySelectorAll('a[href*="/match/"]');
                if (links && links.length > 0) return 'READY';
                var hasSiteNav = document.querySelector('a[href*="/schedules/"], a[href*="/competitions/"], .schedules, #schedules');
                if (document.readyState === 'complete' && hasSiteNav && bodyText.length > 150) {
                  return 'READY';
                }
                return 'LOADING';
              } catch (e) {
                return 'LOADING';
              }
            })();
        """

        internal const val MATCH_PROBE_JS = """
            (function() {
              try {
                var t = (document.title || '').toLowerCase();
                var bodyText = (document.body && document.body.innerText ? document.body.innerText.slice(0, 1200) : '').toLowerCase();
                if (t.indexOf('attention required') >= 0 ||
                    bodyText.indexOf('sorry, you have been blocked') >= 0 ||
                    bodyText.indexOf('error 1020') >= 0 ||
                    bodyText.indexOf('403 forbidden') >= 0 ||
                    (bodyText.indexOf('access denied') >= 0 && bodyText.indexOf('cloudflare') >= 0)) {
                  return 'ACCESS_DENIED';
                }
                if (t.indexOf('just a moment') >= 0 ||
                    bodyText.indexOf('checking your browser') >= 0 ||
                    bodyText.indexOf('verify you are human') >= 0 ||
                    bodyText.indexOf('performing security verification') >= 0 ||
                    bodyText.indexOf('enable javascript and cookies to continue') >= 0 ||
                    (bodyText.indexOf('ray id') >= 0 && bodyText.indexOf('cloudflare') >= 0) ||
                    document.querySelector('#cf-wrapper, .cf-browser-verification, #challenge-running, #challenge-stage, #turnstile-wrapper, .cf-turnstile, input[name="cf-turnstile-response"], iframe[src*="challenges.cloudflare.com"], iframe[src*="turnstile"], iframe[src*="hcaptcha"]')) {
                  return 'CHALLENGE';
                }
                var ch = document.querySelectorAll('a[href*="/channels/"], a[href*="/channel/"], .b_channel, #wc_table tr, table#intl tr');
                return ch && ch.length > 0 ? 'READY' : 'LOADING';
              } catch (e) {
                return 'LOADING';
              }
            })();
        """

        internal const val EXPAND_INTL_TAB_JS = """
            (function() {
              try {
                var triggers = document.querySelectorAll('a[href*="#intl"], [data-target*="intl"], .intl_tab, a, button');
                for (var i = 0; i < triggers.length; i++) {
                  var txt = (triggers[i].textContent || '').trim().toLowerCase();
                  if (txt === 'international coverage' || txt === 'international' || txt.indexOf('all international') >= 0) {
                    triggers[i].click();
                    break;
                  }
                }
              } catch (e) {}
              return 'OK';
            })();
        """

        internal const val EXTRACT_FULL_HTML_JS = """
            (function() {
              try {
                return document.documentElement ? document.documentElement.outerHTML : '';
              } catch (e) {
                return '';
              }
            })();
        """
    }
}
