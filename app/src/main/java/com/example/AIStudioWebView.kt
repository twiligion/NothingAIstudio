package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.ContextCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.util.Collections

/**
 * Thread-safe state holder accessed from Chromium's background IO thread
 * inside [WebViewClient.shouldInterceptRequest].
 */
class WebViewPolicyState(initialRestricted: Boolean) {
  @Volatile
  var isRestrictedMode: Boolean = initialRestricted
}

private val EMPTY_BYTE_ARRAY = ByteArray(0)

private fun blockedResponse(): WebResourceResponse = WebResourceResponse(
  "text/plain",
  "UTF-8",
  403,
  "Blocked",
  emptyMap(),
  ByteArrayInputStream(EMPTY_BYTE_ARRAY)
)

@SuppressLint("SetJavaScriptEnabled")
fun createAIStudioWebView(
  context: Context,
  initialDesktopMode: Boolean,
  policyState: WebViewPolicyState,
  onProgressChanged: (Float, Boolean) -> Unit,
  onUrlChanged: (String) -> Unit,
  onNavigationStateChanged: (canGoBack: Boolean, canGoForward: Boolean) -> Unit,
  onPageError: (String?) -> Unit,
  onOpenExternalUrl: (String) -> Unit,
  onLaunchFileChooser: (ValueCallback<Array<Uri>>, Intent) -> Unit,
  onRequestAudioPermission: (PermissionRequest) -> Unit
): WebView {
  val appContext = context.applicationContext
  WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)

  return WebView(context).apply {
    layoutParams = ViewGroup.LayoutParams(
      ViewGroup.LayoutParams.MATCH_PARENT,
      ViewGroup.LayoutParams.MATCH_PARENT
    )
    // Match Nothing OS pitch-black canvas to eliminate white flashes on cold start/navigation
    setBackgroundColor(Color.BLACK)
    scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
    isScrollbarFadingEnabled = true

    val cookieManager = CookieManager.getInstance()
    cookieManager.setAcceptCookie(true)
    cookieManager.setAcceptThirdPartyCookies(this, true)

    settings.apply {
      javaScriptEnabled = true
      domStorageEnabled = true
      cacheMode = WebSettings.LOAD_DEFAULT
      allowFileAccess = false
      allowContentAccess = false
      setGeolocationEnabled(false)
      mediaPlaybackRequiresUserGesture = false
      useWideViewPort = initialDesktopMode
      loadWithOverviewMode = initialDesktopMode
      mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
      // Pre-raster tiles slightly outside viewport for smoother 120Hz scrolling
      offscreenPreRaster = true
      userAgentString = AIStudioConfig.resolveUserAgent(appContext, initialDesktopMode)

      if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
        WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, true)
      }
    }

    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
      WebViewCompat.addWebMessageListener(
        this,
        AIStudioConfig.DOWNLOAD_JS_OBJECT,
        Collections.singleton(AIStudioConfig.AI_STUDIO_ORIGIN)
      ) { _, message, _, _, _ ->
        message.data?.let { json ->
          DownloadHelper.saveBlobJson(appContext, json)
        }
      }
    }

    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
      WebViewCompat.addDocumentStartJavaScript(
        this,
        """
          (function(){
            var revoke = URL.revokeObjectURL;
            URL.revokeObjectURL = function(u){
              setTimeout(function(){ revoke.call(URL, u); }, 60000);
            };
          })();
        """.trimIndent(),
        Collections.singleton(AIStudioConfig.AI_STUDIO_ORIGIN)
      )
    }

    setDownloadListener { url, _, contentDisposition, mimetype, _ ->
      if (url.startsWith("blob:")) {
        DownloadHelper.downloadBlob(this, url, null, mimetype)
      } else {
        DownloadHelper.downloadDirectUrl(appContext, url, contentDisposition, mimetype)
      }
    }

    var lastReportedProgress = -1
    var lastCanBack = false
    var lastCanForward = false

    fun syncHistoryState(view: WebView?) {
      val back = view?.canGoBack() == true
      val forward = view?.canGoForward() == true
      if (back != lastCanBack || forward != lastCanForward) {
        lastCanBack = back
        lastCanForward = forward
        onNavigationStateChanged(back, forward)
      }
    }

    webChromeClient = object : WebChromeClient() {
      override fun onProgressChanged(view: WebView?, newProgress: Int) {
        if (newProgress != lastReportedProgress) {
          lastReportedProgress = newProgress
          onProgressChanged(newProgress / 100f, newProgress < 100)
        }
        syncHistoryState(view)
      }

      override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: FileChooserParams?
      ): Boolean {
        if (filePathCallback == null) return false
        val intent = runCatching { fileChooserParams?.createIntent() }
          .getOrNull()
          ?: Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            addCategory(Intent.CATEGORY_OPENABLE)
          }
        onLaunchFileChooser(filePathCallback, intent)
        return true
      }

      override fun onPermissionRequest(request: PermissionRequest?) {
        if (request == null) return
        val requestsAudio = request.resources.any {
          it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
        }
        if (!requestsAudio) {
          request.deny()
          return
        }
        val granted = ContextCompat.checkSelfPermission(
          appContext,
          Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
          request.grant(request.resources)
        } else {
          onRequestAudioPermission(request)
        }
      }
    }

    webViewClient = object : WebViewClient() {
      override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        lastReportedProgress = -1
        onProgressChanged(0f, true)
        onPageError(null)
        onUrlChanged(url ?: AIStudioConfig.DEFAULT_URL)
        syncHistoryState(view)
      }

      override fun onPageFinished(view: WebView?, url: String?) {
        lastReportedProgress = 100
        onProgressChanged(1f, false)
        onUrlChanged(url ?: AIStudioConfig.DEFAULT_URL)
        syncHistoryState(view)
        CookieManager.getInstance().flush()
      }

      override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
      ): WebResourceResponse? {
        if (!policyState.isRestrictedMode || request == null) return null
        val uri = request.url ?: return null
        if (AIStudioConfig.isAllowedUri(uri)) return null
        if (BuildConfig.DEBUG) {
          Log.d("AIStudioClient", "Blocked request: $uri")
        }
        return blockedResponse()
      }

      override fun shouldOverrideUrlLoading(
        view: WebView?,
        request: WebResourceRequest?
      ): Boolean {
        if (request == null) return false
        val uri = request.url ?: return false
        val urlString = uri.toString()
        if (urlString == "about:blank") return false

        if (AIStudioConfig.isExternalScheme(uri.scheme)) {
          onOpenExternalUrl(urlString)
          return true
        }

        if (policyState.isRestrictedMode && !AIStudioConfig.isAllowed(uri.host)) {
          if (request.hasGesture() || request.isForMainFrame) {
            onOpenExternalUrl(urlString)
          }
          return true
        }

        return false
      }

      override fun onReceivedError(
        view: WebView?,
        request: WebResourceRequest?,
        error: WebResourceError?
      ) {
        if (request?.isForMainFrame == true) {
          onPageError(error?.description?.toString()?.ifBlank { null } ?: "Failed to load")
        }
      }
    }

    loadUrl(AIStudioConfig.DEFAULT_URL)
  }
}

fun applyDesktopMode(context: Context, webView: WebView, enabled: Boolean) {
  webView.settings.apply {
    userAgentString = AIStudioConfig.resolveUserAgent(context, enabled)
    useWideViewPort = enabled
    loadWithOverviewMode = enabled
  }
  webView.reload()
}

fun resetAIStudioSession(webView: WebView, onComplete: () -> Unit) {
  webView.clearCache(true)
  webView.clearFormData()
  webView.clearHistory()
  webView.clearMatches()
  webView.clearSslPreferences()

  val cookieManager = CookieManager.getInstance()
  cookieManager.removeSessionCookies(null)
  cookieManager.removeAllCookies {
    cookieManager.flush()
    WebStorage.getInstance().deleteAllData()
    webView.loadUrl(AIStudioConfig.DEFAULT_URL)
    onComplete()
  }
}

fun destroyAIStudioWebView(webView: WebView) {
  runCatching {
    CookieManager.getInstance().flush()
    webView.stopLoading()
    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
      WebViewCompat.removeWebMessageListener(webView, AIStudioConfig.DOWNLOAD_JS_OBJECT)
    }
    webView.webChromeClient = null
    webView.webViewClient = WebViewClient()
    webView.setDownloadListener(null)
    (webView.parent as? ViewGroup)?.removeView(webView)
    webView.destroy()
  }
}
