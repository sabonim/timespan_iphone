package com.sabonim.timespan.data.repo

import com.sabonim.timespan.data.db.dao.SessionDao
import com.sabonim.timespan.data.db.toDomain
import com.sabonim.timespan.domain.model.CurrentSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Только чтение. Менять сессии — через TrackingService. */
class SessionRepository(
    private val sessionDao: SessionDao,
) {
    fun observeCurrent(): Flow<CurrentSession?> =
        sessionDao.observeOpenWithActivity()
            .map { it?.toDomain() }
            .distinctUntilChanged()
}
