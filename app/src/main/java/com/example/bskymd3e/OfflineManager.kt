package com.example.bskymd3e

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.URL

@Serializable
data class OfflineThreadSnapshot(
    val parents: List<PostView> = emptyList(),
    val replies: List<PostView> = emptyList()
)

@Serializable
data class OfflineBundle(
    val syncedAtIso: String = "",
    val followingPosts: List<FeedViewPost> = emptyList(),
    val discoverPosts: List<FeedViewPost> = emptyList(),
    val threads: Map<String, OfflineThreadSnapshot> = emptyMap()
)

data class OfflineSettings(
    val autoSyncWifi: Boolean = true,
    val saveVideos: Boolean = false,
    val dataCapMb: Int = 200
)

data class OfflineStatus(
    val syncing: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val usedBytes: Long = 0L,
    val postCount: Int = 0,
    val threadCount: Int = 0,
    val syncedAtIso: String = ""
)

class OfflineManager(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("bsky_offline_prefs", Context.MODE_PRIVATE)
    private val rootDir = File(ctx.filesDir, "offline_hub").apply { mkdirs() }
    private val mediaDir = File(rootDir, "media").apply { mkdirs() }
    private val bundleFile = File(rootDir, "offline_bundle.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<OfflineSettings> = _settings.asStateFlow()

    private val _bundle = MutableStateFlow(loadBundle())
    val bundle: StateFlow<OfflineBundle> = _bundle.asStateFlow()

    private val _status = MutableStateFlow(buildStatus(syncing = false, progress = 0f, text = ""))
    val status: StateFlow<OfflineStatus> = _status.asStateFlow()

    private fun loadSettings() = OfflineSettings(
        autoSyncWifi = prefs.getBoolean("auto_wifi", true),
        saveVideos = prefs.getBoolean("save_videos", false),
        dataCapMb = prefs.getInt("data_cap_mb", 200)
    )

    private fun loadBundle(): OfflineBundle = runCatching {
        if (bundleFile.exists()) json.decodeFromString<OfflineBundle>(bundleFile.readText())
        else OfflineBundle()
    }.getOrDefault(OfflineBundle())

    private fun calcUsedBytes(): Long {
        val mediaBytes = mediaDir.listFiles()?.sumOf { it.length() } ?: 0L
        val jsonBytes = if (bundleFile.exists()) bundleFile.length() else 0L
        return mediaBytes + jsonBytes
    }

    private fun buildStatus(syncing: Boolean, progress: Float, text: String): OfflineStatus {
        val b = _bundle.value
        val count = (b.followingPosts + b.discoverPosts).distinctBy { it.post.uri }.size
        return OfflineStatus(
            syncing = syncing,
            progress = progress,
            statusText = text,
            usedBytes = calcUsedBytes(),
            postCount = count,
            threadCount = b.threads.size,
            syncedAtIso = b.syncedAtIso
        )
    }

    fun updateSettings(newSettings: OfflineSettings) {
        prefs.edit()
            .putBoolean("auto_wifi", newSettings.autoSyncWifi)
            .putBoolean("save_videos", newSettings.saveVideos)
            .putInt("data_cap_mb", newSettings.dataCapMb)
            .apply()
        _settings.value = newSettings
        enforceDataCap()
        _status.value = buildStatus(syncing = _status.value.syncing, progress = _status.value.progress, text = _status.value.statusText)
    }

    fun isOnline(): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun isOnWifi(): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun resolveMediaUrl(remoteUrl: String): String {
        if (remoteUrl.isBlank()) return remoteUrl
        val local = File(mediaDir, "${remoteUrl.hashCode().toUInt()}.bin")
        return if (local.exists() && local.length() > 0L) local.toURI().toString() else remoteUrl
    }

    private fun enforceDataCap() {
        val capBytes = _settings.value.dataCapMb.toLong() * 1024L * 1024L
        var current = calcUsedBytes()
        if (current <= capBytes) return
        val files = mediaDir.listFiles()?.sortedBy { it.lastModified() } ?: return
        for (f in files) {
            if (current <= capBytes) break
            val len = f.length()
            if (f.delete()) current -= len
        }
    }

    fun clearAll() {
        mediaDir.listFiles()?.forEach { it.delete() }
        if (bundleFile.exists()) bundleFile.delete()
        _bundle.value = OfflineBundle()
        _status.value = buildStatus(syncing = false, progress = 0f, text = "Offline storage cleared")
    }

    suspend fun syncNow(client: HttpClient, base: String, session: SessionResponse, manual: Boolean = false) {
        if (_status.value.syncing) return
        if (!isOnline()) return
        if (!manual && (!_settings.value.autoSyncWifi || !isOnWifi())) return

        withContext(Dispatchers.IO) {
            try {
                if (!manual) delay(2500)

                val targetPerFeed = when {
                    _settings.value.dataCapMb <= 50 -> 40
                    _settings.value.dataCapMb <= 100 -> 60
                    else -> 100
                }
                val maxThreads = when {
                    _settings.value.dataCapMb <= 50 -> 20
                    _settings.value.dataCapMb <= 100 -> 30
                    else -> 45
                }

                suspend fun fetchPagedFeed(isDiscover: Boolean): List<FeedViewPost> {
                    val acc = mutableListOf<FeedViewPost>()
                    var pageCursor: String? = null
                    while (acc.size < targetPerFeed) {
                        val res: TimelineResponse = client.get(
                            base + if (isDiscover) "app.bsky.feed.getFeed" else "app.bsky.feed.getTimeline"
                        ) {
                            header(HttpHeaders.Authorization, "Bearer ${session.accessJwt}")
                            if (isDiscover) parameter("feed", "at://did:plc:z72i7hdynmk6r22z27h6tvur/app.bsky.feed.generator/whats-hot")
                            parameter("limit", 50)
                            if (pageCursor != null) parameter("cursor", pageCursor)
                        }.body()
                        acc.addAll(res.feed)
                        pageCursor = res.cursor
                        if (pageCursor == null || res.feed.isEmpty()) break
                        yield()
                    }
                    return acc.distinctBy { it.post.uri }.take(targetPerFeed)
                }

                _status.value = buildStatus(true, 0.1f, "Downloading Following & Discover feeds...")
                val freshFollowing = fetchPagedFeed(isDiscover = false)
                val freshDiscover = fetchPagedFeed(isDiscover = true)

                val prevBundle = _bundle.value
                val mergedFollowing = (freshFollowing + prevBundle.followingPosts)
                    .distinctBy { it.post.uri }
                    .take(targetPerFeed)
                val mergedDiscover = (freshDiscover + prevBundle.discoverPosts)
                    .distinctBy { it.post.uri }
                    .take(targetPerFeed)

                val allFeed = (mergedFollowing + mergedDiscover).distinctBy { it.post.uri }
                val threadTargets = allFeed.filter { it.post.replyCount > 0 }.take(maxThreads)
                val threadMap = prevBundle.threads.toMutableMap()

                threadTargets.forEachIndexed { idx, item ->
                    _status.value = buildStatus(
                        true,
                        0.2f + (0.45f * (idx + 1).toFloat() / threadTargets.size.coerceAtLeast(1)),
                        "Saving threads (${idx + 1}/${threadTargets.size})..."
                    )
                    runCatching {
                        val tr: ThreadResponse = client.get(base + "app.bsky.feed.getPostThread") {
                            header(HttpHeaders.Authorization, "Bearer ${session.accessJwt}")
                            parameter("uri", item.post.uri)
                            parameter("depth", 2)
                            parameter("parentHeight", 6)
                        }.body()
                        val parents = mutableListOf<PostView>()
                        var cur = tr.thread?.parent
                        while (cur?.post != null) { parents.add(0, cur.post); cur = cur.parent }
                        val replies = tr.thread?.replies?.mapNotNull { it.post } ?: emptyList()
                        threadMap[item.post.uri] = OfflineThreadSnapshot(parents, replies)
                    }
                    yield()
                }

                val validUris = allFeed.map { it.post.uri }.toSet()
val trimmedThreads = threadMap.filterKeys { it in validUris }
val newBundle = OfflineBundle(
syncedAtIso = java.time.Instant.now().toString(),
followingPosts = mergedFollowing,
discoverPosts = mergedDiscover,
threads = trimmedThreads
)
bundleFile.writeText(json.encodeToString(newBundle))
_bundle.value = newBundle
// Thumbnail-first photo caching into Coil disk cache
_status.value = buildStatus(true, 0.7f, "Caching photos...")
val loader = SingletonImageLoader.get(ctx)
val imgUrls = buildSet {
allFeed.forEach { item ->
item.post.author.avatar?.let { add(it) }
val emb = item.post.embed?.media ?: item.post.embed
emb?.images?.forEach {
if (it.thumb.isNotBlank()) add(it.thumb)
}
emb?.thumbnail?.let { if (it.isNotBlank()) add(it) }
emb?.external?.thumb?.let { if (it.isNotBlank()) add(it) }
}
}
imgUrls.forEach { url ->
runCatching {
loader.execute(ImageRequest.Builder(ctx).data(url).build())
}
yield()
}
// Optional video/GIF caching within Data Cap
if (_settings.value.saveVideos) {
val capBytes = _settings.value.dataCapMb.toLong() * 1024L * 1024L
val videoUrls = buildSet {
allFeed.forEach { item ->
val emb = item.post.embed?.media ?: item.post.embed
emb?.external?.uri?.let { u ->
if (u.contains(".mp4") || u.contains("tenor.com")) add(u)
}
emb?.playlist?.let { p -> if (p.endsWith(".mp4")) add(p) }
}
}
videoUrls.forEachIndexed { idx, vUrl ->
if (calcUsedBytes() < capBytes) {
_status.value = buildStatus(
true,
0.85f + (0.15f * (idx + 1).toFloat() / videoUrls.size.coerceAtLeast(1)),
"Saving videos..."
)
runCatching {
val target = File(mediaDir, "${vUrl.hashCode().toUInt()}.bin")
if (!target.exists() || target.length() == 0L) {
URL(vUrl).openStream().use { input ->
target.outputStream().use { output -> input.copyTo(output) }
}
}
}
yield()
}
}
}

enforceDataCap()
_status.value = buildStatus(false, 1f, "Offline pack up to date")
} catch (e: Exception) {
_status.value = buildStatus(false, 0f, "Sync paused: ${e.localizedMessage ?: "network error"}")
}
}
}
}

