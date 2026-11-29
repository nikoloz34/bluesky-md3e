package com.example.bskymd3e

import kotlinx.serialization.Serializable

@Serializable data class LoginRequest(val identifier: String, val password: String)
@Serializable data class SessionResponse(val accessJwt: String, val did: String, val handle: String)
@Serializable data class TimelineResponse(val feed: List<FeedViewPost> = emptyList())
@Serializable data class FeedViewPost(val post: PostView)

@Serializable data class PostView(
    val uri: String,
    val author: AuthorProfile,
    val record: PostRecord,
    val likeCount: Int = 0,
    val repostCount: Int = 0
)

@Serializable data class AuthorProfile(
    val handle: String,
    val displayName: String? = null,
    val avatar: String? = null
)

@Serializable data class PostRecord(val text: String = "", val createdAt: String = "")

@Serializable data class CreateRecordRequest(
    val repo: String,
    val collection: String = "app.bsky.feed.post",
    val record: NewPostRecord
)

@Serializable data class NewPostRecord(
    val `$type`: String = "app.bsky.feed.post",
    val text: String,
    val createdAt: String
)
package com.example.bskymd3e

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
            MaterialExpressiveTheme(
                colorScheme = colors,
                motionScheme = MotionScheme.expressive()
            ) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    BskyApp()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BskyApp() {
    val scope = rememberCoroutineScope()
    val client = remember {
        HttpClient(Android) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; encodeDefaults = true }) }
        }
    }
    var session by remember { mutableStateOf<SessionResponse?>(null) }
    var handle by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var posts by remember { mutableStateOf<List<FeedViewPost>>(emptyList()) }
    var composing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    fun refresh(s: SessionResponse) = scope.launch {
        loading = true; error = null
        try {
            val res: TimelineResponse = client.get("https://bsky.social") {
                header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                parameter("limit", 30)
            }.body()
            posts = res.feed
        } catch (e: Exception) { error = e.localizedMessage }
        finally { loading = false }
    }

    if (session == null) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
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
                            val res: SessionResponse = client.post("https://bsky.social") {
                                contentType(ContentType.Application.Json)
                                setBody(LoginRequest(handle.trim().removePrefix("@"), password.trim()))
                            }.body()
                            session = res; refresh(res)
                        } catch (e: Exception) { error = "Login failed" }
                        finally { loading = false }
                    }
                },
                enabled = !loading && handle.isNotBlank() && password.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (loading) LoadingIndicator(Modifier.size(24.dp)) else Text("Sign In")
            }
        }
    } else {
        val active = session!!
        BackHandler(enabled = composing) { composing = false }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 12.dp,
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp,
                    start = 12.dp, end = 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Following", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        if (loading) LoadingIndicator(Modifier.size(28.dp))
                    }
                }
                items(posts, key = { it.post.uri }) { PostCard(it.post) }
            }
            HorizontalFloatingToolbar(
                expanded = true,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
                floatingActionButton = {
                    FloatingToolbarDefaults.VibrantFloatingActionButton(onClick = { composing = true }) {
                        Icon(Icons.Rounded.Edit, "New Post")
                    }
                }
            ) {
                IconButton(onClick = { refresh(active) }) { Icon(Icons.Rounded.Refresh, "Refresh") }
            }
            if (composing) {
                ModalBottomSheet(onDismissRequest = { composing = false }) {
                    Column(Modifier.fillMaxWidth().padding(20.dp).navigationBarsPadding()) {
                        OutlinedTextField(draft, { if (it.length <= 300) draft = it }, placeholder = { Text("What's up?") }, modifier = Modifier.fillMaxWidth().height(130.dp))
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${300 - draft.length}")
                            Button(
                                onClick = {
                                    scope.launch {
                                        client.post("https://bsky.social") {
                                            header(HttpHeaders.Authorization, "Bearer ${active.accessJwt}")
                                            contentType(ContentType.Application.Json)
                                            setBody(CreateRecordRequest(active.did, record = NewPostRecord(text = draft, createdAt = Instant.now().toString())))
                                        }
                                        draft = ""; composing = false; refresh(active)
                                    }
                                },
                                enabled = draft.isNotBlank()
                            ) { Text("Post") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PostCard(post: PostView) {
    ElevatedCard(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(model = post.author.avatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(40.dp).clip(CircleShape))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(post.author.displayName?.ifBlank { post.author.handle } ?: post.author.handle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text("@${post.author.handle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (post.record.text.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(post.record.text, style = MaterialTheme.typography.bodyLarge)
            }
Spacer(Modifier.height(12.dp))
Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
Row(verticalAlignment = Alignment.CenterVertically) {
Icon(Icons.Rounded.Repeat, null, Modifier.size(18.dp))
Text(" ${post.repostCount}", style = MaterialTheme.typography.labelMedium)
}
Row(verticalAlignment = Alignment.CenterVertically) {
Icon(Icons.Rounded.FavoriteBorder, null, Modifier.size(18.dp))
Text(" ${post.likeCount}", style = MaterialTheme.typography.labelMedium)
}
}
}
}
}
