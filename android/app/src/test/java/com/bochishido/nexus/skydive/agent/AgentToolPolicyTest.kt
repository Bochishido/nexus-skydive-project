package com.bochishido.nexus.skydive.agent

import org.junit.Assert.*
import org.junit.Test

class AgentToolPolicyTest {
    private fun parse(name: String, args: Map<String, Any?> = emptyMap()) =
        AgentToolPolicy.parse(name, args)

    @Test
    fun directToolApprovalDeadlineUsesMonotonicThirtySecondExpiry() {
        assertEquals(31_000L, AgentToolApprovalPolicy.expiryAt(1_000L))
        assertFalse(AgentToolApprovalPolicy.isExpired(31_000L, 30_999L))
        assertTrue(AgentToolApprovalPolicy.isExpired(31_000L, 31_000L))
        assertTrue(AgentToolApprovalPolicy.isExpired(31_000L, 31_001L))
    }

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
    fun accessibleClickRequiresExactFreshSemanticSelectorAndArmedSession() {
        val proposal = parse(
            "click_accessible_element",
            mapOf(
                "observation_id" to "com.example.app:4:10000",
                "package_name" to "com.example.app",
                "target_key" to "0.1.2",
                "expected_label" to "Settings",
                "expected_class" to "android.widget.Button",
            ),
        )

        assertNotNull(proposal)
        assertTrue(proposal!!.requiresArmedSession)
        assertEquals("com.example.app", proposal.arguments["package_name"])
        assertEquals("0.1.2", proposal.arguments["target_key"])
        assertTrue(proposal.summary.contains("Settings"))
    }

    @Test
    fun accessibleClickRejectsDangerousLabelsMalformedPathsAndExtraArguments() {
        val base = mapOf(
            "observation_id" to "com.example.app:4:10000",
            "package_name" to "com.example.app",
            "target_key" to "0.1.2",
            "expected_label" to "Settings",
            "expected_class" to "android.widget.Button",
        )
        assertNull(parse("click_accessible_element", base + ("expected_label" to "Delete account")))
        assertNull(parse("click_accessible_element", base + ("target_key" to "0.-1")))
        assertNull(parse("click_accessible_element", base + ("unexpected" to "extra")))
        assertNull(parse("click_accessible_element", base + ("expected_label" to 42)))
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

    @Test
    fun stripsBidiControlsFromApprovalReasonsButPreservesMyanmarJoiners() {
        val bidiControls = "\u061C\u200E\u200F\u202A\u202B\u202C\u202D\u202E\u2066\u2067\u2068\u2069"
        val myanmarShapingControls = "\u1000\u200C\u1001\u200D\u1002"
        val proposal = parse(
            "open_installed_app",
            mapOf(
                "package_name" to "com.android.settings",
                "reason" to ("Open " + bidiControls + myanmarShapingControls + " settings"),
            ),
        )

        assertNotNull(proposal)
        assertEquals(
            "Open " + myanmarShapingControls + " settings",
            proposal!!.arguments["reason"],
        )
    }
}
