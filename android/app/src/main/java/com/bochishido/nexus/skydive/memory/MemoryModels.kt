package com.bochishido.nexus.skydive.memory

enum class MemoryKind { CORE, EPISODIC, PROCEDURAL }
enum class MemoryOrigin { USER_STATED, USER_EDITED, USER_CONFIRMED, MODEL_EXTRACTED, IMPORTED, TASK_OUTCOME }
enum class MemoryConfidence { LOW, MEDIUM, HIGH, UNRATED }
enum class MemoryVerification { USER_STATED, USER_REVIEWED, USER_CONFIRMED, UNVERIFIED, DISPUTED }
enum class MemoryStatus { ACTIVE, ARCHIVED }
enum class MemorySourceType { USER_ENTRY, USER_EDIT, USER_MESSAGE, TASK_OUTCOME, DEVICE_OBSERVATION, EXTERNAL_URL, IMPORTED_FILE }

/** Source metadata only. References may be displayed to the user but are never fetched automatically. */
data class MemorySource(
    val type: MemorySourceType,
    val label: String,
    val reference: String? = null,
    val observedAtEpochMillis: Long? = null,
    val contentSha256: String? = null,
) {
    override fun toString(): String = "MemorySource(type=$type, label=[redacted], reference=[redacted])"
}

/** A draft is persisted only when explicitlyApproved is true. Its text is deliberately redacted from logs. */
data class MemoryDraft(
    val title: String,
    val content: String,
    val kind: MemoryKind = MemoryKind.CORE,
    val origin: MemoryOrigin = MemoryOrigin.USER_STATED,
    val confidence: MemoryConfidence = MemoryConfidence.UNRATED,
    val verification: MemoryVerification = MemoryVerification.USER_STATED,
    val sources: List<MemorySource> = emptyList(),
    val explicitlyApproved: Boolean = false,
) {
    override fun toString(): String = "MemoryDraft(kind=$kind, origin=$origin, explicitlyApproved=$explicitlyApproved, text=[redacted])"
}

data class MemoryRecord(
    val id: String,
    val title: String,
    val content: String,
    val kind: MemoryKind,
    val origin: MemoryOrigin,
    val confidence: MemoryConfidence,
    val verification: MemoryVerification,
    val status: MemoryStatus,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val lastAccessedAtEpochMillis: Long?,
    val accessCount: Int,
    val sources: List<MemorySource>,
) {
    override fun toString(): String =
        "MemoryRecord(id=$id, kind=$kind, origin=$origin, verification=$verification, status=$status, text=[redacted])"
}

data class MemoryForgetReceipt(
    val token: String,
    val memoryId: String,
    val expiresAtElapsedRealtimeMs: Long,
)

class MemoryStoreException(val code: String) : IllegalStateException(code)
