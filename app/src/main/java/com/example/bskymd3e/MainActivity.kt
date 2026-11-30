package com.example.bskymd3e

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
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

    var selectedProfile by remember { mutableStateOf<AuthorProfile?>(null) }
    var profilePosts by remember { mutableStateOf<List<FeedViewPost>>(emptyList()) }
    var profileCursor by remember { mutableStateOf<String?>(null) }
    var selectedThread by remember { mutableStateOf<PostView?>(null) }
    var threadReplies by remember { mutableStateOf<List<PostView>>(emptyList()) }
    var threadParents by remember { mutableStateOf<List<PostView>>(emptyList()) }
    var fullImageUrl by remember { mutableStateOf<String?>(null) }
    var backProgress by remember { mutableFloatStateOf(0f) }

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
        if (reset) { selectedProfile = author; profilePosts = emptyList(); profileCursor = null }
        try {
            if (reset) {
                selectedProfile = client.get(base + "app.bsky.actor.getProfile") {
                    header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}"); parameter("actor", author.handle)
                }.body()
            }
            val feedRes: TimelineResponse = client.get(base + "app.bsky.feed.getAuthorFeed") {
                header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}"); parameter("actor", author.handle); parameter("limit", 25)
                if (!reset && profileCursor != null) parameter("cursor", profileCursor)
            }.body()
            profilePosts = if (reset) feedRes.feed else (profilePosts + feedRes.feed).distinctBy { it.post.uri }
            profileCursor = feedRes.cursor
        } catch (_: Exception) {}
        finally { loading = false }
    }

        

     fun openThread(s: SessionResponse, post: PostView) = scope.launch {
     selectedThread = post; threadParents = emptyList(); threadReplies = emptyList()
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
            selectedThread = selectedThread?.let(upd)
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
        val hasOverlay = fullImageUrl != null || selectedThread != null || selectedProfile != null || composing

        PredictiveBackHandler(enabled = hasOverlay) { progressFlow ->
            try {
                progressFlow.collect { event -> backProgress = event.progress }
                backProgress = 0f
                when {
                    fullImageUrl != null -> fullImageUrl = null
                    selectedThread != null -> selectedThread = null
                    selectedProfile != null -> selectedProfile = null
                    composing -> composing = false
                }
            } catch (_: CancellationException) { backProgress = 0f }
        }

        Box(Modifier.fillMaxSize()) {
            FeedScreen(
                tab = tab, posts = posts, loading = loading, hasMore = cursor != null,
                onTabChange = { tab = it; loadFeed(active, it, true) },
                onLogout = { prefs.edit().clear().apply(); session = null },
                onLoadMore = { loadFeed(active, tab, false) },
                onRefresh = { loadFeed(active, tab, true) },
                onCompose = { composing = true },
                onAuthorClick = { openProfile(active, it) },
                onPostClick = { openThread(active, it) },
                onImageClick = { fullImageUrl = it },
                onLikeClick = { likePost(active, it) }
            )

            val predictiveMod = Modifier.fillMaxSize().graphicsLayer {
                val s = 1f - (backProgress * 0.12f); scaleX = s; scaleY = s; translationX = backProgress * 60f
            }.clip(RoundedCornerShape((backProgress * 32).dp))

                        AnimatedVisibility(visible = selectedProfile != null, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut(), modifier = if (selectedThread == null && fullImageUrl == null) predictiveMod else Modifier.fillMaxSize()) {
                selectedProfile?.let { prof -> ProfileScreen(prof, profilePosts, loading = loading, hasMore = profileCursor != null, onLoadMore = { openProfile(active, prof, false) }, onBack = { selectedProfile = null }, onPostClick = { openThread(active, it) }, onImageClick = { fullImageUrl = it }, onLikeClick = { likePost(active, it) }) }
            }

            AnimatedVisibility(visible = selectedThread != null, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut(), modifier = if (fullImageUrl == null) predictiveMod else Modifier.fillMaxSize()) {
                selectedThread?.let { root ->
                    ThreadScreen(threadParents, root, threadReplies, onBack = { selectedThread = null }, onAuthorClick = { openProfile(active, it) },onPostClick = { openThread(active, it) },
 onImageClick = { fullImageUrl = it }, onLikeClick = { likePost(active, it) }, onSendReply = { text ->
                        scope.launch {
                            val ref = StrongRef(root.uri, root.cid)
                            client.post(base + "com.atproto.repo.createRecord") {
                                header(HttpHeaders.Authorization, "Bearer ${active.accessJwt}"); contentType(ContentType.Application.Json)
                                setBody(CreateRecordRequest(active.did, "app.bsky.feed.post", NewPostRecord(text = text, createdAt = Instant.now().toString(), reply = ReplyRef(ref, ref))))
                            }
                            openThread(active, root)
                        }
                    })
                }
            }

            AnimatedVisibility(visible = fullImageUrl != null, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut() + scaleOut(targetScale = 0.92f), modifier = predictiveMod) {
                fullImageUrl?.let { FullScreenImageViewer(it, onClose = { fullImageUrl = null }) }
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
        }
    }
}
