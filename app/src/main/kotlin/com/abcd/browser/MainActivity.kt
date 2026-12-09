package com.abcd.browser

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.edsuns.adfilter.AdFilter
import android.net.http.SslError
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class MainActivity : Activity() {

    companion object {
        init {
            System.loadLibrary("abcdabi")
        }
    }

    private data class BrowserTab(
        val webView: WebView,
        var url: String = "",
        var title: String = "新标签页"
    )

    private val tabs = mutableListOf<BrowserTab>()
    private var activeTabIndex = -1

    private lateinit var addressBar: EditText
    private lateinit var contentArea: FrameLayout
    private lateinit var homeView: View

    private val preferences by lazy {
        getSharedPreferences("abcd_browser", Context.MODE_PRIVATE)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var adFilter: AdFilter

    private val defaultBookmarks = listOf(
        "https://google.com",
        "https://gemini.google.com",
        "https://chatgpt.com",
        "https://x.com",
        "https://www.instagram.com",
        "https://www.pixiv.net"
    )

    private var bookmarks: MutableList<String> = mutableListOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }

        adFilter = AdFilter.create(applicationContext)
        installDefaultAdFilters()
        bookmarks = loadBookmarks()
        buildInterface()
        createTab()
    }

    private fun installDefaultAdFilters() {
        if (adFilter.hasInstallation) return

        // Lists are downloaded once and then updated by the engine's WorkManager jobs.
        val subscriptions = listOf(
            "EasyList" to "https://easylist.to/easylist/easylist.txt",
            "EasyPrivacy" to "https://easylist.to/easylist/easyprivacy.txt",
            "AdGuard Base" to "https://filters.adtidy.org/extension/chromium/filters/2.txt",
            "AdGuard Tracking Protection" to "https://filters.adtidy.org/extension/chromium/filters/3.txt",
            "AdGuard Chinese" to "https://filters.adtidy.org/extension/chromium/filters/224.txt",
            "AdGuard Annoyances" to "https://filters.adtidy.org/extension/chromium/filters/14.txt",
            "uBlock Anti-Adblock" to "https://ublocko.github.io/uBO-Filters/uF.txt"
        )
        subscriptions.forEach { (name, url) ->
            val filter = adFilter.viewModel.addFilter(name, url)
            adFilter.viewModel.download(filter.id)
        }
    }

    private fun buildInterface() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        addressBar = EditText(this).apply {
            setSingleLine(true)
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF888888.toInt())
            hint = "搜索 Google 或输入网址"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_NORMAL
            imeOptions = EditorInfo.IME_ACTION_GO
            setPadding(dp(12), 0, dp(10), 0)
            background = outlinedBackground(4)
            setSelectAllOnFocus(false)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO ||
                    actionId == EditorInfo.IME_ACTION_SEARCH ||
                    actionId == EditorInfo.IME_ACTION_DONE
                ) {
                    openAddressInput(text?.toString().orEmpty())
                    hideKeyboard()
                    true
                } else {
                    false
                }
            }
            setOnLongClickListener {
                addCurrentBookmark()
                true
            }
        }

        topBar.addView(
            addressBar,
            LinearLayout.LayoutParams(0, dp(46), 1f)
        )

        val refreshButton = makeButton("刷") {
            val tab = currentTab()
            if (tab != null && tab.url.isNotBlank()) {
                tab.webView.reload()
            } else {
                rebuildHomeView()
            }
        }
        val refreshParams = LinearLayout.LayoutParams(dp(48), dp(46))
        refreshParams.marginStart = dp(6)
        topBar.addView(refreshButton, refreshParams)

        contentArea = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }
        homeView = buildHomeView()
        contentArea.addView(
            homeView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val findButton = makeButton("找") { showFindDialog() }
        val tabsButton = makeButton("表") { showTabsDialog() }
        val newButton = makeButton("新") { createTab() }
        val shareButton = makeButton("分") { shareCurrentPage() }
        val shieldButton = makeButton("盾") { showAdBlockDialog() }

        listOf(findButton, tabsButton, newButton, shareButton, shieldButton).forEachIndexed { index, button ->
            val params = LinearLayout.LayoutParams(0, dp(44), 1f)
            if (index > 0) params.marginStart = dp(6)
            bottomBar.addView(button, params)
        }

        root.addView(topBar)
        root.addView(
            contentArea,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = dp(7)
                bottomMargin = dp(7)
            }
        )
        root.addView(bottomBar)

        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
            view.setPadding(dp(8), bars.top + dp(6), dp(8), bars.bottom + dp(6))
            insets
        }
        setContentView(root)
        root.requestApplyInsets()
    }

    private fun buildHomeView(): View {
        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        val center = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }

        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        bookmarks.chunked(2).forEach { rowItems ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }

            rowItems.forEach { bookmark ->
                val tile = TextView(this).apply {
                    text = bookmarkLabel(bookmark)
                    textSize = 14f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    maxLines = 2
                    setPadding(dp(8), dp(10), dp(8), dp(10))
                    background = outlinedBackground(3)
                    setOnClickListener { openUrlInCurrent(bookmark) }
                    setOnLongClickListener {
                        AlertDialog.Builder(this@MainActivity)
                            .setMessage("从首页移除这个网址？\n$bookmark")
                            .setPositiveButton("移除") { _, _ ->
                                bookmarks.remove(bookmark)
                                saveBookmarks()
                                rebuildHomeView()
                            }
                            .setNegativeButton("取消", null)
                            .show()
                        true
                    }
                }
                val tileParams = LinearLayout.LayoutParams(0, dp(58), 1f)
                tileParams.marginStart = dp(5)
                tileParams.marginEnd = dp(5)
                tileParams.topMargin = dp(5)
                tileParams.bottomMargin = dp(5)
                row.addView(tile, tileParams)
            }

            if (rowItems.size == 1) {
                val spacer = View(this)
                row.addView(
                    spacer,
                    LinearLayout.LayoutParams(0, dp(58), 1f).apply {
                        marginStart = dp(5)
                        marginEnd = dp(5)
                    }
                )
            }
            grid.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }

        center.addView(
            grid,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )
        frame.addView(
            center,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        return frame
    }

    private fun rebuildHomeView() {
        if (!::contentArea.isInitialized) return
        if (::homeView.isInitialized) contentArea.removeView(homeView)
        homeView = buildHomeView()
        contentArea.addView(
            homeView,
            0,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        if (currentTab()?.url.isNullOrBlank()) homeView.visibility = View.VISIBLE
    }

    private fun makeButton(label: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = outlinedBackground(4)
            isFocusable = true
            isClickable = true
            setOnClickListener { action() }
        }
    }

    private fun outlinedBackground(radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.BLACK)
            setStroke(dp(1), Color.WHITE)
            cornerRadius = dp(radiusDp).toFloat()
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun loadBookmarks(): MutableList<String> {
        val stored = preferences.getString("bookmarks", null)
            ?: return defaultBookmarks.toMutableList()

        return try {
            val json = JSONArray(stored)
            MutableList(json.length()) { index -> json.getString(index) }
                .filter { it.startsWith("https://") || it.startsWith("http://") }
                .toMutableList()
        } catch (_: Exception) {
            defaultBookmarks.toMutableList()
        }
    }

    private fun saveBookmarks() {
        val json = JSONArray()
        bookmarks.forEach { json.put(it) }
        preferences.edit().putString("bookmarks", json.toString()).apply()
    }

    private fun bookmarkLabel(url: String): String {
        return try {
            Uri.parse(url).host?.removePrefix("www.") ?: url
        } catch (_: Exception) {
            url
        }
    }

    private fun addCurrentBookmark() {
        val url = currentTab()?.webView?.url
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: currentTab()?.url
                ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }

        if (url.isNullOrBlank()) {
            toast("当前没有可收藏的网址")
            return
        }
        if (bookmarks.contains(url)) {
            toast("已经收藏")
            return
        }

        bookmarks.add(url)
        saveBookmarks()
        rebuildHomeView()
        toast("已收藏：${bookmarkLabel(url)}")
    }

    private fun openAddressInput(raw: String) {
        val input = raw.trim()
        if (input.isEmpty()) return

        val resolved = when {
            input.startsWith("https://", true) || input.startsWith("http://", true) -> input
            input.startsWith("www.", true) -> "https://$input"
            android.util.Patterns.WEB_URL.matcher(input).matches() -> "https://$input"
            else -> "https://www.google.com/search?q=${Uri.encode(input)}"
        }
        openUrlInCurrent(resolved)
    }

    private fun createTab(url: String? = null, background: Boolean = false) {
        val webView = WebView(this)
        val tab = BrowserTab(webView = webView, url = url.orEmpty())
        configureWebView(tab)
        tabs.add(tab)

        contentArea.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        webView.visibility = View.GONE

        if (!background) {
            activeTabIndex = tabs.lastIndex
            displayCurrentTab()
        }

        if (!url.isNullOrBlank()) {
            webView.loadUrl(url)
        } else if (!background) {
            displayCurrentTab()
        }
    }

    private fun configureWebView(tab: BrowserTab) {
        val webView = tab.webView
        adFilter.setupWebView(webView)
        webView.setBackgroundColor(Color.BLACK)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            allowFileAccess = false
            allowContentAccess = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (Build.VERSION.SDK_INT >= 26) {
                safeBrowsingEnabled = true
            }
        }

        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): android.webkit.WebResourceResponse? {
                return try {
                    adFilter.shouldIntercept(view, request).resourceResponse
                } catch (_: Exception) {
                    null
                }
            }

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val uri = request.url
                val scheme = uri.scheme?.lowercase(Locale.ROOT)
                if (scheme == "http" || scheme == "https") return false

                if (scheme == "mailto" || scheme == "tel" || scheme == "sms") {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                    } catch (_: Exception) {
                        toast("没有可处理此链接的应用")
                    }
                }
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                adFilter.performScript(view, url)
                tab.url = url
                if (currentTab() === tab) {
                    addressBar.setText(url)
                    addressBar.setSelection(addressBar.text.length)
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                tab.url = url
                tab.title = view.title?.takeIf { it.isNotBlank() } ?: bookmarkLabel(url)
                view.evaluateJavascript(
                    "(function(){try{" +
                        "var s=document.getElementById('abcd-force-black');" +
                        "if(!s){s=document.createElement('style');s.id='abcd-force-black';" +
                        "s.textContent=':root,html,body{color-scheme:dark!important;background:#000!important;color:#fff!important}'+" +
                        "'body,body *:not(img):not(video):not(canvas):not(svg):not(path):not(iframe){background-color:#000!important;color:#fff!important;border-color:#fff!important;outline-color:#fff!important;box-shadow:none!important}'+" +
                        "'img,video,canvas,svg,iframe{background-color:transparent!important}';" +
                        "document.documentElement.appendChild(s);}" +
                        "document.documentElement.style.colorScheme='dark';" +
                        "}catch(e){}})();",
                    null
                )
                if (preferences.getBoolean("anti_adblock_repair", true)) {
                    view.evaluateJavascript(antiAdblockRepairScript(), null)
                }
                if (currentTab() === tab) {
                    addressBar.setText(url)
                    addressBar.setSelection(addressBar.text.length)
                    homeView.visibility = View.GONE
                    view.visibility = View.VISIBLE
                }
            }

            override fun onReceivedSslError(
                view: WebView,
                handler: SslErrorHandler,
                error: SslError
            ) {
                handler.cancel()
            }
        }

        val gestureDetector = android.view.GestureDetector(
            this,
            object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onFling(
                    e1: MotionEvent?,
                    e2: MotionEvent,
                    velocityX: Float,
                    velocityY: Float
                ): Boolean {
                    val start = e1 ?: return false
                    val dx = e2.x - start.x
                    val dy = e2.y - start.y
                    if (abs(dx) > dp(90) && abs(dx) > abs(dy) * 1.25f) {
                        switchTabByOffset(if (dx < 0) 1 else -1)
                        return true
                    }
                    return false
                }
            }
        )

        webView.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
            false
        }

        webView.setOnLongClickListener {
            showPageContextMenu(webView)
            true
        }
    }

    private fun currentTab(): BrowserTab? =
        tabs.getOrNull(activeTabIndex)

    private fun displayCurrentTab() {
        val current = currentTab() ?: return
        tabs.forEach { it.webView.visibility = View.GONE }

        val activeUrl = current.webView.url ?: current.url
        if (activeUrl.isBlank() || activeUrl == "about:blank") {
            homeView.visibility = View.VISIBLE
            addressBar.setText("")
        } else {
            homeView.visibility = View.GONE
            current.webView.visibility = View.VISIBLE
            addressBar.setText(activeUrl)
            addressBar.setSelection(addressBar.text.length)
        }
    }

    private fun openUrlInCurrent(url: String) {
        var tab = currentTab()
        if (tab == null) {
            createTab(url)
            return
        }
        tab.url = url
        displayCurrentTab()
        tab.webView.loadUrl(url)
    }

    private fun switchTabByOffset(offset: Int) {
        if (tabs.size < 2) return
        val next = (activeTabIndex + offset).coerceIn(0, tabs.lastIndex)
        if (next != activeTabIndex) {
            activeTabIndex = next
            displayCurrentTab()
        }
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return

        val wasActive = index == activeTabIndex
        val removed = tabs.removeAt(index)
        contentArea.removeView(removed.webView)
        removed.webView.stopLoading()
        removed.webView.loadUrl("about:blank")
        removed.webView.destroy()

        if (tabs.isEmpty()) {
            activeTabIndex = -1
            createTab()
            return
        }

        when {
            index < activeTabIndex -> activeTabIndex--
            wasActive -> activeTabIndex = index.coerceAtMost(tabs.lastIndex)
        }
        displayCurrentTab()
    }

    private fun showTabsDialog() {
        if (tabs.isEmpty()) return

        val dialog = Dialog(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            setBackgroundColor(Color.BLACK)
        }

        val heading = TextView(this).apply {
            text = "标签页（左右滑动条目可删除）"
            textSize = 15f
            setTextColor(Color.WHITE)
            setPadding(dp(5), dp(5), dp(5), dp(12))
        }
        panel.addView(heading)

        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        tabs.forEachIndexed { index, tab ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = outlinedBackground(3)
                setPadding(dp(10), dp(8), dp(8), dp(8))
            }

            val details = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
            }
            val title = TextView(this).apply {
                text = tab.title.ifBlank { "新标签页" }
                textSize = 14f
                setTextColor(Color.WHITE)
                maxLines = 1
            }
            val url = TextView(this).apply {
                text = tab.url.ifBlank { "首页" }
                textSize = 11f
                setTextColor(0xFFBBBBBB.toInt())
                maxLines = 1
            }
            details.addView(title)
            details.addView(url)
            row.addView(
                details,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )

            val close = TextView(this).apply {
                text = "×"
                textSize = 23f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(dp(10), 0, dp(10), 0)
                setOnClickListener {
                    dialog.dismiss()
                    closeTab(index)
                    showTabsDialogIfAny()
                }
            }
            row.addView(close)
            row.setOnClickListener {
                activeTabIndex = index
                displayCurrentTab()
                dialog.dismiss()
            }

            var downX = 0f
            row.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.x
                        false
                    }
                    MotionEvent.ACTION_UP -> {
                        if (abs(event.x - downX) > dp(80)) {
                            dialog.dismiss()
                            closeTab(index)
                            showTabsDialogIfAny()
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            }

            list.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(62)
                ).apply {
                    bottomMargin = dp(7)
                }
            )
        }

        scroll.addView(list)
        panel.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(320)
            )
        )

        dialog.setContentView(panel)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawable(outlinedBackground(5))
            setLayout(
                (resources.displayMetrics.widthPixels * 0.92f).toInt(),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun showTabsDialogIfAny() {
        if (tabs.isNotEmpty()) showTabsDialog()
    }

    /**
     * Removes common anti-adblock blocking layers from the visible page.
     * Does not fabricate ad impressions, clicks, or ad-network callbacks.
     */
    private fun antiAdblockRepairScript(): String = """
        (function() {
          if (window.__abcdAntiAdblockRepairInstalled) return;
          window.__abcdAntiAdblockRepairInstalled = true;
          const signals = [
            'disable your ad blocker', 'disable adblock', 'ad blocker detected',
            'adblock detected', 'please disable your ad blocker',
            '广告拦截', '请关闭广告拦截', '检测到广告拦截', '关闭广告屏蔽'
          ];
          const visible = el => {
            const r = el.getBoundingClientRect(), s = getComputedStyle(el);
            return r.width > innerWidth * 0.45 && r.height > innerHeight * 0.12 &&
              s.display !== 'none' && s.visibility !== 'hidden' &&
              Number(s.opacity || 1) > 0.05 && (s.position === 'fixed' || s.position === 'sticky');
          };
          const repair = () => {
            try {
              document.querySelectorAll('body *').forEach(el => {
                if (!el || el.children.length > 8 || !visible(el)) return;
                const text = (el.innerText || el.getAttribute('aria-label') || '').toLowerCase();
                if (!text || text.length > 1200 || !signals.some(word => text.includes(word))) return;
                const r = el.getBoundingClientRect();
                if (r.width * r.height < innerWidth * innerHeight * 0.06) return;
                el.style.setProperty('display', 'none', 'important');
                el.setAttribute('data-abcd-antiadblock-hidden', '1');
                document.documentElement.style.setProperty('overflow', 'auto', 'important');
                if (document.body) document.body.style.setProperty('overflow', 'auto', 'important');
              });
            } catch (_) {}
          };
          repair();
          const observer = new MutationObserver(repair);
          observer.observe(document.documentElement, {subtree:true, childList:true, attributes:true});
          window.setTimeout(() => { try { observer.disconnect(); } catch (_) {} }, 12000);
        })();
    """.trimIndent()

    private fun showAdBlockDialog() {
        val viewModel = adFilter.viewModel
        val enabled = viewModel.isEnabled.value == true
        val filters = viewModel.filters.value?.values?.toList().orEmpty()
        val enabledCount = filters.count { it.isEnabled && it.hasDownloaded() }
        val downloadedCount = filters.count { it.hasDownloaded() }
        val repairEnabled = preferences.getBoolean("anti_adblock_repair", true)
        val summary = buildString {
            append(if (enabled) "广告拦截：已开启" else "广告拦截：已关闭")
            append("\n已启用规则集：$enabledCount / ${filters.size}")
            append("\n已下载规则集：$downloadedCount / ${filters.size}")
            append("\n\n反广告拦截修复：${if (repairEnabled) "已开启" else "已关闭"}")
            append("\n仅清理常见反拦截遮罩并尝试恢复页面；不会伪造广告展示、点击或计费回调。")
        }
        val repairSwitch = android.widget.CheckBox(this).apply {
            text = "自动清理常见反广告拦截遮罩"
            setTextColor(Color.WHITE)
            isChecked = repairEnabled
            setPadding(dp(20), dp(8), dp(20), dp(8))
            setOnCheckedChangeListener { _, checked ->
                preferences.edit().putBoolean("anti_adblock_repair", checked).apply()
                currentTab()?.let { tab ->
                    if (checked && tab.url.isNotBlank()) {
                        tab.webView.evaluateJavascript(antiAdblockRepairScript(), null)
                    }
                }
                toast(if (checked) "反广告拦截修复已开启" else "反广告拦截修复已关闭")
            }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            addView(TextView(this@MainActivity).apply {
                text = summary
                setTextColor(Color.WHITE)
                textSize = 14f
                setPadding(dp(16), dp(8), dp(16), dp(4))
            })
            addView(repairSwitch)
        }
        AlertDialog.Builder(this)
            .setTitle("ABCD Shield")
            .setView(content)
            .setPositiveButton(if (enabled) "关闭拦截" else "开启拦截") { _, _ ->
                viewModel.isEnabled.value = !enabled
                toast(if (enabled) "广告拦截已关闭" else "广告拦截已开启")
            }
            .setNeutralButton("更新规则") { _, _ ->
                filters.forEach { viewModel.download(it.id) }
                toast("已开始更新过滤规则")
            }
            .setNegativeButton("完成", null)
            .show()
    }

    private fun showFindDialog() {
        val tab = currentTab()
        if (tab == null || tab.url.isBlank()) {
            toast("当前页面没有可查找的内容")
            return
        }

        val query = EditText(this).apply {
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF888888.toInt())
            hint = "输入要查找的文字"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            background = outlinedBackground(3)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("页内查找")
            .setView(query)
            .setPositiveButton("下一处", null)
            .setNeutralButton("上一处", null)
            .setNegativeButton("完成", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val text = query.text?.toString().orEmpty()
                if (text.isNotBlank()) {
                    tab.webView.findAllAsync(text)
                    tab.webView.findNext(true)
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val text = query.text?.toString().orEmpty()
                if (text.isNotBlank()) {
                    tab.webView.findAllAsync(text)
                    tab.webView.findNext(false)
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                tab.webView.clearMatches()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun showPageContextMenu(webView: WebView) {
        val hit = webView.hitTestResult
        val hitType = hit?.type ?: WebView.HitTestResult.UNKNOWN_TYPE
        val extra = hit?.extra?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        val isImage = hitType == WebView.HitTestResult.IMAGE_TYPE ||
            hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
        val isLink = hitType == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
            hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
        val pageUrl = webView.url.orEmpty()
        val targetUrl = if ((isImage || isLink) && !extra.isNullOrBlank()) extra else pageUrl

        val actions = mutableListOf<Pair<String, () -> Unit>>()
        actions += "在新标签页打开" to {
            if (targetUrl.isNotBlank()) createTab(targetUrl) else createTab()
        }
        actions += "后台打开" to {
            if (targetUrl.isNotBlank()) createTab(targetUrl, background = true)
            else toast("没有可在后台打开的网址")
        }
        actions += "分享" to { shareUrl(targetUrl.ifBlank { pageUrl }) }

        if (isImage && !extra.isNullOrBlank()) {
            actions += "保存图片到相册" to { saveImageToGallery(extra) }
            actions += "以图搜图（Google）" to {
                val lensUrl = "https://lens.google.com/uploadbyurl?url=${Uri.encode(extra)}"
                createTab(lensUrl)
            }
        }

        AlertDialog.Builder(this)
            .setItems(actions.map { it.first }.toTypedArray()) { _, which ->
                actions[which].second.invoke()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun shareCurrentPage() {
        val url = currentTab()?.webView?.url
            ?: currentTab()?.url
            ?: ""
        shareUrl(url)
    }

    private fun shareUrl(url: String) {
        if (url.isBlank()) {
            toast("当前没有可分享的网址")
            return
        }

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
        }
        startActivity(Intent.createChooser(sendIntent, "分享网址"))
    }

    private fun saveImageToGallery(imageUrl: String) {
        if (!(imageUrl.startsWith("https://") || imageUrl.startsWith("http://"))) {
            toast("图片地址无效")
            return
        }

        toast("正在保存图片…")
        Thread {
            var connection: HttpURLConnection? = null
            var insertedUri: Uri? = null
            try {
                connection = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", System.getProperty("http.agent") ?: "Android")
                    CookieManager.getInstance().getCookie(imageUrl)?.let {
                        setRequestProperty("Cookie", it)
                    }
                    connect()
                }

                if (connection.responseCode !in 200..299) {
                    throw IOException("HTTP ${connection.responseCode}")
                }

                val mimeType = connection.contentType
                    ?.substringBefore(';')
                    ?.takeIf { it.startsWith("image/") }
                    ?: "image/jpeg"
                val extension = when (mimeType.lowercase(Locale.ROOT)) {
                    "image/png" -> "png"
                    "image/webp" -> "webp"
                    "image/gif" -> "gif"
                    "image/avif" -> "avif"
                    else -> "jpg"
                }
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "ABCD_$stamp.$extension")
                    put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/ABCD Browser"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }

                insertedUri = contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    values
                ) ?: throw IOException("无法创建相册文件")

                contentResolver.openOutputStream(insertedUri!!)?.use { output ->
                    connection.inputStream.use { input -> input.copyTo(output) }
                } ?: throw IOException("无法写入图片")

                val completed = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                contentResolver.update(insertedUri!!, completed, null, null)

                mainHandler.post { toast("图片已保存到相册") }
            } catch (error: Exception) {
                insertedUri?.let {
                    try {
                        contentResolver.delete(it, null, null)
                    } catch (_: Exception) {
                    }
                }
                mainHandler.post {
                    toast("保存失败：${error.message ?: "网络或图片地址错误"}")
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    private fun hideKeyboard() {
        try {
            val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            manager.hideSoftInputFromWindow(addressBar.windowToken, 0)
            addressBar.clearFocus()
        } catch (_: Exception) {
        }
    }

    private fun toast(message: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        } else {
            mainHandler.post {
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    @Deprecated("Deprecated in Android 13; retained for the minimum supported platform.")
    override fun onBackPressed() {
        val tab = currentTab()
        when {
            tab?.webView?.canGoBack() == true -> tab.webView.goBack()
            tabs.size > 1 -> closeTab(activeTabIndex)
            tab != null && tab.url.isNotBlank() -> {
                tab.webView.loadUrl("about:blank")
                tab.url = ""
                tab.title = "新标签页"
                displayCurrentTab()
            }
            else -> super.onBackPressed()
        }
    }

    override fun onDestroy() {
        tabs.forEach { tab ->
            try {
                tab.webView.stopLoading()
                tab.webView.loadUrl("about:blank")
                tab.webView.destroy()
            } catch (_: Exception) {
            }
        }
        tabs.clear()
        super.onDestroy()
    }
}
