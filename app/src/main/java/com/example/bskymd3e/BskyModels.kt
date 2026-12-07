package com.example.bskymd3e

import kotlinx.serialization.Serializable

@Serializable data class LoginRequest(val identifier: String, val password: String)
@Serializable data class SessionResponse(val accessJwt: String, val did: String, val handle: String, val refreshJwt: String = "")
@Serializable data class TimelineResponse(val feed: List<FeedViewPost> = emptyList(), val cursor: String? = null)
@Serializable data class FeedViewPost(val post: PostView, val reply: ReplyContext? = null, val reason: FeedReason? = null)
@Serializable data class ReplyContext(val root: PostView? = null, val parent: PostView? = null)
@Serializable data class ThreadResponse(val thread: ThreadNode? = null)
@Serializable data class ThreadNode(val post: PostView? = null, val parent: ThreadNode? = null, val replies: List<ThreadNode> = emptyList())

@Serializable data class PostView(
    val uri: String,
    val cid: String = "",
    val author: AuthorProfile,
    val record: PostRecord,
    val embed: PostEmbed? = null,
    val likeCount: Int = 0,
    val repostCount: Int = 0,
    val replyCount: Int = 0,
    val indexedAt: String = "",
    val viewer: ViewerState? = null
)

@Serializable data class ViewerState(val like: String? = null)

@Serializable data class PostEmbed(
    val images: List<EmbedImage> = emptyList(),
    val playlist: String? = null,
    val thumbnail: String? = null,
    val external: ExternalEmbed? = null,
    val media: PostEmbed? = null,
    val record: EmbeddedRecord? = null
)

@Serializable data class EmbeddedRecord(
    val uri: String = "",
    val cid: String = "",
    val author: AuthorProfile? = null,
    val value: PostRecord? = null,
    val embeds: List<PostEmbed> = emptyList(),
    val record: EmbeddedRecord? = null
) {
    fun actual(): EmbeddedRecord? = if (author != null && value != null) this else record?.actual()
    fun toPostView(): PostView? {
        val a = author ?: return null
        val v = value ?: return null
        if (uri.isBlank()) return null
        return PostView(uri = uri, cid = cid, author = a, record = v, embed = embeds.firstOrNull())
    }
}


@Serializable data class ExternalEmbed(val uri: String = "", val title: String = "", val thumb: String? = null)
@Serializable data class AspectRatio(val width: Int = 0, val height: Int = 0)
@Serializable data class EmbedImage(val thumb: String = "", val fullsize: String = "", val alt: String = "", val aspectRatio: AspectRatio? = null)

@Serializable data class AuthorProfile(
    val did: String = "",
    val handle: String,
    val displayName: String? = null,
    val avatar: String? = null,
    val banner: String? = null,
    val description: String? = null,
    val followersCount: Int = 0,
    val postsCount: Int = 0,
    val followsCount: Int = 0,
    val viewer: ProfileViewerState? = null
)

@Serializable data class PostRecord(val text: String = "", val createdAt: String = "", val facets: List<Facet> = emptyList())
@Serializable data class CreateRecordRequest<T>(val repo: String, val collection: String, val record: T)
@Serializable data class NewPostRecord(val `$type`: String = "app.bsky.feed.post", val text: String, val createdAt: String, val reply: ReplyRef? = null)
@Serializable data class ReplyRef(val root: StrongRef, val parent: StrongRef)
@Serializable data class LikeRecord(val `$type`: String = "app.bsky.feed.like", val subject: StrongRef, val createdAt: String)
@Serializable data class StrongRef(val uri: String, val cid: String)
@Serializable data class CreateRecordResponse(val uri: String, val cid: String = "")
@Serializable data class DeleteRecordRequest(val repo: String, val collection: String, val rkey: String)
@Serializable data class ProfileViewerState(val following: String? = null, val followedBy: String? = null)
@Serializable data class FollowRecord(@kotlinx.serialization.SerialName("\$type") val type: String = "app.bsky.graph.follow", val subject: String, val createdAt: String)
@Serializable data class FollowersResponse(val followers: List<AuthorProfile> = emptyList(), val cursor: String? = null)
@Serializable data class FollowsResponse(val follows: List<AuthorProfile> = emptyList(), val cursor: String? = null)
@Serializable data class FeedReason(@kotlinx.serialization.SerialName("\$type") val type: String = "", val by: AuthorProfile? = null)
@Serializable data class SearchPostsResponse(val posts: List<PostView> = emptyList(), val cursor: String? = null)
@Serializable data class SearchActorsResponse(val actors: List<AuthorProfile> = emptyList(), val cursor: String? = null)
@Serializable data class Facet(val index: ByteSlice, val features: List<FacetFeature> = emptyList())
@Serializable data class ByteSlice(val byteStart: Int, val byteEnd: Int)
@Serializable data class FacetFeature(
    @kotlinx.serialization.SerialName("\$type") val type: String = "",
    val did: String? = null,
    val uri: String? = null,
    val tag: String? = null
)
