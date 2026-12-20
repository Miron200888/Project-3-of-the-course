package ru.sibsiu.passnote.core.testing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import ru.sibsiu.passnote.core.common.clipboard.SecureClipboard

/** Подменяет главный поток: корутины ViewModel выполняются сразу, прямо в тесте. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

class FakeSecureClipboard : SecureClipboard {
    val copied = mutableListOf<String>()

    override fun copy(text: String) {
        copied += text
    }
}
