package com.nousfercorp.triferNoter.asr

import android.content.Context

/** Pilihan backend ASR Sherpa. NNAPI meminta driver Android memilih akselerator; tidak menjamin NPU. */
class AsrRuntimePreferences(context: Context) {
    private val prefs = context.getSharedPreferences("asr_runtime", Context.MODE_PRIVATE)
    fun provider(): String = if (prefs.getString("provider", "cpu") == "nnapi") "nnapi" else "cpu"
    fun setProvider(provider: String) { prefs.edit().putString("provider", if (provider == "nnapi") "nnapi" else "cpu").apply() }
}
