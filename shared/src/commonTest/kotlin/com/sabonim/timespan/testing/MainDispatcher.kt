package com.sabonim.timespan.testing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/**
 * Главный поток для тестов ViewModel — как MainDispatcherRule Android-версии, без правил JUnit:
 * [start] зовётся из @BeforeTest, [finish] — из @AfterTest. После теста ViewModel сначала гасятся
 * (viewModelScope отменяется, как при закрытии экрана), и только потом главный поток возвращается:
 * иначе поток Room досылал бы данные в живую ViewModel прямо во время `resetMain`.
 *
 * ViewModel теста создаются через [keep], окружение — через [closing]: порядок
 * уборки (ViewModel → БД → главный поток) задан здесь один раз для всех тестов.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcher {
    private val store = ViewModelStore()
    private var count = 0
    private val closeables = mutableListOf<AutoCloseable>()

    fun start() = Dispatchers.setMain(UnconfinedTestDispatcher())

    fun finish() {
        try {
            store.clear()
            closeables.asReversed().forEach(AutoCloseable::close)
        } finally {
            Dispatchers.resetMain()
        }
    }

    /** Отдать ViewModel под присмотр: после теста она будет закрыта. */
    fun <T : ViewModel> keep(viewModel: T): T = viewModel.also { store.put("vm${count++}", it) }

    /** Закрыть после ViewModel, но до возврата главного потока. */
    fun <T : AutoCloseable> closing(resource: T): T = resource.also { closeables += it }
}
