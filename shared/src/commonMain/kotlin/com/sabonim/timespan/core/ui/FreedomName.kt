package com.sabonim.timespan.core.ui

import com.sabonim.timespan.resources.*
import com.sabonim.timespan.core.Log
import com.sabonim.timespan.core.ui.components.activityName
import com.sabonim.timespan.data.repo.ActivityRepository
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.getString

/**
 * Название «Свободы» для текстов вне экранов (сообщение о сбое): человек мог его сменить.
 * Нужно как раз когда с базой беда, поэтому не прочиталось — готовое из ресурсов, а не второй сбой.
 */
class FreedomName constructor(
    private val activities: ActivityRepository,
) {
    suspend fun get(): String {
        return try {
            activities.findFreedom()?.let { activityName(it, getString(Res.string.freedom)) } ?: getString(Res.string.freedom)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Timespan", "freedom name unreadable, default used", e)
            getString(Res.string.freedom)
        }
    }
}
