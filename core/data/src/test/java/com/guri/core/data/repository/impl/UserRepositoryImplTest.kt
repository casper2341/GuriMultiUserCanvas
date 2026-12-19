package com.guri.core.data.repository.impl

import com.guri.core.model.Result
import com.guri.core.model.User
import com.guri.core.network.service.UserNetworkService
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

/** UserRepositoryImpl passes every call straight to [UserNetworkService], results unchanged. */
class UserRepositoryImplTest {

    private val service = mockk<UserNetworkService>()
    private val repository = UserRepositoryImpl(service)
    private val user = User(id = "u1", name = "Guri", isAnonymous = true)

    @Test
    fun getCurrentUser_returnsServiceResult() = runTest {
        val result = Result.success(user)
        coEvery { service.getCurrentUser() } returns result

        assertSame(result, repository.getCurrentUser())
    }

    @Test
    fun signInAnonymously_returnsServiceResult() = runTest {
        val result = Result.success(user)
        coEvery { service.signInAnonymously() } returns result

        assertSame(result, repository.signInAnonymously())
        coVerify(exactly = 1) { service.signInAnonymously() }
    }

    @Test
    fun signInAnonymously_passesErrorsThrough() = runTest {
        val error = Result.error(IllegalStateException("Anonymous auth disabled"))
        coEvery { service.signInAnonymously() } returns error

        assertSame(error, repository.signInAnonymously())
    }

    @Test
    fun signOut_delegates() = runTest {
        coEvery { service.signOut() } returns Result.success(Unit)

        assertEquals(Result.success(Unit), repository.signOut())
        coVerify(exactly = 1) { service.signOut() }
    }

    @Test
    fun updateUserProfile_passesTheUser() = runTest {
        coEvery { service.updateUserProfile(user) } returns Result.success(Unit)

        repository.updateUserProfile(user)

        coVerify(exactly = 1) { service.updateUserProfile(user) }
    }

    @Test
    fun getUserById_passesTheId() = runTest {
        val result = Result.success(user)
        coEvery { service.getUserById("u1") } returns result

        assertSame(result, repository.getUserById("u1"))
    }

    @Test
    fun observeCurrentUser_returnsServiceFlow() = runTest {
        every { service.observeCurrentUser() } returns flowOf(Result.success(user))

        assertEquals(Result.success(user), repository.observeCurrentUser().first())
    }
}
