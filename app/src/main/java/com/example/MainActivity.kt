package com.example

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.ui.BrowserTab
import com.example.ui.BrowserViewModel
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.EdgeDarkBg
import com.example.ui.theme.EdgeDarkSurface
import com.example.ui.theme.EdgeDarkSurfaceVariant
import com.example.ui.theme.EdgeBlue
import com.example.ui.theme.EdgeBlueLight
import com.example.ui.theme.EdgeTextPrimary
import com.example.ui.theme.EdgeTextSecondary
import com.example.ui.theme.InPrivateBlue
import com.example.ui.theme.InPrivateAccent
import com.example.ui.theme.EdgeBorder
import java.util.Calendar

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    BrowserApp()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserApp(viewModel: BrowserViewModel = viewModel()) {
    val context = LocalContext.current
    
    // UI state flows
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle()
    val isInPrivate by viewModel.isInPrivate.collectAsStateWithLifecycle()
    
    val isMenuVisible by viewModel.isMenuVisible.collectAsStateWithLifecycle()
    val isTabsSwitcherVisible by viewModel.isTabsSwitcherVisible.collectAsStateWithLifecycle()
    val isBookmarksVisible by viewModel.isBookmarksVisible.collectAsStateWithLifecycle()
    val isHistoryVisible by viewModel.isHistoryVisible.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    
    val activeTab = tabs.find { it.id == activeTabId } ?: BrowserTab()
    
    // Maintain a map of WebViews in Compose to keep their scroll/navigation history intact
    val webViewMap = remember { mutableMapOf<String, WebView>() }
    
    // State to toggle full screen search overlay
    var isSearchOverlayVisible by remember { mutableStateOf(false) }
    
    // Handle Android system back button
    BackHandler {
        when {
            isSearchOverlayVisible -> isSearchOverlayVisible = false
            isBookmarksVisible -> viewModel.setBookmarksVisible(false)
            isHistoryVisible -> viewModel.setHistoryVisible(false)
            isTabsSwitcherVisible -> viewModel.setTabsSwitcherVisible(false)
            isMenuVisible -> viewModel.setMenuVisible(false)
            activeTab.url != "tix://home" -> {
                val webView = webViewMap[activeTab.id]
                if (webView != null && webView.canGoBack()) {
                    webView.goBack()
                } else {
                    viewModel.updateActiveTabUrl("tix://home")
                }
            }
            else -> {
                // Exit app or minimize (handled by system since we don't intercept further)
                (context as? ComponentActivity)?.finish()
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        topBar = {
            BrowserHeader(
                activeTab = activeTab,
                isInPrivate = isInPrivate,
                onAddressClick = { isSearchOverlayVisible = true },
                onRefreshClick = {
                    if (activeTab.url != "tix://home") {
                        webViewMap[activeTab.id]?.reload()
                    }
                },
                onStopClick = {
                    if (activeTab.url != "tix://home") {
                        webViewMap[activeTab.id]?.stopLoading()
                    }
                }
            )
        },
        bottomBar = {
            BrowserBottomBar(
                activeTab = activeTab,
                isInPrivate = isInPrivate,
                tabsCount = tabs.size,
                onBackClick = { webViewMap[activeTab.id]?.goBack() },
                onForwardClick = { webViewMap[activeTab.id]?.goForward() },
                onHomeClick = { viewModel.updateActiveTabUrl("tix://home") },
                onTabsClick = { viewModel.setTabsSwitcherVisible(true) },
                onMenuClick = { viewModel.setMenuVisible(true) }
            )
        },
        containerColor = if (isInPrivate) InPrivateBlue else EdgeDarkBg
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Main Content: Show Webview or homepage
            if (activeTab.url == "tix://home") {
                NewTabPage(
                    isInPrivate = isInPrivate,
                    onSearchSubmit = { query ->
                        viewModel.navigateTo(query)
                    },
                    onBookmarkClick = { url ->
                        viewModel.navigateTo(url)
                    },
                    bookmarks = bookmarks,
                    history = history,
                    onHistoryClick = { url ->
                        viewModel.navigateTo(url)
                    }
                )
            } else {
                // Custom web renderer which pulls/creates WebView inside the preserved map
                val webView = webViewMap.getOrPut(activeTab.id) {
                    WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            builtInZoomControls = true
                            displayZoomControls = false
                        }
                        
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                url?.let { viewModel.updateActiveTabUrl(it) }
                                viewModel.updateActiveTabProgress(10, true)
                            }
                            
                            override fun onPageFinished(view: WebView?, url: String?) {
                                viewModel.updateActiveTabProgress(100, false)
                                view?.title?.let { viewModel.updateActiveTabTitle(it) }
                                view?.url?.let { viewModel.updateActiveTabUrl(it) }
                                viewModel.updateActiveTabNavigationState(
                                    canGoBack = view?.canGoBack() ?: false,
                                    canGoForward = view?.canGoForward() ?: false
                                )
                            }
                            
                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                url?.let { viewModel.updateActiveTabUrl(it) }
                                viewModel.updateActiveTabNavigationState(
                                    canGoBack = view?.canGoBack() ?: false,
                                    canGoForward = view?.canGoForward() ?: false
                                )
                            }
                        }
                        
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                viewModel.updateActiveTabProgress(newProgress, newProgress < 100)
                            }
                            
                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                title?.let { viewModel.updateActiveTabTitle(it) }
                            }
                        }
                        
                        loadUrl(activeTab.url)
                    }
                }
                
                // Keep the desktop mode user agent configuration updated reactive to activeTab changes
                val desktopUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36 Edge/120.0.0.0"
                LaunchedEffect(activeTab.isDesktopMode) {
                    val currentUA = webView.settings.userAgentString
                    if (activeTab.isDesktopMode && currentUA != desktopUserAgent) {
                        webView.settings.userAgentString = desktopUserAgent
                        webView.reload()
                    } else if (!activeTab.isDesktopMode && currentUA == desktopUserAgent) {
                        webView.settings.userAgentString = null // Reset to default
                        webView.reload()
                    }
                }

                // Safely reactivity to url change from external elements or actions
                LaunchedEffect(activeTab.url) {
                    val cleanWebUrl = webView.url?.trimEnd('/') ?: ""
                    val cleanActiveUrl = activeTab.url.trimEnd('/')
                    if (activeTab.url != "tix://home" && cleanWebUrl != cleanActiveUrl) {
                        webView.loadUrl(activeTab.url)
                    }
                }
                
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // Options Menu Bottom Sheet
    if (isMenuVisible) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setMenuVisible(false) },
            containerColor = EdgeDarkSurface,
            contentColor = EdgeTextPrimary
        ) {
            OptionsMenuContent(
                activeTab = activeTab,
                isInPrivate = isInPrivate,
                onNewTab = {
                    viewModel.openNewTab()
                },
                onToggleInPrivate = {
                    viewModel.toggleInPrivate()
                },
                onBookmarksClick = {
                    viewModel.setBookmarksVisible(true)
                    viewModel.setMenuVisible(false)
                },
                onHistoryClick = {
                    viewModel.setHistoryVisible(true)
                    viewModel.setMenuVisible(false)
                },
                onToggleDesktopMode = {
                    viewModel.toggleDesktopMode()
                },
                onAddBookmark = {
                    viewModel.addCurrentPageToBookmarks()
                    Toast.makeText(context, "Adicionado aos favoritos", Toast.LENGTH_SHORT).show()
                },
                onReload = {
                    if (activeTab.url != "tix://home") {
                        webViewMap[activeTab.id]?.reload()
                    }
                    viewModel.setMenuVisible(false)
                },
                onShare = {
                    if (activeTab.url != "tix://home") {
                        val sendIntent: Intent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, activeTab.url)
                            type = "text/plain"
                        }
                        val shareIntent = Intent.createChooser(sendIntent, "Partilhar link")
                        context.startActivity(shareIntent)
                    } else {
                        Toast.makeText(context, "Não há página para partilhar", Toast.LENGTH_SHORT).show()
                    }
                    viewModel.setMenuVisible(false)
                },
                onCopyLink = {
                    if (activeTab.url != "tix://home") {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("URL", activeTab.url)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "Link copiado para a área de transferência", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Não há link para copiar", Toast.LENGTH_SHORT).show()
                    }
                    viewModel.setMenuVisible(false)
                },
                onClearData = {
                    // Clear Web cache
                    WebView(context).clearCache(true)
                    viewModel.clearHistory()
                    Toast.makeText(context, "Dados de navegação limpos", Toast.LENGTH_SHORT).show()
                    viewModel.setMenuVisible(false)
                }
            )
        }
    }

    // Tabs Switcher Overlay
    if (isTabsSwitcherVisible) {
        TabsSwitcherOverlay(
            tabs = tabs,
            activeTabId = activeTabId,
            isInPrivate = isInPrivate,
            onClose = { viewModel.setTabsSwitcherVisible(false) },
            onSelectTab = { id -> viewModel.selectTab(id) },
            onCloseTab = { id ->
                viewModel.closeTab(id)
                webViewMap[id]?.destroy()
                webViewMap.remove(id)
            },
            onNewTab = { viewModel.openNewTab() },
            onCloseAll = {
                // Destroy all WebViews
                webViewMap.values.forEach { it.destroy() }
                webViewMap.clear()
                viewModel.closeAllTabs()
            }
        )
    }

    // Bookmarks Manager Overlay
    if (isBookmarksVisible) {
        BookmarksOverlay(
            bookmarks = bookmarks,
            isInPrivate = isInPrivate,
            onClose = { viewModel.setBookmarksVisible(false) },
            onBookmarkSelect = { url ->
                viewModel.navigateTo(url)
                viewModel.setBookmarksVisible(false)
            },
            onDeleteBookmark = { url ->
                viewModel.removeBookmark(url)
            }
        )
    }

    // History Manager Overlay
    if (isHistoryVisible) {
        HistoryOverlay(
            history = history,
            isInPrivate = isInPrivate,
            onClose = { viewModel.setHistoryVisible(false) },
            onHistorySelect = { url ->
                viewModel.navigateTo(url)
                viewModel.setHistoryVisible(false)
            },
            onDeleteHistory = { id ->
                viewModel.deleteHistoryEntry(id)
            },
            onClearAllHistory = {
                viewModel.clearHistory()
            }
        )
    }

    // Full Screen Search Overlay
    if (isSearchOverlayVisible) {
        SearchOverlay(
            currentInput = searchQuery,
            activeTabUrl = if (activeTab.url == "tix://home") "" else activeTab.url,
            isInPrivate = isInPrivate,
            bookmarks = bookmarks,
            history = history,
            onQueryChange = { viewModel.updateSearchQuery(it) },
            onDismiss = { isSearchOverlayVisible = false },
            onSearchSubmit = { input ->
                viewModel.navigateTo(input)
                isSearchOverlayVisible = false
            }
        )
    }
}

// ==========================================
// COMPOSABLE COMPONENTS
// ==========================================

@Composable
fun BrowserHeader(
    activeTab: BrowserTab,
    isInPrivate: Boolean,
    onAddressClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onStopClick: () -> Unit
) {
    val headerBg = if (isInPrivate) InPrivateBlue else EdgeDarkSurface
    val accentColor = if (isInPrivate) InPrivateAccent else EdgeBlue
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerBg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Address Bar rounded box
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(if (isInPrivate) Color(0xFF131D2E) else EdgeDarkSurfaceVariant)
                    .clickable { onAddressClick() }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isInPrivate) Icons.Default.PrivacyTip else if (activeTab.url.startsWith("https://")) Icons.Default.Lock else Icons.Default.Public,
                    contentDescription = "Security Status",
                    tint = if (isInPrivate) InPrivateAccent else if (activeTab.url.startsWith("https://")) Color(0xFF32A852) else EdgeTextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                
                Spacer(modifier = Modifier.width(8.dp))
                
                val displayUrl = when {
                    activeTab.url == "tix://home" -> "Pesquisar ou digitar endereço"
                    else -> activeTab.url.replace("https://", "").replace("http://", "").removeSuffix("/")
                }
                
                Text(
                    text = displayUrl,
                    color = if (activeTab.url == "tix://home") EdgeTextSecondary else EdgeTextPrimary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (activeTab.isDesktopMode) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Laptop,
                        contentDescription = "Desktop Mode",
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Refresh / Stop Button
            IconButton(
                onClick = {
                    if (activeTab.isLoading) onStopClick() else onRefreshClick()
                },
                modifier = Modifier
                    .size(40.dp)
                    .testTag("refresh_button")
            ) {
                Icon(
                    imageVector = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                    contentDescription = if (activeTab.isLoading) "Parar" else "Recarregar",
                    tint = EdgeTextPrimary
                )
            }
        }

        // Edge loading progress indicator
        if (activeTab.isLoading) {
            LinearProgressIndicator(
                progress = { activeTab.progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = accentColor,
                trackColor = Color.Transparent,
            )
        } else {
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
fun BrowserBottomBar(
    activeTab: BrowserTab,
    isInPrivate: Boolean,
    tabsCount: Int,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onHomeClick: () -> Unit,
    onTabsClick: () -> Unit,
    onMenuClick: () -> Unit
) {
    val barBg = if (isInPrivate) InPrivateBlue else EdgeDarkSurface
    val accentColor = if (isInPrivate) InPrivateAccent else EdgeBlue
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(barBg)
            .border(width = 0.5.dp, color = EdgeBorder, shape = RoundedCornerShape(0.dp))
            .navigationBarsPadding(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        // Back
        IconButton(
            onClick = onBackClick,
            enabled = activeTab.canGoBack,
            modifier = Modifier.size(48.dp).testTag("back_button")
        ) {
            Icon(
                imageVector = Icons.Default.ArrowBack,
                contentDescription = "Retroceder",
                tint = if (activeTab.canGoBack) EdgeTextPrimary else EdgeTextSecondary.copy(alpha = 0.3f)
            )
        }

        // Forward
        IconButton(
            onClick = onForwardClick,
            enabled = activeTab.canGoForward,
            modifier = Modifier.size(48.dp).testTag("forward_button")
        ) {
            Icon(
                imageVector = Icons.Default.ArrowForward,
                contentDescription = "Avançar",
                tint = if (activeTab.canGoForward) EdgeTextPrimary else EdgeTextSecondary.copy(alpha = 0.3f)
            )
        }

        // Home
        IconButton(
            onClick = onHomeClick,
            modifier = Modifier.size(48.dp).testTag("home_button")
        ) {
            Icon(
                imageVector = Icons.Default.Home,
                contentDescription = "Página Inicial",
                tint = if (activeTab.url == "tix://home") accentColor else EdgeTextPrimary
            )
        }

        // Tabs Swapper
        IconButton(
            onClick = onTabsClick,
            modifier = Modifier.size(48.dp).testTag("tabs_button")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .border(2.dp, if (isInPrivate) InPrivateAccent else EdgeTextPrimary, RoundedCornerShape(6.dp))
            ) {
                Text(
                    text = tabsCount.toString(),
                    color = if (isInPrivate) InPrivateAccent else EdgeTextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Options Menu button (Edge logo styled or simple dots)
        IconButton(
            onClick = onMenuClick,
            modifier = Modifier.size(48.dp).testTag("menu_button")
        ) {
            // A custom iconic layout resembling Edge's hub menu button (4 dots or simple menu bars)
            Icon(
                imageVector = Icons.Default.Menu,
                contentDescription = "Menu do Edge",
                tint = EdgeTextPrimary
            )
        }
    }
}

@Composable
fun NewTabPage(
    isInPrivate: Boolean,
    onSearchSubmit: (String) -> Unit,
    onBookmarkClick: (String) -> Unit,
    bookmarks: List<com.example.data.Bookmark>,
    history: List<com.example.data.HistoryEntry>,
    onHistoryClick: (String) -> Unit
) {
    val scrollState = rememberScrollState()
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (isInPrivate) {
                        listOf(InPrivateBlue, Color(0xFF07090E))
                    } else {
                        listOf(EdgeDarkBg, Color(0xFF0F1012))
                    }
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(24.dp))

            // Logo Section (Rotated bento-style logo header with blue-to-cyan gradient)
            Box(
                modifier = Modifier
                    .rotate(3f)
                    .size(68.dp)
                    .shadow(12.dp, RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF2563EB), Color(0xFF22D3EE))
                        ),
                        RoundedCornerShape(18.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "T",
                    color = Color.White,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.offset(y = (-2).dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Tix Browser",
                color = EdgeTextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                textAlign = TextAlign.Center
            )

            Text(
                text = if (isInPrivate) "NAVEGAÇÃO INPRIVATE ATIVA" else "POWERED BY ATLAS ENGINE",
                color = if (isInPrivate) InPrivateAccent else EdgeTextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Homepage quick search bar (Bento styled high contrast rounded-full pill)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (isInPrivate) Color(0xFF131D2E) else EdgeDarkSurfaceVariant)
                    .border(
                        width = 1.dp,
                        color = if (isInPrivate) InPrivateAccent.copy(alpha = 0.4f) else EdgeBorder.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(24.dp)
                    )
                    .clickable { onSearchSubmit("") /* Triggers focus query in full overlay */ }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Procurar",
                    tint = if (isInPrivate) InPrivateAccent else EdgeTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Pesquisar ou digitar endereço...",
                    color = EdgeTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Voz",
                    tint = if (isInPrivate) InPrivateAccent else EdgeTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ==========================================
            // BENTO GRID CONTAINER
            // ==========================================
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Shortcuts Bento block (col-span-4 row-span-2)
                Card(
                    colors = CardDefaults.cardColors(containerColor = EdgeDarkSurface),
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, EdgeBorder.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "ATALHOS RÁPIDOS",
                            color = EdgeTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        val dials = listOf(
                            DailItem("Google", "https://www.google.com", Color(0xFFEA4335)),
                            DailItem("YouTube", "https://www.youtube.com", Color(0xFFFF0000)),
                            DailItem("Wikipedia", "https://www.wikipedia.org", Color(0xFF8E8E93)),
                            DailItem("GitHub", "https://github.com", Color(0xFFF8FAFC)),
                            DailItem("Gusto", "https://gusto-atlas-1087375508773.us-west1.run.app/", EdgeBlueLight),
                            DailItem("Bing", "https://www.bing.com", Color(0xFF008372)),
                            DailItem("Outlook", "https://outlook.live.com", Color(0xFF0078D4)),
                            DailItem("Edge", "https://www.microsoft.com/edge", Color(0xFF0F82E6))
                        )

                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            userScrollEnabled = false,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(dials) { item ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSearchSubmit(item.url) }
                                        .padding(vertical = 4.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(Color(0xFF23262B), RoundedCornerShape(12.dp))
                                            .shadow(2.dp, RoundedCornerShape(12.dp))
                                    ) {
                                        Text(
                                            text = item.name.first().toString(),
                                            color = item.color,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Black
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = item.name,
                                        color = EdgeTextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Weather & Stocks side-by-side Bento Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Weather Card (col-span-2)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(130.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF1E293B), Color(0xFF0F172A))
                                )
                            )
                            .border(1.dp, Color(0xFF3B82F6).copy(alpha = 0.15f), RoundedCornerShape(28.dp))
                            .padding(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "24°",
                                    color = Color.White,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                // Golden Glowing Sun Icon
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .background(Color(0xFFFBBF24).copy(alpha = 0.2f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .background(Color(0xFFFBBF24), CircleShape)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Sunny",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "São Paulo, BR",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }

                    // Stocks Card (col-span-2)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = EdgeDarkSurface),
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(1.dp, EdgeBorder.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .weight(1f)
                            .height(130.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "NASDAQ",
                                    color = EdgeTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.5.sp
                                )
                                Text(
                                    text = "+1.2%",
                                    color = Color(0xFF34D399),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            
                            // Beautiful Stock chart visualization (using simple row boxes of varied heights)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(35.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                val bars = listOf(0.15f, 0.45f, 0.35f, 0.65f, 0.55f, 0.85f, 0.75f, 1f)
                                bars.forEach { heightRatio ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(heightRatio)
                                            .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(Color(0xFF34D399), Color(0xFF34D399).copy(alpha = 0.2f))
                                                )
                                            )
                                    )
                                }
                            }

                            Text(
                                text = "Índice Tecnológico",
                                color = EdgeTextSecondary,
                                fontSize = 9.sp
                            )
                        }
                    }
                }

                // 3. News Bento Card (col-span-2 row-span-4)
                Card(
                    colors = CardDefaults.cardColors(containerColor = EdgeDarkSurface),
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, EdgeBorder.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        // Decorative tech pattern or gradient header representing news image
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF1E1B4B), Color(0xFF0F172A))
                                    )
                                ),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(12.dp)
                                    .background(Color(0xFF2563EB), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "TECH",
                                    color = Color.White,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "The future of Atlas Search Engine is here.",
                                color = EdgeTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                style = androidx.compose.ui.text.TextStyle(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Explore velocidades extremas com IA integrada e otimizada pelo Atlas Run Engine.",
                                color = EdgeTextSecondary,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "há 2 horas",
                                color = EdgeTextSecondary.copy(alpha = 0.7f),
                                fontSize = 9.sp
                            )
                        }
                    }
                }

                // 4. Favorites (Bookmarks Bento Grid)
                if (bookmarks.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = EdgeDarkSurface),
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(1.dp, EdgeBorder.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "SEUS FAVORITOS",
                                color = EdgeTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )

                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(bookmarks) { bookmark ->
                                    val domain = bookmark.url.replace("https://", "").replace("http://", "").split("/").firstOrNull() ?: ""
                                    Box(
                                        modifier = Modifier
                                            .width(110.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color(0xFF1E2024))
                                            .border(1.dp, EdgeBorder.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                                            .clickable { onBookmarkClick(bookmark.url) }
                                            .padding(10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            AsyncImage(
                                                model = "https://www.google.com/s2/favicons?sz=64&domain=$domain",
                                                contentDescription = bookmark.title,
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape),
                                                error = rememberVectorPainter(Icons.Default.Language)
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = bookmark.title,
                                                color = EdgeTextPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Recent Visited History Bento Card
                if (history.isNotEmpty() && !isInPrivate) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = EdgeDarkSurface),
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(1.dp, EdgeBorder.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "HISTÓRICO RECENTE",
                                color = EdgeTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                modifier = Modifier.padding(bottom = 12.dp)
                            )

                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                history.take(4).forEach { entry ->
                                    val domain = entry.url.replace("https://", "").replace("http://", "").split("/").firstOrNull() ?: ""
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF1E2024))
                                            .clickable { onHistoryClick(entry.url) }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = "https://www.google.com/s2/favicons?sz=64&domain=$domain",
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape),
                                            error = rememberVectorPainter(Icons.Default.Language)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.title.ifEmpty { entry.url },
                                                color = EdgeTextPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = domain,
                                                color = EdgeTextSecondary,
                                                fontSize = 10.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

data class DailItem(val name: String, val url: String, val color: Color)

@Composable
fun OptionsMenuContent(
    activeTab: BrowserTab,
    isInPrivate: Boolean,
    onNewTab: () -> Unit,
    onToggleInPrivate: () -> Unit,
    onBookmarksClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onAddBookmark: () -> Unit,
    onReload: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onClearData: () -> Unit
) {
    val accentColor = if (isInPrivate) InPrivateAccent else EdgeBlue
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tix Browser Hub",
                color = EdgeTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            
            if (isInPrivate) {
                Surface(
                    color = InPrivateAccent.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "InPrivate",
                        color = InPrivateAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Grid of options
        val list = listOf(
            MenuOption("Novo Separador", Icons.Default.Add, onNewTab),
            MenuOption(if (isInPrivate) "Sair InPrivate" else "InPrivate", Icons.Default.PrivacyTip, onToggleInPrivate, iconColor = if (isInPrivate) InPrivateAccent else EdgeTextPrimary),
            MenuOption("Favoritos", Icons.Default.Star, onBookmarksClick),
            MenuOption("Histórico", Icons.Default.History, onHistoryClick),
            MenuOption(if (activeTab.isDesktopMode) "Modo Telemóvel" else "Modo Desktop", Icons.Default.Laptop, onToggleDesktopMode, iconColor = if (activeTab.isDesktopMode) accentColor else EdgeTextPrimary),
            MenuOption("Favoritar Página", Icons.Default.StarBorder, onAddBookmark, enabled = activeTab.url != "tix://home"),
            MenuOption("Recarregar", Icons.Default.Refresh, onReload, enabled = activeTab.url != "tix://home"),
            MenuOption("Partilhar", Icons.Default.Share, onShare, enabled = activeTab.url != "tix://home"),
            MenuOption("Copiar Link", Icons.Default.ContentCopy, onCopyLink, enabled = activeTab.url != "tix://home"),
            MenuOption("Limpar Cache", Icons.Default.Delete, onClearData)
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxWidth().height(200.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(list) { opt ->
                val opacity = if (opt.enabled) 1f else 0.35f
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = opt.enabled) { opt.onClick() }
                        .padding(vertical = 4.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .background(EdgeDarkSurfaceVariant, CircleShape)
                    ) {
                        Icon(
                            imageVector = opt.icon,
                            contentDescription = opt.label,
                            tint = opt.iconColor.copy(alpha = opacity),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = opt.label,
                        color = EdgeTextPrimary.copy(alpha = opacity),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

data class MenuOption(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val iconColor: Color = EdgeTextPrimary
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TabsSwitcherOverlay(
    tabs: List<BrowserTab>,
    activeTabId: String,
    isInPrivate: Boolean,
    onClose: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onCloseAll: () -> Unit
) {
    val accentColor = if (isInPrivate) InPrivateAccent else EdgeBlue
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable(
                indication = null,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            ) { onClose() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(EdgeDarkBg)
                .border(0.5.dp, EdgeBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .clickable(enabled = false) {} // block click through
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Separadores Abertos (${tabs.size})",
                    color = EdgeTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )

                Row {
                    TextButton(onClick = onCloseAll) {
                        Text("Fechar Tudo", color = Color(0xFFEA4335), fontSize = 13.sp)
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar", tint = EdgeTextPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(tabs) { tab ->
                    val isActive = tab.id == activeTabId
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(EdgeDarkSurface)
                            .border(
                                width = if (isActive) 2.dp else 1.dp,
                                color = if (isActive) accentColor else EdgeBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                onSelectTab(tab.id)
                            }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val displayUrl = if (tab.url == "tix://home") "Página Inicial" else tab.url.replace("https://", "").replace("http://", "").split("/").firstOrNull() ?: ""
                                AsyncImage(
                                    model = "https://www.google.com/s2/favicons?sz=64&domain=$displayUrl",
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape),
                                    error = rememberVectorPainter(Icons.Default.Language)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tab.title,
                                    color = EdgeTextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                IconButton(
                                    onClick = { onCloseTab(tab.id) },
                                    modifier = Modifier.size(20.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Fechar Aba",
                                        tint = EdgeTextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(EdgeDarkSurfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (tab.url == "tix://home") "tix://home" else tab.url,
                                    color = EdgeTextSecondary,
                                    fontSize = 10.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Add tab floating or bottom bar action
            Button(
                onClick = onNewTab,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_tab_button"),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Novo Separador", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun BookmarksOverlay(
    bookmarks: List<com.example.data.Bookmark>,
    isInPrivate: Boolean,
    onClose: () -> Unit,
    onBookmarkSelect: (String) -> Unit,
    onDeleteBookmark: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.8f))
            .clickable(
                indication = null,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            ) { onClose() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(EdgeDarkBg)
                .border(0.5.dp, EdgeBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .clickable(enabled = false) {}
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = if (isInPrivate) InPrivateAccent else EdgeBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Favoritos",
                        color = EdgeTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = EdgeTextPrimary)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (bookmarks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.StarBorder, contentDescription = null, tint = EdgeTextSecondary, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Sem favoritos salvos", color = EdgeTextSecondary, fontSize = 13.sp)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(bookmarks) { bmk ->
                        val domain = bmk.url.replace("https://", "").replace("http://", "").split("/").firstOrNull() ?: ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(EdgeDarkSurface)
                                .clickable { onBookmarkSelect(bmk.url) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = "https://www.google.com/s2/favicons?sz=64&domain=$domain",
                                contentDescription = null,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape),
                                error = rememberVectorPainter(Icons.Default.Language)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bmk.title,
                                    color = EdgeTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = bmk.url,
                                    color = EdgeTextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteBookmark(bmk.url) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar Favorito", tint = Color(0xFFEA4335))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryOverlay(
    history: List<com.example.data.HistoryEntry>,
    isInPrivate: Boolean,
    onClose: () -> Unit,
    onHistorySelect: (String) -> Unit,
    onDeleteHistory: (Int) -> Unit,
    onClearAllHistory: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.8f))
            .clickable(
                indication = null,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            ) { onClose() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .background(EdgeDarkBg)
                .border(0.5.dp, EdgeBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .clickable(enabled = false) {}
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, contentDescription = null, tint = if (isInPrivate) InPrivateAccent else EdgeBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Histórico",
                        color = EdgeTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (history.isNotEmpty()) {
                        TextButton(onClick = onClearAllHistory) {
                            Text("Limpar", color = Color(0xFFEA4335), fontSize = 13.sp)
                        }
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar", tint = EdgeTextPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (history.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.History, contentDescription = null, tint = EdgeTextSecondary, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("O histórico de navegação está vazio", color = EdgeTextSecondary, fontSize = 13.sp)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(history) { entry ->
                        val domain = entry.url.replace("https://", "").replace("http://", "").split("/").firstOrNull() ?: ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(EdgeDarkSurface)
                                .clickable { onHistorySelect(entry.url) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = "https://www.google.com/s2/favicons?sz=64&domain=$domain",
                                contentDescription = null,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape),
                                error = rememberVectorPainter(Icons.Default.Language)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title.ifEmpty { entry.url },
                                    color = EdgeTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = entry.url,
                                    color = EdgeTextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onDeleteHistory(entry.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Excluir Entrada", tint = Color(0xFFEA4335))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchOverlay(
    currentInput: String,
    activeTabUrl: String,
    isInPrivate: Boolean,
    bookmarks: List<com.example.data.Bookmark>,
    history: List<com.example.data.HistoryEntry>,
    onQueryChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSearchSubmit: (String) -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    
    // Request focus and open keyboard immediately when search overlay opens
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    
    val filteredBookmarks = remember(currentInput, bookmarks) {
        if (currentInput.isEmpty()) emptyList()
        else bookmarks.filter { it.title.contains(currentInput, ignoreCase = true) || it.url.contains(currentInput, ignoreCase = true) }.take(5)
    }
    
    val filteredHistory = remember(currentInput, history) {
        if (currentInput.isEmpty()) {
            history.take(8) // Show recent on empty query
        } else {
            history.filter { it.title.contains(currentInput, ignoreCase = true) || it.url.contains(currentInput, ignoreCase = true) }.take(8)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isInPrivate) InPrivateBlue else EdgeDarkBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Search Input Row with instant keyboard trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Voltar",
                        tint = EdgeTextPrimary
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                TextField(
                    value = currentInput,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("search_input_field"),
                    placeholder = { Text("Pesquisar ou introduzir endereço", color = EdgeTextSecondary, fontSize = 14.sp) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = EdgeDarkSurface,
                        unfocusedContainerColor = EdgeDarkSurface,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = EdgeTextPrimary,
                        unfocusedTextColor = EdgeTextPrimary,
                        cursorColor = if (isInPrivate) InPrivateAccent else EdgeBlue
                    ),
                    shape = RoundedCornerShape(24.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (currentInput.isNotEmpty()) {
                                onSearchSubmit(currentInput)
                            }
                        }
                    ),
                    trailingIcon = {
                        if (currentInput.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Limpar", tint = EdgeTextSecondary)
                            }
                        }
                    }
                )

                if (currentInput.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(
                        onClick = { onSearchSubmit(currentInput) }
                    ) {
                        Text("Ir", color = if (isInPrivate) InPrivateAccent else EdgeBlue, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Suggestions List
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Current clipboard suggestions if present
                if (currentInput.isEmpty() && activeTabUrl.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(EdgeDarkSurface)
                                .clickable { onQueryChange(activeTabUrl) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, tint = EdgeTextSecondary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text("Copiar URL atual", color = EdgeTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(activeTabUrl, color = EdgeTextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Bookmarks matches
                if (filteredBookmarks.isNotEmpty()) {
                    item {
                        Text("Resultados em Favoritos", color = if (isInPrivate) InPrivateAccent else EdgeBlue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    items(filteredBookmarks) { bmk ->
                        SuggestionItem(title = bmk.title, subtitle = bmk.url, onClick = { onSearchSubmit(bmk.url) })
                    }
                }

                // History / Search Suggestions
                if (filteredHistory.isNotEmpty()) {
                    item {
                        Text(
                            text = if (currentInput.isEmpty()) "Visitas Recentes" else "Resultados no Histórico",
                            color = if (isInPrivate) InPrivateAccent else EdgeBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                    items(filteredHistory) { entry ->
                        SuggestionItem(title = entry.title, subtitle = entry.url, onClick = { onSearchSubmit(entry.url) })
                    }
                }

                // Default Web search action item
                if (currentInput.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSearchSubmit(currentInput) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = if (isInPrivate) InPrivateAccent else EdgeBlue)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Procurar no Gusto por \"$currentInput\"",
                                color = EdgeTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SuggestionItem(title: String, subtitle: String, onClick: () -> Unit) {
    val domain = subtitle.replace("https://", "").replace("http://", "").split("/").firstOrNull() ?: ""
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = "https://www.google.com/s2/favicons?sz=64&domain=$domain",
            contentDescription = null,
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape),
            error = rememberVectorPainter(Icons.Default.Language)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title.ifEmpty { subtitle },
                color = EdgeTextPrimary,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = EdgeTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


