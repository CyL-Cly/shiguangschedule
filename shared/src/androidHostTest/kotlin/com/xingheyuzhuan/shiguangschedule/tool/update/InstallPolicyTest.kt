package com.xingheyuzhuan.shiguangschedule.tool.update

import android.content.pm.PackageInstaller
import com.xingheyuzhuan.shiguangschedule.tool.update.InstallPolicy.Action
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InstallPolicyTest {
    @Test
    fun android12AndLaterPreferSilentSelfUpdate() {
        for (sdk in listOf(31, 36, 37)) {
            val policy = InstallPolicy(sdk)
            assertTrue(policy.silent)
            assertEquals(Action.Success, policy.onStatus(PackageInstaller.STATUS_SUCCESS))
        }
    }

    @Test
    fun oldVersionsUseTheSystemInstallerDirectly() {
        for (sdk in 26..30) {
            val policy = InstallPolicy(sdk)
            assertFalse(policy.silent)
            assertEquals(Action.Confirm, policy.onStatus(PackageInstaller.STATUS_PENDING_USER_ACTION))
            assertEquals(Action.Success, policy.onStatus(PackageInstaller.STATUS_SUCCESS))
        }
    }

    @Test
    fun silentRejectionAllowsExactlyOneInteractiveRetry() {
        for (status in listOf(
            PackageInstaller.STATUS_FAILURE, PackageInstaller.STATUS_FAILURE_BLOCKED,
            PackageInstaller.STATUS_FAILURE_ABORTED, PackageInstaller.STATUS_FAILURE_TIMEOUT,
        )) {
            val policy = InstallPolicy(36)
            assertEquals(Action.RetryInteractive, policy.onStatus(status))
            assertFalse(policy.silent)
            assertEquals(Action.Failed, policy.onStatus(PackageInstaller.STATUS_FAILURE))
        }
    }

    @Test
    fun neverRetryAfterConfirmationOrUserCancellation() {
        for (sdk in listOf(26, 31, 37)) {
            val policy = InstallPolicy(sdk)
            assertEquals(Action.Confirm, policy.onStatus(PackageInstaller.STATUS_PENDING_USER_ACTION))
            assertEquals(Action.Cancelled, policy.onStatus(PackageInstaller.STATUS_FAILURE_ABORTED))
        }
    }

    @Test
    fun doNotRetryPackageErrorsOrInsufficientStorage() {
        for (status in listOf(
            PackageInstaller.STATUS_FAILURE_INVALID, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_STORAGE,
        )) {
            assertEquals(Action.Failed, InstallPolicy(36).onStatus(status))
        }
    }
}
