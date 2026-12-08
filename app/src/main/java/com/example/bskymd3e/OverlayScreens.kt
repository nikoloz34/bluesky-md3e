package com.example.bskymd3e

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import coil3.compose.AsyncImage
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Person
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.luminance
import java.util.Locale

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}


private fun formatStatCount(n: Int): String = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0).removeSuffix(".0M").removeSuffix("M") + "M"
    n >= 10_000 -> String.format(Locale.US, "%.1fK", n / 1_000.0).removeSuffix(".0K").removeSuffix("K") + "K"
    else -> n.toString()
}


@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun ProfileScreen(
    prof: AuthorProfile,
    posts: List<FeedViewPost>,
    tabsPosts: Map<Int, List<FeedViewPost>> = emptyMap(),
    selectedTab: Int = 0,
    onSelectTab: (Int) -> Unit = {},
    loading: Boolean,
    hasMore: Boolean,
    listState: LazyListState = rememberLazyListState(),
    pageListStates: List<LazyListState> = remember { List(4) { LazyListState() } },
    headerOffsetState: MutableFloatState = remember { mutableFloatStateOf(0f) },
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit = {},
    onBack: () -> Unit,
    showBackButton: Boolean = true,
    onPostClick: (PostView) -> Unit,
    onImageClick: (List<String>, Int) -> Unit,
    onLikeClick: (PostView) -> Unit,
    onQuoteClick: (PostView) -> Unit = {},
    myDid: String = "",
    onFollowToggle: (AuthorProfile) -> Unit = {},
    onOpenFollows: (AuthorProfile, Int) -> Unit = { _, _ -> },
    onAuthorClick: (AuthorProfile) -> Unit = {},
    onMentionClick: (String) -> Unit = {},
    onHashtagClick: (String) -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
    val tabs = remember { listOf("Posts", "Replies", "Media", "Videos") }
    val pagerState = rememberPagerState(initialPage = selectedTab) { tabs.size }
    val activePageState = pageListStates[pagerState.currentPage]
    LaunchedEffect(selectedTab) {
        if (pagerState.currentPage != selectedTab) pagerState.animateScrollToPage(selectedTab)
    }
    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != selectedTab) onSelectTab(pagerState.settledPage)
    }

    var headerHeightPx by remember { mutableIntStateOf(0) }
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    var tabsHeightPx by remember { mutableIntStateOf(0) }
    var headerOffsetPx by headerOffsetState
    val maxCollapsePx = (headerHeightPx - topBarHeightPx - tabsHeightPx).coerceAtLeast(0).toFloat()

    val nestedScrollConnection = remember(maxCollapsePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (maxCollapsePx <= 0f) return Offset.Zero
                val delta = available.y
                if (delta < 0f && headerOffsetPx > -maxCollapsePx) {
                    val newOffset = (headerOffsetPx + delta).coerceIn(-maxCollapsePx, 0f)
                    val consumed = newOffset - headerOffsetPx
                    headerOffsetPx = newOffset
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (maxCollapsePx <= 0f) return Offset.Zero
                val delta = available.y
                if (delta > 0f && headerOffsetPx < 0f) {
                    val newOffset = (headerOffsetPx + delta).coerceIn(-maxCollapsePx, 0f)
                    val used = newOffset - headerOffsetPx
                    headerOffsetPx = newOffset
                    return Offset(0f, used)
                }
                return Offset.Zero
            }
        }
    }



            

    val topBarSolidFraction by remember(maxCollapsePx) {
        derivedStateOf {
            if (maxCollapsePx <= 0f) 0f
            else (-headerOffsetPx / (maxCollapsePx * 0.65f)).coerceIn(0f, 1f)
        }
    }
    val showScrollToTop by remember {
        derivedStateOf { activePageState.firstVisibleItemIndex > 1 || activePageState.firstVisibleItemScrollOffset > 300 || headerOffsetPx < -120f }
    }

    val view = LocalView.current
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val useLightStatusIcons = darkTheme || topBarSolidFraction < 0.55f

    val activity = remember(view) { view.context.findActivity() as? ComponentActivity }
    SideEffect {
        activity?.enableEdgeToEdge(
            statusBarStyle = if (useLightStatusIcons) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            }
        )
    }
    DisposableEffect(activity, darkTheme) {
        onDispose {
            activity?.enableEdgeToEdge(
                statusBarStyle = if (darkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
            )
        }
    }


     Scaffold(
     modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                modifier = Modifier
                        .onGloballyPositioned { topBarHeightPx = it.size.height }
                        .background(MaterialTheme.colorScheme.background.copy(alpha = topBarSolidFraction * 0.94f)),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                navigationIcon = {
                    if (showBackButton) {

                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.padding(start = 4.dp).background(Color.Black.copy(alpha = (1f - topBarSolidFraction) * 0.42f), CircleShape)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            "Back",
                            tint = if (topBarSolidFraction < 0.55f) Color.White else MaterialTheme.colorScheme.onSurface

                        )
                    }
                    }
                },
                title = {
                    Column(Modifier.graphicsLayer { alpha = topBarSolidFraction }) {
                        Text(prof.displayName?.ifBlank { prof.handle } ?: prof.handle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("@${prof.handle}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            )
        }
        ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
     PullToRefreshBox(
         isRefreshing = loading && posts.isNotEmpty(),
         onRefresh = onRefresh,
         state = pullState,
         indicator = {
             PullToRefreshDefaults.LoadingIndicator(
                 state = pullState,
                 isRefreshing = loading && posts.isNotEmpty(),
                 modifier = Modifier
                     .align(Alignment.TopCenter)
                     .padding(top = innerPadding.calculateTopPadding())
             )
         },
         modifier = Modifier.fillMaxSize()
     ) {

                                val collapseOffsetPx = (-headerOffsetPx).coerceIn(0f, maxCollapsePx)


                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                    .nestedScroll(nestedScrollConnection)
                ) { page ->
                    val pagePosts = if (page == selectedTab) posts else (tabsPosts[page] ?: emptyList())
                    val pageState = pageListStates[page]
                    
                                            val topSpacerDp = with(androidx.compose.ui.platform.LocalDensity.current) {
                        (headerHeightPx - collapseOffsetPx.toInt()).coerceAtLeast(topBarHeightPx + tabsHeightPx).toDp()
                    }




                    LazyColumn(
                        state = pageState,
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                        contentPadding = PaddingValues(top = topSpacerDp, bottom = 88.dp)
                    ) {
                        itemsIndexed(pagePosts, key = { _, it -> "${page}_${it.post.uri}" }, contentType = { _, _ -> "post" }) { idx, item ->
                            if (page == selectedTab && idx >= pagePosts.size - 4 && hasMore && !loading) {
                                LaunchedEffect(idx, page) { onLoadMore() }
                            }
                            Box(Modifier.padding(horizontal = 12.dp, vertical = 5.dp)) {
                                PostCard(
                                    post = item.post,
                                    repostedBy = item.reason?.by,
                                    onRepostAuthorClick = { item.reason?.by?.let { if (it.did != prof.did) onAuthorClick(it) } },
                                    onAuthorClick = { if (item.post.author.did != prof.did) onAuthorClick(item.post.author) },
                                    onPostClick = { onPostClick(item.post) },
                                    onImageClick = onImageClick,
                                    onLikeClick = { onLikeClick(item.post) },
                                    onQuoteClick = onQuoteClick,
                                    onMentionClick = onMentionClick,
                                    onHashtagClick = onHashtagClick
                                )
                            }
                        }
                        if (loading && page == selectedTab && pagePosts.isNotEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    LoadingIndicator(modifier = Modifier.size(36.dp))
                                }
                            }
                        }
                    }
                }

                                Column(
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { headerHeightPx = it.size.height }
                        .graphicsLayer { translationY = -collapseOffsetPx }
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = (1f - topBarSolidFraction * 1.35f).coerceIn(0f, 1f) }
                            .background(MaterialTheme.colorScheme.background.copy(alpha = (1f - topBarSolidFraction).coerceIn(0f, 1f)))
                    ) {



                            Box(Modifier.fillMaxWidth().height(176.dp)) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                ) {
                                    if (!prof.banner.isNullOrBlank()) {
                                        AsyncImage(
                                            model = prof.banner,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(start = 16.dp)
                                        .size(78.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .border(3.dp, MaterialTheme.colorScheme.background, CircleShape)
                                ) {
                                    if (!prof.avatar.isNullOrBlank()) {
                                        AsyncImage(
                                            model = prof.avatar,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(38.dp)
                                        )
                                    }
                                }
                                if (prof.did.isNotBlank() && prof.did != myDid) {
                                    val isFollowing = prof.viewer?.following != null
                                    Box(
                                        Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(end = 16.dp, bottom = 2.dp)
                                    ) {
                                        if (isFollowing) {
                                            FilledTonalButton(onClick = { onFollowToggle(prof) }) { Text("Following") }
                                        } else {
                                            Button(onClick = { onFollowToggle(prof) }) { Text("Follow") }
                                        }
                                    }
                                }
                            }

                            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                Text(
                                    prof.displayName?.ifBlank { prof.handle } ?: prof.handle,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
"@${prof.handle}",
style = MaterialTheme.typography.bodyMedium,
color = MaterialTheme.colorScheme.onSurfaceVariant
)
Row(
horizontalArrangement = Arrangement.spacedBy(14.dp),
modifier = Modifier.padding(top = 8.dp)
) {
Text(
"${formatStatCount(prof.followersCount)} followers",
style = MaterialTheme.typography.labelLarge,
color = MaterialTheme.colorScheme.primary,
modifier = Modifier.clickable { onOpenFollows(prof, 0) }
)
Text(
"${formatStatCount(prof.followsCount)} following",
style = MaterialTheme.typography.labelLarge,
color = MaterialTheme.colorScheme.primary,
modifier = Modifier.clickable { onOpenFollows(prof, 1) }
)
if (prof.postsCount > 0) {
Text(
"${formatStatCount(prof.postsCount)} posts",
style = MaterialTheme.typography.labelLarge,
color = MaterialTheme.colorScheme.onSurfaceVariant
)
}
}
prof.description?.takeIf { it.isNotBlank() }?.let { bio ->
RichBskyText(
text = bio,
style = MaterialTheme.typography.bodyMedium,
modifier = Modifier.padding(top = 8.dp),
onMentionClick = onMentionClick,
onHashtagClick = onHashtagClick
)
}
}
}                            
Column(
    Modifier
        .fillMaxWidth()
        .onGloballyPositioned { tabsHeightPx = it.size.height }
        .background(MaterialTheme.colorScheme.background.copy(alpha = if (topBarSolidFraction > 0.1f) 0.94f else 1f))
) {


PrimaryScrollableTabRow(
selectedTabIndex = pagerState.currentPage,
edgePadding = 12.dp,
containerColor = Color.Transparent
) {
tabs.forEachIndexed { index, title ->
Tab(
selected = selectedTab == index,
onClick = { coroutineScope.launch { pagerState.animateScrollToPage(index) } },

text = { Text(title, fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium) }
)
}
}
}
}                    
if (loading && posts.isEmpty()) {
LoadingIndicator(modifier = Modifier.align(Alignment.Center).size(48.dp))
}
            val scrimAlpha = (1f - topBarSolidFraction) * 0.55f
            if (scrimAlpha > 0.01f) {
                val topH = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 48.dp
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(topH)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = scrimAlpha), Color.Transparent)))
                )
            }

if (showScrollToTop) {
SmallFloatingActionButton(
onClick = { coroutineScope.launch { headerOffsetPx = 0f; activePageState.animateScrollToItem(0) } },
containerColor = MaterialTheme.colorScheme.secondaryContainer,
contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
modifier = Modifier
.align(Alignment.BottomStart)
.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
.padding(start = 16.dp, bottom = 16.dp)
) {
Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Scroll to top")
}
}
}
}
}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(
    parents: List<PostView>,
    rootPost: PostView,
    replies: List<PostView>,
    listState: LazyListState = rememberLazyListState(),
    onBack: () -> Unit,
    onAuthorClick: (AuthorProfile) -> Unit,
    onPostClick: (PostView) -> Unit,
    onImageClick: (List<String>, Int) -> Unit,
    onLikeClick: (PostView) -> Unit,
    onSendReply: (String) -> Unit,
    onQuoteClick: (PostView) -> Unit = {},
        myDid: String = "",
    onFollowToggle: (AuthorProfile) -> Unit = {},
    onMentionClick: (String) -> Unit = {},
    onHashtagClick: (String) -> Unit = {}

) {
    var replyText by remember { mutableStateOf("") }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                modifier = Modifier.background(MaterialTheme.colorScheme.background.copy(alpha = (1f - scrollBehavior.state.collapsedFraction) * 0.94f)).graphicsLayer { alpha = 1f - scrollBehavior.state.collapsedFraction },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                title = { Text("Thread", fontWeight = FontWeight.Bold) }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth()
    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
    .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { if (it.length <= 300) replyText = it },
                        placeholder = { Text("Write a reply...") },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = { if (replyText.isNotBlank()) { onSendReply(replyText); replyText = "" } },
                        enabled = replyText.isNotBlank()
                    ) { Icon(Icons.AutoMirrored.Rounded.Send, "Reply") }
                }
            }
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
              modifier = Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentPadding = PaddingValues(top = innerPadding.calculateTopPadding() + 4.dp, bottom = innerPadding.calculateBottomPadding() + 12.dp, start = 12.dp, end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(parents, key = { "p_${it.uri}" }) { p ->
                    PostCard(p, onAuthorClick = { onAuthorClick(p.author) }, onPostClick = { onPostClick(p) }, onImageClick = onImageClick, onLikeClick = { onLikeClick(p) }, onQuoteClick = onQuoteClick)
                }
                item {
                    PostCard(rootPost, parentPost = null, onAuthorClick = { onAuthorClick(rootPost.author) }, onPostClick = {}, onImageClick = onImageClick, onLikeClick = { onLikeClick(rootPost) }, onQuoteClick = onQuoteClick,
                    showFollowButton = rootPost.author.did.isNotBlank() && rootPost.author.did != myDid && rootPost.author.viewer?.following == null, onFollowClick = { onFollowToggle(rootPost.author) },
                   onMentionClick = onMentionClick,
                   onHashtagClick = onHashtagClick
                             )
                }
                item { Text("Replies (${replies.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) }
                                        items(replies, key = { it.uri }) { rep ->
                            PostCard(
                                post = rep,
                                onAuthorClick = { onAuthorClick(rep.author) },
                                onPostClick = { onPostClick(rep) },
                                onImageClick = onImageClick,
                                onLikeClick = { onLikeClick(rep) },
                                onQuoteClick = onQuoteClick,
                                onMentionClick = onMentionClick,
                                onHashtagClick = onHashtagClick,
                                showFullDate = true
                            )
                        }
            }                
             StatusBarScrim(scrollBehavior, Modifier.align(Alignment.TopCenter))
            }
            }
            }
 @OptIn(ExperimentalFoundationApi::class)
@Composable
fun FullScreenImageViewer(
    imageUrls: List<String>,
    initialIndex: Int = 0,
    onClose: () -> Unit
) {
    val urls = remember(imageUrls) { imageUrls.ifEmpty { listOf("") } }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (urls.size - 1).coerceAtLeast(0)),
        pageCount = { urls.size }
    )
    var chromeVisible by remember { mutableStateOf(true) }
    var currentPageZoomed by remember { mutableStateOf(false) }
    var dismissOffsetY by remember { mutableFloatStateOf(0f) }

    val view = LocalView.current
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val activity = remember(view) { view.context.findActivity() as? ComponentActivity }

    SideEffect {
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        activity?.window?.let { win ->
            val controller = WindowCompat.getInsetsController(win, view)
            if (chromeVisible) {
                controller.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            } else {
                controller.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            }
        }
    }
    DisposableEffect(activity, darkTheme) {
        onDispose {
            activity?.window?.let { win ->
                WindowCompat.getInsetsController(win, view)
                    .show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            }
            activity?.enableEdgeToEdge(
                statusBarStyle = if (darkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
            )
        }
    }

    val bgAlpha = (1f - (kotlin.math.abs(dismissOffsetY) / 700f)).coerceIn(0.35f, 1f)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = bgAlpha))
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !currentPageZoomed && dismissOffsetY == 0f,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = dismissOffsetY
                    val s = (1f - (kotlin.math.abs(dismissOffsetY) / 1800f)).coerceIn(0.82f, 1f)
                    scaleX = s
                    scaleY = s
                }
        ) { page ->
            var scale by remember(page) { mutableFloatStateOf(1f) }
            var offset by remember(page) { mutableStateOf(Offset.Zero) }

            LaunchedEffect(pagerState.currentPage, scale) {
                if (pagerState.currentPage == page) {
                    currentPageZoomed = scale > 1.02f
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(page) {
                        androidx.compose.foundation.gestures.detectTapGestures(
                            onTap = { chromeVisible = !chromeVisible },
                            onDoubleTap = {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            }
                        )
                    }
                    .pointerInput(page, scale) {
                        if (scale <= 1.02f) {
                            androidx.compose.foundation.gestures.detectVerticalDragGestures(
                                onVerticalDrag = { change, dragAmount ->
                                    if (dragAmount > 0f || dismissOffsetY > 0f) {
                                        change.consume()
                                        dismissOffsetY = (dismissOffsetY + dragAmount).coerceAtLeast(0f)
                                    }
                                },
                                onDragEnd = {
                                    if (dismissOffsetY > 220f) {
                                        onClose()
                                    } else {
                                        dismissOffsetY = 0f
                                    }
                                },
                                onDragCancel = { dismissOffsetY = 0f }
                            )
                        }
                    }
                    .pointerInput(page) {
                        androidx.compose.foundation.gestures.awaitEachGesture {
                            var zoomChange = 1f
                            var panChange = Offset.Zero
                            var pastTouchSlop = false
                            val touchSlop = viewConfiguration.touchSlop
                            androidx.compose.foundation.gestures.awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val canceled = event.changes.any { it.isConsumed }
                                if (!canceled) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (!pastTouchSlop) {
                                        zoomChange *= zoom
                                        panChange += pan
                                        val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                        val zoomMotion = kotlin.math.abs(1 - zoomChange) * centroidSize
                                        val panMotion = panChange.getDistance()
                                        if (zoomMotion > touchSlop || (scale > 1.02f && panMotion > touchSlop)) {
                                            pastTouchSlop = true
                                        }
                                    }
                                    if (pastTouchSlop) {
                                        if (zoom != 1f || scale > 1.02f) {
                                            scale = (scale * zoom).coerceIn(1f, 5f)
                                            offset = if (scale > 1.02f) offset + pan else Offset.Zero
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
            ) {
                AsyncImage(
                    model = urls[page],
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            }
        }

        if (chromeVisible) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (urls.size > 1) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.6f)
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${urls.size}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                FilledTonalIconButton(
                    onClick = onClose,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = Color.Black.copy(alpha = 0.6f),
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Rounded.Close, "Close")
                }
            }

            if (urls.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 20.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    repeat(urls.size) { idx ->
                        val activeDot = pagerState.currentPage == idx
                        Box(
                            Modifier
                                .size(if (activeDot) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (activeDot) Color.White else Color.White.copy(alpha = 0.45f))
                        )
                               }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FollowsScreen(
    actor: AuthorProfile,
    initialTab: Int,
    followers: List<AuthorProfile>,
    following: List<AuthorProfile>,
    followersListState: LazyListState = rememberLazyListState(),
    followingListState: LazyListState = rememberLazyListState(),
    loading: Boolean,
    hasMoreFollowers: Boolean,
    hasMoreFollowing: Boolean,
    myDid: String,
    onBack: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onLoadMore: (Int) -> Unit,
    onAuthorClick: (AuthorProfile) -> Unit,
    onFollowToggle: (AuthorProfile) -> Unit
) {
    val pagerState = rememberPagerState(initialPage = initialTab, pageCount = { 2 })
    val coroutineScope = rememberCoroutineScope()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val collapsed = scrollBehavior.state.collapsedFraction
    val headerBg = MaterialTheme.colorScheme.background.copy(alpha = 0.94f)

    LaunchedEffect(pagerState.currentPage) {
        onSelectTab(pagerState.currentPage)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            ) {
                TopAppBar(
                    modifier = Modifier.graphicsLayer { alpha = 1f - collapsed },
                    scrollBehavior = scrollBehavior,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Column {
                            Text(actor.displayName?.ifBlank { actor.handle } ?: actor.handle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("@${actor.handle}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                )
                PrimaryTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = Color.Transparent
                ) {
                    Tab(
                        selected = pagerState.currentPage == 0,
                        onClick = { coroutineScope.launch { pagerState.animateScrollToPage(0) } },
                        text = { Text("Followers (${actor.followersCount})") }
                    )
                    Tab(
                        selected = pagerState.currentPage == 1,
                        onClick = { coroutineScope.launch { pagerState.animateScrollToPage(1) } },
                        text = { Text("Following (${actor.followsCount})") }
                    )
                }
            }
        }
    ) { innerPadding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val activeList = if (page == 0) followers else following
            val hasMore = if (page == 0) hasMoreFollowers else hasMoreFollowing
            val listState = if (page == 0) followersListState else followingListState

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp,
                    start = 12.dp,
                    end = 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(activeList, key = { _, u -> "${page}_${u.did}" }) { idx, user ->
                    if (idx >= activeList.size - 4 && hasMore && !loading) {
                        LaunchedEffect(idx, page) { onLoadMore(page) }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().clickable { onAuthorClick(user) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            AsyncImage(
                                model = user.avatar,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp).clip(CircleShape)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(user.displayName?.ifBlank { user.handle } ?: user.handle, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("@${user.handle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!user.description.isNullOrBlank()) {
                                    Text(user.description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                                }
                            }
                            if (user.did.isNotBlank() && user.did != myDid) {
                                Spacer(Modifier.width(8.dp))
                                val isFollowing = user.viewer?.following != null
                                if (isFollowing) {
                                    FilledTonalButton(onClick = { onFollowToggle(user) }) { Text("Following") }
                                } else {
                                    Button(onClick = { onFollowToggle(user) }) { Text("+ Follow") }
                                }
                            }
                        }
                    }
                }
                if (loading) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            
                         LoadingIndicator(modifier = Modifier.size(40.dp))

                        }
                    }
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SearchScreen(
    initialQuery: String = "",
    postResults: List<PostView>,
    actorResults: List<AuthorProfile>,
    loading: Boolean,
    hasMorePosts: Boolean,
    hasMoreActors: Boolean,
    myDid: String,
    onBack: () -> Unit,
    showBackButton: Boolean = true,
    onSearch: (String, Int, Boolean) -> Unit,
    onAuthorClick: (AuthorProfile) -> Unit,
    onPostClick: (PostView) -> Unit,
    onImageClick: (List<String>, Int) -> Unit,
    onLikeClick: (PostView) -> Unit,
    onQuoteClick: (PostView) -> Unit = {},
    onFollowToggle: (AuthorProfile) -> Unit,
    onMentionClick: (String) -> Unit = {},
    onHashtagClick: (String) -> Unit = {},
    bottomBar: @Composable () -> Unit = {}
) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val coroutineScope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val postsListState = rememberLazyListState()
    val actorsListState = rememberLazyListState()
    val headerBg = MaterialTheme.colorScheme.background.copy(alpha = 0.94f)

    val activeListState = if (pagerState.currentPage == 0) postsListState else actorsListState
    val showScrollToTop by remember {
        derivedStateOf { activeListState.firstVisibleItemIndex > 0 || activeListState.firstVisibleItemScrollOffset > 200 }
    }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) {
            onSearch(initialQuery.trim(), pagerState.currentPage, true)
        } else {
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        if (query.isNotBlank()) {
            val emptyTab = (pagerState.currentPage == 0 && postResults.isEmpty()) ||
                (pagerState.currentPage == 1 && actorResults.isEmpty())
            if (emptyTab) onSearch(query.trim(), pagerState.currentPage, true)
        }
    }

    Scaffold(
        bottomBar = bottomBar,
        modifier = Modifier.fillMaxSize(),
        topBar = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = if (showBackButton) 4.dp else 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)

                ) {
                    if (showBackButton) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    }
                
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        shape = CircleShape,
                        placeholder = { Text("Search posts, people, #tags...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            keyboard?.hide()
                            if (query.isNotBlank()) onSearch(query.trim(), pagerState.currentPage, true)
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                    )
                }
                PrimaryTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = Color.Transparent
                ) {
                    Tab(
                        selected = pagerState.currentPage == 0,
                        onClick = { coroutineScope.launch { pagerState.animateScrollToPage(0) } },
                        text = { Text("Posts") }
                    )
                    Tab(
                        selected = pagerState.currentPage == 1,
                        onClick = { coroutineScope.launch { pagerState.animateScrollToPage(1) } },
                        text = { Text("People") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                if (page == 0) {
                    LazyColumn(
                        state = postsListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                        contentPadding = PaddingValues(
                            top = innerPadding.calculateTopPadding() + 8.dp,
                            bottom = innerPadding.calculateBottomPadding() + 88.dp,
                            start = 12.dp,
                            end = 12.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(postResults, key = { idx, p -> "sp_${idx}_${p.uri}" }) { idx, post ->
                            if (idx >= postResults.size - 4 && hasMorePosts && !loading) {
                                LaunchedEffect(idx) { onSearch(query.trim(), 0, false) }
                            }
                            PostCard(
                                post = post,
                                onAuthorClick = { onAuthorClick(post.author) },
                                onPostClick = { onPostClick(post) },
                                onImageClick = onImageClick,
                                onLikeClick = { onLikeClick(post) },
                                onQuoteClick = onQuoteClick,
                                onMentionClick = onMentionClick,
                                onHashtagClick = onHashtagClick

                            )
                        }
                        if (loading && postResults.isNotEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    LoadingIndicator(modifier = Modifier.size(36.dp))
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = actorsListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                        contentPadding = PaddingValues(
                            top = innerPadding.calculateTopPadding() + 8.dp,
                            bottom = innerPadding.calculateBottomPadding() + 88.dp,
                            start = 12.dp,
                            end = 12.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(actorResults, key = { idx, u -> "sa_${idx}_${u.did}" }) { idx, user ->
                            if (idx >= actorResults.size - 4 && hasMoreActors && !loading) {
                                LaunchedEffect(idx) { onSearch(query.trim(), 1, false) }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth().clickable { onAuthorClick(user) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    AsyncImage(
                                        model = user.avatar,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(44.dp).clip(CircleShape)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(user.displayName?.ifBlank { user.handle } ?: user.handle, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("@${user.handle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (!user.description.isNullOrBlank()) {
                                            Text(user.description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                                        }
                                    }
                                    if (user.did.isNotBlank() && user.did != myDid) {
                                        Spacer(Modifier.width(8.dp))
                                        val isFollowing = user.viewer?.following != null
if (isFollowing) {
FilledTonalButton(onClick = { onFollowToggle(user) }) { Text("Following") }
} else {
Button(onClick = { onFollowToggle(user) }) { Text("+ Follow") }
}
}
}
}
}
if (loading && actorResults.isNotEmpty()) {
item {
Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
LoadingIndicator(modifier = Modifier.size(36.dp))
}
}
}
}
}
}
if (loading && ((pagerState.currentPage == 0 && postResults.isEmpty()) || (pagerState.currentPage == 1 && actorResults.isEmpty()))) {
LoadingIndicator(modifier = Modifier.align(Alignment.Center).size(48.dp))
}
if (showScrollToTop) {
SmallFloatingActionButton(
onClick = { coroutineScope.launch { activeListState.animateScrollToItem(0) } },
containerColor = MaterialTheme.colorScheme.secondaryContainer,
contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
modifier = Modifier
.align(Alignment.BottomStart)
.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
.padding(start = 16.dp, bottom = 16.dp)
) {
Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Scroll to top")
}
}
}
}
}
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OfflineHubScreen(
    bundle: OfflineBundle,
    status: OfflineStatus,
    settings: OfflineSettings,
    isOnline: Boolean,
    onUpdateSettings: (OfflineSettings) -> Unit,
    onSyncNow: () -> Unit,
    onClearAll: () -> Unit,
    onAuthorClick: (AuthorProfile) -> Unit,
    onPostClick: (PostView) -> Unit,
    onImageClick: (List<String>, Int) -> Unit,
    onLikeClick: (PostView) -> Unit,
    onQuoteClick: (PostView) -> Unit = {},
    onMentionClick: (String) -> Unit = {},
    onHashtagClick: (String) -> Unit = {},
    resolveMediaUrl: (String) -> String = { it },
    bottomBar: @Composable () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    selectedTab: Int = 0,
    onSelectTab: (Int) -> Unit = {}
) {
) {
    val feedTab = selectedTab
    val activePosts = if (feedTab == 0) bundle.followingPosts else bundle.discoverPosts
    val usedMb = remember(status.usedBytes) { String.format(Locale.US, "%.1f", status.usedBytes / (1024.0 * 1024.0)) }
    val capOptions = remember { listOf(50, 100, 200, 500, 1024) }

    Scaffold(
        bottomBar = bottomBar,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.94f)
                ),
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                title = {
                    Column {
                        Text("Offline Hub", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (isOnline) "Online · Ready to sync" else "Offline · Viewing saved pack",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
SegmentedButton onClicks):
 onClick = { onSelectTab(0) },
 onClick = { onSelectTab(1) },
SegmentedButton onClicks):
onClick = { onSelectTab(0) },
onClick = { onSelectTab(1) },
(SegmentedButton onClicks):
onClick = { onSelectTab(0) },
onClick = { onSelectTab(1) },
SegmentedButton onClicks):
onClick = { onSelectTab(0) },
onClick = { onSelectTab(1) },state = listState,
(SegmentedButton onClicks):
onClick = { onSelectTab(0) },
onClick = { onSelectTab(1) },
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
                start = 12.dp,
                end = 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "offline_sync_card") {
                ElevatedCard(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Offline Snapshot", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                val syncedRel = remember(status.syncedAtIso) { formatPostTimestamp(status.syncedAtIso) }
                                Text(
                                    text = "${status.postCount} posts · ${status.threadCount} threads · $usedMb / ${settings.dataCapMb} MB" +
                                        if (syncedRel.isNotBlank()) " · $syncedRel ago" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
if (status.syncing) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                LinearProgressIndicator(
                                    progress = { status.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().clip(CircleShape)
                                )
                                if (status.statusText.isNotBlank()) {
                                    Text(status.statusText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onSyncNow,
                                enabled = isOnline && !status.syncing,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (status.syncing) "Downloading..." else "Download Now")
                            }
                            OutlinedButton(
                                onClick = onClearAll,
                                enabled = !status.syncing && status.usedBytes > 0L
                            ) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            item(key = "offline_settings_card") {
                ElevatedCard(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Offline Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Auto-download on Wi-Fi", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text("Automatically save latest posts & photos when connected to Wi-Fi", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = settings.autoSyncWifi,
                                onCheckedChange = { onUpdateSettings(settings.copy(autoSyncWifi = it)) }
                            )
                        }

                        HorizontalDivider()

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Save videos & GIFs automatically", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text("Download MP4 clips & GIFs up to your storage cap", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = settings.saveVideos,
                                onCheckedChange = { onUpdateSettings(settings.copy(saveVideos = it)) }
                            )
                        }

                        HorizontalDivider()

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Storage Data Cap (${settings.dataCapMb} MB)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                capOptions.forEach { cap ->
                                    FilterChip(
                                        selected = settings.dataCapMb == cap,
                                        onClick = { onUpdateSettings(settings.copy(dataCapMb = cap)) },
                                        label = { Text(if (cap >= 1024) "1G" else "${cap}M", maxLines = 1, softWrap = false) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "offline_feed_tabs") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = feedTab == 0,
                        onClick = { feedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Following (${bundle.followingPosts.size})") }
                    SegmentedButton(
                        selected = feedTab == 1,
                        onClick = { feedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Discover (${bundle.discoverPosts.size})") }
                }
            }

            if (activePosts.isEmpty()) {
                item(key = "offline_empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        Text("No saved posts yet. Tap Download Now while online.",
style = MaterialTheme.typography.bodyMedium,
color = MaterialTheme.colorScheme.onSurfaceVariant
)
}
}
} else {
itemsIndexed(activePosts, key = { idx, it -> "off_${feedTab}${idx}${it.post.uri}" }) { _, item ->
PostCard(
post = item.post,
parentPost = item.reply?.parent,
onAuthorClick = { onAuthorClick(item.post.author) },
onPostClick = { onPostClick(item.post) },
onImageClick = onImageClick,
onLikeClick = { onLikeClick(item.post) },
onQuoteClick = onQuoteClick,
repostedBy = item.reason?.by,
onRepostAuthorClick = { item.reason?.by?.let { onAuthorClick(it) } },
onMentionClick = onMentionClick,
onHashtagClick = onHashtagClick,
resolveMediaUrl = resolveMediaUrl
)
}
}
}
}
}
