package com.example.bskymd3e

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Environment
import java.io.File
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.Instant
import io.ktor.client.plugins.HttpTimeout

sealed interface Route {
    data object Feed : Route
    data object OfflineHub : Route
    data class Profile(val author: AuthorProfile) : Route
    data class Thread(val post: PostView) : Route
    data class Image(val urls: List<String>, val initialIndex: Int = 0) : Route
    data class Follows(val actor: AuthorProfile, val initialTab: Int) : Route
    data class Search(val initialQuery: String = "") : Route

}
private fun applyLikeAll(
    targetUri: String,
    newCount: Int,
    likeUri: String?,
    posts: List<FeedViewPost>,
    profilePosts: List<FeedViewPost>,
    threadParents: List<PostView>,
    threadReplies: List<PostView>,
    activeThreadRoot: PostView?,
    onResult: (List<FeedViewPost>, List<FeedViewPost>, List<PostView>, List<PostView>, PostView?) -> Unit
) {
    val updPost: (PostView) -> PostView = { p ->
        if (p.uri != targetUri) p
        else p.copy(likeCount = newCount, viewer = (p.viewer ?: ViewerState()).copy(like = likeUri))
    }
    onResult(
        posts.map { it.copy(post = updPost(it.post)) },
        profilePosts.map { it.copy(post = updPost(it.post)) },
        threadParents.map { updPost(it) },
        threadReplies.map { updPost(it) },
        activeThreadRoot?.let { updPost(it) }
    )
}



class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
             val isNight = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
     enableEdgeToEdge(
         statusBarStyle = if (isNight) {
             androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
         } else {
             androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
         }
     )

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
    val offlineManager = remember { OfflineManager(ctx) }
    val offlineBundle by offlineManager.bundle.collectAsState()
    val offlineStatus by offlineManager.status.collectAsState()
    val offlineSettings by offlineManager.settings.collectAsState()
    var isOfflineMode by remember { mutableStateOf(false) }
    val base = "https" + "://bsky.social/xrpc/"
    val scope = rememberCoroutineScope()
        val client = remember {
        HttpClient(Android) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; encodeDefaults = true }) }
            install(HttpTimeout) { requestTimeoutMillis = 12_000; connectTimeoutMillis = 8_000 }
        }
    }

    var crashReport by remember {
        val f = File(ctx.filesDir, "last_crash.txt")
        mutableStateOf(if (f.exists()) f.readText().also { f.delete() } else null)
    }


        var session by remember {
        val jwt = prefs.getString("jwt", null)
        val did = prefs.getString("did", null)
        val handle = prefs.getString("handle", null)
        val refresh = prefs.getString("refresh", "") ?: ""
        mutableStateOf(if (jwt != null && did != null && handle != null) SessionResponse(jwt, did, handle, refresh) else null)
    }
    var handle by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var posts by remember { mutableStateOf<List<FeedViewPost>>(emptyList()) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var composing by remember { mutableStateOf(false) }
    var backStack by remember { mutableStateOf<List<Route>>(listOf(Route.Feed)) }
    var goingBack by remember { mutableStateOf(false) }
    var backProgress by remember { mutableFloatStateOf(0f) }
 val feedListState = rememberLazyListState()
 val offlineListState = rememberLazyListState()
var offlineFeedTab by remember { mutableIntStateOf(0) }
 var profileListState by remember { mutableStateOf(LazyListState()) }
 var threadListState by remember { mutableStateOf(LazyListState()) }
 var profileData by remember { mutableStateOf<AuthorProfile?>(null) }
var profilePosts by remember { mutableStateOf<List<FeedViewPost>>(emptyList()) }
 var profileCursor by remember { mutableStateOf<String?>(null) }
        
            data class ProfileTabData(
        val posts: List<FeedViewPost> = emptyList(),
        val cursor: String? = null
    )
    data class ProfileCacheEntry(
        val profile: AuthorProfile,
        val selectedTab: Int = 0,
        val tabs: Map<Int, ProfileTabData> = emptyMap(),
        val listState: LazyListState,
        val pageListStates: List<LazyListState> = List(4) { LazyListState() },
        val headerOffsetState: MutableFloatState = mutableFloatStateOf(0f)
    )

    var profileCache by remember { mutableStateOf<Map<String, ProfileCacheEntry>>(emptyMap()) }
    var threadParents by remember { mutableStateOf<List<PostView>>(emptyList()) }
    var threadReplies by remember { mutableStateOf<List<PostView>>(emptyList()) }
    var activeThreadRoot by remember { mutableStateOf<PostView?>(null) }
    var wasGestureBack by remember { mutableStateOf(false) }
    var followersList by remember { mutableStateOf<List<AuthorProfile>>(emptyList()) }
    var followingList by remember { mutableStateOf<List<AuthorProfile>>(emptyList()) }
    var searchPosts by remember { mutableStateOf<List<PostView>>(emptyList()) }
    var searchActors by remember { mutableStateOf<List<AuthorProfile>>(emptyList()) }
    var searchPostsCursor by remember { mutableStateOf<String?>(null) }
    var searchActorsCursor by remember { mutableStateOf<String?>(null) }
    var followersCursor by remember { mutableStateOf<String?>(null) }
    var followingCursor by remember { mutableStateOf<String?>(null) }
    var followersListState by remember { mutableStateOf(LazyListState()) }
    var followingListState by remember { mutableStateOf(LazyListState()) }


    fun push(route: Route) { goingBack = false; backProgress = 0f; backStack = backStack + route }
    fun pop() {
        if (composing) { composing = false; return }
        if (backStack.size > 1) { goingBack = true; backStack = backStack.dropLast(1) }
    }
    
            suspend fun refreshAuth(s: SessionResponse): SessionResponse? {
        if (s.refreshJwt.isBlank()) {
            prefs.edit().clear().apply()
            session = null
            return null
        }
        return try {
            val fresh: SessionResponse = client.post(base + "com.atproto.server.refreshSession") {
                header(HttpHeaders.Authorization, "Bearer ${s.refreshJwt}")
            }.body()
            prefs.edit().putString("jwt", fresh.accessJwt).putString("did", fresh.did).putString("handle", fresh.handle).putString("refresh", fresh.refreshJwt).apply()
            session = fresh
            fresh
                } catch (e: io.ktor.client.plugins.ClientRequestException) {
            if (e.response.status.value in listOf(400, 401)) {
                prefs.edit().clear().apply()
                session = null
            }
            null
        } catch (_: Exception) {
            // Network offline / timeout: keep saved session so Offline Mode works!
            null
        }

    }

    fun loadFeed(s: SessionResponse, feedTab: Int = tab, reset: Boolean = true, canRefresh: Boolean = true): kotlinx.coroutines.Job = scope.launch {
        if (loading && !reset) return@launch
            if (!offlineManager.isOnline()) {
            val saved = if (feedTab == 0) offlineBundle.followingPosts else offlineBundle.discoverPosts
            posts = saved
            cursor = null
            isOfflineMode = true
            loading = false
            return@launch
        }

        loading = true; error = null
        try {
            val endpoint = if (feedTab == 0) "app.bsky.feed.getTimeline" else "app.bsky.feed.getFeed"
                val res: TimelineResponse = withContext(Dispatchers.IO) {
                client.get(base + endpoint) {
                    header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                    if (feedTab == 1) parameter("feed", "at://did:plc:z72i7hdynmk6r22z27h6tvur/app.bsky.feed.generator/whats-hot")
                    parameter("limit", 25)
                    if (!reset && cursor != null) parameter("cursor", cursor)
                }.body()
            }

            posts = if (reset) res.feed else (posts + res.feed)
            isOfflineMode = false
            cursor = res.cursor
            loading = false
        } catch (e: Exception) {
            loading = false
            if (reset && canRefresh) {
                val fresh = refreshAuth(s)
                if (fresh != null) {
                    loadFeed(fresh, feedTab, reset = true, canRefresh = false)
                    return@launch
                }
            }
                        val saved = if (feedTab == 0) offlineBundle.followingPosts else offlineBundle.discoverPosts
            if (saved.isNotEmpty()) {
                posts = saved
                cursor = null
                isOfflineMode = true
            } else {
                error = e.localizedMessage
            }

        }
    }



                var loadingProfileTab by remember { mutableStateOf<String?>(null) }

    fun openProfile(
        s: SessionResponse,
        author: AuthorProfile,
        reset: Boolean = true,
        pushRoute: Boolean = true,
        tabIdx: Int? = null
    ) = scope.launch {
        val key = author.did.ifBlank { author.handle }
        val existing = profileCache[key]
        val activeTab = tabIdx ?: existing?.selectedTab ?: 0
        val reqKey = "$key:$activeTab"

        if (pushRoute) {
            if (existing != null && !reset) {
                profileListState = existing.listState
                profileData = existing.profile
                push(Route.Profile(existing.profile))
                return@launch
            }
            val freshState = existing?.listState ?: LazyListState()
            profileListState = freshState
            profileData = existing?.profile ?: author
            val initEntry = (existing ?: ProfileCacheEntry(author, activeTab, emptyMap(), freshState)).copy(selectedTab = activeTab)
            profileCache = profileCache + (key to initEntry)
            push(Route.Profile(existing?.profile ?: author))
            kotlinx.coroutines.delay(220)
        } else if (existing != null && tabIdx != null) {
            profileCache = profileCache + (key to existing.copy(selectedTab = tabIdx))
            val cachedTab = existing.tabs[tabIdx]
            if (cachedTab != null && cachedTab.posts.isNotEmpty() && !reset) return@launch
        }

        if (loadingProfileTab == reqKey) return@launch
        loadingProfileTab = reqKey
        loading = true
        try {
            val filter = when (activeTab) {
                1 -> "posts_with_replies"
                2 -> "posts_with_media"
                3 -> "posts_with_video"
                else -> "posts_no_replies"
            }
            val (loadedProf, feedRes) = withContext(Dispatchers.IO) {
                val prof: AuthorProfile = if (reset && existing?.profile?.banner == null) {
                    client.get(base + "app.bsky.actor.getProfile") {
                        header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                        parameter("actor", author.handle.ifBlank { author.did })
                    }.body()
                } else {
                    existing?.profile ?: author
                }
                val currentCursor = if (reset) null else existing?.tabs?.get(activeTab)?.cursor
                val feed: TimelineResponse = client.get(base + "app.bsky.feed.getAuthorFeed") {
                    header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                    parameter("actor", author.handle.ifBlank { author.did })
                    parameter("filter", filter)
                    parameter("limit", 25)
                    if (!reset && currentCursor != null) parameter("cursor", currentCursor)
                }.body()
                prof to feed
            }
            val latestEntry = profileCache[key]
            val prevPosts = if (reset) emptyList() else (latestEntry?.tabs?.get(activeTab)?.posts ?: emptyList())
            val mergedPosts = if (reset) feedRes.feed else (prevPosts + feedRes.feed).distinctBy { it.post.uri }
            val activeState = latestEntry?.listState ?: profileListState
            val activePageStates = latestEntry?.pageListStates ?: List(4) { LazyListState() }
            val activeHeaderState = latestEntry?.headerOffsetState ?: mutableFloatStateOf(0f)
            val updatedTabs = (latestEntry?.tabs ?: emptyMap()) + (activeTab to ProfileTabData(mergedPosts, feedRes.cursor))
            val currentSelectedTab = latestEntry?.selectedTab ?: activeTab
            profileData = loadedProf
            val nextCache = profileCache + (key to ProfileCacheEntry(loadedProf, currentSelectedTab, updatedTabs, activeState, activePageStates, activeHeaderState))
            profileCache = if (nextCache.size > 15) nextCache.toList().takeLast(15).toMap() else nextCache
        } catch (_: Exception) {
        } finally {
            if (loadingProfileTab == reqKey) {
                loadingProfileTab = null
                loading = false
            }
        }
    }




    fun openThread(s: SessionResponse, post: PostView, pushRoute: Boolean = true) = scope.launch {
             if (pushRoute) {
        threadListState = LazyListState()
        threadParents = emptyList()
        threadReplies = emptyList()
            activeThreadRoot = post
                 
        push(Route.Thread(post))
             }
        try {
                val res: ThreadResponse = withContext(Dispatchers.IO) {
                client.get(base + "app.bsky.feed.getPostThread") {
                    header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}"); parameter("uri", post.uri); parameter("depth", 2); parameter("parentHeight", 10)
                }.body()
            }

            val chain = mutableListOf<PostView>()
            var cur = res.thread?.parent
            while (cur?.post != null) { chain.add(0, cur.post); cur = cur.parent }
            threadParents = chain
            threadReplies = res.thread?.replies?.mapNotNull { it.post } ?: emptyList()
        } catch (_: Exception) {
            offlineBundle.threads[post.uri]?.let { snap ->
                threadParents = snap.parents
                threadReplies = snap.replies
            }
        }
    }

            fun likePost(s: SessionResponse, post: PostView) = scope.launch {
        val existingLikeUri = post.viewer?.like
        val isUnliking = existingLikeUri != null
        val newCount = (post.likeCount + if (isUnliking) -1 else 1).coerceAtLeast(0)
        val optimisticUri = if (isUnliking) null else "pending"
              fun syncCacheLike(uriToSet: String?) {
            profileCache = profileCache.mapValues { (_, entry) ->
                entry.copy(tabs = entry.tabs.mapValues { (_, td) ->
                    td.copy(posts = td.posts.map {
                        if (it.post.uri != post.uri) it
                        else it.copy(post = it.post.copy(likeCount = newCount, viewer = (it.post.viewer ?: ViewerState()).copy(like = uriToSet)))
                    })
                })
            }
        }


        applyLikeAll(post.uri, newCount, optimisticUri, posts, profilePosts, threadParents, threadReplies, activeThreadRoot) { p, pp, tp, tr, atr ->
            posts = p; profilePosts = pp; threadParents = tp; threadReplies = tr; activeThreadRoot = atr
        }
     syncCacheLike(optimisticUri)

        try {
            if (isUnliking) {
                val rkey = existingLikeUri!!.substringAfterLast("/")
                client.post(base + "com.atproto.repo.deleteRecord") {
                    header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                    contentType(ContentType.Application.Json)
                    setBody(DeleteRecordRequest(repo = s.did, collection = "app.bsky.feed.like", rkey = rkey))
                }
            } else {
                val res: CreateRecordResponse = client.post(base + "com.atproto.repo.createRecord") {
                    header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                    contentType(ContentType.Application.Json)
                    setBody(
                        CreateRecordRequest(
                            s.did,
                            "app.bsky.feed.like",
                            LikeRecord(subject = StrongRef(post.uri, post.cid), createdAt = Instant.now().toString())
                        )
                    )
                }.body()
                applyLikeAll(post.uri, newCount, res.uri, posts, profilePosts, threadParents, threadReplies, activeThreadRoot) { p, pp, tp, tr, atr ->
                    posts = p; profilePosts = pp; threadParents = tp; threadReplies = tr; activeThreadRoot = atr
                }
                                syncCacheLike(res.uri)

            }
        } catch (_: Exception) {}
    }
    fun loadFollowsTab(s: SessionResponse, actorDid: String, tabIdx: Int, reset: Boolean = true) = scope.launch {
        if (loading && !reset) return@launch
        loading = true
        try {
            if (tabIdx == 0) {
                val res: FollowersResponse = client.get(base + "app.bsky.graph.getFollowers") {
                    header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                    parameter("actor", actorDid)
                    parameter("limit", 30)
                    if (!reset && followersCursor != null) parameter("cursor", followersCursor)
                }.body()
                followersList = if (reset) res.followers else followersList + res.followers
                followersCursor = res.cursor
            } else {
                val res: FollowsResponse = client.get(base + "app.bsky.graph.getFollows") {
                    header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                    parameter("actor", actorDid)
                    parameter("limit", 30)
                    if (!reset && followingCursor != null) parameter("cursor", followingCursor)
                }.body()
                followingList = if (reset) res.follows else followingList + res.follows
                followingCursor = res.cursor
            }
        } catch (_: Exception) {
        } finally {
            loading = false
        }
    }

    fun openFollows(s: SessionResponse, actor: AuthorProfile, initialTab: Int) {
        followersList = emptyList()
        followingList = emptyList()
        followersCursor = null
        followingCursor = null
        followersListState = LazyListState()
        followingListState = LazyListState()

        push(Route.Follows(actor, initialTab))
        loadFollowsTab(s, actor.did, 0, true)
        loadFollowsTab(s, actor.did, 1, true)
    }
        fun runSearch(s: SessionResponse, q: String, tabIdx: Int, reset: Boolean = true) = scope.launch {
        if (q.isBlank() || (loading && !reset)) return@launch
        loading = true
        try {
            if (tabIdx == 0) {
                val res: SearchPostsResponse = withContext(Dispatchers.IO) {
                    client.get(base + "app.bsky.feed.searchPosts") {
                        header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                        parameter("q", q)
                        parameter("limit", 25)
                        if (!reset && searchPostsCursor != null) parameter("cursor", searchPostsCursor)
                    }.body()
                }
                searchPosts = if (reset) res.posts else (searchPosts + res.posts).distinctBy { it.uri }
                searchPostsCursor = res.cursor
            } else {
                val res: SearchActorsResponse = withContext(Dispatchers.IO) {
                    client.get(base + "app.bsky.actor.searchActors") {
                        header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                        parameter("q", q)
                        parameter("limit", 25)
                        if (!reset && searchActorsCursor != null) parameter("cursor", searchActorsCursor)
                    }.body()
                }
                searchActors = if (reset) res.actors else (searchActors + res.actors).distinctBy { it.did }
                searchActorsCursor = res.cursor
            }
        } catch (_: Exception) {
        } finally {
            loading = false
        }
    }


    fun openSearch(initialQuery: String = "") {
        searchPosts = emptyList()
        searchActors = emptyList()
        searchPostsCursor = null
        searchActorsCursor = null
        push(Route.Search(initialQuery))
    }

    fun toggleFollow(s: SessionResponse, target: AuthorProfile) = scope.launch {
        val existingFollowUri = target.viewer?.following
        val isUnfollowing = existingFollowUri != null
        val optimisticUri = if (isUnfollowing) null else "pending"

        fun updateAuthor(a: AuthorProfile): AuthorProfile {
            if (a.did != target.did) return a
            val delta = if (isUnfollowing) -1 else 1
            return a.copy(
                followersCount = (a.followersCount + delta).coerceAtLeast(0),
                viewer = (a.viewer ?: ProfileViewerState()).copy(following = optimisticUri)
            )
        }

        profileData = profileData?.let { updateAuthor(it) }
        followersList = followersList.map { updateAuthor(it) }
        followingList = followingList.map { updateAuthor(it) }
        activeThreadRoot = activeThreadRoot?.let { if (it.author.did == target.did) it.copy(author = updateAuthor(it.author)) else it }
        posts = posts.map { if (it.post.author.did == target.did) it.copy(post = it.post.copy(author = updateAuthor(it.post.author))) else it }
                   profileCache = profileCache.mapValues { (_, entry) ->
            entry.copy(
                profile = updateAuthor(entry.profile),
                tabs = entry.tabs.mapValues { (_, td) ->
                    td.copy(posts = td.posts.map { if (it.post.author.did == target.did) it.copy(post = it.post.copy(author = updateAuthor(it.post.author))) else it })
                }
            )
        }



        try {
            val finalUri: String? = if (isUnfollowing) {
                val rkey = existingFollowUri!!.substringAfterLast("/")
                client.post(base + "com.atproto.repo.deleteRecord") {
                    header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                    contentType(ContentType.Application.Json)
                    setBody(DeleteRecordRequest(s.did, "app.bsky.graph.follow", rkey))
                }
                null
            } else {
                val res: CreateRecordResponse = client.post(base + "com.atproto.repo.createRecord") {
                    header(HttpHeaders.Authorization, "Bearer ${s.accessJwt}")
                    contentType(ContentType.Application.Json)
                    setBody(CreateRecordRequest(s.did, "app.bsky.graph.follow", FollowRecord(subject = target.did, createdAt = Instant.now().toString())))
                }.body()
                res.uri
            }

            fun applyFinal(a: AuthorProfile): AuthorProfile =
                if (a.did != target.did) a else a.copy(viewer = (a.viewer ?: ProfileViewerState()).copy(following = finalUri))

            profileData = profileData?.let { applyFinal(it) }
            followersList = followersList.map { applyFinal(it) }
            followingList = followingList.map { applyFinal(it) }
            activeThreadRoot = activeThreadRoot?.let { if (it.author.did == target.did) it.copy(author = applyFinal(it.author)) else it }
                                    profileCache = profileCache.mapValues { (_, entry) ->
                entry.copy(
                    profile = applyFinal(entry.profile),
                    tabs = entry.tabs.mapValues { (_, td) ->
                        td.copy(posts = td.posts.map { if (it.post.author.did == target.did) it.copy(post = it.post.copy(author = applyFinal(it.post.author))) else it })
                    }
                )
            }


            posts = posts.map { if (it.post.author.did == target.did) it.copy(post = it.post.copy(author = applyFinal(it.post.author))) else it }
        } catch (_: Exception) {}
    }


            LaunchedEffect(session?.did, tab) {
        session?.let { s ->
            loadFeed(s, tab, true)
            offlineManager.syncNow(client, base, s, manual = false)
        }
    }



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
                            prefs.edit().putString("jwt", res.accessJwt).putString("did", res.did).putString("handle", res.handle).putString("refresh", res.refreshJwt).apply()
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
                    fun isRootTab(r: Route): Boolean =
         r is Route.Feed || r is Route.Search || r is Route.OfflineHub ||
             (r is Route.Profile && r.author.did == active.did)

     val mainBottomBar: @Composable () -> Unit = {
         NavigationBar {
             NavigationBarItem(
                 selected = currentRoute is Route.Feed,
                 onClick = {
                     if (currentRoute is Route.Feed) {
                         scope.launch { feedListState.animateScrollToItem(0) }
                     } else {
                         goingBack = false
                         backProgress = 0f
                         backStack = listOf(Route.Feed)
                     }
                 },
                 icon = { Icon(Icons.Rounded.Home, contentDescription = "Home") },
                 label = { Text("Home") }
             )
             NavigationBarItem(
                 selected = currentRoute is Route.Search,
                 onClick = {
                     if (currentRoute !is Route.Search) {
                         goingBack = false
                         backProgress = 0f
                         searchPosts = emptyList()
                         searchActors = emptyList()
                         searchPostsCursor = null
                         searchActorsCursor = null
                         backStack = listOf(Route.Search(""))
                     }
                 },
                 icon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                 label = { Text("Search") }
             )
             NavigationBarItem(
                 selected = currentRoute is Route.OfflineHub,
                 onClick = {
                     if (currentRoute !is Route.OfflineHub) {
                         goingBack = false
                         backProgress = 0f
                         backStack = listOf(Route.OfflineHub)
                     }
                 },
                 icon = {
                     Icon(
                         imageVector = when {
                             offlineStatus.syncing -> Icons.Rounded.CloudSync
                             isOfflineMode || !offlineManager.isOnline() -> Icons.Rounded.CloudOff
                             offlineStatus.postCount > 0 -> Icons.Rounded.CloudDone
                             else -> Icons.Rounded.CloudDownload
                         },
                         contentDescription = "Offline Hub"
                     )
                 },
                 label = { Text("Offline") }
             )
             NavigationBarItem(
                 selected = currentRoute is Route.Profile && currentRoute.author.did == active.did,
                 onClick = {
                     val isMyProf = currentRoute is Route.Profile && currentRoute.author.did == active.did
                     if (!isMyProf) {
                         goingBack = false
                         backProgress = 0f
                         val me = AuthorProfile(did = active.did, handle = active.handle)
                         backStack = listOf(Route.Profile(me))
                         openProfile(active, me, pushRoute = false)
                     }
                 },
                 icon = { Icon(Icons.Rounded.Person, contentDescription = "Profile") },
                 label = { Text("Profile") }
             )
         }
     }


                                    LaunchedEffect(currentRoute) {
                if (currentRoute is Route.Thread) openThread(active, currentRoute.post, false)
            }

                        var wasGestureBack by remember { mutableStateOf(false) }

            PredictiveBackHandler(enabled = backStack.size > 1 || composing) { progressFlow ->
    try {
        progressFlow.collect { event -> backProgress = event.progress }
        pop()
        backProgress = 0f
    } catch (_: CancellationException) {
        backProgress = 0f
    }
}




                val showBottomBar = isRootTab(currentRoute)
        Scaffold(
            bottomBar = { if (showBottomBar) mainBottomBar() },
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { outerPad ->
            Box(Modifier.fillMaxSize().padding(bottom = outerPad.calculateBottomPadding())) {

            val prevRoute = if (backProgress > 0f && backStack.size > 1) backStack[backStack.size - 2] else null
                            if (prevRoute != null) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 0.55f + (backProgress * 0.45f) }) {
                        when (prevRoute) {
                            is Route.Feed -> FeedScreen(
                                tab = tab,
                                posts = posts,
                                loading = loading,
                                hasMore = cursor != null,
                                listState = feedListState,
                                onTabChange = {},
                                onLogout = {},
                                onLoadMore = {},
                                onRefresh = {},
                                onCompose = {},
                                onAuthorClick = {},
                                onPostClick = {},
                                onImageClick = { _, _ -> },
                                onLikeClick = {},
                                bottomBar = {}

                            )
                                                        is Route.Profile -> {
                                val entry = profileCache[prevRoute.author.did.ifBlank { prevRoute.author.handle }]
                                val tabData = entry?.tabs?.get(entry.selectedTab)
                                ProfileScreen(
                                    prof = entry?.profile ?: prevRoute.author,
                                    posts = tabData?.posts ?: emptyList(),
                                                                 tabsPosts = entry?.tabs?.mapValues { it.value.posts } ?: emptyMap(),

                                    selectedTab = entry?.selectedTab ?: 0,
                                    loading = false,
                                    hasMore = tabData?.cursor != null,
                                    listState = entry?.listState ?: profileListState,
                                    pageListStates = entry?.pageListStates ?: remember { List(4) { LazyListState() } },
                                    headerOffsetState = entry?.headerOffsetState ?: remember { mutableFloatStateOf(0f) },

                                    onBack = {},
                                    onLoadMore = {},
                                    onPostClick = {},
                                    onImageClick = { _, _ -> },
                                    onLikeClick = {}
                                )
                            }


                            is Route.Thread -> ThreadScreen(
                                listState = threadListState,
                                rootPost = prevRoute.post,
                                parents = threadParents,
                                replies = threadReplies,
                                onBack = {},
                                onLikeClick = {},
                                onPostClick = {},
                                onAuthorClick = {},
                                onImageClick = { _, _ -> },
                                onSendReply = {}
                            )
                            is Route.Image -> FullScreenImageViewer(imageUrls = prevRoute.urls, initialIndex = prevRoute.initialIndex, onClose = {})

                                                    is Route.Follows -> FollowsScreen(
                            actor = prevRoute.actor,
                            initialTab = prevRoute.initialTab,
                            followers = followersList,
                            following = followingList,
                             followersListState = followersListState,
                             followingListState = followingListState,
                           
                            loading = false,
                            hasMoreFollowers = false,
                            hasMoreFollowing = false,
                            myDid = active.did,
                            onBack = {},
                            onSelectTab = {},
                            onLoadMore = {},
                            onAuthorClick = {},
                            onFollowToggle = {}
                        )
                        is Route.Search -> SearchScreen(
                            initialQuery = prevRoute.initialQuery,
                            postResults = searchPosts,
                            actorResults = searchActors,
                            loading = false,
                            hasMorePosts = false,
                            hasMoreActors = false,
                            myDid = active.did,
                            onBack = {},
                            onSearch = { _, _, _ -> },
                            onAuthorClick = {},
                            onPostClick = {},
                            onImageClick = { _, _ -> },
                            onLikeClick = {},
                            onFollowToggle = {},
                            bottomBar = {}

                        )
                        is Route.OfflineHub -> OfflineHubScreen(
                            bundle = offlineBundle,
                            status = offlineStatus,
                            settings = offlineSettings,
                            isOnline = offlineManager.isOnline(),
                            onUpdateSettings = {},
                            onSyncNow = {},
                            onClearAll = {},
                            onAuthorClick = {},
                            onPostClick = {},
                            onImageClick = { urls, idx -> push(Route.Image(urls, idx)) },
                            onLikeClick = {},
                            bottomBar = {},
                            listState = offlineListState, 
                            selectedTab = offlineFeedTab,
                            onSelectTab = { offlineFeedTab = it }

                        )

                        }
                    }
                }

                            val scaleMod = if (backProgress > 0f) Modifier.graphicsLayer {
    val s = 1f - (backProgress * 0.12f)
    scaleX = s
    scaleY = s
    translationX = backProgress * 60f
}.clip(RoundedCornerShape((backProgress * 32).dp)) else Modifier

AnimatedContent(
    targetState = currentRoute,
    modifier = scaleMod,
            transitionSpec = {
            val tabSwitch = isRootTab(initialState) && isRootTab(targetState)
            if (tabSwitch) {
                fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
            } else if (goingBack) {
                slideInHorizontally { -it / 4 } + fadeIn() togetherWith slideOutHorizontally { it } + fadeOut()
            } else {
                slideInHorizontally { it } + fadeIn() togetherWith slideOutHorizontally { -it / 4 } + fadeOut()
            }
        },

    label = "route"
) { r ->

                    when (r) {


                            is Route.Feed -> FeedScreen(
                            tab = tab,
                            posts = posts,
                            loading = loading,
                            hasMore = cursor != null,

                            listState = feedListState,
                            onTabChange = { tab = it },
                            onLogout = { prefs.edit().clear().apply(); posts = emptyList(); cursor = null; session = null },                       
                            onLoadMore = { loadFeed(active, tab, false) },
                            onRefresh = { loadFeed(active); scope.launch { offlineManager.syncNow(client, base, active, manual = false) } },
                            onCompose = { composing = true },
                            onAuthorClick = { openProfile(active, it) },
                            onPostClick = { openThread(active, it) },
                            onImageClick = { urls, idx -> push(Route.Image(urls, idx)) },
                            onLikeClick = { likePost(active, it) },
                            onQuoteClick = { openThread(active, it) },
                            onSearchClick = { openSearch() },
                            onProfileClick = { openProfile(active, AuthorProfile(did = active.did, handle = active.handle)) },
                            onMentionClick = { actor ->
                                val clean = actor.removePrefix("@")
                                openProfile(active, AuthorProfile(did = if (clean.startsWith("did:")) clean else "", handle = clean))
                            },
                            onHashtagClick = { tag -> openSearch(tag) },
                            isOfflineMode = isOfflineMode,
                            offlineSyncedAt = offlineStatus.syncedAtIso,
                            resolveMediaUrl = { offlineManager.resolveMediaUrl(it) },
                            bottomBar = {}
                        

                        )
                                                is Route.Profile -> {
                            val entry = profileCache[r.author.did.ifBlank { r.author.handle }]
                            val activeTab = entry?.selectedTab ?: 0
                            val tabData = entry?.tabs?.get(activeTab)
                            ProfileScreen(
                                prof = entry?.profile ?: r.author,
                                posts = tabData?.posts ?: emptyList(),
                                tabsPosts = entry?.tabs?.mapValues { it.value.posts } ?: emptyMap(),
                                selectedTab = activeTab,
                                onSelectTab = { newTab -> openProfile(active, r.author, reset =false, pushRoute = false, tabIdx = newTab) },
                                loading = loading,
                                hasMore = tabData?.cursor != null,
                                pageListStates = entry?.pageListStates ?: remember { List(4) { LazyListState() } },
                                headerOffsetState = entry?.headerOffsetState ?: remember { mutableFloatStateOf(0f) },
                                listState = entry?.listState ?: profileListState,
                                onBack = { pop() },
                                showBackButton = backStack.size > 1,
                                onLoadMore = { openProfile(active, r.author, reset = false, pushRoute = false, tabIdx = activeTab) },
                                onRefresh = { openProfile(active, r.author, reset = true, pushRoute = false, tabIdx = activeTab) },

        onPostClick = { openThread(active, it) },
        onImageClick = { urls, idx -> push(Route.Image(urls, idx)) },
        onLikeClick = { likePost(active, it) },
        onQuoteClick = { openThread(active, it) },
        myDid = active.did,
        onFollowToggle = { toggleFollow(active, it) },
        onOpenFollows = { actor, tabIdx -> openFollows(active, actor, tabIdx) },
        onAuthorClick = { openProfile(active, it) },
        onMentionClick = { actor ->
                                val clean = actor.removePrefix("@")
                                openProfile(active, AuthorProfile(did = if (clean.startsWith("did:")) clean else "", handle = clean))
                            },
                            onHashtagClick = { tag -> openSearch(tag) }

    )
}


                        is Route.Thread -> ThreadScreen(
                            listState = threadListState,
                            rootPost = activeThreadRoot?.takeIf { it.uri == r.post.uri } ?: r.post,

                            parents = threadParents,
                            replies = threadReplies,
                            onBack = { pop() },
                            onLikeClick = { likePost(active, it) },
                            

                            onPostClick = { openThread(active, it) },
                            onAuthorClick = { openProfile(active, it) },
                            onImageClick = { urls, idx -> push(Route.Image(urls, idx)) },
                            myDid = active.did,
                            onFollowToggle = { toggleFollow(active, it) },
                            onQuoteClick = { openThread(active, it) },
                                                        onMentionClick = { actor ->
                                val clean = actor.removePrefix("@")
                                openProfile(active, AuthorProfile(did = if (clean.startsWith("did:")) clean else "", handle = clean))
                            },
                            onHashtagClick = { tag -> openSearch(tag) },

                            onSendReply = { text ->
                                scope.launch {
                                    val rootPost = threadParents.firstOrNull() ?: r.post
                                    val rootRef = StrongRef(rootPost.uri, rootPost.cid)
                                    val parentRef = StrongRef(r.post.uri, r.post.cid)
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
                                    openThread(active, r.post, false)
                                }
                            }
                        )
                        is Route.Image -> FullScreenImageViewer(
                            imageUrls = r.urls,
                            initialIndex = r.initialIndex,
                            onClose = { pop() }
                        )
                        is Route.Follows -> FollowsScreen(
                        actor = r.actor,
                        initialTab = r.initialTab,
                        followers = followersList,
                        following = followingList,
                        followersListState = followersListState,
                        followingListState = followingListState,

                        loading = loading,
                        hasMoreFollowers = followersCursor != null,
                        hasMoreFollowing = followingCursor != null,
                        myDid = active.did,
                        onBack = { pop() },
                        onSelectTab = { tabIdx ->
                            if (tabIdx == 0 && followersList.isEmpty()) loadFollowsTab(active, r.actor.did, 0, true)
                            if (tabIdx == 1 && followingList.isEmpty()) loadFollowsTab(active, r.actor.did, 1, true)
                        },
                        onLoadMore = { tabIdx -> loadFollowsTab(active, r.actor.did, tabIdx, false) },
                        onAuthorClick = { openProfile(active, it) },
                        onFollowToggle = { toggleFollow(active, it) }
                    )
                        is Route.Search -> SearchScreen(
                            initialQuery = r.initialQuery,
                            postResults = searchPosts,
                            actorResults = searchActors,
                            loading = loading,
                            hasMorePosts = searchPostsCursor != null,
                            hasMoreActors = searchActorsCursor != null,
                            myDid = active.did,
                            onBack = { pop() },
                            showBackButton = backStack.size > 1,
                            onSearch = { q, tabIdx, reset -> runSearch(active, q, tabIdx, reset) },
                            onAuthorClick = { openProfile(active, it) },
                            onPostClick = { openThread(active, it) },
                            onImageClick = { urls, idx -> push(Route.Image(urls, idx)) },
                            onLikeClick = { likePost(active, it) },
                            onQuoteClick = { openThread(active, it) },
                            onFollowToggle = { toggleFollow(active, it) },
                                onMentionClick = { actor ->
                                val clean = actor.removePrefix("@")
                                openProfile(active, AuthorProfile(did = if (clean.startsWith("did:")) clean else "", handle = clean))
                            },
                            onHashtagClick = { tag -> openSearch(tag) },
                            bottomBar = {}
                        )
                        is Route.OfflineHub -> OfflineHubScreen(
                            bundle = offlineBundle,
                            status = offlineStatus,
                            settings = offlineSettings,
                            isOnline = offlineManager.isOnline(),
                            onUpdateSettings = { offlineManager.updateSettings(it) },
                            onSyncNow = { scope.launch { offlineManager.syncNow(client, base, active, manual = true) } },
                            onClearAll = { offlineManager.clearAll() },
                            onAuthorClick = { openProfile(active, it) },
                            onPostClick = { openThread(active, it) },
                            onImageClick = { urls, idx -> push(Route.Image(urls, idx)) },
                            onLikeClick = { likePost(active, it) },
                            onQuoteClick = { openThread(active, it) },
                            onMentionClick = { actor ->
                                val clean = actor.removePrefix("@")
                                openProfile(active, AuthorProfile(did = if (clean.startsWith("did:")) clean else "", handle = clean))
                            },
                            onHashtagClick = { tag -> openSearch(tag) },
                            resolveMediaUrl = { offlineManager.resolveMediaUrl(it) },
                            bottomBar = {},
                            listState = offlineListState,
                            selectedTab = offlineFeedTab,
                            onSelectTab = { offlineFeedTab = it },

                        )


                        }
                                                        if (composing) {
                    var draft by remember { mutableStateOf("") }
                    ModalBottomSheet(onDismissRequest = { composing = false }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { composing = false }) { Text("Cancel") }
                                Text("${300 - draft.length}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Button(
                                    enabled = draft.trim().isNotEmpty(),
                                    onClick = {
                                        val textToSend = draft.trim()
                                        composing = false
                                        scope.launch {
                                            client.post(base + "com.atproto.repo.createRecord") {
                                                header(HttpHeaders.Authorization, "Bearer ${active.accessJwt}")
                                                contentType(ContentType.Application.Json)
                                                setBody(
                                                    CreateRecordRequest(
                                                        active.did,
                                                        "app.bsky.feed.post",
                                                        NewPostRecord(text = textToSend, createdAt = Instant.now().toString())
                                                    )
                                                )
                                            }
                                            loadFeed(active)
                                        }
                                    }
                                ) { Text("Post") }
                            }
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { if (it.length <= 300) draft = it },
                                placeholder = { Text("What's on your mind?") },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp)
                            )
                        }
                    }
                }


            }
        }
    }
}
}
