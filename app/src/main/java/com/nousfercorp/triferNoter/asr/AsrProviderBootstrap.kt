package com.nousfercorp.triferNoter.asr

/** Describes the session provider requested from Sherpa and any CPU fallback. */
internal data class AsrSession<T>(
    val value: T,
    val provider: String,
    val fellBackFromNnapi: Boolean = false,
)

/**
 * Opens an ASR session with a stable CPU fallback. This reports the Sherpa provider used to create the
 * session; NNAPI provider selection alone cannot prove that a device driver executes work on its NPU/GPU.
 */
internal fun <T> createAsrSession(requestedProvider: String, create: (String) -> T): AsrSession<T> {
    if (requestedProvider != "nnapi") return AsrSession(create("cpu"), "cpu")

    return try {
        AsrSession(create("nnapi"), "nnapi")
    } catch (_: Exception) {
        AsrSession(create("cpu"), "cpu", fellBackFromNnapi = true)
    } catch (_: LinkageError) {
        AsrSession(create("cpu"), "cpu", fellBackFromNnapi = true)
    }
}
