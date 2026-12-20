package com.bochishido.nexus.skydive.agent

import com.google.ai.edge.litertlm.ToolCall
import org.junit.Assert.*
import org.junit.Test

class AgentToolPolicyTest {
    @Test fun allowsKnownNoArgumentTools() {
        val names = listOf("request_screen_observation", "read_current_screen_observation",
            "clear_current_screen_observation", "get_skydive_status")
        names.forEach { assertNotNull(AgentToolPolicy.parse(ToolCall(it, emptyMap()))) }
        assertFalse(AgentToolPolicy.parse(ToolCall(names.first(), emptyMap()))!!.requiresArmedSession)
    }

    @Test fun openAppRequiresExactPackageAndReason() {
        val proposal = AgentToolPolicy.parse(ToolCall("open_installed_app", mapOf(
            "package_name" to "com.android.settings",
            "reason" to "Open network settings for the requested change",
        )))
        assertNotNull(proposal)
        assertTrue(proposal!!.requiresArmedSession)
        assertEquals("com.android.settings", proposal.arguments["package_name"])
    }

    @Test fun rejectsUnknownAndExtraArguments() {
        assertNull(AgentToolPolicy.parse(ToolCall("delete_all_files", emptyMap())))
        assertNull(AgentToolPolicy.parse(ToolCall("request_screen_observation",
            mapOf("package_name" to "com.example.app"))))
    }

    @Test fun rejectsMalformedPackageNames() {
        listOf("", "com..example", ".com.example", "com.example.",
            "com.example; rm -rf", "com.example/Activity").forEach { packageName ->
            assertNull(AgentToolPolicy.parse(ToolCall("open_installed_app", mapOf(
                "package_name" to packageName,
                "reason" to "Open the app requested by the user",
            ))))
        }
    }

    @Test fun rejectsMissingOrNonStringArguments() {
        assertNull(AgentToolPolicy.parse(ToolCall("open_installed_app",
            mapOf("package_name" to "com.example.app"))))
        assertNull(AgentToolPolicy.parse(ToolCall("open_installed_app",
            mapOf("package_name" to "com.example.app", "reason" to 42))))
    }

    @Test fun reasonIsCappedAndBlankReasonRejected() {
        val proposal = AgentToolPolicy.parse(ToolCall("open_installed_app", mapOf(
            "package_name" to "com.example.app", "reason" to "A".repeat(220),
        )))
        assertEquals(180, proposal!!.arguments["reason"]!!.length)
        assertNull(AgentToolPolicy.parse(ToolCall("open_installed_app", mapOf(
            "package_name" to "com.example.app", "reason" to "  ",
        ))))
    }

    @Test fun catalogIsBounded() {
        assertEquals(5, NexusAgentToolCatalog.providers.size)
    }
}
