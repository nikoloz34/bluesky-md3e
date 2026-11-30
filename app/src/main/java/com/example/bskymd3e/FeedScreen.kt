package com.example.bskymd3e

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import coil3.compose.AsyncImage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    prof: AuthorProfile,
    posts: List<FeedViewPost>,
    loading: Boolean,
    hasMore: Boolean,
    onLoadMore: () -> Unit,
    onBack: () -> Unit,
    onPostClick: (PostView) -> Unit,
    onImageClick: (String) -> Unit,
    onLikeClick: (PostView) -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                modifier = Modifier.graphicsLayer { alpha = 1f - scrollBehavior.state.collapsedFraction },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent),
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                title = { Text(prof.displayName?.ifBlank { prof.handle } ?: prof.handle, maxLines = 1) }
            )
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.fillMaxSize(),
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
                    PostCard(item.post, onAuthorClick = {}, onPostClick = { onPostClick(item.post) }, onImageClick = onImageClick, onLikeClick = { onLikeClick(item.post) })
                }
            }
            StatusBarScrim(scrollBehavior.state.collapsedFraction, Modifier.align(Alignment.TopCenter))
             HorizontalFloatingToolbar(
                expanded = true,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
                floatingActionButton = { FloatingToolbarDefaults.VibrantFloatingActionButton(onClick = onCompose) { Icon(Icons.Rounded.Edit, "Post") } }
            ) { IconButton(onClick = onRefresh) { Icon(Icons.Rounded.Refresh, "Refresh") } }
        }
    }
}

@Composable
fun StatusBarScrim(collapsedFraction: Float, modifier: Modifier = Modifier) {
    val alpha = collapsedFraction * 0.88f
    if (alpha > 0f) {
        val bg = MaterialTheme.colorScheme.background
        Box(
            modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(Brush.verticalGradient(listOf(bg.copy(alpha = alpha), Color.Transparent)))
        )
    }
}
       }
    }
}

@Composable
fun PostCard(post: PostView, parentPost: PostView? = null, onAuthorClick: () -> Unit, onPostClick: () -> Unit, onImageClick: (String) -> Unit, onLikeClick: () -> Unit) {
    ElevatedCard(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().clickable { onPostClick() }) {
        Column(Modifier.padding(16.dp)) {
            if (parentPost != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            text = "↳ Replying to ${parentPost.author.displayName?.ifBlank { parentPost.author.handle } ?: parentPost.author.handle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (parentPost.record.text.isNotBlank()) {
                            Text(parentPost.record.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onAuthorClick() }) {
                AsyncImage(model = post.author.avatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(CircleShape))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(post.author.displayName?.ifBlank { post.author.handle } ?: post.author.handle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("@${post.author.handle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (post.record.text.isNotBlank()) { Spacer(Modifier.height(10.dp)); Text(post.record.text, style = MaterialTheme.typography.bodyLarge) }

            val activeEmbed = post.embed?.media ?: post.embed
            activeEmbed?.images?.firstOrNull()?.let { img ->
                Spacer(Modifier.height(10.dp))
                AsyncImage(
                    model = img.thumb,
                    contentDescription = img.alt,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).clip(RoundedCornerShape(16.dp)).clickable { onImageClick(img.fullsize.ifBlank { img.thumb }) }
                )
            }
            activeEmbed?.playlist?.let { hlsUrl ->
                Spacer(Modifier.height(10.dp))
                InlineVideoPlayer(playlistUrl = hlsUrl, thumbnailUrl = activeEmbed.thumbnail)
            }
            activeEmbed?.external?.let { ext ->
                if (ext.uri.contains(".mp4") || ext.uri.contains("tenor.com")) {
                    Spacer(Modifier.height(10.dp))
                    InlineVideoPlayer(playlistUrl = ext.uri, thumbnailUrl = ext.thumb, isGif = true)
                } else if (ext.thumb != null) {
                    Spacer(Modifier.height(10.dp))
                    AsyncImage(
                        model = ext.thumb,
                        contentDescription = ext.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(16.dp)).clickable { onImageClick(ext.thumb) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, null, Modifier.size(18.dp))
                    Text(" ${post.replyCount}", style = MaterialTheme.typography.labelMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Repeat, null, Modifier.size(18.dp))
                    Text(" ${post.repostCount}", style = MaterialTheme.typography.labelMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onLikeClick() }) {
                    val liked = post.viewer?.like != null
                    Icon(if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, Modifier.size(18.dp), tint = if (liked) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                    Text(" ${post.likeCount}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun InlineVideoPlayer(playlistUrl: String, thumbnailUrl: String?, isGif: Boolean = false) {
    val ctx = LocalContext.current
    var playing by remember { mutableStateOf(isGif) }

    if (!playing) {
        Box(
            Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(16.dp)).background(Color.Black).clickable { playing = true },
            contentAlignment = Alignment.Center
) {
if (thumbnailUrl != null) {
AsyncImage(model = thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
}
FilledTonalIconButton(onClick = { playing = true }, modifier = Modifier.size(52.dp)) {
Icon(Icons.Rounded.PlayArrow, "Play Video", modifier = Modifier.size(32.dp))
}
}
} else {
val exoPlayer = remember(playlistUrl) {
ExoPlayer.Builder(ctx).build().apply {
setMediaItem(MediaItem.fromUri(playlistUrl))
repeatMode = if (isGif) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
volume = if (isGif) 0f else 1f
prepare()
playWhenReady = true
}
}
DisposableEffect(exoPlayer) { onDispose { exoPlayer.release() } }
AndroidView(
factory = {
PlayerView(it).apply {
player = exoPlayer
useController = !isGif
layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 650)
}
},
modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(16.dp))
)
}
}
