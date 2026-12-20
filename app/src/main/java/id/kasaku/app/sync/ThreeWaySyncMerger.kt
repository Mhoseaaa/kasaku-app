package id.kasaku.app.sync

import id.kasaku.app.data.local.SyncStateEntity
import java.security.MessageDigest

data class MergePlan(
    val toPush: List<SyncTableRow>,
    val toPull: List<SyncTableRow>,
    val nextSyncStates: List<SyncStateEntity>,
    val conflicts: List<SyncConflict>,
)

/**
 * Deterministic 3-way hash merge between local Room rows, remote Google Sheet rows,
 * and last-synced base hashes stored in `sync_state`.
 *
 * Conflict policy: Last-Write-Wins by `updatedAt`; exact ties favor local so the
 * device owner's edits are not silently overwritten.
 */
object ThreeWaySyncMerger {

    fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        val out = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            out.append(HEX_CHARS[v ushr 4])
            out.append(HEX_CHARS[v and 0x0F])
        }
        return out.toString()
    }

    fun canonicalHash(row: SyncTableRow): String =
        sha256Hex("${row.tableName}|${row.rowId}|${row.deletedAt ?: -1L}|${row.payloadJson}")

    fun merge(
        baseStates: Map<Pair<String, String>, SyncStateEntity>,
        localRows: List<SyncTableRow>,
        remoteRows: List<SyncTableRow>,
        nowMillis: Long,
    ): MergePlan {
        val localByKey = localRows.associateBy { it.tableName to it.rowId }
        val remoteByKey = remoteRows.associateBy { it.tableName to it.rowId }
        val allKeys = (localByKey.keys + remoteByKey.keys + baseStates.keys)
            .sortedWith(compareBy({ it.first }, { it.second }))

        val toPush = mutableListOf<SyncTableRow>()
        val toPull = mutableListOf<SyncTableRow>()
        val nextStates = mutableListOf<SyncStateEntity>()
        val conflicts = mutableListOf<SyncConflict>()

        for (key in allKeys) {
            val local = localByKey[key]
            val remote = remoteByKey[key]
            val base = baseStates[key]
            val localHash = local?.let(::canonicalHash)
            val remoteHash = remote?.let(::canonicalHash)
            val baseHash = base?.baseHash

            when {
                local != null && remote == null -> {
                    // Only exists locally: push new or re-push if not yet known remotely.
                    toPush += local
                    nextStates += SyncStateEntity(
                        tableName = local.tableName,
                        rowId = local.rowId,
                        baseHash = localHash!!,
                        baseJson = local.payloadJson,
                        lastSyncedAt = nowMillis,
                    )
                }

                local == null && remote != null -> {
                    // Only exists remotely: pull into Room.
                    toPull += remote
                    nextStates += SyncStateEntity(
                        tableName = remote.tableName,
                        rowId = remote.rowId,
                        baseHash = remoteHash!!,
                        baseJson = remote.payloadJson,
                        lastSyncedAt = nowMillis,
                    )
                }

                local != null && remote != null -> {
                    if (localHash == remoteHash) {
                        // Converged.
                        nextStates += SyncStateEntity(
                            tableName = local.tableName,
                            rowId = local.rowId,
                            baseHash = localHash!!,
                            baseJson = local.payloadJson,
                            lastSyncedAt = nowMillis,
                        )
                    } else if (baseHash != null && localHash == baseHash && remoteHash != baseHash) {
                        // Only remote changed since last sync.
                        toPull += remote
                        nextStates += SyncStateEntity(
                            tableName = remote.tableName,
                            rowId = remote.rowId,
                            baseHash = remoteHash!!,
                            baseJson = remote.payloadJson,
                            lastSyncedAt = nowMillis,
                        )
                    } else if (baseHash != null && remoteHash == baseHash && localHash != baseHash) {
                        // Only local changed since last sync.
                        toPush += local
                        nextStates += SyncStateEntity(
                            tableName = local.tableName,
                            rowId = local.rowId,
                            baseHash = localHash!!,
                            baseJson = local.payloadJson,
                            lastSyncedAt = nowMillis,
                        )
                    } else {
                        // Both sides changed (or initial sync with differing rows): LWW by updatedAt, ties favor local.
                        if (local.updatedAt >= remote.updatedAt) {
                            toPush += local
                            conflicts += SyncConflict(local.tableName, local.rowId, winner = "LOCAL")
                            nextStates += SyncStateEntity(
                                tableName = local.tableName,
                                rowId = local.rowId,
                                baseHash = localHash!!,
                                baseJson = local.payloadJson,
                                lastSyncedAt = nowMillis,
                            )
                        } else {
                            toPull += remote
                            conflicts += SyncConflict(remote.tableName, remote.rowId, winner = "REMOTE")
                            nextStates += SyncStateEntity(
                                tableName = remote.tableName,
                                rowId = remote.rowId,
                                baseHash = remoteHash!!,
                                baseJson = remote.payloadJson,
                                lastSyncedAt = nowMillis,
                            )
                        }
                    }
                }
            }
        }

        return MergePlan(
            toPush = toPush,
            toPull = toPull,
            nextSyncStates = nextStates,
            conflicts = conflicts,
        )
    }

    private const val HEX_CHARS = "0123456789abcdef"
}
