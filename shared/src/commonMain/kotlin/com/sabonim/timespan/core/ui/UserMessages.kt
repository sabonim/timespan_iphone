package com.sabonim.timespan.core.ui

import com.sabonim.timespan.core.Log
import org.jetbrains.compose.resources.StringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch

/** Сообщение снизу экрана: строка из ресурсов и уже готовые подстановки (время, числа). */
data class UserMessage(val text: StringResource, val args: List<String> = emptyList())

/**
 * Сообщения пользователю об ошибках (docs/code-rules.md, «Ошибки не глотаются»):
 * сбой пишется в лог без личных данных и показывается снизу экрана. На Android, когда приложение
 * закрыто, сбой приходил уведомлением; здесь уведомления — блок 5, а до тех пор сообщение ждёт
 * в очереди и показывается при следующем открытии.
 *
 * Channel, а не SharedFlow: пока экран пересоздаётся (поворот, смена языка),
 * слушателя нет — сообщение ждёт в буфере, а не пропадает.
 */
class UserMessages {
    private val channel = Channel<UserMessage>(Channel.BUFFERED)
    val messages: Flow<UserMessage> = channel.receiveAsFlow()

    /** [args] — готовые подстановки (например, название «Свободы»); в лог не идут. */
    fun reportError(message: StringResource, error: Throwable, vararg args: String) {
        // Только тип и стек: тексты пользователя в исключения не попадают
        Log.e(TAG, "user-visible failure", error)
        send(UserMessage(message, args.toList()))
    }

    /**
     * Не сбой, а ответ человеку («так нельзя, потому что…»): без записи ошибки в лог.
     * [args] — готовые подстановки (время уже отформатировано на языке приложения).
     */
    fun inform(message: StringResource, vararg args: String) = send(UserMessage(message, args.toList()))

    private fun send(message: UserMessage) {
        if (channel.trySend(message).isFailure) Log.e(TAG, "user message dropped: buffer full")
    }

    private companion object {
        const val TAG = "Timespan"
    }
}

/** Единый способ запускать действие из ViewModel: сбой не теряется. */
fun ViewModel.launchReporting(
    messages: UserMessages,
    errorMessage: StringResource,
    block: suspend () -> Unit,
): Job = viewModelScope.launch {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        messages.reportError(errorMessage, e)
    }
}

/** Единый способ читать данные для экрана: сбой показывается, экран получает [fallback]. */
fun <T> Flow<T>.catchReporting(messages: UserMessages, errorMessage: StringResource, fallback: T): Flow<T> =
    catch { e ->
        if (e is CancellationException) throw e
        messages.reportError(errorMessage, e)
        emit(fallback)
    }

/**
 * Единственный способ держать наблюдателя уровня приложения (без экрана):
 * сбой чтения показывается, наблюдение продолжается после паузы, а не
 * умирает до перезапуска процесса — и не роняет процесс.
 */
fun <T> Flow<T>.retryReporting(messages: UserMessages, errorMessage: StringResource): Flow<T> =
    retryWhen { e, attempt ->
        if (e is CancellationException) return@retryWhen false
        messages.reportError(errorMessage, e)
        delay(RETRY_BASE_MS shl attempt.coerceAtMost(RETRY_MAX_SHIFT).toInt())
        true
    }

private const val RETRY_BASE_MS = 1_000L

/** Пауза растёт 1, 2, 4… с и упирается в ~1 мин: постоянный сбой не крутит процессор. */
private const val RETRY_MAX_SHIFT = 6L
