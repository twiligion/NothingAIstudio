package com.example

import android.content.Context
import android.net.Uri
import android.webkit.WebSettings
import java.util.Locale

object AIStudioConfig {
  const val DEFAULT_URL = "https://aistudio.google.com/"
  const val NEW_PROMPT_URL = "https://aistudio.google.com/prompts/new_chat"
  const val API_KEYS_URL = "https://aistudio.google.com/app/apikey"
  const val AI_STUDIO_ORIGIN = "https://aistudio.google.com"
  const val DOWNLOAD_JS_OBJECT = "aiStudioAssistDownload"

  const val PREFS_NAME = "ai_studio_prefs"
  const val PREF_DESKTOP_MODE = "desktop_mode"
  const val PREF_RESTRICTED_MODE = "restricted_mode"

  /**
   * Minimal root domains covering Google AI Studio, Google Sign-In, APIs,
   * static assets, and developer docs without redundant subdomain entries.
   */
  private val ALLOWED_ROOT_DOMAINS: HashSet<String> = hashSetOf(
    "google.com",
    "googleapis.com",
    "gstatic.com",
    "googleusercontent.com",
    "ai.google.dev",
    "accounts.youtube.com",
    "gemini.google.com"
  )

  @Volatile
  private var cachedMobileUserAgent: String? = null

  private val cachedDesktopUserAgent: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
    val arch = System.getProperty("os.arch")?.takeIf { it.isNotBlank() } ?: "x86_64"
    "Mozilla/5.0 (X11; Linux $arch) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
  }

  /**
   * Lock-free parent-domain lookup for high-frequency WebView request interception.
   * Walks dot boundaries from exact host up to its root domain (typically 1-3 steps).
   */
  fun isAllowed(host: String?): Boolean {
    if (host.isNullOrEmpty()) return false
    var candidate = host.lowercase(Locale.ROOT)
    // Strip trailing dot if present (FQDN form)
    if (candidate.endsWith('.')) {
      candidate = candidate.dropLast(1)
      if (candidate.isEmpty()) return false
    }

    while (true) {
      if (ALLOWED_ROOT_DOMAINS.contains(candidate)) return true
      val dotIndex = candidate.indexOf('.')
      if (dotIndex == -1 || dotIndex == candidate.lastIndex) return false
      candidate = candidate.substring(dotIndex + 1)
    }
  }

  fun isAllowedUri(uri: Uri?): Boolean {
    if (uri == null) return false
    val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
    return when (scheme) {
      "about", "blob", "data" -> true
      "https", "http" -> isAllowed(uri.host)
      else -> false
    }
  }

  fun isExternalScheme(scheme: String?): Boolean {
    if (scheme == null) return false
    return when (scheme.lowercase(Locale.ROOT)) {
      "https", "http", "blob", "data", "about" -> false
      else -> true
    }
  }

  /**
   * Builds and caches a clean Chrome User-Agent for Android WebView that avoids
   * Google Account sign-in "403: disallowed_useragent" by stripping "; wv" and "Version/x.y".
   */
  fun getMobileUserAgent(context: Context): String {
    cachedMobileUserAgent?.let { return it }
    val defaultUa = runCatching {
      WebSettings.getDefaultUserAgent(context.applicationContext)
    }.getOrDefault(
      "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    )

    var cleaned = defaultUa.replace("; wv", "")
    val versionIdx = cleaned.indexOf("Version/")
    if (versionIdx != -1) {
      val endIdx = cleaned.indexOf(' ', versionIdx)
      cleaned = if (endIdx != -1) {
        cleaned.removeRange(versionIdx, endIdx + 1)
      } else {
        cleaned.substring(0, versionIdx).trimEnd()
      }
    }
    cachedMobileUserAgent = cleaned
    return cleaned
  }

  fun getDesktopUserAgent(): String = cachedDesktopUserAgent

  fun resolveUserAgent(context: Context, isDesktopMode: Boolean): String {
    return if (isDesktopMode) getDesktopUserAgent() else getMobileUserAgent(context)
  }
}
