package com.example.bskymd3e

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Environment
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.engine.android.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.Instant

sealed interface Route {
    data object Feed : Route
    data class Profile(val author: AuthorProfile) : Route
    data class Thread(val post: PostView) : Route
    data class Image(val url: String) : Route
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
                val crashFile = File(filesDir, "last_crash.txt")
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val trace = "${Instant.now()}\n${throwable.stackTraceToString()}"
            runCatching { crashFile.writeText(trace) }
            runCatching {
                val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                File(dl, "bsky_crash_log.txt").writeText(trace)
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }

        setContent {
            val ctx = LocalContext.current
            val dark = isSystemInDarkTheme()
            val colors = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                    if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
                dark -> darkColorScheme()
                else -> lightColorScheme()
            }
            MaterialTheme(colorScheme = colors) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { BskyApp() }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BskyApp() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("bsky", Context.MODE_PRIVATE) }
    val base = "https" + "://bsky.social/xrpc/"
    val scope = rememberCoroutineScope()
    val client = remember {
        HttpClient(Android) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; encodeDefaults = true }) } }
    } 
    var crashReport by remember {
        val f = File(ctx.filesDir, "last_crash.txt")
        mutableStateOf(if (f.exists()) f.readText().also { f.delete() } else null)
    }


    var session by remember {
        val jwt = prefs.getString("jwt", null); val did = prefs.getString("did", null); val h = prefs.getString("handle", null)
        mutableStateOf(if (jwt != null && did != null && h != null) SessionResponse(jwt, did, h) else null)
    }
    var handle by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var posts by remember { mutableStateOf<List<FeedViewPost>>(emptyList()) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var composing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    var backStack by remember { mutableStateOf<List<Route>>(listOf(Route.Feed)) }
    var goingBack by remember { mutableStateOf(false) }
    var backProgress by remember { mutableFloatStateOf(0f) }
 val feedListState = rememberLazyListState()
 var profileListState by remember { mutableStateOf(LazyListState()) }
 var threadListState by remember { mutableStateOf(LazyListState()) }
    var profileData by remember { mutableStateOf<AuthorProfile?>(null) }
    var profilePosts by remember { mutableStateOf<List<FeedViewPost>>(emptyList()) }
    var profileCursor by remember { mutableStateOf<String?>(null) }
    var threadParents by remember { mutableStateOf<List<PostView>>(emptyList()) }
    var threadReplies by remember { mutableStateOf<List<PostView>>(emptyList()) }

    fun push(route: Route) { goingBack = false; backProgress = 0f; backStack = backStack + route }
    fun pop() {
        if (composing) { composing = false; return }
        if (backStack.size > 1) { goingBack = true; backStack = backStack.dropLast(1) }
    }
    fun loadFeed(s: SessionResponse, feedTab: Int = tab, reset: Boolean = true) = scope.launch {
        if (loading) return@launch
        loading = true; error = null
        try {
            val endpoint = if (feedTab == 0) "app.bsky.feed.getTimeline" else "app.bsky.feed.getFeed"
            val res: TimelineResponse = client.get(base + endpoint) {
                header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                if (feedTab == 1) parameter("feed", "at" + "://did:plc:z72i7hdynmk6r22z27h6tvur/app.bsky.feed.generator/whats-hot")
                parameter("limit", 25)
                if (!reset && cursor != null) parameter("cursor", cursor)
            }.body()
            posts = if (reset) res.feed else (posts + res.feed).distinctBy { it.post.uri }
            cursor = res.cursor
        } catch (e: Exception) { error = e.localizedMessage }
        finally { loading = false }
    }

    fun openProfile(s: SessionResponse, author: AuthorProfile, reset: Boolean = true) = scope.launch {
        if (loading && !reset) return@launch
        loading = true
        if (reset) {profileListState = LazyListState(); profileData = author; profilePosts = emptyList(); profileCursor = null; push(Route.Profile(author)) }
        try {
            if (reset) {
                profileData = client.get(base + "app.bsky.actor.getProfile") {
                    header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}"); parameter("actor", author.handle)
                }.body()
            }
            val feedRes: TimelineResponse = client.get(base + "app.bsky.feed.getAuthorFeed") {
                header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}"); parameter("actor", author.handle); parameter("filter", "posts_no_replies"); parameter("limit", 25)
                if (!reset && profileCursor != null) parameter("cursor", profileCursor)
            }.body()
            profilePosts = if (reset) feedRes.feed else (profilePosts + feedRes.feed).distinctBy { it.post.uri }
            profileCursor = feedRes.cursor
        } catch (_: Exception) {}
        finally { loading = false }
    }

    fun openThread(s: SessionResponse, post: PostView, pushRoute: Boolean = true) = scope.launch {
             if (pushRoute) {
        threadListState = LazyListState()
        threadParents = emptyList()
        threadReplies = emptyList()
        push(Route.Thread(post))
             }
        try {
            val res: ThreadResponse = client.get(base + "app.bsky.feed.getPostThread") {
                header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}"); parameter("uri", post.uri); parameter("depth", 2); parameter("parentHeight", 10)
            }.body()
            val chain = mutableListOf<PostView>()
            var cur = res.thread?.parent
            while (cur?.post != null) { chain.add(0, cur.post); cur = cur.parent }
            threadParents = chain
            threadReplies = res.thread?.replies?.mapNotNull { it.post } ?: emptyList()
        } catch (_: Exception) {}
    }

    fun likePost(s: SessionResponse, post: PostView) = scope.launch {
        if (post.viewer?.like != null) return@launch
        try {
            client.post(base + "com.atproto.repo.createRecord") {
                header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}"); contentType(ContentType.Application.Json)
                setBody(CreateRecordRequest(s.did, "app.bsky.feed.like", LikeRecord(subject = StrongRef(post.uri, post.cid), createdAt = Instant.now().toString())))
            }
            val upd: (PostView) -> PostView = { if (it.uri == post.uri) it.copy(likeCount = it.likeCount + 1, viewer = ViewerState("liked")) else it }
            posts = posts.map { it.copy(post = upd(it.post)) }
            profilePosts = profilePosts.map { it.copy(post = upd(it.post)) }
            threadReplies = threadReplies.map(upd)
            threadParents = threadParents.map(upd)
        } catch (_: Exception) {}
    }

    LaunchedEffect(session) { session?.let { loadFeed(it, tab, true) } }

    if (session == null) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Bluesky MD3E", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(handle, { handle = it }, label = { Text("Handle") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(password, { password = it }, label = { Text("App Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    scope.launch {
                        loading = true; error = null
                        try {
                            val res: SessionResponse = client.post(base + "com.atproto.server.createSession") {
                                contentType(ContentType.Application.Json)
                                setBody(LoginRequest(handle.trim().removePrefix("@"), password.trim()))
                            }.body()
                            prefs.edit().putString("jwt", res.accessJwt).putString("did", res.did).putString("handle", res.handle).apply()
                            session = res
                        } catch (_: Exception) { error = "Login failed" }
                        finally { loading = false }
                    }
                },
                enabled = !loading && handle.isNotBlank() && password.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) { if (loading) LoadingIndicator(Modifier.size(24.dp)) else Text("Sign In") }
        }
    } else {
        val active = session!!
        val currentRoute = backStack.last()
            LaunchedEffect(currentRoute) {
            if (currentRoute is Route.Thread) openThread(active, currentRoute.post, false)
        }

        PredictiveBackHandler(enabled = backStack.size > 1 || composing) { progressFlow ->
            try {
                progressFlow.collect { event -> backProgress = event.progress }
                pop()
                backProgress = 0f
            } catch (_: CancellationException) { backProgress = 0f }
        }

        Box(Modifier.fillMaxSize()) {
            val scaleMod = if (backProgress > 0f) Modifier.fillMaxSize().graphicsLayer {
                val s = 1f - (backProgress * 0.12f); scaleX = s; scaleY = s; translationX = backProgress * 60f
            }.clip(RoundedCornerShape((backProgress * 32).dp)) else Modifier.fillMaxSize()

                        AnimatedContent(
                targetState = currentRoute,
                modifier = scaleMod,
                transitionSpec = {
                    if (goingBack) (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { it } + fadeOut())
                    else (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                },
                label = "route_anim"
            ) { route ->
                when (route) {
                    is Route.Feed -> FeedScreen(
                        listState = feedListState,
                        tab = tab, posts = posts, loading = loading, hasMore = cursor != null,
                        onTabChange = { tab = it; loadFeed(active, it, true) },
                        onLogout = { prefs.edit().clear().apply(); session = null },
                        onLoadMore = { loadFeed(active, tab, false) },
                        onRefresh = { loadFeed(active, tab, true) },
                        onCompose = { composing = true },
                        onAuthorClick = { openProfile(active, it) },
                        onPostClick = { openThread(active, it) },
                        onImageClick = { push(Route.Image(it)) },
                        onLikeClick = { likePost(active, it) }
                    )
                    is Route.Profile -> ProfileScreen(
                        listState = profileListState,
                        prof = profileData ?: route.author, posts = profilePosts, loading = loading, hasMore = profileCursor != null,
                        onLoadMore = { openProfile(active, route.author, false) },
                        onBack = { pop() },
                        onPostClick = { openThread(active, it) },
                        onImageClick = { push(Route.Image(it)) },
                        onLikeClick = { likePost(active, it) }
                    )
                                when (val route = r) {
                is Route.Feed -> FeedScreen(
                    handle = active.handle,
                    feedTab = feedTab,
                    onTabChange = { feedTab = it; loadFeed(active, it, true) },
                    posts = if (feedTab == 0) followingPosts else discoverPosts,
                    loading = loading,
                    listState = if (feedTab == 0) followingListState else discoverListState,
                    onRefresh = { loadFeed(active, feedTab, true) },
                    onLoadMore = { loadFeed(active, feedTab, false) },
                    onLike = { likePost(active, it) },
                    onPostClick = { openThread(active, it) },
                    onAuthorClick = { openProfile(active, it) },
                    onImageClick = { push(Route.Image(it)) },
                    onCompose = { composing = true },
                    onLogout = {
                        prefs.edit().clear().apply()
                        session = null
                        followingPosts = emptyList()
                        discoverPosts = emptyList()
                        backStack = listOf(Route.Feed)
                    }
                )
                is Route.Profile -> ProfileScreen(
                    profile = profileData,
                    posts = profilePosts,
                    loading = profileLoading,
                    listState = profileListState,
                    onBack = { pop() },
                    onLike = { likePost(active, it) },
                    onPostClick = { openThread(active, it) },
                    onAuthorClick = { openProfile(active, it) },
                    onImageClick = { push(Route.Image(it)) }
                )
                is Route.Thread -> ThreadScreen(
                    rootPost = route.post,
                    parents = threadParents,
                    replies = threadReplies,
                    listState = threadListState,
                    onBack = { pop() },
                    onLike = { likePost(active, it) },
                    onPostClick = { openThread(active, it) },
                    onAuthorClick = { openProfile(active, it) },
                    onImageClick = { push(Route.Image(it)) },
                    onSendReply = { text ->
                        scope.launch {
                            val rootPost = threadParents.firstOrNull() ?: route.post
                            val rootRef = StrongRef(rootPost.uri, rootPost.cid)
                            val parentRef = StrongRef(route.post.uri, route.post.cid)
                            client.post(base + "com.atproto.repo.createRecord") {
                                header(HttpHeaders.Authorization, "Bearer ${active.accessJwt}")
                                contentType(ContentType.Application.Json)
                                setBody(
                                    CreateRecordRequest(
                                        active.did,
                                        "app.bsky.feed.post",
                                        NewPostRecord(
                                            text = text,
                                            createdAt = Instant.now().toString(),
                                            reply = ReplyRef(rootRef, parentRef)
                                        )
                                    )
                                )
                            }
                            openThread(active, route.post, false)
                        }
                    }
                )
                is Route.Image -> FullScreenImageViewer(
                    url = route.url,
                    onDismiss = { pop() }
                )
            }


            if (composing) {
                ModalBottomSheet(onDismissRequest = { composing = false }) {
                    Column(Modifier.fillMaxWidth().padding(20.dp).navigationBarsPadding()) {
                        OutlinedTextField(draft, { if (it.length <= 300) draft = it }, placeholder = { Text("What's up?") }, modifier = Modifier.fillMaxWidth().height(130.dp))
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${300 - draft.length}")
                            Button(onClick = {
                                scope.launch {
                                    client.post(base + "com.atproto.repo.createRecord") {
                                        header(HttpHeaders.Authorization, "Bearer ${active.accessJwt}"); contentType(ContentType.Application.Json)
                                        setBody(CreateRecordRequest(active.did, "app.bsky.feed.post", NewPostRecord(text = draft, createdAt = Instant.now().toString())))
                                    }
                                    draft = ""; composing = false; loadFeed(active, tab, true)
                                }
                            }, enabled = draft.isNotBlank()) { Text("Post") }
                        }
                    }
                }
            }

            crashReport?.let { log ->
                AlertDialog(
                    onDismissRequest = { crashReport = null },
                    title = { Text("Previous Crash Log Saved") },
                    text = {
                        Column(Modifier.heightIn(max = 300.dp)) {
                            Text("Saved to Downloads/bsky_crash_log.txt:", style = MaterialTheme.typography.labelMedium)
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(value = log, onValueChange = {}, readOnly = true, textStyle = MaterialTheme.typography.bodySmall)
                        }
                    },
                    confirmButton = { TextButton(onClick = { crashReport = null }) { Text("Close") } }
                )
            }
        }
    }
}
