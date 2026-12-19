package com.guri.core.testing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Replaces `Dispatchers.Main` (which `viewModelScope` runs on, and which doesn't exist on the
 * JVM) with a test dispatcher for the duration of each test.
 *
 * The default [UnconfinedTestDispatcher] runs launched coroutines eagerly, so a ViewModel's
 * state is already updated when the call that triggered it returns. Pass the same
 * [testDispatcher] to anything else the ViewModel launches on, such as its application scope.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val testDispatcher: TestDispatcher = UnconfinedTestDispatcher()
) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(testDispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}
