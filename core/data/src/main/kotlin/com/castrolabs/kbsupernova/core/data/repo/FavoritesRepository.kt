package com.castrolabs.kbsupernova.core.data.repo

import androidx.room.withTransaction
import com.castrolabs.kbsupernova.core.data.db.FavoriteEntity
import com.castrolabs.kbsupernova.core.data.db.HistoryEntity
import com.castrolabs.kbsupernova.core.data.db.KbDatabase
import com.castrolabs.kbsupernova.core.model.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Favoritos persistidos con Room por clave estable de canal: sobreviven a las actualizaciones. */
class FavoritesRepository(private val db: KbDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    private val dao = db.favoriteDao()

    fun observeFavorites(): Flow<List<Channel>> = dao.observeFavoriteChannels().map { l -> l.map { it.toModel() } }
    fun observeFavoriteKeys(): Flow<Set<String>> = dao.observeKeys().map { it.toSet() }

    suspend fun add(key: String) = db.withTransaction {
        dao.insert(FavoriteEntity(key, dao.maxPosition() + 1, clock()))
    }

    suspend fun remove(key: String) = db.withTransaction {
        dao.delete(key)
        normalize()
    }

    suspend fun toggle(key: String): Boolean = db.withTransaction {
        val exists = dao.all().any { it.channelKey == key }
        if (exists) remove(key) else add(key)
        !exists
    }

    /** Mueve un favorito [delta] posiciones (negativo = hacia la izquierda). */
    suspend fun move(key: String, delta: Int) = db.withTransaction {
        val list = dao.all().toMutableList()
        val index = list.indexOfFirst { it.channelKey == key }
        if (index < 0) return@withTransaction
        val target = (index + delta).coerceIn(0, list.lastIndex)
        if (target == index) return@withTransaction
        val item = list.removeAt(index)
        list.add(target, item)
        dao.upsertAll(list.mapIndexed { i, f -> f.copy(position = i) })
    }

    private suspend fun normalize() {
        dao.upsertAll(dao.all().mapIndexed { i, f -> f.copy(position = i) })
    }
}

class HistoryRepository(private val db: KbDatabase, private val clock: () -> Long = System::currentTimeMillis) {
    fun observeRecent(limit: Int = 20): Flow<List<Channel>> =
        db.historyDao().observeRecent(limit).map { l -> l.map { it.toModel() } }

    suspend fun markWatched(key: String) {
        db.historyDao().upsert(HistoryEntity(key, clock()))
        db.historyDao().trim()
    }
}
