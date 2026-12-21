package com.example

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.DraggableNothingMenuToggle
import com.example.ui.NothingBottomDock
import com.example.ui.NothingErrorOverlay
import com.example.ui.NothingLoadingBar
import com.example.ui.NothingResetDialog
import com.example.ui.NothingTopBar
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.NothingBlack

class MainActivity : ComponentActivity() {

  private var activeWebView: WebView? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.BLACK),
      navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
    )
    requestMaxRefreshRateAtCurrentResolution()

    setContent {
      MyApplicationTheme(darkTheme = true) {
        NothingAIStudioScreen(
          onWebViewReady = { webView -> activeWebView = webView },
          onWebViewDisposed = { webView ->
            if (activeWebView === webView) activeWebView = null
          }
        )
      }
    }
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
      activeWebView?.clearCache(false)
    }
  }

  /**
   * Unlocks peak refresh rate (e.g. 90Hz/120Hz on Nothing Phones) without
   * changing the display's physical resolution.
   */
  private fun requestMaxRefreshRateAtCurrentResolution() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val currentDisplay = display ?: return
      val currentMode = currentDisplay.mode ?: return
      val bestMode = currentDisplay.supportedModes
        .asSequence()
        .filter {
          it.physicalWidth == currentMode.physicalWidth &&
            it.physicalHeight == currentMode.physicalHeight
        }
        .maxByOrNull { it.refreshRate }

      if (bestMode != null && bestMode.modeId != currentMode.modeId && bestMode.refreshRate > 60f) {
        window.attributes = window.attributes.apply {
          preferredDisplayModeId = bestMode.modeId
        }
      }
    }
  }
}

@Composable
private fun NothingAIStudioScreen(
  onWebViewReady: (WebView) -> Unit,
  onWebViewDisposed: (WebView) -> Unit
) {
  val context = LocalContext.current
  val activity = context as? Activity
  val lifecycleOwner = LocalLifecycleOwner.current
  val prefs = remember(context) {
    context.applicationContext.getSharedPreferences(AIStudioConfig.PREFS_NAME, Context.MODE_PRIVATE)
  }

  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var currentUrl by remember { mutableStateOf(AIStudioConfig.DEFAULT_URL) }
  var isLoading by remember { mutableStateOf(true) }
  var progress by remember { mutableFloatStateOf(0f) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }

  // Bars hidden by default; toggle button tucked off the right edge
  var showBars by remember { mutableStateOf(false) }
  var isDesktopMode by remember {
    mutableStateOf(prefs.getBoolean(AIStudioConfig.PREF_DESKTOP_MODE, false))
  }
  var isRestrictedMode by remember {
    mutableStateOf(prefs.getBoolean(AIStudioConfig.PREF_RESTRICTED_MODE, true))
  }
  val policyState = remember { WebViewPolicyState(isRestrictedMode) }

  var showResetDialog by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }

  var containerWidthPx by remember { mutableIntStateOf(0) }
  var containerHeightPx by remember { mutableIntStateOf(0) }

  var fileUploadCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
  var pendingAudioRequest by remember { mutableStateOf<PermissionRequest?>(null) }

  val fileChooserLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val callback = fileUploadCallback
    fileUploadCallback = null
    if (callback == null) return@rememberLauncherForActivityResult

    val uris: Array<Uri>? = if (result.resultCode == Activity.RESULT_OK && result.data != null) {
      val dataIntent = result.data
      val clipData = dataIntent?.clipData
      val singleUri = dataIntent?.data
      when {
        clipData != null -> Array(clipData.itemCount) { i -> clipData.getItemAt(i).uri }
        singleUri != null -> arrayOf(singleUri)
        else -> null
      }
    } else {
      null
    }
    callback.onReceiveValue(uris)
  }

  val audioPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    val request = pendingAudioRequest
    pendingAudioRequest = null
    if (request != null) {
      if (granted) {
        request.grant(request.resources)
      } else {
        request.deny()
        Toast.makeText(
          context,
          context.getString(R.string.mic_permission_denied),
          Toast.LENGTH_SHORT
        ).show()
      }
    }
  }

  BackHandler(enabled = true) {
    when {
      showBars -> showBars = false
      canGoBack -> webViewRef?.goBack()
      else -> activity?.finish()
    }
  }

  fun openInBrowser(targetUrl: String) {
    try {
      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
    } catch (_: ActivityNotFoundException) {
      Toast.makeText(context, context.getString(R.string.no_app_for_link), Toast.LENGTH_SHORT).show()
    }
  }

  fun toggleDesktopMode() {
    val next = !isDesktopMode
    isDesktopMode = next
    prefs.edit().putBoolean(AIStudioConfig.PREF_DESKTOP_MODE, next).apply()
    webViewRef?.let { wv ->
      applyDesktopMode(context.applicationContext, wv, next)
    }
    val msg = if (next) R.string.desktop_mode_on else R.string.desktop_mode_off
    Toast.makeText(context, context.getString(msg), Toast.LENGTH_SHORT).show()
  }

  fun toggleRestrictedMode() {
    val next = !isRestrictedMode
    isRestrictedMode = next
    policyState.isRestrictedMode = next
    prefs.edit().putBoolean(AIStudioConfig.PREF_RESTRICTED_MODE, next).apply()
    val msg = if (next) R.string.urls_restricted else R.string.all_urls
    Toast.makeText(context, context.getString(msg), Toast.LENGTH_SHORT).show()
  }

  // Properly pause/resume WebView JS timers & flush cookies with Activity lifecycle
  DisposableEffect(lifecycleOwner, webViewRef) {
    val wv = webViewRef
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          wv?.onResume()
          wv?.resumeTimers()
        }
        Lifecycle.Event.ON_PAUSE -> {
          CookieManager.getInstance().flush()
          wv?.onPause()
          wv?.pauseTimers()
        }
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  // Guarantee zero leaks on full screen disposal
  DisposableEffect(Unit) {
    onDispose {
      fileUploadCallback?.onReceiveValue(null)
      fileUploadCallback = null
      pendingAudioRequest?.deny()
      pendingAudioRequest = null
      webViewRef?.let { wv ->
        onWebViewDisposed(wv)
        destroyAIStudioWebView(wv)
      }
      webViewRef = null
    }
  }

  // Native OS-synced IME + NavigationBar inset (no fighting double spring = crisp 120 FPS)
  val bottomSystemInsets = WindowInsets.navigationBars.union(WindowInsets.ime)

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(NothingBlack)
      .onSizeChanged { size ->
        containerWidthPx = size.width
        containerHeightPx = size.height
      }
  ) {
    AndroidView(
      factory = { ctx ->
        createAIStudioWebView(
          context = ctx,
          initialDesktopMode = isDesktopMode,
          policyState = policyState,
          onProgressChanged = { newProgress, loading ->
            progress = newProgress
            if (isLoading != loading) isLoading = loading
          },
          onUrlChanged = { url -> currentUrl = url },
          onNavigationStateChanged = { back, forward ->
            canGoBack = back
            canGoForward = forward
          },
          onPageError = { err -> errorMessage = err },
          onOpenExternalUrl = { url -> openInBrowser(url) },
          onLaunchFileChooser = { callback, intent ->
            fileUploadCallback?.onReceiveValue(null)
            fileUploadCallback = callback
            fileChooserLauncher.launch(intent)
          },
          onRequestAudioPermission = { request ->
            pendingAudioRequest?.deny()
            pendingAudioRequest = request
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
          }
        ).also { wv ->
          webViewRef = wv
          onWebViewReady(wv)
        }
      },
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .padding(top = 4.dp)
        .windowInsetsPadding(bottomSystemInsets)
    )

    NothingLoadingBar(
      progressProvider = { progress },
      isLoading = isLoading,
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(top = 2.dp)
    )

    NothingTopBar(
      visible = showBars,
      isDesktopMode = isDesktopMode,
      isLoading = isLoading,
      isRestrictedMode = isRestrictedMode,
      showOverflowMenu = showOverflowMenu,
      onNewPrompt = { webViewRef?.loadUrl(AIStudioConfig.NEW_PROMPT_URL) },
      onToggleDesktopMode = ::toggleDesktopMode,
      onReloadOrStop = {
        webViewRef?.let { wv -> if (isLoading) wv.stopLoading() else wv.reload() }
      },
      onToggleOverflowMenu = { showOverflowMenu = it },
      onToggleRestrictedMode = ::toggleRestrictedMode,
      onOpenApiKeys = { webViewRef?.loadUrl(AIStudioConfig.API_KEYS_URL) },
      onOpenInBrowser = { openInBrowser(currentUrl) },
      onRequestReset = { showResetDialog = true },
      modifier = Modifier
        .align(Alignment.TopCenter)
        .statusBarsPadding()
        .padding(horizontal = 14.dp, vertical = 8.dp)
    )

    NothingBottomDock(
      visible = showBars,
      canGoBack = canGoBack,
      canGoForward = canGoForward,
      onGoBack = { webViewRef?.goBack() },
      onGoForward = { webViewRef?.goForward() },
      onGoHome = { webViewRef?.loadUrl(AIStudioConfig.DEFAULT_URL) },
      onOpenApiKeys = { webViewRef?.loadUrl(AIStudioConfig.API_KEYS_URL) },
      onHideBars = { showBars = false },
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .windowInsetsPadding(bottomSystemInsets)
        .padding(horizontal = 16.dp, vertical = 10.dp)
    )

    DraggableNothingMenuToggle(
      showBars = showBars,
      containerWidthPx = containerWidthPx,
      containerHeightPx = containerHeightPx,
      onToggleBars = { showBars = !showBars },
      modifier = Modifier.align(Alignment.TopEnd)
    )

    errorMessage?.let { msg ->
      NothingErrorOverlay(
        message = msg,
        onRetry = {
          errorMessage = null
          webViewRef?.reload()
        }
      )
    }
  }

  if (showResetDialog) {
    NothingResetDialog(
      onConfirm = {
        showResetDialog = false
        webViewRef?.let { wv ->
          resetAIStudioSession(wv) {
            Toast.makeText(
              context,
              context.getString(R.string.reset_chat_done),
              Toast.LENGTH_SHORT
            ).show()
          }
        }
      },
      onDismiss = { showResetDialog = false }
    )
  }
}
