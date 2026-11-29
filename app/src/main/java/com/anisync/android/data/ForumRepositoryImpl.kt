package com.anisync.android.data

import com.anisync.android.data.util.InflightTracker
import com.anisync.android.CreateForumCommentMutation
import com.anisync.android.CreateForumCommentReplyMutation
import com.anisync.android.CreateForumThreadMutation
import com.anisync.android.DeleteForumCommentMutation
import com.anisync.android.DeleteForumThreadMutation
import com.anisync.android.GetForumCommentsQuery
import com.anisync.android.GetForumOverviewQuery
import com.anisync.android.GetForumThreadQuery
import com.anisync.android.GetForumThreadsQuery
import com.anisync.android.GetThreadCommentLikesQuery
import com.anisync.android.GetThreadLikesQuery
import com.anisync.android.GetViewerQuery
import com.anisync.android.ToggleLikeThreadCommentMutation
import com.anisync.android.ToggleLikeThreadMutation
import com.anisync.android.ToggleThreadSubscriptionMutation
import com.anisync.android.data.local.dao.SavedForumThreadDao
import com.anisync.android.data.local.entity.SavedForumThreadEntity
import com.anisync.android.data.util.safeApiCall
import com.anisync.android.domain.ForumCategory
import com.anisync.android.domain.ForumMediaCategory
import com.anisync.android.domain.ForumComment
import com.anisync.android.domain.ForumRepository
import com.anisync.android.domain.ForumThread
import com.anisync.android.domain.PaginatedResult
import com.anisync.android.domain.Result
import com.anisync.android.domain.ThreadSortOption
import com.anisync.android.domain.UserSummary
import com.anisync.android.type.ThreadSort
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.Optional
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.fetchPolicy
import kotlinx.coroutines.flow.first
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

private const val CACHE_MAX_ENTRIES = 200

/** AniList serves no entry past this offset, whatever page size you ask for. */
private const val MAX_PAGINATED_ENTRIES = 5000
private const val DEFAULT_COMMENT_PER_PAGE = 25

private val THREAD_SORT_BY_NAME: Map<String, ThreadSort> =
    ThreadSort.entries.associateBy { it.name }

class ForumRepositoryImpl @Inject constructor(
    private val apolloClient: ApolloClient,
    private val savedForumThreadDao: SavedForumThreadDao
) : ForumRepository {

    // In-memory cache for "which API page contains comment X" so reopening the
    // same deep-link does not re-run the binary search. API page is ascending,
    // independent of the user-selected display sort.
    private val pageLookupCache = ConcurrentHashMap<Pair<Int, Int>, Int>()

    // Cache of the thread's last API page (count of pages under ascending sort),
    // so display-sort=DESC translation does not need an extra round-trip per call.
    private val lastApiPageCache = ConcurrentHashMap<Int, Int>()

    private fun <K, V> ConcurrentHashMap<K, V>.putBounded(key: K, value: V) {
        if (size >= CACHE_MAX_ENTRIES && !containsKey(key)) {
            clear()
        }
        put(key, value)
    }

    // =========================================================================
    // READ: Recent threads (Forum hub / overview)
    // =========================================================================

    override suspend fun getRecentThreads(
        page: Int,
        sort: String?
    ): Result<PaginatedResult<ForumThread>> {
        return runCatchingApi("load forum threads") {
            val sortList = sort?.split(",")
                ?.mapNotNull { s -> THREAD_SORT_BY_NAME[s.trim()] }
                ?: listOf(ThreadSort.IS_STICKY, ThreadSort.REPLIED_AT_DESC)

            val response = apolloClient
                .query(
                    GetForumOverviewQuery(
                        page = Optional.present(page),
                        sort = Optional.present(sortList)
                    )
                )
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .execute()

            val pageData = response.data?.Page
            val threads =
                pageData?.threads?.filterNotNull()?.filterNot { it.user?.isBlocked == true }?.map { it.toForumThread() } ?: emptyList()

            PaginatedResult(
                items = threads,
                hasNextPage = pageData?.pageInfo?.hasNextPage ?: false,
                currentPage = pageData?.pageInfo?.currentPage ?: page,
                totalPages = 0
            )
        }
    }

    // =========================================================================
    // READ: Threads by category / media / author / search (advanced)
    // =========================================================================

    /**
     * A re-triggered identical thread search joins the request in flight, on top of the ViewModel's
     * debounce and distinct pipeline.
     */
    private val threadSearchInflight = InflightTracker()

    private suspend fun <T> dedupeThreadSearch(key: String, block: suspend () -> T): T =
        threadSearchInflight.deduplicate(key, block = block)

    override suspend fun searchThreads(
        search: String?,
        categoryId: Int?,
        mediaCategoryId: Int?,
        userId: Int?,
        subscribed: Boolean?,
        sort: ThreadSortOption,
        page: Int,
        allowCached: Boolean
    ): Result<PaginatedResult<ForumThread>> {
        val trimmed = search?.trim()?.takeIf { it.isNotBlank() }
        // SEARCH_MATCH only ranks meaningfully with a query — fall back when blank.
        val sortList = if (sort == ThreadSortOption.RELEVANCE && trimmed == null) {
            ThreadSortOption.Default.apiValue
        } else {
            sort.apiValue
        }
        val key =
            "threads:$trimmed:$categoryId:$mediaCategoryId:$userId:$subscribed:${sort.name}:$page"
        return runCatchingApi("load forum threads") {
            dedupeThreadSearch(key) {
                val response = apolloClient
                    .query(
                        GetForumThreadsQuery(
                            page = Optional.present(page),
                            categoryId = Optional.presentIfNotNull(categoryId),
                            mediaCategoryId = Optional.presentIfNotNull(mediaCategoryId),
                            userId = Optional.presentIfNotNull(userId),
                            subscribed = Optional.presentIfNotNull(subscribed),
                            search = Optional.presentIfNotNull(trimmed),
                            sort = Optional.present(sortList)
                        )
                    )
                    // Thread lists are browsed for what is new, so the network stays the default.
                    // The details screen only shows a three-item preview, where a cached answer
                    // within Thread's window is worth more than a request per visit.
                    .fetchPolicy(if (allowCached) FetchPolicy.CacheFirst else FetchPolicy.NetworkOnly)
                    .execute()

                val pageData = response.data?.Page
                val threads =
                    pageData?.threads?.filterNotNull()?.filterNot { it.user?.isBlocked == true }?.map { it.toForumThread() } ?: emptyList()

                PaginatedResult(
                    items = threads,
                    hasNextPage = pageData?.pageInfo?.hasNextPage ?: false,
                    currentPage = pageData?.pageInfo?.currentPage ?: page,
                    totalPages = 0
                )
            }
        }
    }

    override suspend fun getThreadsByCategory(
        categoryId: Int?,
        search: String?,
        page: Int
    ): Result<PaginatedResult<ForumThread>> = searchThreads(
        search = search,
        categoryId = categoryId,
        page = page
    )

    // =========================================================================
    // READ: Single thread detail
    // =========================================================================

    override suspend fun getThread(threadId: Int): Result<ForumThread> {
        return runCatchingApi("load thread details") {
            val response = apolloClient
                .query(GetForumThreadQuery(id = threadId))
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .execute()

            response.data?.Thread?.toForumThread()
                ?: throw IllegalStateException("Thread not found")
        }
    }

    // =========================================================================
    // READ: Thread comments (Recursive tree build)
    // =========================================================================

    /**
     * Loads a "display page" of top-level comments for [threadId].
     *
     * AniList's `Page.threadComments(sort:)` argument does not actually re-order
     * results, so all sort handling is done client-side: we always fetch from
     * the API in ascending-id order and translate display-page numbers and
     * within-page ordering ourselves.
     *
     * - sort == "ID" (oldest first): displayPage maps directly to apiPage,
     *   items returned as the API delivers them.
     * - sort == "ID_DESC" (newest first): displayPage 1 == the most recent
     *   comments, which live on the highest apiPage. We map
     *   apiPage = lastApiPage - displayPage + 1 and reverse the items so the
     *   newest comment of the thread appears at the top of displayPage 1.
     *
     * That highest apiPage is the one the API will serve, not the one `pageInfo` reports. AniList
     * paginates 5000 entries and no more, so on a long thread the last pages exist in the count
     * and cannot be requested, from either direction.
     */
    override suspend fun getComments(
        threadId: Int,
        page: Int,
        sort: String?
    ): Result<PaginatedResult<ForumComment>> {
        return runCatchingApi("load comments") {
            val isDesc = sort?.equals("ID_DESC", ignoreCase = true) == true

            // The walk starts from the deepest page the API will serve, not from the real last
            // page. A thread with 7081 root comments reports lastPage 284, and asking for page
            // 284 asks for entry 7100, past the 5000 the API will paginate.
            val apiPage = if (isDesc) {
                val reachable = fetchLastApiPage(threadId)
                    .coerceAtMost(maxReadablePage(DEFAULT_COMMENT_PER_PAGE))
                (reachable - page + 1).coerceAtLeast(1)
            } else page

            val response = apolloClient
                .query(
                    GetForumCommentsQuery(
                        threadId = threadId,
                        page = Optional.present(apiPage)
                    )
                )
                .fetchPolicy(FetchPolicy.NetworkOnly)
                .execute()

            val pageData = response.data?.Page
            val rootNodes = pageData?.threadComments?.filterNotNull() ?: emptyList()
            val info = pageData?.pageInfo
            val apiLastPage = info?.lastPage ?: apiPage
            // Keep the cache fresh in case new comments grew the thread.
            lastApiPageCache.putBounded(threadId, apiLastPage)

            // Report only the pages the caller can actually reach. Handing the UI 284 sent both
            // "Load more" and the page jumper into the same refusal from the ascending side.
            val reachableLastPage = apiLastPage.coerceAtMost(maxReadablePage(info?.perPage))

            val ordered = rootNodes
                .mapNotNull { mapToForumComment(it) }
                .let { if (isDesc) it.asReversed() else it }

            PaginatedResult(
                items = ordered,
                hasNextPage = page < reachableLastPage,
                currentPage = page,
                totalPages = reachableLastPage,
                lastPage = reachableLastPage,
                total = info?.total ?: 0,
            )
        }
    }

    /**
     * Returns the display-space page that contains [commentId]. Internally we
     * binary-search the API (always ascending), then translate the resulting
     * apiPage into the user-selected display-page space.
     */
    override suspend fun findCommentPage(
        threadId: Int,
        commentId: Int,
        sort: String?,
        perPage: Int,
    ): Result<Int> {
        val isDesc = sort?.equals("ID_DESC", ignoreCase = true) == true
        val apiPageResult = findApiPageForComment(threadId, commentId)
        return when (apiPageResult) {
            is Result.Success -> {
                val apiPage = apiPageResult.data
                val displayPage = if (isDesc) {
                    val lastApi = lastApiPageCache[threadId]
                        ?: (runCatchingApi("probe last page") { fetchLastApiPage(threadId) }
                            as? Result.Success)?.data
                        ?: apiPage
                    // Same window getComments walks, or a deep link resolves to a page the
                    // descending view has no way to open.
                    val reachable = lastApi.coerceAtMost(maxReadablePage(perPage))
                    (reachable - apiPage + 1).coerceAtLeast(1)
                } else apiPage
                Result.Success(displayPage)
            }

            is Result.Error -> apiPageResult
        }
    }

    private suspend fun findApiPageForComment(
        threadId: Int,
        commentId: Int,
    ): Result<Int> {
        pageLookupCache[threadId to commentId]?.let { return Result.Success(it) }

        return runCatchingApi("locate comment page") {
            val firstResp = apolloClient
                .query(GetForumCommentsQuery(threadId = threadId, page = Optional.present(1)))
                .fetchPolicy(FetchPolicy.CacheFirst)
                .execute()
            val firstNodes = firstResp.data?.Page?.threadComments?.filterNotNull() ?: emptyList()
            val lastPage = firstResp.data?.Page?.pageInfo?.lastPage ?: 1
            lastApiPageCache.putBounded(threadId, lastPage)

            if (firstNodes.any { it.id == commentId }) {
                pageLookupCache.putBounded(threadId to commentId, 1)
                return@runCatchingApi 1
            }
            if (lastPage <= 1) {
                throw IllegalStateException("Comment $commentId not found in thread $threadId")
            }

            var lo = 2
            var hi = lastPage
            while (lo <= hi) {
                val mid = (lo + hi) / 2
                val resp = apolloClient
                    .query(GetForumCommentsQuery(threadId = threadId, page = Optional.present(mid)))
                    .fetchPolicy(FetchPolicy.CacheFirst)
                    .execute()
                val nodes = resp.data?.Page?.threadComments?.filterNotNull() ?: emptyList()
                if (nodes.isEmpty()) {
                    hi = mid - 1
                    continue
                }
                val firstId = nodes.first().id ?: 0
                val lastId = nodes.last().id ?: 0
                val lower = minOf(firstId, lastId)
                val upper = maxOf(firstId, lastId)

                when {
                    commentId in lower..upper -> {
                        if (nodes.any { it.id == commentId }) {
                            pageLookupCache.putBounded(threadId to commentId, mid)
                            return@runCatchingApi mid
                        }
                        throw IllegalStateException("Comment $commentId not on a top-level page")
                    }

                    commentId < lower -> hi = mid - 1
                    else -> lo = mid + 1
                }
            }
            throw IllegalStateException("Comment $commentId not found in thread $threadId")
        }
    }

    /**
     * The deepest page AniList will serve. It refuses any request whose last entry would sit past
     * [MAX_PAGINATED_ENTRIES], so on a 25-per-page list that is page 200 and everything after it
     * is unreachable in either direction.
     */
    private fun maxReadablePage(perPage: Int?): Int =
        (MAX_PAGINATED_ENTRIES / (perPage ?: DEFAULT_COMMENT_PER_PAGE).coerceAtLeast(1))
            .coerceAtLeast(1)

    private suspend fun fetchLastApiPage(threadId: Int): Int {
        lastApiPageCache[threadId]?.let { return it }
        val resp = apolloClient
            .query(GetForumCommentsQuery(threadId = threadId, page = Optional.present(1)))
            .fetchPolicy(FetchPolicy.CacheFirst)
            .execute()
        val lp = resp.data?.Page?.pageInfo?.lastPage ?: 1
        lastApiPageCache.putBounded(threadId, lp)
        return lp
    }

    /**
     * Handles recursive conversion of both Apollo types and nested Map types
     * resulting from the Json scalar Any-mapping. Comments authored by a blocked user are
     * dropped along with their reply subtree (issue #76); non-blocked replies nested under a
     * non-blocked comment are kept and filtered at their own level. (Top-level comments carry a
     * typed `isBlocked`; for `childComments`, served as an opaque JSON scalar, we read `isBlocked`
     * from the map when AniList includes it.)
     */
    private fun mapToForumComment(node: Any?): ForumComment? {
        if (node == null) return null

        return when (node) {
            is GetForumCommentsQuery.ThreadComment -> {
                if (node.user?.isBlocked == true) return null
                val children =
                    (node.childComments as? List<*>)?.mapNotNull { mapToForumComment(it) }
                        ?: emptyList()
                ForumComment(
                    id = node.id ?: 0,
                    body = node.comment ?: "",
                    bodyMarkdown = node.commentRaw,
                    likeCount = node.likeCount ?: 0,
                    isLiked = node.isLiked ?: false,
                    authorId = node.user?.id ?: 0,
                    authorName = node.user?.name ?: "Unknown",
                    authorAvatarUrl = node.user?.avatar?.large,
                    authorDonatorTier = node.user?.donatorTier ?: 0,
                    authorDonatorBadge = node.user?.donatorBadge,
                    createdAt = (node.createdAt ?: 0).toLong(),
                    siteUrl = node.siteUrl,
                    childComments = children
                )
            }

            is Map<*, *> -> {
                val userMap = node["user"] as? Map<*, *>
                val avatarMap = userMap?.get("avatar") as? Map<*, *>
                if (userMap?.get("isBlocked") == true) return null
                val children =
                    (node["childComments"] as? List<*>)?.mapNotNull { mapToForumComment(it) }
                        ?: emptyList()

                ForumComment(
                    id = (node["id"] as? Number)?.toInt() ?: 0,
                    body = node["comment"] as? String ?: "",
                    likeCount = (node["likeCount"] as? Number)?.toInt() ?: 0,
                    isLiked = node["isLiked"] as? Boolean ?: false,
                    authorId = (userMap?.get("id") as? Number)?.toInt() ?: 0,
                    authorName = userMap?.get("name") as? String ?: "Unknown",
                    authorAvatarUrl = avatarMap?.get("large") as? String,
                    authorDonatorTier = (userMap?.get("donatorTier") as? Number)?.toInt() ?: 0,
                    authorDonatorBadge = userMap?.get("donatorBadge") as? String,
                    createdAt = (node["createdAt"] as? Number)?.toLong() ?: 0L,
                    siteUrl = node["siteUrl"] as? String,
                    childComments = children
                )
            }

            else -> null
        }
    }

    // =========================================================================
    // WRITE: Mutations
    // =========================================================================

    override suspend fun createThread(
        title: String,
        body: String,
        categoryIds: List<Int>,
        mediaCategoryIds: List<Int>?,
        id: Int?
    ): Result<ForumThread> {
        return runCatchingApi("create thread") {
            val response = apolloClient.mutation(
                CreateForumThreadMutation(
                    id = if (id != null) Optional.present(id) else Optional.absent(),
                    title = title,
                    body = body,
                    categories = categoryIds,
                    mediaCategories = if (mediaCategoryIds != null) Optional.present(mediaCategoryIds) else Optional.absent()
                )
            ).execute()
            response.data?.SaveThread?.toForumThread()
                ?: throw IllegalStateException("Failed to create thread")
        }
    }

    override suspend fun createComment(threadId: Int, comment: String, id: Int?): Result<ForumComment> {
        return runCatchingApi("post comment") {
            val response = apolloClient.mutation(
                CreateForumCommentMutation(
                    id = if (id != null) Optional.present(id) else Optional.absent(),
                    threadId = threadId,
                    comment = comment
                )
            ).execute()
            response.data?.SaveThreadComment?.toForumComment()
                ?: throw IllegalStateException("Failed to post comment")
        }
    }

    override suspend fun replyToComment(
        threadId: Int,
        comment: String,
        parentCommentId: Int,
        id: Int?
    ): Result<ForumComment> {
        return runCatchingApi("post reply") {
            val response = apolloClient.mutation(
                CreateForumCommentReplyMutation(
                    id = if (id != null) Optional.present(id) else Optional.absent(),
                    threadId = threadId,
                    comment = comment,
                    parentCommentId = parentCommentId
                )
            ).execute()
            response.data?.SaveThreadComment?.toForumComment()
                ?: throw IllegalStateException("Failed to post reply")
        }
    }

    override suspend fun deleteThread(threadId: Int): Result<Unit> {
        return runCatchingApi("delete thread") {
            val response = apolloClient
                .mutation(DeleteForumThreadMutation(id = threadId))
                .execute()
            if (response.data?.DeleteThread?.deleted != true) {
                throw IllegalStateException("Thread was not deleted")
            }
        }
    }

    override suspend fun deleteComment(commentId: Int): Result<Unit> {
        return runCatchingApi("delete comment") {
            val response = apolloClient
                .mutation(DeleteForumCommentMutation(id = commentId))
                .execute()
            if (response.data?.DeleteThreadComment?.deleted != true) {
                throw IllegalStateException("Comment was not deleted")
            }
        }
    }

    @Volatile private var cachedViewerId: Int? = null

    override suspend fun getViewerId(): Int? {
        cachedViewerId?.let { return it }
        return try {
            val response = apolloClient
                .query(GetViewerQuery())
                .fetchPolicy(FetchPolicy.CacheFirst)
                .execute()
            val id = response.data?.Viewer?.id
            if (id != null) cachedViewerId = id
            id
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun toggleLikeThread(threadId: Int): Result<Unit> {
        return runCatchingApi("update like") {
            apolloClient.mutation(ToggleLikeThreadMutation(id = threadId)).execute()
        }
    }

    override suspend fun toggleLikeComment(commentId: Int): Result<Unit> {
        return runCatchingApi("update like") {
            apolloClient.mutation(
                ToggleLikeThreadCommentMutation(
                    id = commentId
                )
            ).execute()
        }
    }

    override suspend fun getThreadLikes(threadId: Int): Result<List<UserSummary>> = safeApiCall {
        val response = apolloClient
            .query(GetThreadLikesQuery(threadId))
            .fetchPolicy(FetchPolicy.NetworkOnly)
            .execute()

        if (response.hasErrors()) {
            throw Exception(response.errors?.first()?.message ?: "Failed to load likes")
        }

        response.data?.Thread?.likes?.filterNotNull()?.map { user ->
            UserSummary(
                id = user.id,
                name = user.name,
                avatarUrl = user.avatar?.large ?: user.avatar?.medium
            )
        } ?: emptyList()
    }

    override suspend fun getThreadCommentLikes(commentId: Int): Result<List<UserSummary>> = safeApiCall {
        val response = apolloClient
            .query(GetThreadCommentLikesQuery(commentId))
            .fetchPolicy(FetchPolicy.NetworkOnly)
            .execute()

        if (response.hasErrors()) {
            throw Exception(response.errors?.first()?.message ?: "Failed to load likes")
        }

        // ThreadComment(id) returns [ThreadComment]; pick first.
        val comment = response.data?.ThreadComment?.filterNotNull()?.firstOrNull()
            ?: throw Exception("Comment not found")

        comment.likes?.filterNotNull()?.map { user ->
            UserSummary(
                id = user.id,
                name = user.name,
                avatarUrl = user.avatar?.large ?: user.avatar?.medium
            )
        } ?: emptyList()
    }

    override suspend fun getSubscribedThreads(page: Int): Result<PaginatedResult<ForumThread>> {
        return runCatchingApi("load subscribed threads") {
            val response = apolloClient.query(
                GetForumOverviewQuery(
                    page = Optional.present(page),
                    sort = Optional.present(listOf(ThreadSort.REPLIED_AT_DESC)),
                    subscribed = Optional.present(true)
                )
            ).fetchPolicy(FetchPolicy.NetworkOnly).execute()
            val threads = response.data?.Page?.threads?.filterNotNull()
                ?.filterNot { it.user?.isBlocked == true }
                ?.map { it.toForumThread() }
                ?: emptyList()
            PaginatedResult(
                items = threads,
                hasNextPage = response.data?.Page?.pageInfo?.hasNextPage ?: false,
                currentPage = response.data?.Page?.pageInfo?.currentPage ?: page,
                totalPages = 0
            )
        }
    }

    override suspend fun toggleThreadSubscription(threadId: Int, subscribe: Boolean): Result<Unit> {
        return runCatchingApi("update subscription") {
            apolloClient.mutation(
                ToggleThreadSubscriptionMutation(threadId = threadId, subscribe = subscribe)
            ).execute()
        }
    }

    // =========================================================================
    // LOCAL: Saved Threads (Persistence)
    // =========================================================================

    override suspend fun getSavedThreads(): List<ForumThread> {
        return savedForumThreadDao.getAll().first().map { entity ->
            ForumThread(
                id = entity.threadId,
                title = entity.title,
                body = null,
                replyCount = entity.replyCount,
                viewCount = entity.viewCount,
                likeCount = entity.likeCount,
                isLiked = entity.isLiked,
                isSubscribed = false,
                isLocked = entity.isLocked,
                authorId = 0,
                authorName = entity.authorName,
                authorAvatarUrl = entity.authorAvatarUrl,
                repliedAt = entity.repliedAt,
                replyUserName = entity.replyUserName,
                replyUserAvatarUrl = entity.replyUserAvatarUrl,
                categories = entity.categories,
                mediaTitle = entity.mediaTitle,
                mediaCoverUrl = entity.mediaCoverUrl,
                createdAt = entity.savedAt,
                updatedAt = entity.savedAt,
                siteUrl = null
            )
        }
    }

    override suspend fun saveThread(thread: ForumThread) {
        savedForumThreadDao.insert(
            SavedForumThreadEntity(
                threadId = thread.id,
                title = thread.title,
                authorName = thread.authorName,
                authorAvatarUrl = thread.authorAvatarUrl,
                replyCount = thread.replyCount,
                viewCount = thread.viewCount,
                likeCount = thread.likeCount,
                isLiked = thread.isLiked,
                isLocked = thread.isLocked,
                repliedAt = thread.repliedAt,
                replyUserName = thread.replyUserName,
                replyUserAvatarUrl = thread.replyUserAvatarUrl,
                categories = thread.categories,
                mediaTitle = thread.mediaTitle,
                mediaCoverUrl = thread.mediaCoverUrl
            )
        )
    }

    override suspend fun unsaveThread(threadId: Int) = savedForumThreadDao.delete(threadId)
    override suspend fun isThreadSaved(threadId: Int) = savedForumThreadDao.exists(threadId)

    // =========================================================================
    // PRIVATE MAPPERS
    // =========================================================================

    private fun buildForumThread(
        id: Int?,
        title: String?,
        body: String? = null,
        bodyMarkdown: String? = null,
        replyCount: Int?,
        viewCount: Int?,
        likeCount: Int?,
        isLiked: Boolean?,
        isSubscribed: Boolean?,
        isLocked: Boolean?,
        isSticky: Boolean? = null,
        userId: Int?,
        userName: String?,
        userAvatarLarge: String?,
        userDonatorTier: Int? = null,
        userDonatorBadge: String? = null,
        repliedAt: Int? = null,
        replyUserName: String? = null,
        replyUserAvatarLarge: String? = null,
        replyCommentId: Int? = null,
        createdAt: Int?,
        updatedAt: Int? = null,
        siteUrl: String? = null,
        categories: List<Pair<Int?, String?>>? = null,
        mediaTitle: String? = null,
        mediaCoverUrl: String? = null,
        mediaCover: com.anisync.android.domain.CoverImage? = null,
        mediaCategories: List<ForumMediaCategory> = emptyList()
    ) = ForumThread(
        id = id ?: 0,
        title = title ?: "(Untitled)",
        body = body,
        bodyMarkdown = bodyMarkdown,
        replyCount = replyCount ?: 0,
        viewCount = viewCount ?: 0,
        likeCount = likeCount ?: 0,
        isLiked = isLiked ?: false,
        isSubscribed = isSubscribed ?: false,
        isLocked = isLocked ?: false,
        isSticky = isSticky ?: false,
        authorId = userId ?: 0,
        authorName = userName ?: "Unknown",
        authorAvatarUrl = userAvatarLarge,
        authorDonatorTier = userDonatorTier ?: 0,
        authorDonatorBadge = userDonatorBadge,
        repliedAt = repliedAt?.toLong(),
        replyUserName = replyUserName,
        replyUserAvatarUrl = replyUserAvatarLarge,
        replyCommentId = replyCommentId,
        categories = categories?.map { (cId, cName) -> ForumCategory(cId ?: 0, cName ?: "") }
            ?: emptyList(),
        createdAt = (createdAt ?: 0).toLong(),
        updatedAt = (updatedAt ?: repliedAt ?: createdAt ?: 0).toLong(),
        siteUrl = siteUrl,
        mediaTitle = mediaTitle,
        mediaCoverUrl = mediaCoverUrl,
        mediaCover = mediaCover,
        mediaCategories = mediaCategories)

    private fun GetForumOverviewQuery.Thread.toForumThread() = buildForumThread(
        id = id,
        title = title,
        replyCount = replyCount,
        viewCount = viewCount,
        likeCount = likeCount,
        isLiked = isLiked,
        isSubscribed = isSubscribed,
        isLocked = isLocked,
        isSticky = isSticky,
        userId = user?.id,
        userName = user?.name,
        userAvatarLarge = user?.avatar?.large,
        repliedAt = repliedAt,
        replyUserName = replyUser?.name,
        replyUserAvatarLarge = replyUser?.avatar?.large,
        replyCommentId = replyCommentId,
        createdAt = createdAt,
        categories = categories?.filterNotNull()?.map { it.id to it.name },
        mediaTitle = mediaCategories?.firstOrNull()?.title?.romaji
            ?: mediaCategories?.firstOrNull()?.title?.english
            ?: mediaCategories?.firstOrNull()?.title?.native,
        mediaCoverUrl = mediaCategories?.firstOrNull()?.coverImage?.medium,
        mediaCover = com.anisync.android.domain.CoverImage.of(mediaCategories?.firstOrNull()?.coverImage?.medium, mediaCategories?.firstOrNull()?.coverImage?.large, mediaCategories?.firstOrNull()?.coverImage?.extraLarge),
        mediaCategories = mediaCategories?.filterNotNull()?.mapNotNull { media ->
            val mediaTitle = media.title?.romaji ?: media.title?.english ?: media.title?.native
            mediaTitle?.takeIf { it.isNotBlank() }?.let {
                ForumMediaCategory(
                    mediaId = media.id,
                    title = it,
                    coverUrl = media.coverImage?.medium,
                    imageColor = media.coverImage?.color,
                    coverImage = com.anisync.android.domain.CoverImage.of(
                        media.coverImage?.medium,
                        media.coverImage?.large,
                        media.coverImage?.extraLarge
                    )
                )
            }
        } ?: emptyList()
    )

    private fun GetForumThreadsQuery.Thread.toForumThread() = buildForumThread(
        id = id,
        title = title,
        body = body,
        replyCount = replyCount,
        viewCount = viewCount,
        likeCount = likeCount,
        isLiked = isLiked,
        isSubscribed = isSubscribed,
        isLocked = isLocked,
        isSticky = isSticky,
        userId = user?.id,
        userName = user?.name,
        userAvatarLarge = user?.avatar?.large,
        repliedAt = repliedAt,
        replyUserName = replyUser?.name,
        replyUserAvatarLarge = replyUser?.avatar?.large,
        replyCommentId = replyCommentId,
        createdAt = createdAt,
        categories = categories?.filterNotNull()?.map { it.id to it.name },
        mediaTitle = mediaCategories?.firstOrNull()?.title?.romaji
            ?: mediaCategories?.firstOrNull()?.title?.english
            ?: mediaCategories?.firstOrNull()?.title?.native,
        mediaCoverUrl = mediaCategories?.firstOrNull()?.coverImage?.medium,
        mediaCover = com.anisync.android.domain.CoverImage.of(mediaCategories?.firstOrNull()?.coverImage?.medium, mediaCategories?.firstOrNull()?.coverImage?.large, mediaCategories?.firstOrNull()?.coverImage?.extraLarge),
        mediaCategories = mediaCategories?.filterNotNull()?.mapNotNull { media ->
            val mediaTitle = media.title?.romaji ?: media.title?.english ?: media.title?.native
            mediaTitle?.takeIf { it.isNotBlank() }?.let {
                ForumMediaCategory(
                    mediaId = media.id,
                    title = it,
                    coverUrl = media.coverImage?.medium,
                    imageColor = media.coverImage?.color,
                    coverImage = com.anisync.android.domain.CoverImage.of(
                        media.coverImage?.medium,
                        media.coverImage?.large,
                        media.coverImage?.extraLarge
                    )
                )
            }
        } ?: emptyList()
    )

    private fun GetForumThreadQuery.Thread.toForumThread() = buildForumThread(
        id = id,
        title = title,
        body = body,
        bodyMarkdown = bodyRaw,
        replyCount = replyCount,
        viewCount = viewCount,
        likeCount = likeCount,
        isLiked = isLiked,
        isSubscribed = isSubscribed,
        isLocked = isLocked,
        isSticky = isSticky,
        userId = user?.id,
        userName = user?.name,
        userAvatarLarge = user?.avatar?.large,
        userDonatorTier = user?.donatorTier,
        userDonatorBadge = user?.donatorBadge,
        repliedAt = repliedAt,
        replyUserName = replyUser?.name,
        replyUserAvatarLarge = replyUser?.avatar?.large,
        createdAt = createdAt,
        updatedAt = updatedAt,
        siteUrl = siteUrl,
        categories = categories?.filterNotNull()?.map { it.id to it.name },
        mediaTitle = mediaCategories?.firstOrNull()?.title?.romaji
            ?: mediaCategories?.firstOrNull()?.title?.english
            ?: mediaCategories?.firstOrNull()?.title?.native,
        mediaCoverUrl = mediaCategories?.firstOrNull()?.coverImage?.medium,
        mediaCover = com.anisync.android.domain.CoverImage.of(mediaCategories?.firstOrNull()?.coverImage?.medium, mediaCategories?.firstOrNull()?.coverImage?.large, mediaCategories?.firstOrNull()?.coverImage?.extraLarge),
        mediaCategories = mediaCategories?.filterNotNull()?.mapNotNull { media ->
            val mediaTitle = media.title?.romaji ?: media.title?.english ?: media.title?.native
            mediaTitle?.takeIf { it.isNotBlank() }?.let {
                ForumMediaCategory(
                    mediaId = media.id,
                    title = it,
                    coverUrl = media.coverImage?.medium,
                    imageColor = media.coverImage?.color,
                    coverImage = com.anisync.android.domain.CoverImage.of(
                        media.coverImage?.medium,
                        media.coverImage?.large,
                        media.coverImage?.extraLarge
                    )
                )
            }
        } ?: emptyList()
    )

    private fun CreateForumThreadMutation.SaveThread.toForumThread() = buildForumThread(
        id = id,
        title = title,
        body = body,
        replyCount = replyCount,
        viewCount = viewCount,
        likeCount = likeCount,
        isLiked = isLiked,
        isSubscribed = null,
        isLocked = isLocked,
        userId = user?.id,
        userName = user?.name,
        userAvatarLarge = user?.avatar?.large,
        userDonatorTier = user?.donatorTier,
        userDonatorBadge = user?.donatorBadge,
        createdAt = createdAt,
        siteUrl = siteUrl,
        categories = categories?.filterNotNull()?.map { it.id to it.name },
        mediaCategories = mediaCategories?.filterNotNull()?.mapNotNull { media ->
            val mediaTitle = media.title?.romaji ?: media.title?.english ?: media.title?.native
            mediaTitle?.takeIf { it.isNotBlank() }?.let {
                ForumMediaCategory(
                    mediaId = media.id,
                    title = it,
                    coverUrl = media.coverImage?.medium,
                    imageColor = media.coverImage?.color,
                    coverImage = com.anisync.android.domain.CoverImage.of(
                        media.coverImage?.medium,
                        media.coverImage?.large,
                        media.coverImage?.extraLarge
                    )
                )
            }
        } ?: emptyList())

    private fun CreateForumCommentMutation.SaveThreadComment.toForumComment() = ForumComment(
        id = id ?: 0,
        body = comment ?: "",
        likeCount = likeCount ?: 0,
        isLiked = isLiked ?: false,
        authorId = user?.id ?: 0,
        authorName = user?.name ?: "Unknown",
        authorAvatarUrl = user?.avatar?.large,
        authorDonatorTier = user?.donatorTier ?: 0,
        authorDonatorBadge = user?.donatorBadge,
        createdAt = (createdAt ?: 0).toLong(),
        siteUrl = siteUrl
    )

    private fun CreateForumCommentReplyMutation.SaveThreadComment.toForumComment() = ForumComment(
        id = id ?: 0,
        body = comment ?: "",
        likeCount = likeCount ?: 0,
        isLiked = isLiked ?: false,
        authorId = user?.id ?: 0,
        authorName = user?.name ?: "Unknown",
        authorAvatarUrl = user?.avatar?.large,
        authorDonatorTier = user?.donatorTier ?: 0,
        authorDonatorBadge = user?.donatorBadge,
        createdAt = (createdAt ?: 0).toLong(),
        siteUrl = siteUrl
    )

    /**
     * Delegates to the centralized [safeApiCall] for consistent error handling.
     * Kept as a wrapper to preserve the `action` parameter for context in logs.
     */
    private suspend inline fun <T> runCatchingApi(action: String, crossinline block: suspend () -> T): Result<T> {
        return com.anisync.android.data.util.safeApiCall { block() }
    }
}