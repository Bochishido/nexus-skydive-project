package com.bochishido.nexus.skydive

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bochishido.nexus.skydive.agent.AgentActionJournal
import com.bochishido.nexus.skydive.agent.AgentActionJournalStatus
import com.bochishido.nexus.skydive.agent.AgentApprovalCapabilityException
import com.bochishido.nexus.skydive.agent.AgentApprovalCapabilityStore
import com.bochishido.nexus.skydive.agent.AgentTaskExecutionCoordinator
import com.bochishido.nexus.skydive.agent.AgentTaskExecutionCoordinatorException
import com.bochishido.nexus.skydive.agent.AgentTaskExecutionJournal
import com.bochishido.nexus.skydive.agent.AgentTaskGraphInput
import com.bochishido.nexus.skydive.agent.AgentTaskGraphStore
import com.bochishido.nexus.skydive.agent.AgentTaskStepPlan
import com.bochishido.nexus.skydive.agent.AgentTaskBudget
import com.bochishido.nexus.skydive.agent.AgentTaskStatus
import com.bochishido.nexus.skydive.agent.AgentTaskDispatchResult
import com.bochishido.nexus.skydive.agent.RegisteredAndroidTaskToolAdapter
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import android.content.Intent
import org.json.JSONObject
import java.security.MessageDigest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Until
import androidx.test.uiautomator.ResultsReporter
import androidx.test.uiautomator.activeWindow
import androidx.test.uiautomator.takeScreenshot
import androidx.test.uiautomator.saveToFile
import androidx.test.uiautomator.uiAutomator
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * First real-Android UI qualification slice for the M1.5 self-test bridge.
 *
 * It uses a clean CI emulator and the side-by-side M1.4 debug package. It does
 * not request microphone, camera, Accessibility, network, or model-download
 * permissions. Screenshots are attached to the instrumentation result bundle.
 */
@RunWith(AndroidJUnit4::class)
class SkydiveNavigationInstrumentedTest {
    @Test
    fun appLaunchesAndPrimaryDestinationsRenderWithScreenshots() = uiAutomator {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val appPackage = instrumentation.targetContext.packageName
        val device = UiDevice.getInstance(instrumentation)

        SkydiveTestAppLauncher.launch(instrumentation.targetContext, device)

        val reporter = ResultsReporter("NEXUS Skydive Android 15 navigation")
        val screenshotDirectory = File(
            instrumentation.targetContext.getExternalFilesDir(null) ?: instrumentation.targetContext.filesDir,
            "pec-m1-5",
        )
        check(screenshotDirectory.exists() || screenshotDirectory.mkdirs())

        fun captureEvidence(filename: String, title: String) {
            val resultFile = reporter.addNewFile(filename = filename, title = title)
            device.activeWindow().takeScreenshot().saveToFile(resultFile)
            resultFile.copyTo(File(screenshotDirectory, filename), overwrite = true)
        }

        captureEvidence(
            filename = "00-home.jpg",
            title = "NEXUS Skydive immediately after Android 15 emulator launch",
        )

        val destinations = listOf("Overview", "Tasks", "Activity", "Settings")
        destinations.forEachIndexed { index, destination ->
            clickVisibleText(device, destination)
            device.waitForIdle()
            when (destination) {
                "Overview" -> {
                    waitForVisibleText(device, "System overview")
                    assertPageContentBelowHeader(device, "System overview")
                }
                "Tasks" -> {
                    waitForVisibleText(device, "Task proposals")
                    assertPageContentBelowHeader(device, "Task proposals")
                }
                "Activity" -> {
                    waitForVisibleText(device, "EVENT JOURNAL")
                    assertPageContentBelowHeader(device, "EVENT JOURNAL")
                }
                "Settings" -> {
                    waitForVisibleText(device, "05 / PREFERENCES")
                    assertPageContentBelowHeader(device, "05 / PREFERENCES")
                }
            }

            captureEvidence(
                filename = "%02d-%s.jpg".format(index + 1, destination.lowercase()),
                title = "NEXUS Skydive $destination destination on Android 15 emulator",
            )

            if (destination == "Tasks") {
                scrollTaskObjectiveToHeaderAndAssert(device)
                captureEvidence(
                    filename = "20-new-local-task-section-below-fixed-header.jpg",
                    title = "NEXUS Skydive NEW LOCAL TASK section remains below the fixed AppHeader while scrolling",
                )
                scrollToBottomAndAssertLocalTaskState(device)
                captureEvidence(
                    filename = "21-local-task-records-above-navigation.jpg",
                    title = "NEXUS Skydive final local-task state remaining above the fixed bottom NavigationBar",
                )
                scrollToTop(device)
            }

            if (destination == "Settings") {
                scrollUntilVisible(device, "DEVICE SELF-TEST")
                clickVisibleText(device, "DEVICE SELF-TEST")
                clickVisibleText(device, "Run safe device self-test")
                waitForVisibleText(device, "Report ready", 20_000)

                // Verify the actual app-private persisted report, schema bound and digest.
                val reportFile = File(
                    instrumentation.targetContext.filesDir,
                    "diagnostics/latest-device-self-test.json",
                )
                check(reportFile.isFile && reportFile.length() in 1L..(32L * 1024L))
                val leftoverSelfTestFiles = instrumentation.targetContext.cacheDir
                    .listFiles()
                    ?.filter { it.name.startsWith("nexus-device-self-test-") }
                    .orEmpty()
                check(leftoverSelfTestFiles.isEmpty()) {
                    "Device Self-Test left temporary private-storage files behind"
                }
                val encodedReport = reportFile.readText()
                val reportRoot = JSONObject(encodedReport)
                check(reportRoot.keys().asSequence().toSet() == setOf("payload", "payloadSha256"))
                val payload = reportRoot.getJSONObject("payload")
                check(payload.getString("schemaVersion") == "nexus-device-self-test/v1")
                check(
                    payload.keys().asSequence().toSet() == setOf(
                        "schemaVersion", "source", "reportId", "createdAtEpochMs",
                        "app", "device", "capabilities", "checks", "limitations",
                    ),
                )
                val appInfo = payload.getJSONObject("app")
                check(appInfo.getString("packageName") == appPackage)
                check(appInfo.getString("versionName") == "0.1.0-alpha.33")
                check(appInfo.getInt("versionCode") == 33)
                check(appInfo.getString("sourceCommit").matches(Regex("[0-9a-fA-F]{40}")))
                check(appInfo.getString("sourceBranch") == BuildConfig.SOURCE_BRANCH)
                check(
                    appInfo.keys().asSequence().toSet() == setOf(
                        "versionName", "versionCode", "packageName", "sourceCommit",
                        "sourceBranch", "buildType", "supportedAbis",
                    ),
                )
                val deviceInfo = payload.getJSONObject("device")
                check(
                    deviceInfo.keys().asSequence().toSet() == setOf(
                        "manufacturer", "model", "androidApiLevel", "totalMemoryBytes",
                        "availableMemoryBytes", "availableStorageBytes", "thermalStatus",
                    ),
                )
                val capabilities = payload.getJSONObject("capabilities")
                check(capabilities.getBoolean("androidKeystoreAvailable"))
                check(!capabilities.getBoolean("cameraPermissionGranted"))
                check(!capabilities.getBoolean("microphonePermissionGranted"))
                val checkResults = payload.getJSONArray("checks")
                val permissionStatuses = (0 until checkResults.length()).associate { index ->
                    val item = checkResults.getJSONObject(index)
                    item.getString("testId") to item.getString("status")
                }
                check(permissionStatuses["app.identity"] == "PASS")
                check(permissionStatuses["storage.private_round_trip"] == "PASS")
                check(permissionStatuses["keystore.provider"] == "PASS")
                check(permissionStatuses["device.memory_snapshot"] == "PASS")
                check(permissionStatuses["device.storage_snapshot"] == "PASS")
                check(permissionStatuses["device.thermal_snapshot"] in setOf("PASS", "NOT_RUN"))
                check(permissionStatuses["permission.camera_state"] == "BLOCKED")
                check(permissionStatuses["permission.microphone_state"] == "BLOCKED")
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest(payload.toString().toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it.toInt() and 0xff) }
                check(digest == reportRoot.getString("payloadSha256"))

                // Confirm Android exposes at least one text-share handler without sending anything.
                val shareIntent = Intent(Intent.ACTION_SEND).setType("text/plain")
                check(instrumentation.targetContext.packageManager.queryIntentActivities(shareIntent, 0).isNotEmpty())

                scrollUntilVisible(device, "Review and share report")
                clickVisibleText(device, "Review and share report")
                waitForVisibleText(device, "Review diagnostic report")
                waitForVisibleText(device, "APP & BUILD")
                // The report is intentionally a bounded, internally scrollable dialog.
                // Verify each section as it is brought into the visible viewport instead
                // of requiring off-screen text to appear in UiAutomator's visible tree.
                scrollUntilVisible(device, "DEVICE")
                waitForVisibleText(device, "DEVICE")
                scrollUntilVisible(device, "CAPABILITIES")
                waitForVisibleText(device, "CAPABILITIES")
                scrollUntilVisible(device, "CHECK RESULTS")
                waitForVisibleText(device, "CHECK RESULTS")
                waitForVisibleTextContaining(device, "BLOCKED")
                check(device.findObject(By.textContains("schemaVersion")) == null) {
                    "The diagnostic preview must not expose the raw serialized JSON as its primary UI."
                }
                captureEvidence(
                    filename = "05-device-self-test-report-preview.jpg",
                    title = "NEXUS Skydive diagnostic report preview before user-selected sharing",
                )
                // Open the Android Sharesheet only after the full report was reviewed.
                clickVisibleText(device, "Share report")
                // Android 15's text ACTION_SEND chooser exposes the system heading
                // "Sharing text"; OEM/system wording does not preserve the app chooser title.
                waitForVisibleText(device, "Sharing text")
                waitForVisibleTextContaining(device, "nexus-device-self-test")
                captureEvidence(
                    filename = "06-device-self-test-sharesheet.jpg",
                    title = "Android Sharesheet opened only after the user reviewed the diagnostic report",
                )
                device.pressBack()
                check(waitForAppToBeVisible(appPackage, timeoutMs = 10_000))
                captureEvidence(
                    filename = "07-device-self-test.jpg",
                    title = "NEXUS Skydive safe device self-test result after dismissing the Sharesheet",
                )

            }
        }

        // Safety is a dashboard action, not a Settings control. Return to Chat before opening it.
        clickVisibleText(device, "Chat")
        device.waitForIdle()

        clickVisibleTextContaining(device, "SAFETY")
        device.waitForIdle()

        captureEvidence(
            filename = "09-approvals.jpg",
            title = "NEXUS Skydive Approvals destination opened from Safety",
        )

        reporter.reportToInstrumentation()
    }

    @Test
    fun localTaskCanBeDeniedWithoutDispatching() = uiAutomator {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val appPackage = instrumentation.targetContext.packageName
        val device = UiDevice.getInstance(instrumentation)

        SkydiveTestAppLauncher.launch(instrumentation.targetContext, device)

        clickVisibleText(device, "Tasks")
        waitForVisibleText(device, "Task proposals")
        scrollUntilVisible(device, "Create local task proposal")
        clickVisibleText(device, "Create local task proposal", 15_000)
        check(waitUntil(15_000L) {
            device.findObject(By.textContains("created as PROPOSED")) != null
        }) {
            "The create control was tapped but no proposal result appeared. " +
                "currentPackage=${device.currentPackageName}"
        }
        // Scroll only after the asynchronous task-creation operation has completed.
        scrollUntilVisibleContaining(device, "created as PROPOSED", attempts = 16)
        waitForVisibleTextContaining(device, "created as PROPOSED", 15_000)
        scrollUntilVisible(device, "Accept this local task")
        clickVisibleText(device, "Accept this local task", 15_000)
        scrollUntilVisibleUpContaining(device, "accepted locally")
        waitForVisibleTextContaining(device, "accepted locally")
        scrollUntilVisibleStartingWith(device, "Request approval for:")
        clickVisibleTextStartingWith(device, "Request approval for:", 15_000)
        // The task card exposes the current state. The Approvals destination below
        // independently confirms that the one-shot capability is actually pending.
        scrollUntilVisible(device, "AWAITING APPROVAL")
        waitForVisibleText(device, "AWAITING APPROVAL", 15_000)
        clickVisibleTextContaining(device, "SAFETY")
        waitForVisibleText(device, "Approvals")
        scrollUntilVisible(device, "WAITING FOR YOUR DECISION")
        waitForVisibleText(device, "WAITING FOR YOUR DECISION")
        captureApprovalEvidence(device, instrumentation)

        scrollUntilVisible(device, "Deny")
        clickVisibleText(device, "Deny")
        scrollUntilVisible(device, "No pending native task approval")
        waitForVisibleText(device, "No pending native task approval")
        check(device.findObject(By.text("WAITING FOR YOUR DECISION")) == null) {
            "A denied task approval remained visible after the denial was recorded."
        }
        captureApprovalEvidence(device, instrumentation)
    }


    @Test
    fun localReadOnlyTaskApprovalCanBeConsumedOnce() = uiAutomator {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val appPackage = instrumentation.targetContext.packageName
        val device = UiDevice.getInstance(instrumentation)

        SkydiveTestAppLauncher.launch(instrumentation.targetContext, device)
        clickVisibleText(device, "Tasks")
        waitForVisibleText(device, "Task proposals")
        scrollUntilVisible(device, "Create local task proposal")
        clickVisibleText(device, "Create local task proposal", 15_000)
        check(waitUntil(15_000L) {
            device.findObject(By.textContains("created as PROPOSED")) != null
        }) {
            "The create control was tapped but no proposal result appeared. " +
                "currentPackage=${device.currentPackageName}"
        }
        // Scroll only after the asynchronous task-creation operation has completed.
        scrollUntilVisibleContaining(device, "created as PROPOSED", attempts = 16)
        waitForVisibleTextContaining(device, "created as PROPOSED", 15_000)
        scrollUntilVisible(device, "Accept this local task")
        clickVisibleText(device, "Accept this local task", 15_000)
        scrollUntilVisibleUpContaining(device, "accepted locally")
        waitForVisibleTextContaining(device, "accepted locally")
        scrollUntilVisibleStartingWith(device, "Request approval for:")
        clickVisibleTextStartingWith(device, "Request approval for:", 15_000)
        // The pending-approval action is the durable signal that the task is awaiting
        // a decision. Verify it, then independently confirm the capability on Approvals.
        scrollUntilVisible(device, "Cancel pending approval")
        waitForVisibleText(device, "Cancel pending approval", 15_000)
        clickVisibleTextContaining(device, "SAFETY")
        scrollUntilVisible(device, "Approve once")
        waitForVisibleText(device, "Approve once")
        clickVisibleText(device, "Approve once")
        scrollUntilVisible(device, "No pending native task approval")
        waitForVisibleText(device, "No pending native task approval", 15_000)
    }

    @Test
    fun approvalExpiryAndDuplicateConsumptionFailClosedOnAndroidRuntime() = uiAutomator {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "pec-m1-5-coordinator-" + UUID.randomUUID())
        check(directory.mkdirs())
        val session = UUID.randomUUID().toString()
        val taskStore = AgentTaskGraphStore(File(directory, "tasks.json"), session)
        val approvalStore = AgentApprovalCapabilityStore(File(directory, "approvals.json"), session)
        val executionJournal = AgentTaskExecutionJournal(File(directory, "execution.json"), session)
        val dispatchCount = AtomicInteger()
        val coordinator = AgentTaskExecutionCoordinator(
            taskStore = taskStore,
            capabilityStore = approvalStore,
            executionJournal = executionJournal,
            adapter = RegisteredAndroidTaskToolAdapter {
                dispatchCount.incrementAndGet()
                AgentTaskDispatchResult.AcceptedUnverified("deterministic Android instrumentation fixture")
            },
            processSessionId = session,
        )
        val wallNow = 1_800_000_000_000L
        val elapsedNow = 25_000L

        try {
            fun createPlannedTask(taskId: String, timestamp: Long) : com.bochishido.nexus.skydive.agent.AgentTaskGraph {
                val proposal = coordinator.createLocalTask(
                    AgentTaskGraphInput(
                        objective = "Read the local NEXUS runtime status",
                        successCriteria = "The registered read-only status adapter returns a bounded result",
                        steps = listOf(
                            AgentTaskStepPlan(
                                id = "read-status",
                                description = "Read local runtime status",
                                acceptanceCriteria = "The local status adapter returns a result",
                                toolName = "get_skydive_status",
                                timeoutMs = 10_000L,
                            ),
                        ),
                        budget = AgentTaskBudget(maxSteps = 1, maxToolCalls = 1, maxElapsedMs = 30_000L),
                        id = taskId,
                    ),
                    timestamp,
                )
                return coordinator.acceptLocalTask(proposal.id, proposal.checkpointRevision, timestamp + 1)
            }

            val expiredTask = createPlannedTask("nx-m15-expiry", wallNow)
            val expiredApproval = coordinator.requestApproval(
                taskId = expiredTask.id,
                stepId = expiredTask.steps.single().id,
                expectedRevision = expiredTask.checkpointRevision,
                nowEpochMs = wallNow + 2,
                nowElapsedRealtimeMs = elapsedNow,
            )
            val expiryFailure = runCatching {
                coordinator.approve(
                    expiredApproval.taskId,
                    expiredApproval.stepId,
                    expiredApproval.checkpointRevision,
                    wallNow + 3,
                    expiredApproval.expiresAtElapsedRealtimeMs,
                )
            }.exceptionOrNull()
            check(expiryFailure is AgentApprovalCapabilityException &&
                expiryFailure.code == "APPROVAL_EXPIRED")
            check(dispatchCount.get() == 0)
            check(taskStore.get(expiredTask.id)?.status == AgentTaskStatus.CANCELLED)
            check(approvalStore.records().single().state.name == "EXPIRED")

            val duplicateTask = createPlannedTask("nx-m15-duplicate", wallNow + 100)
            val duplicateApproval = coordinator.requestApproval(
                taskId = duplicateTask.id,
                stepId = duplicateTask.steps.single().id,
                expectedRevision = duplicateTask.checkpointRevision,
                nowEpochMs = wallNow + 102,
                nowElapsedRealtimeMs = elapsedNow + 100_000,
            )
            val firstResult = coordinator.approve(
                duplicateApproval.taskId,
                duplicateApproval.stepId,
                duplicateApproval.checkpointRevision,
                wallNow + 103,
                elapsedNow + 100_001,
            )
            check(firstResult is com.bochishido.nexus.skydive.agent.AgentTaskExecutionResult.AcceptedUnverified)
            val duplicateFailure = runCatching {
                coordinator.approve(
                    duplicateApproval.taskId,
                    duplicateApproval.stepId,
                    duplicateApproval.checkpointRevision,
                    wallNow + 104,
                    elapsedNow + 100_002,
                )
            }.exceptionOrNull()
            check(duplicateFailure is AgentTaskExecutionCoordinatorException &&
                duplicateFailure.code == "APPROVAL_NOT_PENDING")
            check(dispatchCount.get() == 1)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun interruptedActionJournalRecoversAsUnknownWithoutReplayOnAndroidRuntime() = uiAutomator {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "pec-m1-5-recovery-" + UUID.randomUUID())
        check(directory.mkdirs())
        val journalFile = File(directory, "action-journal.json")
        val actionId = UUID.randomUUID().toString()
        val journal = AgentActionJournal(journalFile)
        try {
            journal.append(actionId, "get_skydive_status", null, AgentActionJournalStatus.PROPOSED, 1L)
            journal.append(actionId, "get_skydive_status", null, AgentActionJournalStatus.APPROVED, 2L)
            journal.append(actionId, "get_skydive_status", null, AgentActionJournalStatus.ACTION_STARTED, 3L)

            val recovered = AgentActionJournal(journalFile).recoverInterrupted(nowEpochMs = 4L)
            val latest = recovered.last { it.actionId == actionId }
            check(latest.status == AgentActionJournalStatus.OUTCOME_UNKNOWN)
            check(latest.summary.contains("never replayed"))
            check(recovered.count { it.actionId == actionId } == 4)
            check(recovered.none { it.actionId == actionId && it.status == AgentActionJournalStatus.COMPLETED })
        } finally {
            directory.deleteRecursively()
        }
    }


private fun scrollUntilVisible(device: UiDevice, text: String, attempts: Int = 48) {
    fun visible() = runCatching {
        device.findObject(By.text(text))?.visibleBounds?.height()?.let { it > 0 } == true
    }.getOrDefault(false)
    if (visible()) return
    repeat(attempts) {
        scrollContentDown(device)
        if (visible()) return
    }
    error("UI text did not become visible while scrolling down: $text | Visible text: ${uiTextSnapshot(device)}")
}

private fun scrollUntilVisibleContaining(device: UiDevice, text: String, attempts: Int = 48) {
    fun visible() = runCatching {
        device.findObject(By.textContains(text))?.visibleBounds?.height()?.let { it > 0 } == true
    }.getOrDefault(false)
    if (visible()) return
    repeat(attempts) {
        scrollContentDown(device)
        if (visible()) return
    }
    error("UI text containing '$text' did not become visible while scrolling down | Visible text: ${uiTextSnapshot(device)}")
}

private fun scrollUntilVisibleStartingWith(device: UiDevice, text: String, attempts: Int = 48) {
    fun visible() = runCatching {
        device.findObject(By.textStartsWith(text))?.visibleBounds?.height()?.let { it > 0 } == true
    }.getOrDefault(false)
    if (visible()) return
    repeat(attempts) {
        scrollContentDown(device)
        if (visible()) return
    }
    error("UI text starting with '$text' did not become visible while scrolling down | Visible text: ${uiTextSnapshot(device)}")
}

private fun scrollUntilVisibleUp(device: UiDevice, text: String, attempts: Int = 48) {
    fun visible() = runCatching {
        device.findObject(By.text(text))?.visibleBounds?.height()?.let { it > 0 } == true
    }.getOrDefault(false)
    if (visible()) return
    repeat(attempts) {
        scrollContentUp(device)
        if (visible()) return
    }
    error("UI text did not become visible while scrolling up: $text | Visible text: ${uiTextSnapshot(device)}")
}

private fun scrollUntilVisibleUpContaining(device: UiDevice, text: String, attempts: Int = 48) {
    fun visible() = runCatching {
        device.findObject(By.textContains(text))?.visibleBounds?.height()?.let { it > 0 } == true
    }.getOrDefault(false)
    if (visible()) return
    repeat(attempts) {
        scrollContentUp(device)
        if (visible()) return
    }
    error("UI text containing '$text' did not become visible while scrolling up | Visible text: ${uiTextSnapshot(device)}")
}

private fun scrollToTop(device: UiDevice) {
    val x = device.displayWidth / 2
    val startY = (device.displayHeight * 0.28f).toInt()
    val endY = (device.displayHeight * 0.82f).toInt()
    repeat(6) {
        device.swipe(x, startY, x, endY, 12)
        device.waitForIdle()
    }
}

private fun scrollPageContainer(device: UiDevice, direction: Direction, percent: Float = 0.55f) {
    val containers = runCatching { device.findObjects(By.scrollable(true)) }
        .getOrDefault(emptyList())
    val container = containers.mapNotNull { candidate ->
        runCatching {
            val bounds = candidate.visibleBounds
            if (bounds.width() >= device.displayWidth / 2 &&
                bounds.height() >= device.displayHeight / 3
            ) {
                candidate to (bounds.width().toLong() * bounds.height().toLong())
            } else {
                null
            }
        }.getOrNull()
    }.maxByOrNull { it.second }?.first

    val scrolled = container?.let {
        runCatching { it.scroll(direction, percent) }.getOrDefault(false)
    } ?: false
    if (scrolled) {
        runCatching { device.waitForIdle() }
        return
    }

    // Accessibility trees can be rebuilt between findObjects() and scroll().
    // A stale UiObject2 must not abort the whole navigation suite.
    val x = device.displayWidth / 2
    val startY = if (direction == Direction.DOWN) device.displayHeight * 0.72f else device.displayHeight * 0.36f
    val endY = if (direction == Direction.DOWN) device.displayHeight * 0.36f else device.displayHeight * 0.72f
    device.swipe(x, startY.toInt(), x, endY.toInt(), 36)
    device.waitForIdle()
}

private fun scrollContentUp(device: UiDevice) {
    scrollPageContainer(device, Direction.UP)
}

private fun scrollContentDown(device: UiDevice) {
    scrollPageContainer(device, Direction.DOWN)
}

private fun assertPageContentBelowHeader(device: UiDevice, pageTitle: String) {
    val headerBottomText = device.wait(Until.findObject(By.text("Choose her name")), 5_000)
        ?: error("Persistent AppHeader anchor was not exposed to accessibility. | Visible text: ${uiTextSnapshot(device)}")
    val pageHeading = device.wait(Until.findObject(By.text(pageTitle)), 5_000)
        ?: error("Page heading was not exposed to accessibility: $pageTitle")
    val headerBottom = headerBottomText.visibleBounds.bottom
    val headingTop = pageHeading.visibleBounds.top
    check(headingTop > headerBottom) {
        "Page heading '$pageTitle' overlaps the fixed AppHeader: headingTop=$headingTop, headerBottom=$headerBottom"
    }
}

private fun scrollTaskObjectiveToHeaderAndAssert(device: UiDevice) {
    // Start from a known scroll position. Earlier iterations could begin below
    // the target and keep scrolling toward the bottom until the target was gone.
    scrollToTop(device)
    val headerBottom = device.wait(Until.findObject(By.text("Choose her name")), 5_000)
        ?.visibleBounds?.bottom
        ?: error("Persistent AppHeader anchor was not exposed while checking the Tasks page.")

    // Assert against the actual editable field label rather than a decorative
    // section caption, which Compose may merge or omit from the accessibility tree.
    val selector = By.text("Task objective")
    var targetTop = -1
    var targetBottom = -1
    for (attempt in 0 until 40) {
        val target = device.findObject(selector)
        if (target != null && target.visibleBounds.height() > 0) {
            val bounds = target.visibleBounds
            if (bounds.top >= headerBottom + 8) {
                targetTop = bounds.top
                targetBottom = bounds.bottom
                break
            }
            // Move the page content down slightly when the field is under the header.
            nudgeContentDown(device)
        } else {
            scrollPageContainer(device, Direction.DOWN, 0.22f)
        }
    }

    check(targetTop >= headerBottom + 8 && targetBottom > targetTop) {
        "Task objective field is not visible below the fixed AppHeader: " +
            "targetTop=$targetTop targetBottom=$targetBottom headerBottom=$headerBottom. " +
            "Visible text: ${uiTextSnapshot(device)}"
    }
}

private fun nudgeContentDown(device: UiDevice) {
    scrollPageContainer(device, Direction.UP, 0.10f)
}

private fun scrollToBottomAndAssertLocalTaskState(device: UiDevice) {
    // The clean test app starts without stored tasks. Scroll until the final
    // local-task empty state is visible inside the fixed app viewport.
    repeat(48) { scrollContentDown(device) }
    val emptyState = device.wait(
        Until.findObject(By.textContains("No local task snapshots yet.")),
        5_000,
    ) ?: error(
        "The final local-task empty state was not reachable after scrolling to the bottom. " +
            "Visible text: ${uiTextSnapshot(device)}"
    )
    val navigationSettings = device.wait(Until.findObject(By.text("Settings")), 5_000)
        ?: error("Fixed bottom NavigationBar Settings item was not exposed.")
    val emptyBounds = emptyState.visibleBounds
    val navigationTop = navigationSettings.visibleBounds.top
    check(emptyBounds.height() > 0 && emptyBounds.bottom < navigationTop) {
        "Final local-task content is obscured by fixed bottom navigation: " +
            "contentBottom=${emptyBounds.bottom} navigationTop=$navigationTop. " +
            "Visible text: ${uiTextSnapshot(device)}"
    }
}


private fun waitForVisibleText(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
    check(device.wait(Until.hasObject(By.text(text)), timeoutMs)) {
        "Visible UI text did not appear: $text | Visible text: ${uiTextSnapshot(device)}"
    }
}

private fun waitForVisibleTextContaining(device: UiDevice, text: String, timeoutMs: Long = 10_000) {
    check(device.wait(Until.hasObject(By.textContains(text)), timeoutMs)) {
        "Visible UI text containing '$text' did not appear | Visible text: ${uiTextSnapshot(device)}"
    }
}

private fun uiTextSnapshot(device: UiDevice): String =
    device.findObjects(By.clazz("android.widget.TextView"))
        .mapNotNull { it.text?.takeIf(String::isNotBlank) }
        .distinct()
        .take(120)
        .joinToString(" | ")
        .take(6_000)

private fun clickVisibleText(device: UiDevice, text: String, timeoutMs: Long = 10_000) {

    val selector = By.text(text)
    val target = device.wait(Until.findObject(selector), timeoutMs)
        ?: error("Visible UI text not found: $text | Visible text: ${uiTextSnapshot(device)}")
    clickMatchingControl(device, target, selector, text)
}

private fun clickVisibleTextContaining(device: UiDevice, text: String, timeoutMs: Long = 10_000) {

    val selector = By.textContains(text)
    val target = device.wait(Until.findObject(selector), timeoutMs)
        ?: error("Visible UI text containing '$text' not found | Visible text: ${uiTextSnapshot(device)}")
    clickMatchingControl(device, target, selector, text)
}

private fun clickVisibleTextStartingWith(device: UiDevice, text: String, timeoutMs: Long = 10_000) {

    val selector = By.textStartsWith(text)
    val target = device.wait(Until.findObject(selector), timeoutMs)
        ?: error("Visible UI text starting with '$text' not found | Visible text: ${uiTextSnapshot(device)}")
    clickMatchingControl(device, target, selector, text)
}
private fun captureApprovalEvidence(device: UiDevice, instrumentation: android.app.Instrumentation) {
    val file = File(
        instrumentation.targetContext.getExternalFilesDir(null) ?: instrumentation.targetContext.filesDir,
        "pec-m1-5",
    )
    check(file.exists() || file.mkdirs())
    device.activeWindow().takeScreenshot().saveToFile(
        File(file, "task-safety-" + System.currentTimeMillis() + ".jpg"),
    )
}
}


private fun clickMatchingControl(
    device: UiDevice,
    target: UiObject2,
    textSelector: BySelector,
    description: String,
) {
    val targetBounds = target.visibleBounds
    check(targetBounds.width() > 0 && targetBounds.height() > 0) {
        "Target is not visible: $description"
    }

    // Always click the real enabled control, not a text node whose own
    // accessibility click action may not invoke the Compose Button callback.
    val control = if (target.isClickable) {
        target
    } else {
        device.findObjects(By.clickable(true).hasDescendant(textSelector))
            .asSequence()
            .filter { candidate ->
                val bounds = candidate.visibleBounds
                candidate.isEnabled &&
                    bounds.width() > 0 &&
                    bounds.height() > 0 &&
                    bounds.contains(targetBounds.centerX(), targetBounds.centerY())
            }
            .minByOrNull { candidate ->
                val bounds = candidate.visibleBounds
                bounds.width().toLong() * bounds.height().toLong()
            }
    }
    check(control != null) {
        "No enabled clickable control was found for '$description'. " +
            "targetClass=${target.className}; targetClickable=${target.isClickable}; " +
            "targetEnabled=${target.isEnabled}; targetBounds=$targetBounds; " +
            "currentPackage=${device.currentPackageName}"
    }
    check(control.isEnabled) {
        "The actual control for '$description' is disabled. " +
            "controlClass=${control.className}; controlBounds=${control.visibleBounds}; " +
            "currentPackage=${device.currentPackageName}"
    }
    val controlBounds = control.visibleBounds
    check(device.click(controlBounds.centerX(), controlBounds.centerY())) {
        "Android rejected the center tap for enabled control '$description'. " +
            "controlBounds=$controlBounds"
    }
    device.waitForIdle()
}


private fun clickDiagnosticUiTextSnapshot(device: UiDevice): String =
    device.findObjects(By.clazz("android.widget.TextView"))
        .mapNotNull { node -> node.text?.toString()?.takeIf { it.isNotBlank() } }
        .distinct()
        .take(120)
        .joinToString(" | ")
        .take(6_000)

