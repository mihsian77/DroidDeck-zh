package com.droiddeck.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepairPlanTest {
    @Test fun ordersBlockingIssuesBeforeAdvisoryOnes() {
        val issues = RepairPlan.issues(
            gpuOk = false,
            runtimeOk = false,
            processLimitBlocked = true,
            storageLow = true,
            signedIn = false,
        )

        assertEquals(
            listOf(
                RepairIssueKind.RUNTIME,
                RepairIssueKind.PROCESS_LIMIT,
                RepairIssueKind.STORAGE,
                RepairIssueKind.GPU,
                RepairIssueKind.ACCOUNT,
            ),
            issues.map { it.kind },
        )
        assertEquals(2, RepairPlan.blockingCount(issues))
    }

    @Test fun readySetupHasNoSteps() {
        val issues = RepairPlan.issues(
            gpuOk = true,
            runtimeOk = true,
            processLimitBlocked = false,
            storageLow = false,
            signedIn = true,
        )

        assertTrue(issues.isEmpty())
        assertEquals(0, RepairPlan.blockingCount(issues))
    }

    @Test fun autoCleanNeedsAStorageStepAndSomethingSafeToClean() {
        val storageOnly = RepairPlan.issues(
            gpuOk = true,
            runtimeOk = true,
            processLimitBlocked = false,
            storageLow = true,
            signedIn = true,
        )
        val runtimeOnly = RepairPlan.issues(
            gpuOk = true,
            runtimeOk = false,
            processLimitBlocked = false,
            storageLow = false,
            signedIn = true,
        )

        assertTrue(RepairPlan.canAutoClean(storageOnly, canCleanNow = true))
        assertFalse(RepairPlan.canAutoClean(storageOnly, canCleanNow = false))
        assertFalse(RepairPlan.canAutoClean(runtimeOnly, canCleanNow = true))
    }
}
