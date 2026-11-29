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
