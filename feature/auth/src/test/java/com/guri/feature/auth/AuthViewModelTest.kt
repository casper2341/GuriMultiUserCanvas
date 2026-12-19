package com.guri.feature.auth

import com.guri.core.model.Result
import com.guri.core.model.User
import com.guri.core.testing.FakeUserRepository
import com.guri.core.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AuthViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val userRepository = FakeUserRepository()

    @Test
    fun initialState_isSignedOutAndIdle() {
        val state = AuthViewModel(userRepository).uiState.value

        assertFalse(state.isLoading)
        assertFalse(state.isSignedIn)
        assertNull(state.errorMessage)
    }

    @Test
    fun signIn_success_marksSignedIn() {
        userRepository.signInResult = Result.success(User(id = "u1", isAnonymous = true))
        val viewModel = AuthViewModel(userRepository)

        viewModel.signInAnonymously()

        val state = viewModel.uiState.value
        assertTrue(state.isSignedIn)
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
        assertEquals(1, userRepository.signInCalls)
    }

    @Test
    fun signIn_failure_showsTheErrorMessage() {
        userRepository.signInResult = Result.error(IllegalStateException("Network down"))
        val viewModel = AuthViewModel(userRepository)

        viewModel.signInAnonymously()

        val state = viewModel.uiState.value
        assertFalse(state.isSignedIn)
        assertFalse(state.isLoading)
        assertEquals("Network down", state.errorMessage)
    }

    @Test
    fun signIn_failureWithoutMessage_showsAFallback() {
        userRepository.signInResult = Result.error(RuntimeException())
        val viewModel = AuthViewModel(userRepository)

        viewModel.signInAnonymously()

        assertEquals("Sign-in failed", viewModel.uiState.value.errorMessage)
    }

    @Test
    fun retryAfterFailure_clearsTheOldError() {
        userRepository.signInResult = Result.error(IllegalStateException("Network down"))
        val viewModel = AuthViewModel(userRepository)
        viewModel.signInAnonymously()

        userRepository.signInResult = Result.success(User(id = "u1"))
        viewModel.signInAnonymously()

        assertNull(viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.isSignedIn)
    }
}
