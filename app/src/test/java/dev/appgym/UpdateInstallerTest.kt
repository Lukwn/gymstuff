package dev.appgym

import android.content.pm.PackageInstaller
import dev.appgym.data.repo.InstallState
import dev.appgym.data.repo.after
import dev.appgym.data.repo.installFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateInstallerTest {
    private val failures = listOf(
        PackageInstaller.STATUS_FAILURE_ABORTED,
        PackageInstaller.STATUS_FAILURE_BLOCKED,
        PackageInstaller.STATUS_FAILURE_CONFLICT,
        PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
        PackageInstaller.STATUS_FAILURE_INVALID,
        PackageInstaller.STATUS_FAILURE_STORAGE,
        PackageInstaller.STATUS_FAILURE_TIMEOUT,
    )

    private fun InstallState.receive(status: Int, session: Int = 7) = after(status, session, current = 7, screen = null)

    @Test
    fun `notices from other sessions are ignored`() {
        listOf(InstallState.Working, InstallState.Failed("x")).forEach {
            assertEquals(it, it.receive(PackageInstaller.STATUS_FAILURE_ABORTED, session = 6))
            assertEquals(it, it.receive(PackageInstaller.STATUS_SUCCESS, session = 6))
        }
    }

    @Test
    fun `pending action without a screen fails`() {
        val state = InstallState.Working.receive(PackageInstaller.STATUS_PENDING_USER_ACTION)
        assertEquals(InstallState.Failed(installFailure(PackageInstaller.STATUS_FAILURE)), state)
    }

    @Test
    fun `success goes back to idle`() {
        assertEquals(InstallState.Idle, InstallState.Working.receive(PackageInstaller.STATUS_SUCCESS))
    }

    @Test
    fun `every failure keeps its message`() {
        (failures + PackageInstaller.STATUS_FAILURE).forEach {
            assertEquals(InstallState.Failed(installFailure(it)), InstallState.Working.receive(it))
        }
    }

    @Test
    fun `known failures have their own message and unknown ones the generic`() {
        val generic = installFailure(PackageInstaller.STATUS_FAILURE)
        val messages = failures.map(::installFailure) + generic
        assertEquals(messages.size, messages.toSet().size)
        messages.forEach { assertTrue(it, it.isNotBlank() && it.endsWith(".")) }
        assertEquals(generic, installFailure(1234))
    }
}
