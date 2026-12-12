package com.example.data.sports.providers

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

enum class CloudflareVerificationStatus {
    IDLE,
    CHALLENGE_REQUIRED,
    VERIFYING,
    VERIFIED,
    BLOCKED_ERROR
}

data class CloudflareVerificationUiState(
    val status: CloudflareVerificationStatus = CloudflareVerificationStatus.IDLE,
    val challengeUrl: String? = null,
    val requireChannels: Boolean = false,
    val isSheetVisible: Boolean = false,
    val isBannerDismissed: Boolean = false,
    val hasAutoPromptedThisSession: Boolean = false,
    val errorMessage: String? = null,
    val verifiedAtEpochMs: Long? = null,
    val retryNonce: Int = 0
) {
    val shouldShowBanner: Boolean
        get() = !isSheetVisible &&
            !isBannerDismissed &&
            !challengeUrl.isNullOrBlank() &&
            (status == CloudflareVerificationStatus.CHALLENGE_REQUIRED ||
                status == CloudflareVerificationStatus.BLOCKED_ERROR)
}

/**
 * Coordinates user-assisted Cloudflare verification when direct and background requests
 * encounter an interactive CAPTCHA or access-denied challenge on LiveSoccerTV.
 *
 * Guarantees:
 * - Only allows HTTPS navigation on LiveSoccerTV and Cloudflare challenge domains.
 * - Automatically presents the visible CAPTCHA verification prompt once when access is blocked,
 *   and never re-opens it repeatedly once access is verified or dismissed by the user.
 * - Preserves verification session strictly locally in Android's WebView CookieManager.
 */
class CloudflareVerificationManager {

    private val _state = MutableStateFlow(CloudflareVerificationUiState())
    val state: StateFlow<CloudflareVerificationUiState> = _state.asStateFlow()

    fun reportChallengeDetected(
        url: String,
        requireChannels: Boolean = false,
        autoOpenSheet: Boolean = false
    ) {
        if (!isAllowedTargetUrl(url)) return
        val nowMs = System.currentTimeMillis()
        _state.update { current ->
            // Do not interrupt an already-open verification sheet or immediately re-prompt after verification
            if (current.isSheetVisible) return@update current
            val recentlyVerified = current.verifiedAtEpochMs != null &&
                (nowMs - current.verifiedAtEpochMs) < RECENT_VERIFICATION_COOLDOWN_MS
            if (recentlyVerified && current.status == CloudflareVerificationStatus.VERIFIED) {
                return@update current
            }
            val shouldAutoOpenPrompt = autoOpenSheet &&
                !current.hasAutoPromptedThisSession &&
                !current.isBannerDismissed
            if (shouldAutoOpenPrompt) {
                current.copy(
                    status = CloudflareVerificationStatus.VERIFYING,
                    challengeUrl = url,
                    requireChannels = requireChannels,
                    isSheetVisible = true,
                    isBannerDismissed = false,
                    hasAutoPromptedThisSession = true,
                    errorMessage = null,
                    retryNonce = current.retryNonce + 1
                )
            } else {
                val sameUrlDismissed = current.isBannerDismissed && current.challengeUrl == url
                current.copy(
                    status = CloudflareVerificationStatus.CHALLENGE_REQUIRED,
                    challengeUrl = url,
                    requireChannels = requireChannels,
                    isBannerDismissed = sameUrlDismissed,
                    errorMessage = null
                )
            }
        }
    }

    fun reportAccessConfirmedSilently() {
        val nowMs = System.currentTimeMillis()
        _state.update { current ->
            if (current.status == CloudflareVerificationStatus.IDLE && !current.isSheetVisible) {
                return@update current
            }
            current.copy(
                status = CloudflareVerificationStatus.VERIFIED,
                isSheetVisible = false,
                isBannerDismissed = false,
                errorMessage = null,
                verifiedAtEpochMs = nowMs
            )
        }
    }

    fun openVerificationSheet(
        overrideUrl: String? = null,
        requireChannels: Boolean? = null
    ) {
        _state.update { current ->
            val candidateUrl = overrideUrl?.takeIf { isAllowedTargetUrl(it) }
                ?: current.challengeUrl?.takeIf { isAllowedTargetUrl(it) }
                ?: DEFAULT_VERIFICATION_URL
            current.copy(
                status = CloudflareVerificationStatus.VERIFYING,
                challengeUrl = candidateUrl,
                requireChannels = requireChannels ?: current.requireChannels,
                isSheetVisible = true,
                isBannerDismissed = false,
                errorMessage = null,
                retryNonce = current.retryNonce + 1
            )
        }
    }

    fun dismissVerificationSheet() {
        _state.update { current ->
            val nextStatus = when (current.status) {
                CloudflareVerificationStatus.VERIFIED -> CloudflareVerificationStatus.VERIFIED
                CloudflareVerificationStatus.BLOCKED_ERROR -> CloudflareVerificationStatus.BLOCKED_ERROR
                else -> CloudflareVerificationStatus.CHALLENGE_REQUIRED
            }
            current.copy(
                status = nextStatus,
                isSheetVisible = false
            )
        }
    }

    fun dismissBanner() {
        _state.update { it.copy(isBannerDismissed = true) }
    }

    fun markVerified() {
        val nowMs = System.currentTimeMillis()
        _state.update { current ->
            current.copy(
                status = CloudflareVerificationStatus.VERIFIED,
                isSheetVisible = false,
                isBannerDismissed = false,
                errorMessage = null,
                verifiedAtEpochMs = nowMs
            )
        }
    }

    fun markBlockedError(message: String) {
        _state.update { current ->
            current.copy(
                status = CloudflareVerificationStatus.BLOCKED_ERROR,
                errorMessage = message
            )
        }
    }

    fun requestRetry() {
        _state.update { current ->
            val targetUrl = current.challengeUrl?.takeIf { isAllowedTargetUrl(it) }
                ?: DEFAULT_VERIFICATION_URL
            current.copy(
                status = CloudflareVerificationStatus.VERIFYING,
                challengeUrl = targetUrl,
                isSheetVisible = true,
                errorMessage = null,
                retryNonce = current.retryNonce + 1
            )
        }
    }

    companion object {
        const val DEFAULT_VERIFICATION_URL = "https://www.livesoccertv.com/schedules/"
        private const val RECENT_VERIFICATION_COOLDOWN_MS = 20_000L

        /**
         * Strict allowlist for primary verification target URLs (HTTPS on livesoccertv.com only).
         */
        fun isAllowedTargetUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            val parsed = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return false
            if (!"https".equals(parsed.scheme, ignoreCase = true)) return false
            val host = parsed.host?.lowercase(Locale.US)?.trim().orEmpty()
            return host == "livesoccertv.com" || host.endsWith(".livesoccertv.com")
        }

        /**
         * Strict allowlist for visible WebView top-level navigation:
         * Permits HTTPS on LiveSoccerTV and official Cloudflare/Turnstile/hCaptcha challenge hosts only.
         * Blocks javascript:, file:, content:, data:, intent:, http:, and unrelated third-party sites.
         */
        fun isAllowedWebViewNavigation(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            val trimmed = url.trim()
            if (trimmed == "about:blank") return true
            val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
            if (!"https".equals(parsed.scheme, ignoreCase = true)) return false
            val host = parsed.host?.lowercase(Locale.US)?.trim().orEmpty()
            if (host.isEmpty()) return false
            return host == "livesoccertv.com" ||
                host.endsWith(".livesoccertv.com") ||
                host == "challenges.cloudflare.com" ||
                host == "cloudflare.com" ||
                host.endsWith(".cloudflare.com") ||
                host == "hcaptcha.com" ||
                host.endsWith(".hcaptcha.com") ||
                host == "recaptcha.net" ||
                host.endsWith(".recaptcha.net") ||
                host.endsWith(".gstatic.com")
        }
    }
}
