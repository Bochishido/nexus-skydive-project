
package com.bochishido.nexus.skydive

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.accessibilityservice.AccessibilityServiceInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bochishido.nexus.skydive.accessibility.SkydiveAccessibilityService
import com.bochishido.nexus.skydive.runtime.ExecutionGate
import com.bochishido.nexus.skydive.runtime.ExecutionGateSnapshot
import com.bochishido.nexus.skydive.ui.SkydiveDashboard

class MainActivity : ComponentActivity() {
    private var gateState by mutableStateOf(ExecutionGate.snapshot())
    private var gateSubscription: AutoCloseable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshAccessibilityState()

        gateSubscription = ExecutionGate.observe { snapshot ->
            runOnUiThread {
                gateState = snapshot
            }
        }

        setContent {
            SkydiveDashboard(
                gate = gateState,
                onOpenAccessibilitySettings = {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                onArmGate = {
                    ExecutionGate.armSession()
                    gateState = ExecutionGate.snapshot()
                },
                onEmergencyStop = {
                    ExecutionGate.emergencyStop()
                    gateState = ExecutionGate.snapshot()
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        refreshAccessibilityState()
    }

    override fun onDestroy() {
        gateSubscription?.close()
        gateSubscription = null
        super.onDestroy()
    }

    private fun refreshAccessibilityState() {
        val manager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        val isEnabled = manager
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { service ->
                val info = service.resolveInfo?.serviceInfo
                info?.packageName == packageName &&
                    info.name == SkydiveAccessibilityService::class.java.name
            }

        ExecutionGate.updateAccessibilityEnabled(isEnabled)
        gateState = ExecutionGate.snapshot()
    }
}
