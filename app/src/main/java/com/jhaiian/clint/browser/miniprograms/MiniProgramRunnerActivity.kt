package com.jhaiian.clint.browser.miniprograms

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Subject
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jhaiian.clint.R
import com.jhaiian.clint.browser.MainActivity
import com.jhaiian.clint.downloads.FilterChipPill
import com.jhaiian.clint.ui.ClintDropdownMenu
import com.jhaiian.clint.ui.listscreen.ClintSearchField
import com.jhaiian.clint.ui.listscreen.ListMenuItem
import com.jhaiian.clint.ui.theme.ClintComposeTheme
import com.jhaiian.clint.ui.theme.LocalClintColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Runs one mini program: title bar with a (placeholder) overflow menu, a row of
 * category pills, and a three-column grid of cover + title cards, following the
 * structure of the original 海阔视界 running page in Clint's own styling.
 * Tapping a card opens its address in the browser like a normal page.
 */
class MiniProgramRunnerActivity : ComponentActivity() {
    private var programId by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        programId = intent.getStringExtra(EXTRA_PROGRAM_ID).orEmpty()
        setContent {
            ClintComposeTheme {
                val program = remember(programId) {
                    MiniProgramStore(this@MiniProgramRunnerActivity).find(programId)
                }
                key(programId) {
                    MiniProgramRunnerScreen(program = program, onExit = { finish() })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newId = intent.getStringExtra(EXTRA_PROGRAM_ID).orEmpty()
        if (newId.isNotEmpty()) programId = newId
    }

    companion object {
        const val EXTRA_PROGRAM_ID = "extra_mini_program_id"

        fun intent(context: Context, programId: String): Intent =
            Intent(context, MiniProgramRunnerActivity::class.java)
                .putExtra(EXTRA_PROGRAM_ID, programId)
    }
}

internal const val MINI_PROGRAM_TAB_PATH = "/clint/mini-program/"

internal fun miniProgramTabUrl(programId: String): String =
    "https://appassets.androidplatform.net$MINI_PROGRAM_TAB_PATH$programId"

internal fun miniProgramIdFromUrl(url: String?): String? {
    if (url.isNullOrEmpty()) return null
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.host != "appassets.androidplatform.net") return null
    val path = uri.path.orEmpty()
    if (!path.startsWith(MINI_PROGRAM_TAB_PATH)) return null
    return path.removePrefix(MINI_PROGRAM_TAB_PATH)
        .substringBefore('/').takeIf { it.isNotEmpty() }
}

internal object MiniProgramCategoryPrefs {
    private fun prefs(context: android.content.Context) =
        context.getSharedPreferences("clint_mini_program_categories", android.content.Context.MODE_PRIVATE)

    fun defaultValue(context: android.content.Context, programId: String): String? =
        prefs(context).getString("default_$programId", null)

    fun setDefault(context: android.content.Context, programId: String, value: String) {
        prefs(context).edit().putString("default_$programId", value).apply()
    }

    fun clearDefault(context: android.content.Context, programId: String) {
        prefs(context).edit().remove("default_$programId").apply()
    }

    fun pinnedValues(context: android.content.Context, programId: String): List<String> =
        prefs(context).getString("pinned_$programId", "")
            ?.split("\u0001")?.filter { it.isNotEmpty() } ?: emptyList()

    fun customCategories(
        context: android.content.Context,
        programId: String
    ): List<MiniProgramCategory> {
        val raw = prefs(context).getString("custom_$programId", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = org.json.JSONArray(raw)
            List(array.length()) { i ->
                val obj = array.getJSONObject(i)
                MiniProgramCategory(obj.getString("name"), obj.getString("value"))
            }
        }.getOrDefault(emptyList())
    }

    fun setCustomCategories(
        context: android.content.Context,
        programId: String,
        categories: List<MiniProgramCategory>
    ) {
        val array = org.json.JSONArray()
        categories.forEach { category ->
            array.put(
                org.json.JSONObject()
                    .put("name", category.name)
                    .put("value", category.value)
            )
        }
        prefs(context).edit().putString("custom_$programId", array.toString()).apply()
    }

    fun hiddenValues(context: android.content.Context, programId: String): List<String> =
        prefs(context).getString("hidden_$programId", "")
            ?.split("\u0001")?.filter { it.isNotEmpty() } ?: emptyList()

    fun setHiddenValues(
        context: android.content.Context,
        programId: String,
        values: List<String>
    ) {
        prefs(context).edit()
            .putString("hidden_$programId", values.joinToString("\u0001"))
            .apply()
    }

    fun setPinned(context: android.content.Context, programId: String, values: List<String>) {
        prefs(context).edit()
            .putString("pinned_$programId", values.joinToString("\u0001"))
            .apply()
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun MiniProgramRunnerScreen(
    program: MiniProgram?,
    onExit: () -> Unit,
    onOpenArticle: (String, Boolean) -> Unit = { _, _ -> }
) {
    val colors = LocalClintColors.current
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val savedUiState = remember(program?.id) {
        program?.let { MiniProgramCacheManager.restoreUiState(it.id) }
    }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = savedUiState?.scrollIndex ?: 0,
        initialFirstVisibleItemScrollOffset = savedUiState?.scrollOffset ?: 0
    )
    var showBackToTop by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    var loadPreviousRef: (() -> Unit)? = null
    val backToTopScrollConnection = remember(density) {
        object : NestedScrollConnection {
            private var accumulated = 0f
            private val showThreshold = with(density) { 48.dp.toPx() }
            private val hideThreshold = with(density) { 24.dp.toPx() }

            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val delta = available.y
                if (delta > 0 && gridState.firstVisibleItemIndex <= 2) {
                    loadPreviousRef?.invoke()
                }
                if (delta != 0f) {
                    if ((delta > 0) != (accumulated > 0)) accumulated = 0f
                    accumulated += delta
                    when {
                        // Scrolling up past the threshold reveals the button,
                        // scrolling down past it hides it again.
                        accumulated > showThreshold &&
                            gridState.firstVisibleItemIndex > 9 -> {
                            showBackToTop = true
                            accumulated = 0f
                        }
                        accumulated < -hideThreshold -> {
                            showBackToTop = false
                            accumulated = 0f
                        }
                    }
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.firstVisibleItemIndex }.collect { index ->
            if (index <= 9) showBackToTop = false
        }
    }
    val pullState = rememberPullToRefreshState()

    var ruleSource by remember(program?.id) { mutableStateOf(program?.source.orEmpty()) }
    val ruleResult = remember(ruleSource) {
        if (ruleSource.isBlank()) null
        else runCatching { MiniProgramRule.parse(ruleSource) }
    }
    val rule = ruleResult?.getOrNull()

    var menuOpen by remember { mutableStateOf(false) }
    var categoriesExpanded by remember { mutableStateOf(false) }
    var pinnedValues by remember(program?.id) {
        mutableStateOf(
            program?.let { MiniProgramCategoryPrefs.pinnedValues(context, it.id) }
                ?: emptyList()
        )
    }
    var showAddCategory by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<MiniProgramCategory?>(null) }
    var newCategoryName by remember { mutableStateOf("") }
    var newCategoryValue by remember { mutableStateOf("") }
    val displayPrefs = remember(context) {
        context.getSharedPreferences(
            "clint_mini_program_display", android.content.Context.MODE_PRIVATE
        )
    }
    var deleteCategoryFor by remember { mutableStateOf<MiniProgramCategory?>(null) }
    var showTitleRegex by remember { mutableStateOf(false) }
    var filterPatterns by remember(program?.id) {
        mutableStateOf(
            displayPrefs.getString("title_filter_${program?.id}", "")
                ?.split("\u0001")?.filter { it.isNotEmpty() } ?: emptyList()
        )
    }
    var replaceRules by remember(program?.id) {
        mutableStateOf(
            displayPrefs.getString("title_replace_${program?.id}", "")
                ?.split("\u0001")?.filter { it.isNotEmpty() }
                ?.map { entry ->
                    val parts = entry.split("\u0002", limit = 2)
                    parts[0] to parts.getOrElse(1) { "" }
                } ?: emptyList()
        )
    }
    val orderedCategories = remember(rule, pinnedValues) {
        val all = rule?.categories ?: emptyList()
        val pinned = pinnedValues.mapNotNull { value ->
            all.firstOrNull { it.value == value }
        }
        pinned + all.filter { category -> pinned.none { it.value == category.value } }
    }
    var selectedCategory by remember(program?.id) {
        val currentDefault = program?.let {
            MiniProgramCategoryPrefs.defaultValue(context, it.id)
        }
        val defaultValue = if (savedUiState != null &&
            savedUiState.defaultValue == currentDefault
        ) {
            savedUiState.categoryValue
        } else {
            currentDefault
        }
        val index = orderedCategories.indexOfFirst { it.value == defaultValue }
        mutableIntStateOf(if (index >= 0) index else 0)
    }
    var categoryMenuFor by remember { mutableStateOf<MiniProgramCategory?>(null) }
    var titleMaxLines by remember(program?.id) {
        mutableIntStateOf(
            displayPrefs.getInt("title_max_lines_${program?.id}", 1)
        )
    }
    var showDesc by remember(program?.id) {
        mutableStateOf(
            displayPrefs.getBoolean("show_desc_${program?.id}", false)
        )
    }
    var items by remember { mutableStateOf<List<MiniProgramItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var firstPage by remember { mutableIntStateOf(1) }
    var loadingPrevious by remember { mutableStateOf(false) }
    var jumping by remember { mutableStateOf(false) }
    var showJumpPage by remember { mutableStateOf(false) }
    var jumpPageInput by remember { mutableStateOf("") }
    var jumpCategory by remember { mutableStateOf<MiniProgramCategory?>(null) }
    var loading by remember { mutableStateOf(rule != null) }
    var refreshing by remember { mutableStateOf(false) }
    var endReached by remember { mutableStateOf(false) }
    var error by remember {
        mutableStateOf(ruleResult?.exceptionOrNull()?.message)
    }
    var generation by remember { mutableIntStateOf(0) }
    var searchMode by remember { mutableStateOf(savedUiState?.searchKeyword != null) }
    var searchQuery by remember { mutableStateOf(savedUiState?.searchKeyword.orEmpty()) }
    var searchKeyword by remember { mutableStateOf(savedUiState?.searchKeyword) }

    fun currentCategory(): MiniProgramCategory? =
        orderedCategories.getOrNull(selectedCategory)

    // Immutable snapshot of what a request is for, captured when the
    // request starts so prefetch/paging/cache keys cannot drift if the
    // user switches category or search keyword mid-flight.
    data class RequestContext(
        val key: String,
        val keyword: String?,
        val category: MiniProgramCategory?,
        val hasPaging: Boolean
    )

    fun currentRequestContext(): RequestContext {
        val keyword = searchKeyword
        val category = currentCategory()
        val ruleVersion = ruleSource.hashCode()
        val key = if (keyword != null) {
            "${program?.id}|$ruleVersion|search|$keyword"
        } else {
            "${program?.id}|$ruleVersion|cat|${category?.value.orEmpty()}"
        }
        return RequestContext(
            key = key,
            keyword = keyword,
            category = category,
            hasPaging = if (keyword != null) {
                rule?.searchHasPaging == true
            } else {
                rule?.hasPaging == true
            }
        )
    }

    // Pad each page to a multiple of 3 with invisible spacers so page
    // boundaries always start at a row head, whichever direction pages
    // are attached from.
    fun padPage(pageItems: List<MiniProgramItem>, pageNumber: Int): List<MiniProgramItem> {
        val remainder = pageItems.size % 3
        if (remainder == 0 || pageItems.isEmpty()) return pageItems
        val spacers = (1..(3 - remainder)).map { index ->
            MiniProgramItem("", "", "", "spacer:$pageNumber:$index:${pageItems.size}")
        }
        return pageItems + spacers
    }

    suspend fun fetchPage(
        request: RequestContext,
        requestPage: Int
    ): List<MiniProgramItem> {
        val activeRule = rule ?: return emptyList()
        val keyword = request.keyword
        return if (keyword != null) {
            activeRule.fetchSearchItems(context, program!!, keyword, requestPage)
        } else {
            activeRule.fetchItems(context, program!!, request.category, requestPage)
        }
    }

    fun prefetchPage(request: RequestContext, targetPage: Int) {
        if (!request.hasPaging || program == null || targetPage < 1) return
        if (!MiniProgramCacheManager.beginPrefetch(request.key, targetPage)) return
        val requestGeneration = generation
        scope.launch {
            var fetched: List<MiniProgramItem>? = null
            runCatching { fetchPage(request, targetPage) }.onSuccess {
                if (requestGeneration == generation) fetched = it
            }
            MiniProgramCacheManager.finishPrefetch(request.key, targetPage, fetched)
        }
    }

    fun prefetchNext(request: RequestContext, currentPage: Int) {
        prefetchPage(request, currentPage + 1)
    }

    /** Prefetch both neighbours of the loaded range. */
    fun prefetchAround(request: RequestContext) {
        if (!endReached) prefetchPage(request, page + 1)
        if (firstPage > 1) prefetchPage(request, firstPage - 1)
    }

    fun load(reset: Boolean, isRefresh: Boolean = false) {
        val activeRule = rule ?: return
        if (program == null) return
        if (loading && !reset) return
        val request = currentRequestContext()
        val key = request.key
        if (reset && !isRefresh) {
            MiniProgramCacheManager.getList(key)?.let { cached ->
                generation++
                items = cached.items
                page = cached.page
                firstPage = cached.firstPage
                endReached = cached.endReached
                error = null
                loading = false
                refreshing = false
                prefetchAround(request)
                return
            }
        }
        if (isRefresh) {
            MiniProgramCacheManager.onRefresh(key)
        }
        val requestGeneration = ++generation
        val requestPage = if (reset) 1 else page + 1
        loading = true
        if (isRefresh) refreshing = true
        if (reset) {
            error = null
            // Switching category or searching clears the old list so the
            // loading spinner shows; pull-to-refresh keeps it visible.
            if (!isRefresh) items = emptyList()
        }
        scope.launch {
            try {
                val fetched = if (!reset) {
                    MiniProgramCacheManager.takePrefetched(key, requestPage)
                        ?: fetchPage(request, requestPage)
                } else {
                    fetchPage(request, requestPage)
                }
                if (requestGeneration != generation) return@launch
                if (reset) {
                    items = padPage(fetched.distinctBy { it.url + it.title }, 1)
                    page = 1
                    firstPage = 1
                    endReached = !request.hasPaging || fetched.isEmpty()
                } else {
                    val known = items.mapTo(HashSet()) { it.url + it.title }
                    val fresh = padPage(
                        fetched.distinctBy { it.url + it.title }
                            .filter { (it.url + it.title) !in known },
                        requestPage
                    )
                    items = items + fresh
                    page = requestPage
                    if (fresh.isEmpty()) endReached = true
                }
                MiniProgramCacheManager.putList(key, MiniProgramCacheManager.Entry(items, page, endReached, firstPage))
                prefetchAround(request)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestGeneration != generation) return@launch
                if (reset) {
                    items = emptyList()
                    error = e.message ?: "加载失败"
                } else {
                    endReached = true
                }
            } finally {
                if (requestGeneration == generation) {
                    loading = false
                    refreshing = false
                }
            }
        }
    }

    fun jumpToPage(target: Int, category: MiniProgramCategory? = null) {
        if (program == null || rule == null || target < 1) return
        val baseRequest = currentRequestContext()
        val request = if (category != null && baseRequest.keyword == null) {
            baseRequest.copy(
                key = "${program.id}|${ruleSource.hashCode()}|cat|${category.value}",
                category = category
            )
        } else baseRequest
        val requestGeneration = ++generation
        loading = true
        jumping = true
        error = null
        scope.launch {
            try {
                val fetched = fetchPage(request, target)
                if (requestGeneration != generation) return@launch
                items = padPage(fetched.distinctBy { it.url + it.title }, target)
                page = target
                firstPage = target
                endReached = !request.hasPaging || fetched.isEmpty()
                if (fetched.isEmpty()) error = "这一页没有内容"
                MiniProgramCacheManager.putList(request.key, MiniProgramCacheManager.Entry(items, page, endReached, firstPage))
                gridState.scrollToItem(0)
                prefetchAround(request)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestGeneration == generation) {
                    error = e.message ?: "加载失败"
                }
            } finally {
                if (requestGeneration == generation) {
                    loading = false
                    jumping = false
                }
            }
        }
    }

    fun loadPrevious() {
        if (program == null || rule == null) return
        if (loading || loadingPrevious || firstPage <= 1) return
        val request = currentRequestContext()
        if (!request.hasPaging) return
        val target = firstPage - 1
        val requestGeneration = generation
        loadingPrevious = true
        scope.launch {
            try {
                val fetched = MiniProgramCacheManager
                    .takePrefetched(request.key, target) ?: fetchPage(request, target)
                if (requestGeneration != generation) return@launch
                val known = items.mapTo(HashSet()) { it.url + it.title }
                val fresh = padPage(
                    fetched.distinctBy { it.url + it.title }
                        .filter { (it.url + it.title) !in known },
                    target
                )
                if (fresh.isNotEmpty()) {
                    val firstVisible = gridState.firstVisibleItemIndex
                    val firstOffset = gridState.firstVisibleItemScrollOffset
                    items = fresh + items
                    firstPage = target
                    // Wait for the grid to lay out the prepended page,
                    // otherwise the anchor index is clamped to the top.
                    withFrameNanos { }
                    withFrameNanos { }
                    gridState.scrollToItem(firstVisible + fresh.size, firstOffset)
                    MiniProgramCacheManager.putList(
                        request.key,
                        MiniProgramCacheManager.Entry(items, page, endReached, firstPage)
                    )
                } else {
                    firstPage = target
                }
                prefetchAround(request)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep current list; user can scroll up to retry.
            } finally {
                loadingPrevious = false
            }
        }
    }

    loadPreviousRef = { loadPrevious() }

    LaunchedEffect(rule) {
        if (rule != null) load(reset = true)
    }

    // Restore scroll once items are present (initial index alone is
    // clamped while the list is still empty).
    var scrollRestored by remember(program?.id) { mutableStateOf(false) }
    LaunchedEffect(items.isNotEmpty()) {
        if (!scrollRestored && items.isNotEmpty() && savedUiState != null) {
            gridState.scrollToItem(
                savedUiState.scrollIndex.coerceAtMost(items.size),
                savedUiState.scrollOffset
            )
            scrollRestored = true
        }
    }

    // Remember category/scroll/search so switching to an article tab and
    // back restores the same place instead of resetting.
    LaunchedEffect(program?.id, selectedCategory, searchKeyword) {
        val current = program ?: return@LaunchedEffect
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            if (!scrollRestored && savedUiState != null) {
                return@collect
            }
            MiniProgramCacheManager.saveUiState(
                current.id,
                MiniProgramCacheManager.UiState(
                    categoryValue = currentCategory()?.value,
                    scrollIndex = index,
                    scrollOffset = offset,
                    searchKeyword = searchKeyword,
                    defaultValue = MiniProgramCategoryPrefs
                        .defaultValue(context, current.id)
                )
            )
        }
    }

    LaunchedEffect(gridState, items.size, endReached, loading) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { lastVisible ->
                val total = gridState.layoutInfo.totalItemsCount
                if (!loading && !endReached && items.isNotEmpty() && lastVisible >= total - 7) {
                    load(reset = false)
                }
            }
    }

    fun articleUrl(item: MiniProgramItem): String? {
        // 海阔 jump schemes that simply mean "open this page in the browser".
        var url = item.url.trim()
        listOf("web://", "x5WebView://", "x5://").forEach { prefix ->
            if (url.startsWith(prefix, ignoreCase = true)) {
                url = url.substring(prefix.length)
            }
        }
        return url.takeIf {
            it.startsWith("http://") || it.startsWith("https://")
        }
    }

    fun openResolvedUrl(rawUrl: String, forceNewTab: Boolean = false) {
        var url = rawUrl.trim()
        listOf("web://", "x5WebView://", "x5://").forEach { prefix ->
            if (url.startsWith(prefix, ignoreCase = true)) {
                url = url.substring(prefix.length)
            }
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(context, "这个链接还打不开", Toast.LENGTH_SHORT).show()
            return
        }
        onOpenArticle(url, forceNewTab)
    }

    fun openItem(item: MiniProgramItem, forceNewTab: Boolean = false) {
        val raw = item.url.trim()
        val lazyAt = raw.indexOf("@lazyRule=", ignoreCase = true)
        if (lazyAt >= 0 && rule != null && program != null) {
            val baseUrl = raw.substring(0, lazyAt)
            val script = raw.substring(lazyAt + "@lazyRule=".length)
            scope.launch {
                runCatching {
                    rule.resolveLazyUrl(context, program, baseUrl, script)
                }.onSuccess { resolved ->
                    openResolvedUrl(resolved.ifBlank { baseUrl }, forceNewTab)
                }.onFailure { e ->
                    Toast.makeText(
                        context,
                        e.message ?: "解析链接失败",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            return
        }
        val url = articleUrl(item)
        if (url == null) {
            Toast.makeText(context, "这个链接还打不开", Toast.LENGTH_SHORT).show()
            return
        }
        openResolvedUrl(url, forceNewTab)
    }

    fun copyItemLink(item: MiniProgramItem) {
        val url = articleUrl(item) ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
            as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(item.title, url))
        Toast.makeText(
            context,
            R.string.address_bar_link_copied,
            Toast.LENGTH_SHORT
        ).show()
    }

    fun shareItem(item: MiniProgramItem) {
        val url = articleUrl(item) ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, url)
        }
        context.startActivity(
            Intent.createChooser(
                intent,
                context.getString(R.string.link_share)
            )
        )
    }

    fun closeSearch() {
        searchMode = false
        searchQuery = ""
        if (searchKeyword != null) {
            searchKeyword = null
            load(reset = true)
        }
    }

    fun saveCategories(categories: List<MiniProgramCategory>) {
        val current = program ?: return
        val updated = runCatching {
            val json = org.json.JSONObject(ruleSource)
            json.put("class_name", categories.joinToString("&") { it.name })
            json.put("class_url", categories.joinToString("&") { it.value })
            json.toString()
        }.getOrNull() ?: return
        MiniProgramStore(context).update(current.id, current.name, updated)
        ruleSource = updated
    }

    @Composable
    fun CategoryLongPressMenu(menuCategory: MiniProgramCategory) {
        if (categoryMenuFor?.value != menuCategory.value) return
        if (program == null || rule == null) return
        val isPinned = pinnedValues.contains(menuCategory.value)
        ClintDropdownMenu(
            expanded = true,
            onDismissRequest = { categoryMenuFor = null }
        ) {
            val isDefault = MiniProgramCategoryPrefs
                .defaultValue(context, program.id) == menuCategory.value
            ListMenuItem(
                Icons.Filled.Star,
                stringResource(
                    if (isDefault) R.string.mini_programs_category_clear_default
                    else R.string.mini_programs_category_set_default
                ),
                checked = isDefault
            ) {
                categoryMenuFor = null
                if (isDefault) {
                    MiniProgramCategoryPrefs.clearDefault(context, program.id)
                } else {
                    MiniProgramCategoryPrefs.setDefault(
                        context, program.id, menuCategory.value
                    )
                    // Next open should start at the new default category.
                    MiniProgramCacheManager.onDefaultCategoryChanged(program.id)
                    val index = orderedCategories.indexOfFirst {
                        it.value == menuCategory.value
                    }
                    if (index >= 0 && index != selectedCategory) {
                        selectedCategory = index
                        load(reset = true)
                    }
                }
                Toast.makeText(
                    context,
                    if (isDefault) R.string.mini_programs_category_clear_default
                    else R.string.mini_programs_category_set_default,
                    Toast.LENGTH_SHORT
                ).show()
            }
            ListMenuItem(
                Icons.Filled.PushPin,
                stringResource(
                    if (isPinned) R.string.mini_programs_category_unpin
                    else R.string.mini_programs_category_pin
                ),
                checked = isPinned
            ) {
                categoryMenuFor = null
                val selectedValue = currentCategory()?.value
                pinnedValues = if (isPinned) {
                    pinnedValues - menuCategory.value
                } else {
                    pinnedValues + menuCategory.value
                }
                MiniProgramCategoryPrefs.setPinned(context, program.id, pinnedValues)
                val newOrder = run {
                    val all = rule.categories
                    val pinned = pinnedValues.mapNotNull { value ->
                        all.firstOrNull { it.value == value }
                    }
                    pinned + all.filter { category ->
                        pinned.none { it.value == category.value }
                    }
                }
                val newIndex = newOrder.indexOfFirst { it.value == selectedValue }
                if (newIndex >= 0) selectedCategory = newIndex
            }
            ListMenuItem(
                Icons.Filled.Edit,
                stringResource(R.string.mini_programs_category_edit),
                checked = false
            ) {
                categoryMenuFor = null
                editingCategory = menuCategory
                newCategoryName = menuCategory.name
                newCategoryValue = menuCategory.value
                showAddCategory = true
            }
            if (rule.hasPaging) ListMenuItem(
                Icons.Filled.Numbers,
                stringResource(R.string.mini_programs_jump_page),
                checked = false
            ) {
                categoryMenuFor = null
                jumpCategory = menuCategory
                jumpPageInput = ""
                showJumpPage = true
            }
            ListMenuItem(
                Icons.Filled.Link,
                stringResource(R.string.downloads_sheet_copy_link),
                checked = false
            ) {
                categoryMenuFor = null
                val clipboard = context.getSystemService(
                    android.content.Context.CLIPBOARD_SERVICE
                ) as android.content.ClipboardManager
                clipboard.setPrimaryClip(
                    android.content.ClipData.newPlainText(
                        menuCategory.name,
                        rule.pageUrl(menuCategory, 1)
                    )
                )
                Toast.makeText(
                    context,
                    R.string.address_bar_link_copied,
                    Toast.LENGTH_SHORT
                ).show()
            }
            ListMenuItem(
                Icons.Filled.Delete,
                stringResource(R.string.mini_programs_category_delete),
                checked = false
            ) {
                categoryMenuFor = null
                deleteCategoryFor = menuCategory
            }
        }
    }

    if (showJumpPage && program != null) {
        com.jhaiian.clint.ui.ClintDialog(
            title = stringResource(R.string.mini_programs_jump_page),
            onDismiss = { showJumpPage = false },
            footer = {
                com.jhaiian.clint.ui.ClintDialogActionFooter(
                    positiveLabel = stringResource(R.string.mini_programs_jump_page),
                    onCancel = { showJumpPage = false },
                    onPositive = {
                        val target = jumpPageInput.trim().toIntOrNull()
                        showJumpPage = false
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        if (target != null && target >= 1) {
                            val targetCategory = jumpCategory
                            if (targetCategory != null) {
                                val index = orderedCategories.indexOfFirst {
                                    it.value == targetCategory.value
                                }
                                if (index >= 0) selectedCategory = index
                            }
                            jumpToPage(target, jumpCategory)
                        }
                    },
                    positiveEnabled = (jumpPageInput.trim().toIntOrNull() ?: 0) >= 1
                )
            }
        ) {
            com.jhaiian.clint.ui.ClintOutlinedTextField(
                value = jumpPageInput,
                onValueChange = { value ->
                    jumpPageInput = value.filter { it.isDigit() }
                },
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                label = { Text(stringResource(R.string.mini_programs_page_number)) },
                singleLine = true
            )
        }
    }

    if (showAddCategory && program != null) {
        com.jhaiian.clint.ui.ClintDialog(
            title = stringResource(
                if (editingCategory != null) R.string.mini_programs_category_edit
                else R.string.mini_programs_category_add
            ),
            onDismiss = { showAddCategory = false; editingCategory = null },
            footer = {
                com.jhaiian.clint.ui.ClintDialogActionFooter(
                    onCancel = { showAddCategory = false; editingCategory = null },
                    positiveLabel = stringResource(R.string.mini_programs_save),
                    onPositive = {
                        val category = MiniProgramCategory(
                            newCategoryName.trim(),
                            newCategoryValue.trim()
                        )
                        val editing = editingCategory
                        if (editing != null) {
                            saveCategories(
                                (rule?.categories ?: emptyList()).map {
                                    if (it.value == editing.value) category else it
                                }
                            )
                        } else {
                            saveCategories((rule?.categories ?: emptyList()) + category)
                        }
                        editingCategory = null
                        showAddCategory = false
                    },
                    positiveEnabled = newCategoryName.isNotBlank() &&
                        newCategoryValue.isNotBlank() &&
                        !newCategoryName.contains('&') &&
                        !newCategoryValue.contains('&') &&
                        (rule?.categories ?: emptyList()).none {
                            it.value == newCategoryValue.trim() &&
                                it.value != editingCategory?.value
                        }
                )
            }
        ) {
            com.jhaiian.clint.ui.ClintOutlinedTextField(
                value = newCategoryName,
                onValueChange = { newCategoryName = it },
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                label = { Text(stringResource(R.string.mini_programs_category_name)) },
                singleLine = true
            )
            com.jhaiian.clint.ui.ClintOutlinedTextField(
                value = newCategoryValue,
                onValueChange = { newCategoryValue = it },
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                label = { Text(stringResource(R.string.mini_programs_category_value)) },
                singleLine = true
            )
        }
    }

    val deletingCategory = deleteCategoryFor
    if (deletingCategory != null && program != null) {
        com.jhaiian.clint.ui.ClintDialog(
            title = stringResource(R.string.mini_programs_category_delete),
            onDismiss = { deleteCategoryFor = null },
            footer = {
                com.jhaiian.clint.ui.ClintDialogActionFooter(
                    onCancel = { deleteCategoryFor = null },
                    positiveLabel = stringResource(R.string.mini_programs_delete),
                    onPositive = {
                        val wasSelected = currentCategory()?.value ==
                            deletingCategory.value
                        saveCategories(
                            (rule?.categories ?: emptyList())
                                .filter { it.value != deletingCategory.value }
                        )
                        if (pinnedValues.contains(deletingCategory.value)) {
                            pinnedValues = pinnedValues - deletingCategory.value
                            MiniProgramCategoryPrefs.setPinned(
                                context, program.id, pinnedValues
                            )
                        }
                        deleteCategoryFor = null
                        if (selectedCategory >= orderedCategories.size - 1) {
                            selectedCategory = maxOf(0, orderedCategories.size - 2)
                        }
                        if (wasSelected) load(reset = true)
                    }
                )
            }
        ) {
            Text(
                text = stringResource(
                    R.string.mini_programs_category_delete_confirm,
                    deletingCategory.name
                ),
                color = colors.onSurface,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }

    if (showTitleRegex && program != null) {
        var draftFilters by remember(program.id) {
            mutableStateOf(filterPatterns.ifEmpty { listOf("") })
        }
        var draftReplaces by remember(program.id) {
            mutableStateOf(replaceRules.ifEmpty { listOf("" to "") })
        }
        com.jhaiian.clint.ui.ClintDialog(
            title = stringResource(R.string.mini_programs_title_regex),
            onDismiss = { showTitleRegex = false },
            footer = {
                com.jhaiian.clint.ui.ClintDialogActionFooter(
                    onCancel = { showTitleRegex = false },
                    positiveLabel = stringResource(R.string.mini_programs_save),
                    onPositive = {
                        filterPatterns = draftFilters.filter { it.isNotBlank() }
                        replaceRules = draftReplaces.filter { it.first.isNotBlank() }
                        displayPrefs.edit()
                            .putString(
                                "title_filter_${program.id}",
                                filterPatterns.joinToString("\u0001")
                            )
                            .putString(
                                "title_replace_${program.id}",
                                replaceRules.joinToString("\u0001") {
                                    it.first + "\u0002" + it.second
                                }
                            )
                            .apply()
                        showTitleRegex = false
                    }
                )
            }
        ) {
            Column(
                Modifier.padding(horizontal = 16.dp)
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.mini_programs_regex_filter),
                        color = colors.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { draftFilters = draftFilters + "" }) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = colors.primary)
                    }
                }
                draftFilters.forEachIndexed { index, pattern ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.jhaiian.clint.ui.ClintOutlinedTextField(
                            value = pattern,
                            onValueChange = { value ->
                                draftFilters = draftFilters.toMutableList()
                                    .also { it[index] = value }
                            },
                            modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                            label = {
                                Text(stringResource(R.string.mini_programs_regex_pattern))
                            },
                            singleLine = true
                        )
                        IconButton(onClick = {
                            draftFilters = draftFilters
                                .filterIndexed { i, _ -> i != index }
                                .ifEmpty { listOf("") }
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = colors.iconTint)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.mini_programs_regex_replace),
                        color = colors.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { draftReplaces = draftReplaces + ("" to "") }) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = colors.primary)
                    }
                }
                draftReplaces.forEachIndexed { index, rule ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.jhaiian.clint.ui.ClintOutlinedTextField(
                            value = rule.first,
                            onValueChange = { value ->
                                draftReplaces = draftReplaces.toMutableList()
                                    .also { it[index] = value to rule.second }
                            },
                            modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                            label = {
                                Text(stringResource(R.string.mini_programs_regex_pattern))
                            },
                            singleLine = true
                        )
                        Spacer(Modifier.width(8.dp))
                        com.jhaiian.clint.ui.ClintOutlinedTextField(
                            value = rule.second,
                            onValueChange = { value ->
                                draftReplaces = draftReplaces.toMutableList()
                                    .also { it[index] = rule.first to value }
                            },
                            modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                            label = {
                                Text(stringResource(R.string.mini_programs_regex_replacement))
                            },
                            singleLine = true
                        )
                        IconButton(onClick = {
                            draftReplaces = draftReplaces
                                .filterIndexed { i, _ -> i != index }
                                .ifEmpty { listOf("" to "") }
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = colors.iconTint)
                        }
                    }
                }
            }
        }
    }

    BackHandler(enabled = searchMode) { closeSearch() }

    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = colors.surface, shadowElevation = 4.dp, modifier = Modifier.statusBarsPadding()) {
                Row(
                    Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        program?.let {
                            MiniProgramCacheManager.onProgramExited(it.id)
                        }
                        onExit()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = colors.onSurface
                        )
                    }
                    if (searchMode) {
                        ClintSearchField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            hint = stringResource(R.string.mini_programs_search_site_hint),
                            onClose = { closeSearch() },
                            onSearch = {
                                val keyword = searchQuery.trim()
                                if (keyword.isNotEmpty() && keyword != searchKeyword) {
                                    searchKeyword = keyword
                                    load(reset = true)
                                }
                            }
                        )
                    } else {
                        Text(
                            text = program?.name ?: stringResource(R.string.mini_programs_title),
                            color = colors.onSurface,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                        )
                        if (rule?.hasSearch == true) {
                            IconButton(onClick = { searchMode = true }) {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = stringResource(
                                        R.string.mini_programs_search_site_hint
                                    ),
                                    tint = colors.iconTint
                                )
                            }
                        }
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = null,
                                tint = colors.iconTint
                            )
                        }
                        ClintDropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false }
                        ) {
                            ListMenuItem(
                                Icons.Filled.Title,
                                stringResource(R.string.mini_programs_title_two_lines),
                                checked = titleMaxLines == 2
                            ) {
                                titleMaxLines = if (titleMaxLines == 2) 1 else 2
                                displayPrefs.edit()
                                    .putInt("title_max_lines_${program?.id}", titleMaxLines)
                                    .apply()
                                menuOpen = false
                            }
                            ListMenuItem(
                                Icons.Filled.Code,
                                stringResource(R.string.mini_programs_title_regex),
                                checked = false
                            ) {
                                menuOpen = false
                                showTitleRegex = true
                            }
                            ListMenuItem(
                                Icons.Filled.Subject,
                                stringResource(R.string.mini_programs_show_desc),
                                checked = showDesc
                            ) {
                                showDesc = !showDesc
                                displayPrefs.edit()
                                    .putBoolean("show_desc_${program?.id}", showDesc)
                                    .apply()
                                menuOpen = false
                            }
                            ListMenuItem(
                                Icons.Filled.Add,
                                stringResource(R.string.mini_programs_category_add),
                                checked = false
                            ) {
                                menuOpen = false
                                newCategoryName = ""
                                newCategoryValue = ""
                                showAddCategory = true
                            }
                        }
                    }
                }
            }

            when {
                program == null -> RunnerMessage(
                    text = stringResource(R.string.mini_programs_run_not_found),
                    onRetry = null
                )
                error != null && items.isEmpty() && !loading &&
                    (rule == null || rule.categories.isEmpty()) -> RunnerMessage(
                    text = error.orEmpty(),
                    onRetry = if (rule != null) ({ load(reset = true) }) else null
                )
                loading && items.isEmpty() &&
                    (rule == null || rule.categories.isEmpty()) -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = colors.primary)
                }
                items.isEmpty() && (rule == null || rule.categories.isEmpty()) -> RunnerMessage(
                    text = stringResource(R.string.mini_programs_run_empty),
                    onRetry = { load(reset = true) }
                )
                else -> Box(Modifier.fillMaxSize()) {
                    PullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = {
                            if (firstPage == 1) load(reset = true, isRefresh = true)
                        },
                        state = pullState,
                        enabled = firstPage == 1,
                        modifier = Modifier.fillMaxSize(),
                        indicator = {
                            PullToRefreshDefaults.Indicator(
                                state = pullState,
                                isRefreshing = refreshing,
                                modifier = Modifier.align(Alignment.TopCenter),
                                containerColor = colors.addressBarColor,
                                color = colors.primary
                            )
                        }
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            state = gridState,
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                                .nestedScroll(backToTopScrollConnection),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            if (searchKeyword == null && rule != null && rule.categories.isNotEmpty()) {
                                item(key = "categories", span = { GridItemSpan(maxLineSpan) }) {
                                    if (categoriesExpanded) {
                                        Column {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                orderedCategories.forEachIndexed { index, category ->
                                                    Box {
                                                    FilterChipPill(
                                                        label = category.name,
                                                        count = null,
                                                        icon = null,
                                                        selected = index == selectedCategory,
                                                        onLongClick = { categoryMenuFor = category },
                                                        onClick = {
                                                            if (index != selectedCategory) {
                                                                selectedCategory = index
                                                                load(reset = true)
                                                            }
                                                        }
                                                    )
                                                    CategoryLongPressMenu(category)
                                                    }
                                                }
                                            }
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                IconButton(onClick = { categoriesExpanded = false }) {
                                                    Icon(
                                                        Icons.Filled.KeyboardArrowDown,
                                                        contentDescription = stringResource(
                                                            R.string.mini_programs_run_expand_categories
                                                        ),
                                                        tint = colors.iconTint
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            LazyRow(
                                                modifier = Modifier.weight(1f),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                items(orderedCategories.size) { index ->
                                                    Box {
                                                    FilterChipPill(
                                                        label = orderedCategories[index].name,
                                                        count = null,
                                                        icon = null,
                                                        selected = index == selectedCategory,
                                                        onLongClick = {
                                                            categoryMenuFor = orderedCategories[index]
                                                        },
                                                        onClick = {
                                                            if (index != selectedCategory) {
                                                                selectedCategory = index
                                                                load(reset = true)
                                                            }
                                                        }
                                                    )
                                                    CategoryLongPressMenu(orderedCategories[index])
                                                    }
                                                }
                                            }
                                            Spacer(Modifier.size(8.dp))
                                            Box(
                                                Modifier
                                                    .size(36.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(colors.cardBackground)
                                                    .clickable { categoriesExpanded = true },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Filled.KeyboardArrowRight,
                                                    contentDescription = stringResource(
                                                        R.string.mini_programs_run_expand_categories
                                                    ),
                                                    tint = colors.iconTint
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (items.isEmpty() && loading) {
                                item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                                    Box(
                                        Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = colors.primary)
                                    }
                                }
                            } else if (items.isEmpty()) {
                                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                                    RunnerMessage(
                                        text = error
                                            ?: stringResource(R.string.mini_programs_run_empty),
                                        onRetry = { load(reset = true) }
                                    )
                                }
                            }
                            items(items, key = { it.url + it.title }) { item ->
                                MiniProgramCard(
                                    item = item,
                                    referer = rule?.pageUrl(currentCategory(), page).orEmpty(),
                                    onClick = { openItem(item) },
                                    onOpenInNewTab = { openItem(item, forceNewTab = true) },
                                    onCopyLink = { copyItemLink(item) },
                                    onShare = { shareItem(item) },
                                    titleMaxLines = titleMaxLines,
                                    showDesc = showDesc,
                                    filterPatterns = filterPatterns,
                                    replaceRules = replaceRules
                                )
                            }
                            if (loading && items.isNotEmpty()) {
                                item(key = "loading-more", span = { GridItemSpan(maxLineSpan) }) {
                                    Box(
                                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = colors.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (jumping) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .clickable(
                                    interactionSource = remember {
                                        MutableInteractionSource()
                                    },
                                    indication = null
                                ) { },
                            contentAlignment = Alignment.TopCenter
                        ) {
                            CircularProgressIndicator(
                                color = colors.primary,
                                modifier = Modifier
                                    .padding(top = 12.dp)
                                    .size(24.dp)
                            )
                        }
                    }
                    if (loadingPrevious) {
                        CircularProgressIndicator(
                            color = colors.primary,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 12.dp)
                                .size(24.dp)
                        )
                    }
                    val backToTopAlpha by animateFloatAsState(
                        targetValue = if (showBackToTop) 1f else 0f,
                        label = "backToTopAlpha"
                    )
                    if (backToTopAlpha > 0f) {
                        FloatingActionButton(
                            onClick = {
                                if (showBackToTop) {
                                    if (firstPage > 1) {
                                        jumpToPage(1)
                                    } else {
                                        scope.launch { gridState.animateScrollToItem(0) }
                                    }
                                }
                            },
                            containerColor = colors.buttonBackground,
                            contentColor = colors.buttonIconTint,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 20.dp, bottom = 24.dp)
                                .graphicsLayer {
                                    alpha = backToTopAlpha
                                    scaleX = 0.8f + 0.2f * backToTopAlpha
                                    scaleY = 0.8f + 0.2f * backToTopAlpha
                                }
                        ) {
                            Icon(
                                Icons.Filled.ArrowUpward,
                                contentDescription = stringResource(
                                    R.string.mini_programs_back_to_top
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RunnerMessage(text: String, onRetry: (() -> Unit)?) {
    val colors = LocalClintColors.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = text, color = colors.secondaryText, fontSize = 14.sp)
        if (onRetry != null) {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onRetry) {
                Text(
                    stringResource(R.string.mini_programs_run_retry),
                    color = colors.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniProgramCard(
    item: MiniProgramItem,
    referer: String,
    onClick: () -> Unit,
    onOpenInNewTab: () -> Unit,
    onCopyLink: () -> Unit,
    onShare: () -> Unit,
    titleMaxLines: Int,
    showDesc: Boolean,
    filterPatterns: List<String>,
    replaceRules: List<Pair<String, String>>
) {
    if (item.url.startsWith("spacer:")) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.75f))
        return
    }
    val colors = LocalClintColors.current
    var menuOpen by remember { mutableStateOf(false) }
    Box {
    Column(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { menuOpen = true }
            )
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = rememberMiniProgramImage(item.imageUrl, referer)
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    Icons.Filled.Apps,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = remember(item.title, filterPatterns, replaceRules) {
                var result = item.title
                filterPatterns.forEach { pattern ->
                    result = runCatching {
                        result.replace(Regex(pattern), "")
                    }.getOrDefault(result)
                }
                replaceRules.forEach { (pattern, replacement) ->
                    result = runCatching {
                        result.replace(Regex(pattern), replacement)
                    }.getOrDefault(result)
                }
                result.trim()
            },
            color = colors.onSurface,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            softWrap = true,
            maxLines = titleMaxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().heightIn(min = 18.dp)
        )
        if (showDesc && item.desc.isNotBlank() && item.desc != item.title) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.desc,
                color = colors.secondaryText,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    // Long-press menu following the favorites tile menu: same dropdown and
    // ListMenuItem, so icon sizes match the original.
    ClintDropdownMenu(
        expanded = menuOpen,
        onDismissRequest = { menuOpen = false }
    ) {
        ListMenuItem(
            Icons.AutoMirrored.Filled.OpenInNew,
            stringResource(R.string.link_open_in_new_tab),
            checked = false
        ) {
            menuOpen = false
            onOpenInNewTab()
        }
        ListMenuItem(
            Icons.Filled.Link,
            stringResource(R.string.downloads_sheet_copy_link),
            checked = false
        ) {
            menuOpen = false
            onCopyLink()
        }
        ListMenuItem(
            Icons.Filled.Share,
            stringResource(R.string.download_menu_share),
            checked = false
        ) {
            menuOpen = false
            onShare()
        }
    }
    }
}

private object MiniProgramImages {
    private const val CACHE_ENTRIES = 120
    private const val MAX_BYTES = 4L * 1024 * 1024
    private const val TARGET_PIXELS = 360

    private val cache = LruCache<String, ImageBitmap>(CACHE_ENTRIES)
    private val permits = Semaphore(8)
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun cached(url: String): ImageBitmap? = cache.get(url)

    suspend fun load(url: String, referer: String): ImageBitmap? {
        cache.get(url)?.let { return it }
        return permits.withPermit {
            cache.get(url) ?: withContext(Dispatchers.IO) { fetch(url, referer) }
                ?.also { cache.put(url, it) }
        }
    }

    private fun fetch(url: String, referer: String): ImageBitmap? = try {
        val builder = Request.Builder().url(url).header("Accept", "image/*")
        if (referer.isNotBlank()) builder.header("Referer", referer)
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val bytes = response.body.bytes()
            if (bytes.size > MAX_BYTES) null else decode(bytes)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun decode(bytes: ByteArray): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= TARGET_PIXELS &&
            bounds.outHeight / (sample * 2) >= TARGET_PIXELS
        ) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }
}

@Composable
private fun rememberMiniProgramImage(url: String, referer: String): ImageBitmap? {
    if (url.isBlank()) return null
    val cachedBitmap = remember(url) { MiniProgramImages.cached(url) }
    if (cachedBitmap != null) return cachedBitmap
    val bitmap by produceState<ImageBitmap?>(null, url) {
        value = MiniProgramImages.load(url, referer)
    }
    return bitmap
}
