package com.example.bskymd3e

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.engine.android.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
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
        val jwt = prefs.getString("jwt", null)
        val did = prefs.getString("did", null)
        val h = prefs.getString("handle", null)
        mutableStateOf(if (jwt != null && did != null && h != null) SessionResponse(jwt, did, h) else null)
    }
    var handle by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) } // 0 = Following, 1 = Discover
    var posts by remember { mutableStateOf<List<FeedViewPost>>(emptyList()) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var composing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var selectedProfile by remember { mutableStateOf<AuthorProfile?>(null) }
    var profilePosts by remember { mutableStateOf<List<FeedViewPost>>(emptyList()) }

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

    fun openProfile(s: SessionResponse, author: AuthorProfile) = scope.launch {
        selectedProfile = author; profilePosts = emptyList()
        try {
            selectedProfile = client.get(base + "app.bsky.actor.getProfile") {
                header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                parameter("actor", author.handle)
            }.body()
            val feedRes: TimelineResponse = client.get(base + "app.bsky.feed.getAuthorFeed") {
                header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                parameter("actor", author.handle); parameter("limit", 20)
            }.body()
            profilePosts = feedRes.feed
        } catch (_: Exception) {}
    }

    fun likePost(s: SessionResponse, post: PostView) = scope.launch {
        if (post.viewer?.like != null) return@launch
        try {
            client.post(base + "com.atproto.repo.createRecord") {
                header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                contentType(ContentType.Application.Json)
                setBody(CreateRecordRequest(s.did, "app.bsky.feed.like", LikeRecord(subject = StrongRef(post.uri, post.cid), createdAt = Instant.now().toString())))
            }
            posts = posts.map { if (it.post.uri == post.uri) it.copy(post = post.copy(likeCount = post.likeCount + 1, viewer = ViewerState("liked"))) else it }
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
        BackHandler(enabled = selectedProfile != null || composing) { selectedProfile = null; composing = false }

        if (selectedProfile != null) {
            val prof = selectedProfile!!
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp, bottom = 32.dp, start = 12.dp, end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Column(Modifier.padding(8.dp)) {
                        IconButton(onClick = { selectedProfile = null }) { Icon(Icons.Rounded.ArrowBack, "Back") }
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
itemsIndexed(profilePosts) { _, item -> PostCard(item.post, onAuthorClick = {}, onLikeClick = { likePost(active, item.post) }) }
}
} else {
Box(Modifier.fillMaxSize()) {
LazyColumn(
Modifier.fillMaxSize(),
contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp, start = 12.dp, end = 12.dp),
verticalArrangement = Arrangement.spacedBy(10.dp)
) {
item {
Row(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
SingleChoiceSegmentedButtonRow {
SegmentedButton(selected = tab == 0, onClick = { tab = 0; loadFeed(active, 0, true) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Following") }
SegmentedButton(selected = tab == 1, onClick = { tab = 1; loadFeed(active, 1, true) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("Discover") }
}
if (loading) LoadingIndicator(Modifier.size(28.dp))
else IconButton(onClick = { prefs.edit().clear().apply(); session = null }) { Icon(Icons.AutoMirrored.Rounded.Logout, "Logout") }
}
}
itemsIndexed(posts, key = { _, it -> it.post.uri }) { idx, item ->
if (idx >= posts.size - 4 && cursor != null && !loading) loadFeed(active, tab, false)
PostCard(item.post, onAuthorClick = { openProfile(active, item.post.author) }, onLikeClick = { likePost(active, item.post) })
}
}
HorizontalFloatingToolbar(
expanded = true,
modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
floatingActionButton = { FloatingToolbarDefaults.VibrantFloatingActionButton(onClick = { composing = true }) { Icon(Icons.Rounded.Edit, "Post") } }
) { IconButton(onClick = { loadFeed(active, tab, true) }) { Icon(Icons.Rounded.Refresh, "Refresh") } }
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
header(HttpHeaders.Authorization, "Bearer ${active.accessJwt}")
contentType(ContentType.Application.Json)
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
}
@Composable
fun PostCard(post: PostView, onAuthorClick: () -> Unit, onLikeClick: () -> Unit) {
ElevatedCard(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
Column(Modifier.padding(16.dp)) {
Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onAuthorClick() }) {
AsyncImage(model = post.author.avatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(CircleShape))
Spacer(Modifier.width(12.dp))
Column {
Text(post.author.displayName?.ifBlank { post.author.handle } ?: post.author.handle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
Text("@${post.author.handle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
}
if (post.record.text.isNotBlank()) { Spacer(Modifier.height(10.dp)); Text(post.record.text, style = MaterialTheme.typography.bodyLarge) }
post.embed?.images?.firstOrNull()?.let { img ->
Spacer(Modifier.height(10.dp))
AsyncImage(model = img.thumb, contentDescription = img.alt, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(16.dp)))
}
Spacer(Modifier.height(10.dp))
Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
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
