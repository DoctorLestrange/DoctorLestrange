package com.doctorlestrange.store.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.core.net.toUri
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.doctorlestrange.store.BuildConfig
import com.doctorlestrange.store.R
import com.doctorlestrange.store.ui.theme.LocalStudioColors
import com.doctorlestrange.store.ui.theme.StudioMotion
import com.doctorlestrange.store.ui.theme.rememberStudioHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Chromeless full-screen embedded WebView launcher so GitHub Pages apps
 * look and feel like native apps with zero address bar or browser controls.
 *
 * Includes safe ordered teardown in AndroidView.onRelease, lifecycle pause/resume
 * forwarding, and onRenderProcessGone recovery with automatic software-layer fallback.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebAppViewerScreen(
    url: String,
    title: String,
    defaultKeepScreenOn: Boolean,
    showFloatingHandle: Boolean,
    defaultForceDark: Boolean,
    onExit: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val studio = LocalStudioColors.current
    val haptics = rememberStudioHaptics()
    val bgColorArgb = MaterialTheme.colorScheme.background.toArgb()

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var webViewKey by remember { mutableIntStateOf(0) }
    val isEmulator = remember { isEmulatorEnvironment() }
    var useSoftwareLayer by remember { mutableStateOf(isEmulator) }
    var crashCount by remember { mutableIntStateOf(0) }
    var progress by remember { mutableIntStateOf(0) }
    val hasValidHttpsUrl = remember(url) { isSafeHttpsUrl(url) }
    var isLoading by remember { mutableStateOf(hasValidHttpsUrl) }
    var errorMessage by remember {
        mutableStateOf<String?>(
            when {
                url.isBlank() -> "No valid web app URL was provided."
                !hasValidHttpsUrl -> "Only secure HTTPS web app URLs can be opened in-app."
                else -> null
            }
        )
    }
    var rendererCrashed by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var keepScreenOn by remember { mutableStateOf(defaultKeepScreenOn) }
    var forceDark by remember { mutableStateOf(defaultForceDark) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val density = LocalDensity.current
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val coroutineScope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var pendingRecoverRunnable by remember { mutableStateOf<Runnable?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingDownload by remember { mutableStateOf<PendingDownloadFile?>(null) }
    var activeJsDialog by remember { mutableStateOf<JsDialogRequest?>(null) }
    val destroyedViewIds = remember { mutableSetOf<Int>() }
    val targetHost = remember(url) { runCatching { url.toUri().host?.lowercase().orEmpty() }.getOrDefault("") }

    fun isTrustedBridgeOrigin(currentUrl: String?): Boolean {
        val uri = runCatching { currentUrl.orEmpty().toUri() }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        return scheme == "https" && uri.userInfo == null && host.isNotBlank() && (
            host == targetHost || host == "doctorlestrange.github.io"
            )
    }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        val uris = extractFileChooserUris(result.resultCode, result.data)
        callback?.onReceiveValue(uris)
    }

    val saveDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val file = pendingDownload
        pendingDownload = null
        val destUri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && destUri != null && file != null) {
            coroutineScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(destUri)?.use { out ->
                            out.write(file.bytes)
                            out.flush()
                        } ?: error("Unable to open destination file.")
                    }
                }
                saved.onSuccess {
                    onMessage("Saved ${file.fileName}")
                }.onFailure { err ->
                    onMessage("Save failed: ${err.message ?: "unknown error"}")
                }
            }
        }
    }

    fun requestSaveFile(file: PendingDownloadFile) {
        pendingDownload = file
        val createIntent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = file.mimeType
            putExtra(Intent.EXTRA_TITLE, file.fileName)
        }
        runCatching {
            saveDocumentLauncher.launch(createIntent)
        }.onFailure {
            pendingDownload = null
            onMessage("No file manager available to save ${file.fileName}")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingRecoverRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingRecoverRunnable = null
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
            pendingDownload = null
            activeJsDialog?.cancel()
            activeJsDialog = null
            customViewCallback?.onCustomViewHidden()
            customFullscreenView = null
            customViewCallback = null
        }
    }

    DisposableEffect(keepScreenOn) {
        val prev = hostView.keepScreenOn
        hostView.keepScreenOn = keepScreenOn
        onDispose { hostView.keepScreenOn = prev }
    }

    DisposableEffect(lifecycleOwner, webViewRef) {
        val wv = webViewRef
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> runCatching { wv?.onResume() }
                Lifecycle.Event.ON_PAUSE -> runCatching {
                    wv?.onPause()
                    CookieManager.getInstance().flush()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler {
        when {
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
            }
            menuExpanded -> menuExpanded = false
            !rendererCrashed && webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            else -> onExit()
        }
    }

    fun openExternal(target: String) {
        if (!isSafeOpenLinkUrl(target)) {
            onMessage("Blocked unsupported link type.")
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, target.toUri()).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            onMessage("No browser available to open link")
        }
    }

    fun safeDestroyWebView(webView: WebView, rendererAlreadyGone: Boolean = false) {
        val id = System.identityHashCode(webView)
        if (!destroyedViewIds.add(id)) return
        runCatching {
            if (!rendererAlreadyGone) {
                webView.stopLoading()
                webView.onPause()
            }
            webView.removeJavascriptInterface("__dlHub")
            webView.webChromeClient = null
            // Keep a client whose onRenderProcessGone returns true so a renderer dying
            // mid-teardown never escalates to an unhandled fatal Chromium crash.
            webView.webViewClient = SafeTeardownWebViewClient
            webView.setDownloadListener(null)
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.removeAllViews()
            webView.destroy()
        }
        if (webViewRef === webView) {
            webViewRef = null
        }
    }

    fun recreateWebView(softwareMode: Boolean) {
        pendingRecoverRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRecoverRunnable = null
        customViewCallback?.onCustomViewHidden()
        customFullscreenView = null
        customViewCallback = null
        useSoftwareLayer = softwareMode
        rendererCrashed = false
        errorMessage = null
        isLoading = true
        progress = 0
        webViewKey++
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .onSizeChanged { containerSize = it }
    ) {
        if (!rendererCrashed && hasValidHttpsUrl) {
            key(webViewKey, useSoftwareLayer) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("embedded_webview"),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setBackgroundColor(bgColorArgb)
                            setLayerType(
                                if (useSoftwareLayer) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE,
                                null
                            )
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                setRendererPriorityPolicy(
                                    WebView.RENDERER_PRIORITY_IMPORTANT,
                                    false
                                )
                            }
                            settings.apply {
                                javaScriptEnabled = true
                                javaScriptCanOpenWindowsAutomatically = false
                                domStorageEnabled = true
                                mediaPlaybackRequiresUserGesture = false
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                setSupportZoom(true)
                                allowFileAccess = false
                                allowContentAccess = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                cacheMode = WebSettings.LOAD_DEFAULT
                                userAgentString = "$userAgentString DoctorLestrange/${BuildConfig.VERSION_NAME}"
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    isAlgorithmicDarkeningAllowed = forceDark
                                }
                            }

                            runCatching {
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                            }

                            val bridgeViewId = System.identityHashCode(this)
                            addJavascriptInterface(
                                WebAppNativeBridge(
                                    onPrintRequested = {
                                        mainHandler.post {
                                            if (!destroyedViewIds.contains(bridgeViewId) && isTrustedBridgeOrigin(this.url)) {
                                                printWebViewPage(context, this, title)
                                            }
                                        }
                                    },
                                    onSaveFileRequested = { file ->
                                        mainHandler.post {
                                            if (!destroyedViewIds.contains(bridgeViewId) && isTrustedBridgeOrigin(this.url)) {
                                                requestSaveFile(file)
                                            }
                                        }
                                    },
                                    onError = { msg ->
                                        mainHandler.post {
                                            if (!destroyedViewIds.contains(bridgeViewId)) onMessage(msg)
                                        }
                                    }
                                ),
                                "__dlHub"
                            )

                            setDownloadListener { downloadUrl, _, contentDisposition, mimeType, _ ->
                                when {
                                    downloadUrl.startsWith("blob:", ignoreCase = true) -> {
                                        if (isTrustedBridgeOrigin(this.url)) {
                                            evaluateJavascript(
                                                buildBlobFetchJs(downloadUrl, contentDisposition, mimeType),
                                                null
                                            )
                                        } else {
                                            onMessage("Open in browser to save this file.")
                                        }
                                    }
                                    downloadUrl.startsWith("data:", ignoreCase = true) -> {
                                        coroutineScope.launch {
                                            val decoded = withContext(Dispatchers.Default) {
                                                decodeDataUrl(downloadUrl, contentDisposition, mimeType)
                                            }
                                            if (decoded != null) {
                                                requestSaveFile(decoded)
                                            } else {
                                                onMessage("Unable to export this data file. Open in browser to save it.")
                                            }
                                        }
                                    }
                                    downloadUrl.startsWith("http://", ignoreCase = true) ||
                                        downloadUrl.startsWith("https://", ignoreCase = true) -> {
                                        openExternal(downloadUrl)
                                    }
                                    else -> {
                                        onMessage("Open in browser to download this file.")
                                    }
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                                    if (view !== webViewRef) return
                                    isLoading = true
                                    errorMessage = null
                                }

                                override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                    if (view !== webViewRef) return
                                    isLoading = false
                                    progress = 100
                                    if (view != null && isTrustedBridgeOrigin(pageUrl)) {
                                        view.evaluateJavascript(PRINT_AND_BLOB_BOOTSTRAP_JS, null)
                                    }
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val reqUri = request?.url ?: return false
                                    val scheme = reqUri.scheme?.lowercase().orEmpty()
                                    if (scheme == "blob" || scheme == "data" || scheme == "about") {
                                        return false
                                    }
                                    if (scheme != "http" && scheme != "https") {
                                        if (isSafeExternalScheme(scheme)) {
                                            runCatching {
                                                val intent = Intent(Intent.ACTION_VIEW, reqUri).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                                context.startActivity(intent)
                                            }
                                        }
                                        return true
                                    }
                                    val host = reqUri.host?.lowercase().orEmpty()
                                    val stayInApp = scheme == "https" && (
                                        host == targetHost || host == "doctorlestrange.github.io"
                                        )
                                    return if (stayInApp) {
                                        false
                                    } else {
                                        openExternal(reqUri.toString())
                                        true
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (view !== webViewRef) return
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        errorMessage = error?.description?.toString()
                                            ?: "Unable to reach $title"
                                    }
                                }

                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    errorResponse: WebResourceResponse?
                                ) {
                                    if (view !== webViewRef) return
                                    if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) {
                                        isLoading = false
                                        errorMessage = "Page returned HTTP ${errorResponse?.statusCode}. It may still be deploying or offline."
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView,
                                    detail: RenderProcessGoneDetail
                                ): Boolean {
                                    val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        detail.didCrash()
                                    } else true
                                    safeDestroyWebView(view, rendererAlreadyGone = true)
                                    pendingFileCallback?.onReceiveValue(null)
                                    pendingFileCallback = null
                                    activeJsDialog?.cancel()
                                    activeJsDialog = null
                                    isLoading = false
                                    crashCount++
                                    // Give the OS a moment to reap the terminated renderer before
                                    // attempting one automatic recovery in software rendering mode.
                                    if (crashCount == 1 && !useSoftwareLayer) {
                                        pendingRecoverRunnable?.let { mainHandler.removeCallbacks(it) }
                                        val task = Runnable {
                                            pendingRecoverRunnable = null
                                            recreateWebView(softwareMode = true)
                                        }
                                        pendingRecoverRunnable = task
                                        mainHandler.postDelayed(task, 180L)
                                    } else {
                                        rendererCrashed = true
                                        errorMessage = if (crashed) {
                                            "The embedded web renderer stopped unexpectedly on this device. You can retry in compatibility mode or open in your browser."
                                        } else {
                                            "The web view was closed by the system due to low memory. Tap retry to reload."
                                        }
                                    }
                                    return true
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    if (view !== webViewRef) return
                                    progress = newProgress
                                    if (newProgress >= 100) isLoading = false
                                }

                                override fun onShowFileChooser(
                                    webView: WebView?,
                                    filePathCallback: ValueCallback<Array<Uri>>?,
                                    fileChooserParams: FileChooserParams?
                                ): Boolean {
                                    if (filePathCallback == null) return false
                                    if (webView !== webViewRef) {
                                        filePathCallback.onReceiveValue(null)
                                        return true
                                    }
                                    // Always cancel any prior unresolved callback so <input type="file"> never locks up.
                                    pendingFileCallback?.onReceiveValue(null)
                                    pendingFileCallback = filePathCallback
                                    return try {
                                        val chooserIntent = buildFileChooserIntent(fileChooserParams)
                                        fileChooserLauncher.launch(chooserIntent)
                                        true
                                    } catch (_: Exception) {
                                        pendingFileCallback = null
                                        filePathCallback.onReceiveValue(null)
                                        onMessage("Unable to open file picker on this device.")
                                        false
                                    }
                                }

                                override fun onJsAlert(
                                    view: WebView?,
                                    pageUrl: String?,
                                    message: String?,
                                    result: JsResult?
                                ): Boolean {
                                    if (result == null) return false
                                    if (view !== webViewRef) {
                                        result.cancel()
                                        return true
                                    }
                                    activeJsDialog?.cancel()
                                    activeJsDialog = JsDialogRequest.Alert(
                                        message = message.orEmpty(),
                                        onConfirm = { result.confirm() },
                                        onCancel = { result.cancel() }
                                    )
                                    return true
                                }

                                override fun onJsConfirm(
                                    view: WebView?,
                                    pageUrl: String?,
                                    message: String?,
                                    result: JsResult?
                                ): Boolean {
                                    if (result == null) return false
                                    if (view !== webViewRef) {
                                        result.cancel()
                                        return true
                                    }
                                    activeJsDialog?.cancel()
                                    activeJsDialog = JsDialogRequest.Confirm(
                                        message = message.orEmpty(),
                                        onConfirm = { result.confirm() },
                                        onCancel = { result.cancel() }
                                    )
                                    return true
                                }

                                override fun onJsPrompt(
                                    view: WebView?,
                                    pageUrl: String?,
                                    message: String?,
                                    defaultValue: String?,
                                    result: JsPromptResult?
                                ): Boolean {
                                    if (result == null) return false
                                    if (view !== webViewRef) {
                                        result.cancel()
                                        return true
                                    }
                                    activeJsDialog?.cancel()
                                    activeJsDialog = JsDialogRequest.Prompt(
                                        message = message.orEmpty(),
                                        defaultValue = defaultValue.orEmpty(),
                                        onConfirm = { value -> result.confirm(value) },
                                        onCancel = { result.cancel() }
                                    )
                                    return true
                                }

                                override fun onPermissionRequest(request: PermissionRequest?) {
                                    if (request == null) return
                                    mainHandler.post {
                                        request.deny()
                                        onMessage("This feature requires browser permissions. Open in browser to use it.")
                                    }
                                }

                                override fun onGeolocationPermissionsShowPrompt(
                                    origin: String?,
                                    callback: GeolocationPermissions.Callback?
                                ) {
                                    mainHandler.post {
                                        callback?.invoke(origin, false, false)
                                        onMessage("Location access isn't enabled in-app. Open in browser to use it.")
                                    }
                                }

                                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                    customFullscreenView = view
                                    customViewCallback = callback
                                }

                                override fun onHideCustomView() {
                                    customFullscreenView = null
                                    customViewCallback = null
                                }
                            }

                            webViewRef = this
                            // Defer initial load until after layout/attachment to avoid early
                            // Chromium renderer teardown races during screen entry.
                            val instanceId = System.identityHashCode(this)
                            post {
                                if (!destroyedViewIds.contains(instanceId)) {
                                    runCatching { loadUrl(url) }
                                }
                            }
                        }
                    },
                    update = { webView ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            if (webView.settings.isAlgorithmicDarkeningAllowed != forceDark) {
                                webView.settings.isAlgorithmicDarkeningAllowed = forceDark
                            }
                        }
                    },
                    onRelease = { webView ->
                        safeDestroyWebView(webView)
                    }
                )
            }
        }

        // Fullscreen HTML5 view overlay (if web app enters fullscreen)
        customFullscreenView?.let { fsView ->
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        addView(
                            fsView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                },
                onRelease = { container ->
                    container.removeAllViews()
                }
            )
        }

        // Ultra-thin loading hairline at very top edge (no browser bar)
        AnimatedVisibility(
            visible = isLoading && progress < 100 && errorMessage == null && !rendererCrashed,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            LinearProgressIndicator(
                progress = { (progress / 100f).coerceIn(0.05f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerLowest
            )
        }

        // Graceful error / crash-recovery overlay
        errorMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(studio.statusError.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = studio.statusError,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = if (rendererCrashed) "Web app paused" else "Couldn't open $title",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = onExit) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Back")
                        }
                        if (hasValidHttpsUrl || rendererCrashed) {
                            Button(onClick = {
                                if (rendererCrashed) {
                                    recreateWebView(softwareMode = true)
                                } else {
                                    errorMessage = null
                                    isLoading = true
                                    webViewRef?.loadUrl(url) ?: recreateWebView(softwareMode = useSoftwareLayer)
                                }
                            }) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (rendererCrashed) "Safe Reload" else "Retry")
                            }
                        }
                    }
                    if (isSafeOpenLinkUrl(url)) {
                        OutlinedButton(onClick = { openExternal(url) }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open in Browser")
                        }
                    }
                }
            }
        }

        // Subtle, draggable corner quick-menu pill (keeps pure native app look)
        if (showFloatingHandle && errorMessage == null && !rendererCrashed && customFullscreenView == null) {
            val minOffsetX = if (containerSize.width > 0) {
                -(containerSize.width - with(density) { 76.dp.toPx() }).coerceAtLeast(0f)
            } else -1000f
            val minOffsetY = if (containerSize.height > 0) {
                -(containerSize.height - with(density) { 80.dp.toPx() }).coerceAtLeast(0f)
            } else -1000f
            val expandBelow = containerSize.height > 0 && offsetY < -(containerSize.height * 0.55f)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = 18.dp)
                    .offset {
                        IntOffset(
                            offsetX.coerceIn(minOffsetX, 0f).roundToInt(),
                            offsetY.coerceIn(minOffsetY, 0f).roundToInt()
                        )
                    }
                    .pointerInput(minOffsetX, minOffsetY) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            offsetX = (offsetX + dragAmount.x).coerceIn(minOffsetX, 0f)
                            offsetY = (offsetY + dragAmount.y).coerceIn(minOffsetY, 0f)
                        }
                    }
            ) {
                val quickMenuContent: @Composable () -> Unit = {
                    AnimatedVisibility(
                        visible = menuExpanded,
                        enter = fadeIn() + scaleIn(animationSpec = StudioMotion.PressSpring, initialScale = 0.88f),
                        exit = fadeOut() + scaleOut(targetScale = 0.9f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                            border = BorderStroke(1.dp, studio.hairline),
                            shadowElevation = 6.dp,
                            modifier = Modifier.padding(
                                top = if (expandBelow) 10.dp else 0.dp,
                                bottom = if (expandBelow) 0.dp else 10.dp
                            )
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(onClick = {
                                        webViewRef?.reload()
                                        menuExpanded = false
                                    }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Reload web app",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(onClick = {
                                        keepScreenOn = !keepScreenOn
                                        onMessage(if (keepScreenOn) "Keep screen on" else "Screen timeout restored")
                                    }) {
                                        Icon(
                                            imageVector = if (keepScreenOn) Icons.Rounded.ScreenLockPortrait else Icons.Rounded.StayCurrentPortrait,
                                            contentDescription = "Toggle keep screen on",
                                            tint = if (keepScreenOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        IconButton(onClick = {
                                            val next = !forceDark
                                            forceDark = next
                                            webViewRef?.let { wv ->
                                                wv.settings.isAlgorithmicDarkeningAllowed = next
                                                wv.reload()
                                            }
                                        }) {
                                            Icon(
                                                imageVector = if (forceDark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                                contentDescription = "Toggle web darkening",
                                                tint = if (forceDark) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    IconButton(onClick = {
                                        openExternal(webViewRef?.url ?: url)
                                        menuExpanded = false
                                    }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                            contentDescription = "Open in browser",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = onExit,
                                        modifier = Modifier.testTag("webview_exit_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Exit web app",
                                            tint = studio.statusError,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                val triggerPill: @Composable () -> Unit = {
                    // Minimalist subtle trigger dot (48dp touch target, small inner pill)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptics.tap()
                                menuExpanded = !menuExpanded
                            }
                            .testTag("webview_menu_pill"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(34.dp)
                                .alpha(if (menuExpanded) 1f else 0.58f),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, studio.hairline),
                            shadowElevation = 3.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (menuExpanded) Icons.Rounded.Close else Icons.Rounded.Apps,
                                    contentDescription = stringResource(R.string.content_desc_web_menu),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (expandBelow) {
                        triggerPill()
                        quickMenuContent()
                    } else {
                        quickMenuContent()
                        triggerPill()
                    }
                }
            }
        }

        activeJsDialog?.let { dialogReq ->
            JsDialogModal(
                request = dialogReq,
                title = title,
                onDismiss = { activeJsDialog = null }
            )
        }
    }
}

private object SafeTeardownWebViewClient : WebViewClient() {
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean = true
}

private fun isEmulatorEnvironment(): Boolean {
    val fingerprint = Build.FINGERPRINT.lowercase()
    val model = Build.MODEL.lowercase()
    val hardware = Build.HARDWARE.lowercase()
    val product = Build.PRODUCT.lowercase()
    return fingerprint.contains("generic") ||
        fingerprint.contains("emulator") ||
        model.contains("emulator") ||
        model.contains("android sdk built for") ||
        hardware.contains("goldfish") ||
        hardware.contains("ranchu") ||
        product.contains("sdk_gphone") ||
        product.contains("vbox86p")
}
