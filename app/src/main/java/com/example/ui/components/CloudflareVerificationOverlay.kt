package com.example.ui.components

import android.annotation.SuppressLint
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.sports.providers.CloudflareVerificationManager
import com.example.data.sports.providers.CloudflareVerificationStatus
import com.example.data.sports.providers.CloudflareVerificationUiState
import com.example.data.sports.providers.LiveSoccerTvWebViewFetcher
import com.example.ui.theme.BroadcastCoral
import com.example.ui.theme.BroadcastDeepEmerald
import com.example.ui.theme.BroadcastElevated
import com.example.ui.theme.BroadcastEmerald
import com.example.ui.theme.BroadcastHairline
import com.example.ui.theme.BroadcastOnAccent
import com.example.ui.theme.BroadcastSurface
import com.example.ui.theme.BroadcastTextPrimary
import com.example.ui.theme.BroadcastTextSecondary
import com.example.ui.theme.BroadcastTextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.coroutines.resume

private val verificationJson = Json { ignoreUnknownKeys = true; isLenient = true }

/**
 * Non-intrusive top bar surfaced ONLY when LiveSoccerTV explicitly requests human Cloudflare
 * verification. Keeps normal app scrolling and scores uninterrupted until the user chooses to verify.
 */
@Composable
fun CloudflareChallengeBanner(
    state: CloudflareVerificationUiState,
    onVerifyClick: () -> Unit,
    onDismissClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = BroadcastSurface,
        border = BorderStroke(0.75.dp, BroadcastHairline),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("cloudflare_challenge_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(BroadcastDeepEmerald, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = BroadcastEmerald,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.cf_banner_title),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = BroadcastTextPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = state.errorMessage ?: stringResource(R.string.cf_banner_subtitle),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BroadcastTextSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                onClick = onVerifyClick,
                color = BroadcastEmerald,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .heightIn(min = 34.dp)
                    .testTag("cf_banner_verify_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.cf_banner_action),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = BroadcastOnAccent,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }

            IconButton(
                onClick = onDismissClick,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("cf_banner_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_close),
                    tint = BroadcastTextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Visible user-assisted Cloudflare verification dialog hosting a hardened Android WebView.
 *
 * - Never spoofs browser User-Agent or bypasses CAPTCHAs automatically.
 * - Preserves session cookies strictly locally via Android CookieManager (never logged).
 * - Confirms real LiveSoccerTV content loaded in DOM before marking access verified.
 */
@Composable
fun CloudflareVerificationDialog(
    state: CloudflareVerificationUiState,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onBlockedError: (String) -> Unit,
    onConfirmAccess: (url: String, html: String, requireChannels: Boolean, onResult: (Boolean) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val targetUrl = remember(state.challengeUrl) {
        state.challengeUrl?.takeIf { CloudflareVerificationManager.isAllowedTargetUrl(it) }
            ?: CloudflareVerificationManager.DEFAULT_VERIFICATION_URL
    }

    var cachePrepared by remember { mutableStateOf(false) }
    var cacheUnavailable by remember { mutableStateOf(false) }
    var rendererCrashed by remember { mutableStateOf(false) }
    var webViewInstanceKey by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember(state.retryNonce) { mutableIntStateOf(15) }
    var isPageLoading by remember(state.retryNonce) { mutableStateOf(true) }
    var isCheckingAccess by remember(state.retryNonce) { mutableStateOf(false) }
    var pageLoadedTick by remember(state.retryNonce) { mutableIntStateOf(0) }
    var isConfirmingBackend by remember(state.retryNonce) { mutableStateOf(false) }
    var lastLoadedUrl by remember(state.retryNonce) { mutableStateOf(targetUrl) }

    val blockedMessage = stringResource(R.string.cf_error_still_blocked)
    val networkErrorMessage = stringResource(R.string.cf_error_network)
    val webViewUnavailableMessage = stringResource(R.string.cf_error_webview_unavailable)

    var handledRetryNonce by remember { mutableIntStateOf(state.retryNonce) }
    LaunchedEffect(Unit) {
        val ready = withContext(Dispatchers.IO) {
            LiveSoccerTvWebViewFetcher.prepareWebViewCacheDirectories(context)
        }
        if (ready) {
            cachePrepared = true
        } else {
            cacheUnavailable = true
            onBlockedError(webViewUnavailableMessage)
        }
    }

    // Trigger reload (or recreate WebView after a renderer crash) when the user explicitly taps Retry
    LaunchedEffect(state.retryNonce, webViewRef, rendererCrashed) {
        if (state.retryNonce > handledRetryNonce &&
            CloudflareVerificationManager.isAllowedTargetUrl(targetUrl)
        ) {
            handledRetryNonce = state.retryNonce
            isPageLoading = true
            isCheckingAccess = false
            isConfirmingBackend = false
            loadProgress = 15
            val wv = webViewRef
            if (rendererCrashed || wv == null) {
                rendererCrashed = false
                webViewInstanceKey++
            } else {
                wv.loadUrl(targetUrl)
            }
        }
    }

    var manualCheckNonce by remember(state.retryNonce) { mutableIntStateOf(0) }
    var lastHandledManualNonce by remember(state.retryNonce) { mutableIntStateOf(0) }

    // Inspect the visible WebView DOM when page finishes, on user Done tap, and periodically
    LaunchedEffect(webViewRef, state.retryNonce, state.isSheetVisible, pageLoadedTick, manualCheckNonce) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!state.isSheetVisible) return@LaunchedEffect

        suspend fun runProbeOnce(showBlockedOnChallenge: Boolean): Boolean {
            if (isConfirmingBackend) return false
            val currentUrl = wv.url
                ?.takeIf { CloudflareVerificationManager.isAllowedTargetUrl(it) }
                ?: lastLoadedUrl
            val isMatchUrl = currentUrl.contains("/match/", ignoreCase = true)
            val probeScript = if (state.requireChannels && isMatchUrl) {
                LiveSoccerTvWebViewFetcher.MATCH_PROBE_JS
            } else {
                LiveSoccerTvWebViewFetcher.SCHEDULE_PROBE_JS
            }

            val probe = evaluateWebViewJsString(wv, probeScript)?.trim().orEmpty()
            return when (probe) {
                "ACCESS_DENIED", "CHALLENGE" -> {
                    isCheckingAccess = false
                    if (showBlockedOnChallenge) {
                        onBlockedError(blockedMessage)
                    }
                    false
                }
                "READY" -> {
                    isCheckingAccess = true
                    isConfirmingBackend = true
                    runCatching { CookieManager.getInstance().flush() }

                    val html = evaluateWebViewJsString(
                        wv,
                        LiveSoccerTvWebViewFetcher.EXTRACT_FULL_HTML_JS
                    ).orEmpty()

                    if (html.length > 200) {
                        onConfirmAccess(currentUrl, html, state.requireChannels && isMatchUrl) { verified ->
                            isConfirmingBackend = false
                            isCheckingAccess = false
                            if (!verified && showBlockedOnChallenge) {
                                onBlockedError(blockedMessage)
                            }
                        }
                        true
                    } else {
                        isConfirmingBackend = false
                        isCheckingAccess = false
                        false
                    }
                }
                else -> {
                    if (showBlockedOnChallenge) {
                        onBlockedError(blockedMessage)
                    }
                    false
                }
            }
        }

        if (manualCheckNonce > lastHandledManualNonce) {
            lastHandledManualNonce = manualCheckNonce
            runProbeOnce(showBlockedOnChallenge = true)
        } else if (pageLoadedTick > 0) {
            delay(250L)
            runProbeOnce(showBlockedOnChallenge = false)
        }

        var accessDeniedPolls = 0
        while (state.isSheetVisible) {
            delay(850L)
            if (isConfirmingBackend) continue

            val currentUrl = wv.url
                ?.takeIf { CloudflareVerificationManager.isAllowedTargetUrl(it) }
                ?: lastLoadedUrl
            val isMatchUrl = currentUrl.contains("/match/", ignoreCase = true)
            val probeScript = if (state.requireChannels && isMatchUrl) {
                LiveSoccerTvWebViewFetcher.MATCH_PROBE_JS
            } else {
                LiveSoccerTvWebViewFetcher.SCHEDULE_PROBE_JS
            }

            val probe = evaluateWebViewJsString(wv, probeScript)?.trim().orEmpty()
            when (probe) {
                "ACCESS_DENIED" -> {
                    accessDeniedPolls++
                    if (accessDeniedPolls >= 2 && state.status != CloudflareVerificationStatus.BLOCKED_ERROR) {
                        onBlockedError(blockedMessage)
                    }
                }
                "CHALLENGE" -> {
                    accessDeniedPolls = 0
                    isCheckingAccess = false
                }
                "READY" -> {
                    accessDeniedPolls = 0
                    runProbeOnce(showBlockedOnChallenge = false)
                }
                else -> Unit
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            color = BroadcastSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(0.75.dp, BroadcastHairline),
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.86f)
                .testTag("cloudflare_verification_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(BroadcastDeepEmerald, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VerifiedUser,
                            contentDescription = null,
                            tint = BroadcastEmerald,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.cf_dialog_title),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = BroadcastTextPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                isCheckingAccess -> stringResource(R.string.cf_status_checking)
                                state.status == CloudflareVerificationStatus.BLOCKED_ERROR ->
                                    stringResource(R.string.cf_status_blocked)
                                else -> stringResource(R.string.cf_dialog_subtitle)
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (state.status == CloudflareVerificationStatus.BLOCKED_ERROR) {
                                    BroadcastCoral
                                } else {
                                    BroadcastTextSecondary
                                }
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!isPageLoading) {
                        Button(
                            onClick = { manualCheckNonce++ },
                            enabled = !isConfirmingBackend,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BroadcastEmerald,
                                contentColor = BroadcastOnAccent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("cf_verify_done_button")
                        ) {
                            Text(
                                text = stringResource(R.string.cf_action_done),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                    }

                    IconButton(
                        onClick = onRetry,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("cf_verify_retry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.player_retry),
                            tint = BroadcastEmerald
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("cf_verify_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_close),
                            tint = BroadcastTextSecondary
                        )
                    }
                }

                if (isPageLoading || isCheckingAccess) {
                    LinearProgressIndicator(
                        progress = { if (isCheckingAccess) 0.92f else (loadProgress.coerceIn(10, 95) / 100f) },
                        color = BroadcastEmerald,
                        trackColor = BroadcastElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                    )
                } else {
                    HorizontalDivider(color = BroadcastHairline, thickness = 0.5.dp)
                }

                // Clear error banner with Retry when verification fails or access stays blocked
                if (!state.errorMessage.isNullOrBlank()) {
                    Surface(
                        color = BroadcastCoral.copy(alpha = 0.12f),
                        border = BorderStroke(0.75.dp, BroadcastCoral.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("cf_error_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = BroadcastCoral,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = state.errorMessage,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = BroadcastTextPrimary,
                                    fontSize = 12.sp
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = onRetry,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BroadcastEmerald,
                                    contentColor = BroadcastOnAccent
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("cf_error_retry_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.player_retry),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                }

                // Visible Android WebView container
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(BroadcastElevated)
                ) {
                    if (cacheUnavailable) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = webViewUnavailableMessage,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = BroadcastTextSecondary
                                )
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onDismiss,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BroadcastEmerald,
                                    contentColor = BroadcastOnAccent
                                )
                            ) {
                                Text(stringResource(R.string.cd_close))
                            }
                        }
                    } else if (rendererCrashed) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = networkErrorMessage,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = BroadcastTextSecondary
                                )
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onRetry,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = BroadcastEmerald,
                                    contentColor = BroadcastOnAccent
                                )
                            ) {
                                Text(stringResource(R.string.player_retry))
                            }
                        }
                    } else if (cachePrepared) {
                        key(webViewInstanceKey) {
                            AndroidView(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("cf_verification_webview"),
                                factory = { viewContext ->
                                    createHardenedVerificationWebView(
                                        context = viewContext,
                                        initialUrl = targetUrl,
                                        onProgress = { progress ->
                                            loadProgress = progress
                                            isPageLoading = progress < 100
                                        },
                                        onPageLoaded = { loadedUrl ->
                                            if (CloudflareVerificationManager.isAllowedTargetUrl(loadedUrl)) {
                                                lastLoadedUrl = loadedUrl
                                            }
                                            isPageLoading = false
                                            pageLoadedTick++
                                        },
                                        onMainFrameError = {
                                            isPageLoading = false
                                            onBlockedError(networkErrorMessage)
                                        },
                                        onRenderProcessCrashed = { crashedView ->
                                            if (webViewRef === crashedView) {
                                                webViewRef = null
                                            }
                                            isPageLoading = false
                                            isCheckingAccess = false
                                            isConfirmingBackend = false
                                            rendererCrashed = true
                                            onBlockedError(networkErrorMessage)
                                        }
                                    ).also { created ->
                                        webViewRef = created
                                    }
                                },
                                onRelease = { wv ->
                                    if (webViewRef === wv) {
                                        webViewRef = null
                                    }
                                    safelyDestroyVerificationWebView(wv)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createHardenedVerificationWebView(
    context: android.content.Context,
    initialUrl: String,
    onProgress: (Int) -> Unit,
    onPageLoaded: (String) -> Unit,
    onMainFrameError: () -> Unit,
    onRenderProcessCrashed: (WebView?) -> Unit
): WebView {
    return WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        // Render verification WebView in software mode inside Dialog windows to avoid
        // emulator/SwiftShader GPU compositor crashes (aw_browser_terminator code -1).
        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
        }
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            loadsImagesAutomatically = true
            blockNetworkImage = false
            mediaPlaybackRequiresUserGesture = true
            cacheMode = WebSettings.LOAD_NO_CACHE
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                safeBrowsingEnabled = false
            }
            // Keep genuine Android WebView User-Agent (no fingerprint spoofing)
        }
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)
        }
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                onProgress(newProgress)
            }
        }
        webViewClient = object : WebViewClient() {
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
                if (request?.isForMainFrame == true) return null
                val host = request?.url?.host.orEmpty()
                val path = request?.url?.path?.lowercase().orEmpty()
                val isHeavyMedia = path.endsWith(".mp4") || path.endsWith(".webm") ||
                    path.endsWith(".m3u8") || path.endsWith(".mp3") || path.endsWith(".ogg")
                if (isHeavyMedia || LiveSoccerTvWebViewFetcher.isBlockedTrackerHost(host)) {
                    return WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                }
                return null
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                runCatching { CookieManager.getInstance().flush() }
                if (!url.isNullOrBlank() && url != "about:blank") {
                    onPageLoaded(url)
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    onMainFrameError()
                }
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                // 403/503 on Cloudflare challenge pages is expected while the CAPTCHA loads;
                // DOM polling determines whether it is an interactive challenge vs hard access block.
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                onRenderProcessCrashed(view)
                safelyDestroyVerificationWebView(view)
                return true
            }
        }

        if (CloudflareVerificationManager.isAllowedTargetUrl(initialUrl)) {
            loadUrl(initialUrl)
        }
    }
}

private const val WEBVIEW_DESTROYED_TAG = "sportsky_webview_destroyed"

private fun safelyDestroyVerificationWebView(wv: WebView?) {
    if (wv == null) return
    if (wv.tag == WEBVIEW_DESTROYED_TAG) return
    wv.tag = WEBVIEW_DESTROYED_TAG
    runCatching {
        CookieManager.getInstance().flush()
        wv.stopLoading()
        wv.webChromeClient = null
        wv.webViewClient = WebViewClient()
        wv.onPause()
        (wv.parent as? ViewGroup)?.removeView(wv)
        wv.removeAllViews()
        wv.destroy()
    }
}

private suspend fun evaluateWebViewJsString(wv: WebView, script: String): String? {
    return withTimeoutOrNull(2_500L) {
        suspendCancellableCoroutine { cont ->
            wv.post {
                if (!cont.isActive) return@post
                runCatching {
                    wv.evaluateJavascript(script) { rawResult ->
                        if (cont.isActive) {
                            val decoded = if (rawResult.isNullOrBlank() || rawResult == "null" || rawResult == "undefined") {
                                null
                            } else {
                                runCatching {
                                    (verificationJson.parseToJsonElement(rawResult) as? JsonPrimitive)?.contentOrNull
                                }.getOrNull() ?: rawResult.trim('"')
                            }
                            cont.resume(decoded)
                        }
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }
}
