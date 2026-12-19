package com.bochishido.nexus.skydive.runtime

import androidx.lifecycle.ViewModel
import com.bochishido.nexus.skydive.model.LiteRtMultimodalRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Retains the native model runtime across Activity recreation and disposes it
 * when the owning screen is permanently removed.
 */
class SkydiveRuntimeViewModel : ViewModel() {
    @Volatile
    var runtime: LiteRtMultimodalRuntime? = null

    override fun onCleared() {
        val activeRuntime = runtime
        runtime = null

        if (activeRuntime != null) {
            val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            cleanupScope.launch {
                try {
                    activeRuntime.close()
                } finally {
                    cleanupScope.cancel()
                }
            }
        }

        super.onCleared()
    }
}
