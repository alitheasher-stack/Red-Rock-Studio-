package com.example

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.RedRockGold
import com.example.ui.theme.RedRockGreyBg
import com.example.ui.theme.RedRockGreyCard
import com.example.ui.theme.RedRockSplashBg
import com.example.ui.theme.RedRockVermilion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#1E2329")),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#1E2329"))
        )
        setContent {
            MyApplicationTheme(darkTheme = true) {
                RedRockStudioRoot()
            }
        }
    }
}

@Composable
private fun RedRockStudioRoot(
    aiViewModel: AiViewModel = viewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val aiUiState by aiViewModel.uiState.collectAsStateWithLifecycle()
    val bookContext by aiViewModel.bookContext.collectAsStateWithLifecycle()

    var showSplash by remember { mutableStateOf(true) }
    var showAiSheet by remember { mutableStateOf(false) }
    var splashPlaybackToken by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val openAiWithLiveContext: () -> Unit = {
        val wv = webViewRef
        if (wv != null) {
            val js = """
                (function() {
                  const val = (id) => { const el = document.getElementById(id); return el ? String(el.value || '').trim() : ''; };
                  const activeBtn = document.querySelector('.main-tab-btn.border-rrVermilion');
                  const tab = activeBtn ? (activeBtn.dataset.mainTab || 'publishing') : 'publishing';
                  return JSON.stringify({
                    title: val('inpBookTitle') || val('bookTitleInput') || val('pcInpTitle') || val('calcInpTitle'),
                    author: val('inpAuthorName') || val('authorNameInput') || val('pcInpAuthor'),
                    subtitle: val('bookSubtitleInput'),
                    pageCount: val('inpPageCount') || val('pcInpPages') || val('calcInpPages'),
                    trimSize: val('selTrimPreset') || val('pcSelTrim') || val('calcSelTrim'),
                    activeTab: tab
                  });
                })();
            """.trimIndent()
            wv.evaluateJavascript(js) { raw ->
                runCatching {
                    val unquoted = if (raw != null && raw.startsWith("\"") && raw.endsWith("\"")) {
                        JSONObject("{\"v\":$raw}").getString("v")
                    } else {
                        raw
                    }
                    if (!unquoted.isNullOrBlank() && unquoted != "null") {
                        val obj = JSONObject(unquoted)
                        aiViewModel.updateBookContext(
                            BookContext(
                                title = obj.optString("title", ""),
                                author = obj.optString("author", ""),
                                subtitle = obj.optString("subtitle", ""),
                                pageCount = obj.optString("pageCount", ""),
                                trimSize = obj.optString("trimSize", ""),
                                activeTab = obj.optString("activeTab", "publishing")
                            )
                        )
                    }
                }
                showAiSheet = true
            }
        } else {
            showAiSheet = true
        }
    }

    // Zero-permission system file picker (SAF OpenMultipleDocuments)
    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (callback != null) {
            if (uris.isNotEmpty()) {
                callback.onReceiveValue(uris.toTypedArray())
            } else {
                callback.onReceiveValue(null)
            }
        }
    }

    // Handle Android Back button cleanly: dismiss AI sheet, dismiss splash, go back in WebView, or exit
    BackHandler(enabled = showAiSheet || showSplash || (webViewRef?.canGoBack() == true)) {
        when {
            showAiSheet -> showAiSheet = false
            showSplash -> showSplash = false
            else -> webViewRef?.goBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RedRockGreyBg)
    ) {
        // Unified 4-tab Red Rock Studio WebView Workspace (loaded immediately behind splash)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            RedRockStudioWebView(
                onWebViewReady = { webView -> webViewRef = webView },
                onShowFileChooser = { callback, acceptTypes ->
                    pendingFileCallback?.onReceiveValue(null)
                    pendingFileCallback = callback
                    val mimeFilter = buildMimeTypes(acceptTypes)
                    fileChooserLauncher.launch(mimeFilter)
                },
                onExportFile = { base64, fileName, mimeType ->
                    val result = ExportHelper.saveBase64Export(context, base64, fileName, mimeType)
                    scope.launch {
                        val actionLabel = if (result.success && result.shareIntent != null) "Share" else null
                        val outcome = snackbarHostState.showSnackbar(
                            message = result.message,
                            actionLabel = actionLabel,
                            duration = SnackbarDuration.Long
                        )
                        if (outcome == SnackbarResult.ActionPerformed && result.shareIntent != null) {
                            runCatching {
                                context.startActivity(
                                    Intent.createChooser(result.shareIntent, "Share ${result.displayName}")
                                )
                            }
                        }
                    }
                },
                onReplaySplash = {
                    splashPlaybackToken++
                    showSplash = true
                },
                onOpenAiAssistant = openAiWithLiveContext
            )
        }

        // Floating Gemini AI Publishing Assistant trigger
        AnimatedVisibility(
            visible = !showSplash,
            enter = fadeIn(animationSpec = tween(260)),
            exit = fadeOut(animationSpec = tween(180)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 18.dp)
        ) {
            ExtendedFloatingActionButton(
                onClick = openAiWithLiveContext,
                containerColor = RedRockVermilion,
                contentColor = Color.White,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                shape = RoundedCornerShape(18.dp),
                icon = {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = "Open Gemini AI Assistant",
                        tint = RedRockGold,
                        modifier = Modifier.size(20.dp)
                    )
                },
                text = {
                    Text(
                        text = "AI Assistant",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                },
                modifier = Modifier.testTag("open_ai_assistant_fab")
            )
        }

        // Animated Splash Screen Overlay (Official Red Rock PNG Poster + H.264 MP4 Animation)
        AnimatedVisibility(
            visible = showSplash,
            enter = fadeIn(animationSpec = tween(220)),
            exit = fadeOut(animationSpec = tween(420)),
            modifier = Modifier.fillMaxSize()
        ) {
            SplashVideoOverlay(
                playbackToken = splashPlaybackToken,
                onFinished = { showSplash = false }
            )
        }

        // Toast / Export Snackbar Host
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = RedRockGreyCard,
                contentColor = Color.White,
                actionColor = RedRockGold,
                shape = RoundedCornerShape(14.dp)
            )
        }

        // Gemini AI Publishing Assistant Modal Bottom Sheet
        if (showAiSheet) {
            AiAssistantSheet(
                uiState = aiUiState,
                bookContext = bookContext,
                onQuickAction = { action -> aiViewModel.runQuickAction(action) },
                onSendPrompt = { prompt -> aiViewModel.askCustomPrompt(prompt) },
                onClear = { aiViewModel.clearResponse() },
                onDismiss = { showAiSheet = false }
            )
        }
    }
}

@Composable
private fun SplashVideoOverlay(
    playbackToken: Int,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    var videoStarted by remember(playbackToken) { mutableStateOf(false) }

    LaunchedEffect(playbackToken) {
        delay(4800L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RedRockSplashBg)
            .testTag("splash_screen_overlay")
    ) {
        Image(
            painter = painterResource(id = R.drawable.red_rock_splash),
            contentDescription = "Red Rock Studio splash artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        val videoUri = remember {
            Uri.parse("android.resource://${context.packageName}/${R.raw.red_rock_splash}")
        }
        var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    setOnPreparedListener { mp ->
                        mp.isLooping = false
                        mp.setVolume(0f, 0f)
                        videoStarted = true
                        start()
                    }
                    setOnCompletionListener { onFinished() }
                    setOnErrorListener { _, _, _ -> true }
                    setVideoURI(videoUri)
                    videoViewRef = this
                }
            },
            update = { view ->
                if (playbackToken > 0 && !videoStarted) {
                    view.setVideoURI(videoUri)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        DisposableEffect(Unit) {
            onDispose {
                runCatching { videoViewRef?.stopPlayback() }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.weight(1f))
            Surface(
                color = Color.Black.copy(alpha = 0.45f),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.testTag("skip_splash_button")
            ) {
                TextButton(
                    onClick = onFinished,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = "Skip",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    )
                }
            }
        }

        LinearProgressIndicator(
            color = RedRockVermilion,
            trackColor = Color.White.copy(alpha = 0.16f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 48.dp, vertical = 28.dp)
                .fillMaxWidth()
                .height(3.dp)
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun RedRockStudioWebView(
    onWebViewReady: (WebView) -> Unit,
    onShowFileChooser: (ValueCallback<Array<Uri>>, Array<String>?) -> Unit,
    onExportFile: (String, String, String?) -> Unit,
    onReplaySplash: () -> Unit,
    onOpenAiAssistant: () -> Unit
) {
    val context = LocalContext.current

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(AndroidColor.parseColor("#1E2329"))

                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    allowFileAccess = true
                    allowContentAccess = true
                    mediaPlaybackRequiresUserGesture = false
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                }

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun saveBase64File(base64Data: String, fileName: String, mimeType: String?) {
                            onExportFile(base64Data, fileName, mimeType)
                        }

                        @JavascriptInterface
                        fun replaySplash() {
                            post { onReplaySplash() }
                        }

                        @JavascriptInterface
                        fun openAiAssistant() {
                            post { onOpenAiAssistant() }
                        }
                    },
                    "RedRockAndroid"
                )

                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(
                        view: WebView?,
                        url: String?,
                        favicon: android.graphics.Bitmap?
                    ) {
                        super.onPageStarted(view, url, favicon)
                        view?.evaluateJavascript("window.__RR_NATIVE_SPLASH_SHOWN__ = true;", null)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val uri = request?.url ?: return false
                        val scheme = uri.scheme?.lowercase() ?: return false
                        if (scheme == "file" || scheme == "data" || scheme == "blob" || scheme == "about") {
                            return false
                        }
                        if (scheme == "http" || scheme == "https") {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }
                            return true
                        }
                        return false
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onShowFileChooser(
                        webView: WebView?,
                        filePathCallback: ValueCallback<Array<Uri>>?,
                        fileChooserParams: FileChooserParams?
                    ): Boolean {
                        if (filePathCallback == null) return false
                        onShowFileChooser(filePathCallback, fileChooserParams?.acceptTypes)
                        return true
                    }
                }

                evaluateJavascript("window.__RR_NATIVE_SPLASH_SHOWN__ = true;", null)
                loadUrl("file:///android_asset/index.html")
                onWebViewReady(this)
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .testTag("red_rock_studio_webview")
    )
}

private fun buildMimeTypes(acceptTypes: Array<String>?): Array<String> {
    if (acceptTypes.isNullOrEmpty()) return arrayOf("*/*")
    val expanded = mutableSetOf<String>()
    acceptTypes.flatMap { it.split(",") }.map { it.trim().lowercase() }.forEach { token ->
        when {
            token.isBlank() -> Unit
            token.contains("/") -> expanded.add(token)
            token == ".pdf" -> expanded.add("application/pdf")
            token == ".docx" -> {
                expanded.add("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                expanded.add("application/octet-stream")
            }
            token == ".txt" || token == ".md" -> expanded.add("text/plain")
            token == ".json" -> expanded.add("application/json")
            token == ".png" -> expanded.add("image/png")
            token == ".jpg" || token == ".jpeg" -> expanded.add("image/jpeg")
            token == ".webp" -> expanded.add("image/webp")
            else -> expanded.add("*/*")
        }
    }
    return if (expanded.isEmpty() || expanded.contains("*/*")) {
        arrayOf("*/*")
    } else {
        expanded.toTypedArray()
    }
}
