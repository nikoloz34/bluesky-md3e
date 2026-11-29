onLoadMore = { loadFeed(active, tab, false) },
onRefresh = { loadFeed(active, tab, true) },
onCompose = { composing = true },
onAuthorClick = { openProfile(active, it) },
onPostClick = { openThread(active, it) },
onImageClick = { fullImageUrl = it },
onLikeClick = { likePost(active, it) }
)
val predictiveMod = Modifier
.fillMaxSize()
.graphicsLayer {
val s = 1f - (backProgress * 0.12f)
scaleX = s; scaleY = s; translationX = backProgress * 60f
}
.clip(RoundedCornerShape((backProgress * 32).dp))
AnimatedVisibility(visible = selectedProfile != null, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut(), modifier = if (selectedThread == null && fullImageUrl == null) predictiveMod else Modifier.fillMaxSize()) {
selectedProfile?.let { prof -> ProfileScreen(prof, profilePosts, onBack = { selectedProfile = null }, onPostClick = { openThread(active, it) }, onImageClick = { fullImageUrl = it }, onLikeClick = { likePost(active, it) }) }
}
AnimatedVisibility(visible = selectedThread != null, enter = slideInHorizontally { it } + fadeIn(), exit = slideOutHorizontally { it } + fadeOut(), modifier = if (fullImageUrl == null) predictiveMod else Modifier.fillMaxSize()) {
selectedThread?.let { root ->
ThreadScreen(root, threadReplies, onBack = { selectedThread = null }, onAuthorClick = { openProfile(active, it) }, onImageClick = { fullImageUrl = it }, onLikeClick = { likePost(active, it) }, onSendReply = { text ->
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
