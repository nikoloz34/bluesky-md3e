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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    prof: AuthorProfile,
    posts: List<FeedViewPost>,
    loading: Boolean,
    hasMore: Boolean,
    listState: LazyListState = rememberLazyListState(),
    onLoadMore: () -> Unit,
    onBack: () -> Unit,
    onPostClick: (PostView) -> Unit,
    onImageClick: (String) -> Unit,
    onLikeClick: (PostView) -> Unit,
    onQuoteClick: (PostView) -> Unit = {}
) {
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                modifier = Modifier.background(MaterialTheme.colorScheme.background.copy(alpha = (1f - scrollBehavior.state.collapsedFraction) * 0.94f)).graphicsLayer { alpha = 1f - scrollBehavior.state.collapsedFraction },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                title = { Text(prof.displayName?.ifBlank { prof.handle } ?: prof.handle, maxLines = 1) }
            )
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
    modifier = Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentPadding = PaddingValues(top = innerPadding.calculateTopPadding() + 4.dp, bottom = 32.dp, start = 12.dp, end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Column(Modifier.padding(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(model = prof.avatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp).clip(CircleShape))
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(prof.displayName ?: prof.handle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("@${prof.handle}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${prof.followersCount} followers · ${prof.followsCount} following", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        prof.description?.let { Text(it, modifier = Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium) }
                    }
                }
                itemsIndexed(posts, key = { _, it -> it.post.uri }) { idx, item ->
                    if (idx >= posts.size - 4 && hasMore && !loading) onLoadMore()
                    PostCard(item.post, onAuthorClick = {}, onPostClick = { onPostClick(item.post) }, onImageClick = onImageClick, onLikeClick = { onLikeClick(item.post) }, onQuoteClick = onQuoteClick)
                }
            }
            StatusBarScrim(scrollBehavior.state.collapsedFraction, Modifier.align(Alignment.TopCenter))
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
    onQuoteClick: (PostView) -> Unit = {}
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
                    PostCard(rootPost, parentPost = null, onAuthorClick = { onAuthorClick(rootPost.author) }, onPostClick = {}, onImageClick = onImageClick, onLikeClick = { onLikeClick(rootPost) }, onQuoteClick = onQuoteClick
                             )
                }
                item { Text("Replies (${replies.size})", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) }
                items(replies, key = { it.uri }) { rep ->
                    PostCard(rep, onAuthorClick = { onAuthorClick(rep.author) }, onPostClick = { onPostClick(rep) }, onImageClick = onImageClick, onLikeClick = { onLikeClick(rep) }, onQuoteClick = onQuoteClick)

                }
            }
            StatusBarScrim(scrollBehavior.state.collapsedFraction, Modifier.align(Alignment.TopCenter))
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
