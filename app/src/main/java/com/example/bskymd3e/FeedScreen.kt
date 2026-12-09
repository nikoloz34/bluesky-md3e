package com.example.bskymd3e

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import kotlinx.coroutines.launch
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale


@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FeedScreen(
    tab: Int,
    posts: List<FeedViewPost>,
    loading: Boolean,
    hasMore: Boolean,
    listState: LazyListState = rememberLazyListState(),
    onTabChange: (Int) -> Unit,
    onSearchClick: () -> Unit = {},
    onProfileClick: () -> Unit = {},
    onLogout: () -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onCompose: () -> Unit,
    onAuthorClick: (AuthorProfile) -> Unit,
    onPostClick: (PostView) -> Unit,
    onImageClick: (List<String>, Int) -> Unit,
    onLikeClick: (PostView) -> Unit,
    onQuoteClick: (PostView) -> Unit = {},
    onMentionClick: (String) -> Unit = {},
    onHashtagClick: (String) -> Unit = {},
    isOfflineMode: Boolean = false,
   offlineSyncedAt: String = "",
   resolveMediaUrl: (String) -> String = { it },
 bottomBar: @Composable () -> Unit = {}
) {
    
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val coroutineScope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
        var headerHeightPx by remember { mutableFloatStateOf(0f) }
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }
    val collapse = if (headerHeightPx > 0f) (-headerOffsetPx / headerHeightPx).coerceIn(0f, 1f) else 0f
    val headerScrollConnection = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource
            ): androidx.compose.ui.geometry.Offset {
                if (headerHeightPx <= 0f) return androidx.compose.ui.geometry.Offset.Zero
                val next = (headerOffsetPx + available.y).coerceIn(-headerHeightPx, 0f)
                val consumed = next - headerOffsetPx
                headerOffsetPx = next
                return androidx.compose.ui.geometry.Offset(0f, consumed)
            }
        }
    }
    val coroutineScope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 200 }
    }

    Scaffold(
        bottomBar = bottomBar,
        modifier = Modifier.nestedScroll(headerScrollConnection),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .androidx.compose.ui.layout.onGloballyPositioned { headerHeightPx = it.size.height.toFloat() }
                    .graphicsLayer {
                        alpha = 1f - collapse
                        translationY = headerOffsetPx
                    }

                      .background(
                          Brush.verticalGradient(
                              0.0f to MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                              0.65f to MaterialTheme.colorScheme.background.copy(alpha = 0.68f),
                              1.0f to Color.Transparent
                          )
                      )
                      .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                      .padding(horizontal = 12.dp, vertical = 8.dp)
              ) {
                  Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                      modifier = Modifier.fillMaxWidth()
                  ) {
                      Surface(
                          shape = CircleShape,
                          color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
                          border = androidx.compose.foundation.BorderStroke(
                              1.dp,
                              MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                          ),
                          shadowElevation = 2.dp
                      ) {
                          SingleChoiceSegmentedButtonRow(
                              modifier = Modifier.padding(horizontal = 4.dp)
                          ) {
                              SegmentedButton(
                                  selected = tab == 0,
                                  onClick = { onTabChange(0) },
                                  shape = SegmentedButtonDefaults.itemShape(0, 2),
                                  colors = SegmentedButtonDefaults.colors(
                                      inactiveContainerColor = Color.Transparent
                                  )
                              ) { Text("Following") }
                              SegmentedButton(
                                  selected = tab == 1,
                                  onClick = { onTabChange(1) },
                                  shape = SegmentedButtonDefaults.itemShape(1, 2),
                                  colors = SegmentedButtonDefaults.colors(
                                      inactiveContainerColor = Color.Transparent
                                  )
                              ) { Text("Discover") }
                          }
                      }

                      Surface(
                          shape = CircleShape,
                          color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.95f),
                          border = androidx.compose.foundation.BorderStroke(
                              1.dp,
                              MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                          ),
                          shadowElevation = 2.dp
                      ) {
                          IconButton(onClick = onLogout) {
                              Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Logout")
                          }
                      }
                  }
              }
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
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 4.dp,
                        bottom = innerPadding.calculateBottomPadding() + 96.dp,
                        start = 12.dp,
                        end = 12.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                     if (isOfflineMode) {
                     item(key = "offline_banner") {
                         Surface(
                             shape = RoundedCornerShape(16.dp),
                             color = MaterialTheme.colorScheme.secondaryContainer,
                             modifier = Modifier.fillMaxWidth()
                         ) {
                             Row(
                                 verticalAlignment = Alignment.CenterVertically,
                                 horizontalArrangement = Arrangement.spacedBy(10.dp),
                                 modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                             ) {
                                 Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                                 val syncedLabel = remember(offlineSyncedAt) { formatPostTimestamp(offlineSyncedAt) }
                                 Text(
                                     text = if (syncedLabel.isNotBlank()) "Offline Mode · Synced $syncedLabel ago" else "Offline Mode · Showing saved posts",
                                     style = MaterialTheme.typography.labelLarge,
                                     color = MaterialTheme.colorScheme.onSecondaryContainer
                                 )
                             }
                         }
                     }
                 }

                    itemsIndexed(posts, key = { idx, it -> "${idx}_${it.post.uri}" }, contentType = { _, _ -> "post" }) { idx, item ->

                        if (idx >= posts.size - 4 && hasMore && !loading) {
                        LaunchedEffect(idx) { onLoadMore() }
                        }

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

            StatusBarScrim(collapse, Modifier.align(Alignment.TopCenter))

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

            FloatingActionButton(
                onClick = onCompose,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(end = 16.dp, bottom = 16.dp)
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "Post")
            }
        }
    }
}
@Composable
fun StatusBarScrim(collapseFraction: Float, modifier: Modifier = Modifier) {
    val alpha = collapseFraction * 0.92f
    if (alpha > 0.01f) {
        val bg = MaterialTheme.colorScheme.background
        val topH = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 14.dp
        Box(
            modifier
                .fillMaxWidth()
                .height(topH)
                .background(Brush.verticalGradient(listOf(bg.copy(alpha = alpha), bg.copy(alpha = alpha * 0.5f), Color.Transparent)))
        )
    }
}


@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusBarScrim(scrollBehavior: TopAppBarScrollBehavior, modifier: Modifier = Modifier) {
    val alpha = scrollBehavior.state.collapsedFraction * 0.92f
    if (alpha > 0.01f) {
        val bg = MaterialTheme.colorScheme.background
        val topH = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 14.dp
        Box(
            modifier
                .fillMaxWidth()
                .height(topH)
                .background(Brush.verticalGradient(listOf(bg.copy(alpha = alpha), bg.copy(alpha = alpha * 0.5f), Color.Transparent)))
        )
    }
}

@Composable
fun RichBskyText(
    text: String,
    facets: List<Facet> = emptyList(),
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    modifier: Modifier = Modifier,
    onMentionClick: (String) -> Unit = {},
    onHashtagClick: (String) -> Unit = {}
) {
    val uriHandler = LocalUriHandler.current
    val linkColor = MaterialTheme.colorScheme.primary
    val linkStyles = remember(linkColor) {
        TextLinkStyles(style = SpanStyle(color = linkColor, fontWeight = FontWeight.Medium))
    }

    val annotated = remember(text, facets, linkColor) {
        data class SpanItem(val start: Int, val end: Int, val kind: String, val target: String)
        val spans = mutableListOf<SpanItem>()

        if (facets.isNotEmpty()) {
            val utf8 = text.toByteArray(Charsets.UTF_8)
            fun byteToChar(byteIdx: Int): Int {
                val clamped = byteIdx.coerceIn(0, utf8.size)
                return String(utf8, 0, clamped, Charsets.UTF_8).length
            }
            for (f in facets) {
                val s = byteToChar(f.index.byteStart).coerceIn(0, text.length)
                val e = byteToChar(f.index.byteEnd).coerceIn(0, text.length)
                if (e <= s) continue
                val feat = f.features.firstOrNull() ?: continue
                when {
                    feat.type.endsWith("#mention") && !feat.did.isNullOrBlank() ->
                        spans.add(SpanItem(s, e, "mention", feat.did))
                    feat.type.endsWith("#link") && !feat.uri.isNullOrBlank() ->
                        spans.add(SpanItem(s, e, "link", feat.uri))
                    feat.type.endsWith("#tag") && !feat.tag.isNullOrBlank() ->
                        spans.add(SpanItem(s, e, "tag", "#${feat.tag.removePrefix("#")}"))
                }
            }
        }

        // Regex fallback for bios (no facets) or plain-text links/mentions/hashtags
        val urlRegex = Regex("""https?://[^\s)\]]+""")
        val mentionRegex = Regex("""(?<![\w@])@[a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?(\.[a-zA-Z0-9]([a-zA-Z0-9-]*[a-zA-Z0-9])?)+""")
        val tagRegex = Regex("""(?<![\w#])#[a-zA-Z0-9_]{1,64}""")

        fun overlaps(s: Int, e: Int) = spans.any { s < it.end && e > it.start }

        for (m in urlRegex.findAll(text)) {
            val s = m.range.first; val e = m.range.last + 1
            if (!overlaps(s, e)) spans.add(SpanItem(s, e, "link", m.value))
        }
        for (m in mentionRegex.findAll(text)) {
            val s = m.range.first; val e = m.range.last + 1
            if (!overlaps(s, e)) spans.add(SpanItem(s, e, "mention", m.value.removePrefix("@")))
        }
        for (m in tagRegex.findAll(text)) {
            val s = m.range.first; val e = m.range.last + 1
            if (!overlaps(s, e)) spans.add(SpanItem(s, e, "tag", m.value))
        }

        val sorted = spans.sortedBy { it.start }
        buildAnnotatedString {
            var cursor = 0
            for (sp in sorted) {
                if (sp.start < cursor || sp.start >= text.length) continue
                val end = sp.end.coerceAtMost(text.length)
                if (sp.start > cursor) append(text.substring(cursor, sp.start))
                val label = text.substring(sp.start, end)
                val annotation = LinkAnnotation.Clickable(
                    tag = "${sp.kind}:${sp.target}",
                    styles = linkStyles
                ) {
                    when (sp.kind) {
                        "link" -> runCatching { uriHandler.openUri(sp.target) }
                        "mention" -> onMentionClick(sp.target)
                        "tag" -> onHashtagClick(sp.target)
                    }
                }
                withLink(annotation) { append(label) }
                cursor = end
            }
            if (cursor < text.length) append(text.substring(cursor))
        }
    }

    Text(
        text = annotated,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
        modifier = modifier
    )
}

fun formatPostTimestamp(iso: String, full: Boolean = false): String {
    if (iso.isBlank()) return ""
    val instant = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val zone = ZoneId.systemDefault()
    val zdt = instant.atZone(zone)
    if (full) {
        return DateTimeFormatter.ofPattern("h:mm a · MMM d, yyyy", Locale.US).format(zdt)
    }
    val now = Instant.now()
    val diff = Duration.between(instant, now)
    val mins = diff.toMinutes()
    val hours = diff.toHours()
    val days = diff.toDays()
    val currentYear = now.atZone(zone).year
    return when {
        mins < 1 -> "now"
        mins < 60 -> "${mins}m"
        hours < 24 -> "${hours}h"
        days < 7 -> "${days}d"
        zdt.year == currentYear -> DateTimeFormatter.ofPattern("MMM d", Locale.US).format(zdt)
        else -> DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US).format(zdt)
    }
}

@Composable
fun MultiImageGrid(
    images: List<EmbedImage>,
    onImageClick: (List<String>, Int) -> Unit,
) {
    if (images.isEmpty()) return
    val fullUrls = remember(images) { images.map { it.fullsize.ifBlank { it.thumb } } }

    @Composable
    fun Tile(index: Int, modifier: Modifier) {
        val img = images[index]
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .clickable { onImageClick(fullUrls, index) }
        ) {
            AsyncImage(
                model = img.thumb,
                contentDescription = img.alt,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    when (images.size) {
        1 -> {
            val img = images[0]
            val ratio = remember(img.aspectRatio) {
                val ar = img.aspectRatio
                if (ar != null && ar.width > 0 && ar.height > 0) (ar.width.toFloat() / ar.height.toFloat()).coerceIn(0.75f, 2.2f)
                else 1.5f
            }
            Tile(0, Modifier.fillMaxWidth().aspectRatio(ratio))
        }
        2 -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().height(210.dp)
            ) {
                Tile(0, Modifier.weight(1f).fillMaxHeight())
                Tile(1, Modifier.weight(1f).fillMaxHeight())
            }
        }
        3 -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().height(230.dp)
            ) {
                Tile(0, Modifier.weight(1f).fillMaxHeight())
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    Tile(1, Modifier.weight(1f).fillMaxWidth())
                    Tile(2, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
        else -> {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().height(250.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Tile(0, Modifier.weight(1f).fillMaxHeight())
                    Tile(1, Modifier.weight(1f).fillMaxHeight())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Tile(2, Modifier.weight(1f).fillMaxHeight())
                    Tile(3, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
fun PostCard(post: PostView, parentPost: PostView? = null, onAuthorClick: () -> Unit, onPostClick: () -> Unit, onImageClick: (List<String>, Int) -> Unit, onLikeClick: () -> Unit, onQuoteClick: (PostView) -> Unit = {}, showFollowButton: Boolean = false, onFollowClick: () -> Unit = {},
    repostedBy: AuthorProfile? = null,
    onRepostAuthorClick: () -> Unit = {},
    onMentionClick: (String) -> Unit = {},
    onHashtagClick: (String) -> Unit = {},
    showFullDate: Boolean = false,
    resolveMediaUrl: (String) -> String = { it }         
         
) {

    val uriHandler = LocalUriHandler.current
    val clipboardManager = LocalClipboardManager.current
val haptic = LocalHapticFeedback.current
val context = LocalContext.current
    ElevatedCard(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().clickable { onPostClick() }) {
        Column(Modifier.padding(16.dp)) {
                        if (repostedBy != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .clickable { onRepostAuthorClick() }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Reposted by ${repostedBy.displayName?.ifBlank { repostedBy.handle } ?: repostedBy.handle}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

                    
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
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onAuthorClick() }) {
            AsyncImage(model = post.author.avatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(post.author.displayName?.ifBlank { post.author.handle } ?: post.author.handle, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val relTime = remember(post.record.createdAt, post.indexedAt) {
                    formatPostTimestamp(post.record.createdAt.ifBlank { post.indexedAt }, full = false)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "@${post.author.handle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (relTime.isNotBlank()) {
                        Text(
                            " · $relTime",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
             }
            if (showFollowButton) {
                FilledTonalButton(
                    onClick = onFollowClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("+ Follow", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

                        if (post.record.text.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                RichBskyText(
                    text = post.record.text,
                    facets = post.record.facets,
                    style = MaterialTheme.typography.bodyLarge,
                    onMentionClick = onMentionClick,
                    onHashtagClick = onHashtagClick
                )
            }


            val activeEmbed = post.embed?.media ?: post.embed
            val postImages = activeEmbed?.images.orEmpty()
            if (postImages.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                MultiImageGrid(images = postImages, onImageClick = onImageClick)
            }


            activeEmbed?.playlist?.let { hlsUrl ->
                Spacer(Modifier.height(10.dp))
                InlineVideoPlayer(playlistUrl = resolveMediaUrl(hlsUrl), thumbnailUrl = activeEmbed.thumbnail)
            }
            activeEmbed?.external?.let { ext ->
                if (ext.uri.contains(".mp4") || ext.uri.contains("tenor.com")) {
                    Spacer(Modifier.height(10.dp))
                    InlineVideoPlayer(playlistUrl = resolveMediaUrl(ext.uri), thumbnailUrl = ext.thumb, isGif = true)
                } else {
                    Spacer(Modifier.height(10.dp))
                    val domain = remember(ext.uri) {
                        ext.uri.substringAfter("://").substringBefore("/").removePrefix("www.")
                    }
                                            Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (ext.uri.isNotBlank()) runCatching { uriHandler.openUri(ext.uri) }
                                },
                                onLongClick = {
                                    if (ext.uri.isNotBlank()) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        clipboardManager.setText(AnnotatedString(ext.uri))
                                        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
                                        Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                                
                            }
                                    }
                                    }
                            )
                    ) {

                                Column {
                                if (ext.thumb != null) {
                                AsyncImage(
                                    model = ext.thumb,
                                    contentDescription = ext.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                )
                            }

                            Column(Modifier.padding(12.dp)) {
                                if (domain.isNotBlank()) {
                                    Text(
                                        text = domain,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (ext.title.isNotBlank()) {
                                    Text(
                                        text = ext.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        val quoted = post.embed?.record?.actual()
        if (quoted != null && quoted.author != null && quoted.value != null) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        quoted.toPostView()?.let { onQuoteClick(it) }
                    }
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (quoted.author.avatar != null) {
                            AsyncImage(
                                model = quoted.author.avatar,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(18.dp).clip(CircleShape)
                            )
                        }
                        Text(
                            text = quoted.author.displayName?.ifBlank { quoted.author.handle } ?: quoted.author.handle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val qTime = remember(quoted.value.createdAt) { formatPostTimestamp(quoted.value.createdAt, full = false) }
                        Text(
                            text = if (qTime.isNotBlank()) "@${quoted.author.handle} · $qTime" else "@${quoted.author.handle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                    }
                                        if (quoted.value.text.isNotBlank()) {
                        RichBskyText(
                            text = quoted.value.text,
                            facets = quoted.value.facets,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                            onMentionClick = onMentionClick,
                            onHashtagClick = onHashtagClick
                        )
                    }

                    val qImages = quoted.embeds.firstOrNull()?.let { it.media ?: it }?.images.orEmpty()
                    if (qImages.isNotEmpty()) {
                        MultiImageGrid(images = qImages, onImageClick = onImageClick)
                    }


                }
            }
        }
            if (showFullDate) {
                val fullTime = remember(post.record.createdAt, post.indexedAt) {
                    formatPostTimestamp(post.record.createdAt.ifBlank { post.indexedAt }, full = true)
                }
                if (fullTime.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = fullTime,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLikeClick() }) {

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
