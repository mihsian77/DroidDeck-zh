package com.droiddeck.launcher.ui

internal enum class RepairIssueKind { RUNTIME, PROCESS_LIMIT, STORAGE, GPU, ACCOUNT }

internal data class RepairIssue(val kind: RepairIssueKind, val blocking: Boolean)

internal object RepairPlan {
    /** The checks that need attention, most important first. Only runtime and the child-process limit block a session. */
    fun issues(
        gpuOk: Boolean,
        runtimeOk: Boolean,
        processLimitBlocked: Boolean,
        storageLow: Boolean,
        signedIn: Boolean,
    ): List<RepairIssue> = buildList {
        if (!runtimeOk) add(RepairIssue(RepairIssueKind.RUNTIME, blocking = true))
        if (processLimitBlocked) add(RepairIssue(RepairIssueKind.PROCESS_LIMIT, blocking = true))
        if (storageLow) add(RepairIssue(RepairIssueKind.STORAGE, blocking = false))
        if (!gpuOk) add(RepairIssue(RepairIssueKind.GPU, blocking = false))
        if (!signedIn) add(RepairIssue(RepairIssueKind.ACCOUNT, blocking = false))
    }

    fun blockingCount(issues: List<RepairIssue>): Int = issues.count { it.blocking }

    /** Safe cleanup is offered as the first repair step only when a storage issue exists and something can be cleaned now. */
    fun canAutoClean(issues: List<RepairIssue>, canCleanNow: Boolean): Boolean =
        canCleanNow && issues.any { it.kind == RepairIssueKind.STORAGE }
}
