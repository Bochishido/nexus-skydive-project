package com.bochishido.nexus.skydive.model

/**
 * Bounds storage-manager queries while preserving periodic free-space checks.
 *
 * Import performs one complete preflight before opening the selected source.
 * Known-size files are rechecked every 16 MiB; unknown-size streams are
 * rechecked every 8 MiB because their final storage requirement is not known.
 */
object ModelImportStoragePolicy {
    const val KNOWN_SIZE_RECHECK_INTERVAL_BYTES = 16L * 1024L * 1024L
    const val UNKNOWN_SIZE_RECHECK_INTERVAL_BYTES = 8L * 1024L * 1024L

    fun shouldRecheckStorage(
        copiedBytes: Long,
        lastCheckedBytes: Long,
        hasDeclaredSize: Boolean,
    ): Boolean {
        if (copiedBytes < 0L || lastCheckedBytes < 0L || copiedBytes < lastCheckedBytes) {
            return true
        }
        val interval = if (hasDeclaredSize) {
            KNOWN_SIZE_RECHECK_INTERVAL_BYTES
        } else {
            UNKNOWN_SIZE_RECHECK_INTERVAL_BYTES
        }
        return copiedBytes - lastCheckedBytes >= interval
    }
}
