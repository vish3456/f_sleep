package com.sleepflow.features.authentication

import com.sleepflow.core.common.AppResult
import com.sleepflow.fakes.FakeAuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun submit_validatesEmailAndPasswordBeforeCallingRepository() = runTest {
        val repo = FakeAuthRepository()
        val viewModel = AuthViewModel(repo, initialSignUpMode = true)

        viewModel.onEmailChanged("bad-email")
        viewModel.onPasswordChanged("12345678")
        viewModel.submit()
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertFalse(repo.registerCalled)

        viewModel.onEmailChanged("aarav@sleepflow.app")
        viewModel.onPasswordChanged("short")
        viewModel.submit()
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertFalse(repo.registerCalled)
    }

    @Test
    fun registerSuccess_setsOnboardingRoutingFlag() = runTest {
        val repo = FakeAuthRepository()
        val viewModel = AuthViewModel(repo, initialSignUpMode = true)

        viewModel.onDisplayNameChanged("Aarav")
        viewModel.onEmailChanged("aarav@sleepflow.app")
        viewModel.onPasswordChanged("calm-password-1")
        viewModel.submit()
        advanceUntilIdle()

        assertTrue(repo.registerCalled)
        assertEquals(false, viewModel.uiState.value.authenticatedOnboardingCompleted)
    }

    @Test
    fun loginError_showsBackendMessage() = runTest {
        val repo = FakeAuthRepository(nextResult = AppResult.Error("Invalid email or password."))
        val viewModel = AuthViewModel(repo, initialSignUpMode = false)

        viewModel.onEmailChanged("aarav@sleepflow.app")
        viewModel.onPasswordChanged("wrong-password")
        viewModel.submit()
        advanceUntilIdle()

        assertTrue(repo.loginCalled)
        assertEquals("Invalid email or password.", viewModel.uiState.value.errorMessage)
    }
}
