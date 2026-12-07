package com.cuppa.coffee.data.sync

/** What the last sync did, which is the one line Settings shows. */
enum class SyncStatus {
    SYNCED,
    OFFLINE,

    /** Nothing was sent because the device is signed out or the session expired. */
    SIGNED_OUT,

    /** The local write stands, but the account copy did not accept it yet. */
    NOT_ON_ACCOUNT,

    /** The build has no URL or key, so accounts cannot be reached. */
    UNAVAILABLE,
}

/** The ids the device knew after the last successful sync, plus the row's revision. */
data class SyncState(
    val syncedIds: Set<String> = emptySet(),
    val remoteRevision: Long = 0,
    val hasAccountCopy: Boolean = false,
)

/** The persisted token file. Kept apart from the settings and the brew snapshot. */
interface SessionProvider {
    suspend fun session(): AccountSession?
    suspend fun replace(session: AccountSession)
    suspend fun clear()
}

/**
 * The persisted arrival bookkeeping. Deletions made on the account are only
 * honoured for ids recorded here, so a device never deletes a record it has not
 * seen in the account.
 */
interface SyncStateStore {
    suspend fun read(): SyncState
    suspend fun write(state: SyncState)
}
