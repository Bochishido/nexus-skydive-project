package com.bochishido.nexus.skydive.agent

import org.junit.Assert.*
import org.junit.Test

class AgentToolPolicyTest {
    private fun parse(name: String, args: Map<String, Any?> = emptyMap()) =
        AgentToolPolicy.parse(name, args)

    @Test
    fun allowsKnownNoArgumentTools() {
        val names = listOf(
            "request_screen_observation",
            "read_current_screen_observation",
            "clear_current_screen_observation",
            "get_skydive_status",
        )
        names.forEach { assertNotNull(parse(it)) }
        assertFalse(parse(names.first())!!.requiresArmedSession)
    }

    @Test
    fun openAppRequiresExactPackageAndReason() {
        val proposal = parse(
            "open_installed_app",
            mapOf(
                "package_name" to "com.android.settings",
                "reason" to "Open network settings for the requested change",
            ),
        )
        assertNotNull(proposal)
        assertTrue(proposal!!.requiresArmedSession)
        assertEquals("com.android.settings", proposal.arguments["package_name"])
    }

    @Test
    fun rejectsUnknownToolsAndExtraArguments() {
        assertNull(parse("delete_all_files"))
        assertNull(parse("request_screen_observation", mapOf("package_name" to "com.example.app")))
    }

    @Test
    fun rejectsMalformedPackageNames() {
        listOf("", "com..example", ".com.example", "com.example.",
            "com.example; rm -rf", "com.example/Activity").forEach { packageName ->
            assertNull(parse(
                "open_installed_app",
                mapOf(
                    "package_name" to packageName,
                    "reason" to "Open the app requested by the user",
                ),
            ))
        }
    }

    @Test
    fun rejectsMissingOrNonStringArguments() {
        assertNull(parse("open_installed_app", mapOf("package_name" to "com.example.app")))
        assertNull(parse(
            "open_installed_app",
            mapOf("package_name" to "com.example.app", "reason" to 42),
        ))
    }

    @Test
    fun reasonIsCappedAndBlankReasonRejected() {
        val proposal = parse(
            "open_installed_app",
            mapOf("package_name" to "com.example.app", "reason" to "A".repeat(220)),
        )
        assertEquals(180, proposal!!.arguments["reason"]!!.length)
        assertNull(parse(
            "open_installed_app",
            mapOf("package_name" to "com.example.app", "reason" to "  "),
        ))
    }
}
