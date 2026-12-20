package com.guri.core.data.repository.impl

import com.guri.core.model.BlockedUser
import com.guri.core.model.Report
import com.guri.core.model.Result
import com.guri.core.network.service.ModerationNetworkService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** ModerationRepositoryImpl passes every call straight to [ModerationNetworkService], results unchanged. */
class ModerationRepositoryImplTest {

    private val service = mockk<ModerationNetworkService>()
    private val repository = ModerationRepositoryImpl(service)
    private val ana = BlockedUser(userId = "ana", userName = "Ana")

    @Test
    fun submitReport_passesTheReport() = runTest {
        val report = Report(reporterId = "me", reportedUserId = "ana", reason = Report.Reason.SPAM)
        coEvery { service.submitReport(report) } returns Result.success(Unit)

        assertEquals(Result.success(Unit), repository.submitReport(report))
        coVerify(exactly = 1) { service.submitReport(report) }
    }

    @Test
    fun submitReport_passesErrorsThrough() = runTest {
        val error = Result.error(IllegalStateException("PERMISSION_DENIED"))
        coEvery { service.submitReport(any()) } returns error

        assertSame(error, repository.submitReport(Report()))
    }

    @Test
    fun blockUser_passesOwnerAndUser() = runTest {
        coEvery { service.blockUser("me", ana) } returns Result.success(Unit)

        assertEquals(Result.success(Unit), repository.blockUser("me", ana))
        coVerify(exactly = 1) { service.blockUser("me", ana) }
    }

    @Test
    fun unblockUser_passesOwnerAndUserId() = runTest {
        coEvery { service.unblockUser("me", "ana") } returns Result.success(Unit)

        assertEquals(Result.success(Unit), repository.unblockUser("me", "ana"))
        coVerify(exactly = 1) { service.unblockUser("me", "ana") }
    }

    @Test
    fun observeBlockedUsers_returnsTheServiceFlow() = runTest {
        val result = Result.success(listOf(ana))
        every { service.observeBlockedUsers("me") } returns flowOf(result)

        assertSame(result, repository.observeBlockedUsers("me").first())
    }
}
