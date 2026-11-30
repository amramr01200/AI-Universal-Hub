package com.aiuniversalhub.cloud

import com.aiuniversalhub.brain.HubKnowledgeStore
import com.aiuniversalhub.brain.KnowledgeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

data class CloudSyncReport(
    val uploaded: Int,
    val downloaded: Int,
    val conflicts: Int
)

/**
 * Explicit, bounded sync for saved knowledge only.
 * When the same ID differs on both sides, it reports a conflict instead of
 * silently overwriting either copy. Provider keys and chat histories are excluded.
 */
class CloudKnowledgeSync(
    private val local: HubKnowledgeStore,
    private val cloud: SupabaseRestClient
) {
    suspend fun sync(limit: Int = 100): CloudSyncReport {
        val safeLimit = limit.coerceIn(1, 100)
        val remote = cloud.recentKnowledge(safeLimit)
        val remoteById = remote.associateBy { it.id }
        val localRows = withContext(Dispatchers.IO) { local.recent(safeLimit) }

        var downloaded = 0
        var conflicts = 0
        for (item in remote) {
            val localItem = localRows.firstOrNull { it.id == item.id }
            if (localItem == null) {
                val created = item.updatedAt?.let {
                    runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
                } ?: System.currentTimeMillis()
                val imported = KnowledgeItem(item.id, item.category, item.title, item.body, item.source, created)
                if (withContext(Dispatchers.IO) { local.insertKnowledgeIfMissing(imported) }) downloaded++
            } else if (
                localItem.category != item.category || localItem.title != item.title ||
                localItem.body != item.body || localItem.source != item.source
            ) {
                conflicts++
            }
        }

        var uploaded = 0
        for (item in localRows) {
            if (item.id !in remoteById) {
                cloud.upsertKnowledge(CloudKnowledge(item.id, item.category, item.title, item.body, item.source))
                uploaded++
            }
        }
        return CloudSyncReport(uploaded, downloaded, conflicts)
    }
}
