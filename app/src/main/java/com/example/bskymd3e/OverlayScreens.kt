package com.example.bskymd3e

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat


private fun formatStatCount(n: Int): String = when {
    n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0).removeSuffix(".0M") + "M"
    n >= 10_000 -> String.format("%.1fK", n / 1_000.0).removeSuffix(".0K") + "K"
    else -> n.toString()
}


@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun ProfileScreen(
    prof: AuthorProfile,
    posts: List<FeedViewPost>,
    selectedTab: Int = 0,
    onSelectTab: (Int) -> Unit = {},
    loading: Boolean,
    hasMore: Boolean,
    listState: LazyListState = rememberLazyListState(),
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit = {},
    onBack: () -> Unit,
    onPostClick: (PostView) -> Unit,
    onImageClick: (String) -> Unit,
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
    val topBarSolidFraction by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 240f).coerceIn(0f, 1f)
        }
    }
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 1 || listState.firstVisibleItemScrollOffset > 300 }
    }
    val view = LocalView.current
    val darkTheme = isSystemInDarkTheme()
    val useLightStatusIcons = !darkTheme && topBarSolidFraction < 0.55f

    DisposableEffect(view, useLightStatusIcons, darkTheme) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = !useLightStatusIcons
        onDispose { controller?.isAppearanceLightStatusBars = !darkTheme }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                modifier = Modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = topBarSolidFraction * 0.96f)),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                navigationIcon = {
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

   
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    contentPadding = PaddingValues(top = innerPadding.calculateTopPadding() + 4.dp, bottom = 88.dp, start = 12.dp, end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Column(Modifier.padding(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                AsyncImage(model = prof.avatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp).clip(CircleShape))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(prof.displayName?.ifBlank { prof.handle } ?: prof.handle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text("@${prof.handle}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
                                        Text(
                                            "${prof.followersCount} followers",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clickable { onOpenFollows(prof, 0) }
                                        )
                                        Text(
                                            "${prof.followsCount} following",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clickable { onOpenFollows(prof, 1) }
                                        )
                                    }
                                }
                                if (prof.did.isNotBlank() && prof.did != myDid) {
                                    val isFollowing = prof.viewer?.following != null
                                    if (isFollowing) {
                                        FilledTonalButton(onClick = { onFollowToggle(prof) }) { Text("Following") }
                                    } else {
                                        Button(onClick = { onFollowToggle(prof) }) { Text("Follow") }
                                    }
                                }
                            }

                                                        prof.description?.takeIf { it.isNotBlank() }?.let { bio ->
                                RichBskyText(
                                    text = bio,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 10.dp),
                                    onMentionClick = onMentionClick,
                                    onHashtagClick = onHashtagClick
                                )
                            }

                        }
                    }
                    itemsIndexed(posts, key = { _, it -> it.post.uri }, contentType = { _, _ -> "post" }) { idx, item ->
                        
                        if (idx >= posts.size - 4 && hasMore && !loading) {
                        LaunchedEffect(idx) { onLoadMore() }
}

                        PostCard(
                            post = item.post,
                            repostedBy = item.reason?.by,
                            onRepostAuthorClick = { item.reason?.by?.let { if (it.did != prof.did) onAuthorClick(it) } },
                            onAuthorClick = { if (item.post.author.did != prof.did) onAuthorClick(item.post.author) },
                            onPostClick = { onPostClick(item.post) },
                            onImageClick = onImageClick,
                            onLikeClick = { onLikeClick(item.post) },
                            onQuoteClick = onQuoteClick
                        )
                    }
                    if (loading && posts.isNotEmpty()) {
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
fun ProfileScreen(
    prof: AuthorProfile,
    posts: List<FeedViewPost>,
    selectedTab: Int = 0,
    onSelectTab: (Int) -> Unit = {},
    loading: Boolean,
    hasMore: Boolean,
    listState: LazyListState = rememberLazyListState(),
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit = {},
    onBack: () -> Unit,
    onPostClick: (PostView) -> Unit,
    onImageClick: (String) -> Unit,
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

    val topBarSolidFraction by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 240f).coerceIn(0f, 1f)
        }
    }
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 1 || listState.firstVisibleItemScrollOffset > 300 }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            val barBg = MaterialTheme.colorScheme.surface.copy(alpha = topBarSolidFraction * 0.96f)
            TopAppBar(
                modifier = Modifier.background(barBg),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                ),
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .background(
                                MaterialTheme.colorScheme.surface.copy(alpha = (1f - topBarSolidFraction) * 0.65f),
                                CircleShape
                            )
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                title = {
                    Column(Modifier.graphicsLayer { alpha = topBarSolidFraction }) {
                        Text(
                            prof.displayName?.ifBlank { prof.handle } ?: prof.handle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "@${prof.handle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    item(key = "profile_header") {
                        Column(Modifier.fillMaxWidth()) {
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
@${prof.handle}",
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
}
stickyHeader(key = "profile_tabs") {
Column(
Modifier
.fillMaxWidth()
.background(MaterialTheme.colorScheme.surface)
.padding(top = innerPadding.calculateTopPadding() * topBarSolidFraction)
) {
PrimaryScrollableTabRow(
selectedTabIndex = selectedTab,
edgePadding = 12.dp,
containerColor = Color.Transparent
) {
tabs.forEachIndexed { index, title ->
Tab(
selected = selectedTab == index,
onClick = { onSelectTab(index) },
text = { Text(title, fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium) }
)
}
}
}
}
itemsIndexed(posts, key = { , it -> "${selectedTab}${it.post.uri}" }, contentType = { _, _ -> "post" }) { idx, item ->
if (idx >= posts.size - 4 && hasMore && !loading) {
LaunchedEffect(idx, selectedTab) { onLoadMore() }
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
if (loading && posts.isNotEmpty()) {
item {
Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
LoadingIndicator(modifier = Modifier.size(36.dp))
}
}
}
}
}
if (loading && posts.isEmpty()) {
LoadingIndicator(modifier = Modifier.align(Alignment.Center).size(48.dp))
}
if (showScrollToTop) {
SmallFloatingActionButton(
onClick = { coroutineScope.launch { listState.animateScrollToItem(0) } },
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
    onImageClick: (String) -> Unit,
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
                                onHashtagClick = onHashtagClick
                            )
                        }

            }
            StatusBarScrim(scrollBehavior, Modifier.align(Alignment.TopCenter))

        }
    }
}

@Composable
fun FullScreenImageViewer(imageUrl: String, onClose: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    offset = if (scale > 1f) offset + pan else Offset.Zero
                }
            }
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)
        )
        FilledTonalIconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp)
        ) { Icon(Icons.Rounded.Close, "Close") }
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
    onSearch: (String, Int, Boolean) -> Unit,
    onAuthorClick: (AuthorProfile) -> Unit,
    onPostClick: (PostView) -> Unit,
    onImageClick: (String) -> Unit,
    onLikeClick: (PostView) -> Unit,
    onQuoteClick: (PostView) -> Unit = {},
    onFollowToggle: (AuthorProfile) -> Unit,
        onMentionClick: (String) -> Unit = {},
        onHashtagClick: (String) -> Unit = {}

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
                        .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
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

