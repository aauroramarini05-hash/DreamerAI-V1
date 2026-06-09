package com.example.data

import kotlinx.coroutines.flow.Flow
import java.util.Calendar

class DreamerRepository(private val database: AppDatabase) {
    private val messageDao = database.messageDao()
    private val noteDao = database.noteDao()
    private val usageLogDao = database.usageLogDao()

    fun getMessagesForSession(sessionId: String): Flow<List<MessageEntity>> =
        messageDao.getMessagesForSession(sessionId)

    suspend fun insertMessage(message: MessageEntity) =
        messageDao.insertMessage(message)

    suspend fun deleteMessagesForSession(sessionId: String) =
        messageDao.deleteMessagesForSession(sessionId)

    fun getAllNotes(): Flow<List<NoteEntity>> =
        noteDao.getAllNotes()

    suspend fun insertNote(note: NoteEntity) =
        noteDao.insertNote(note)

    suspend fun deleteNoteById(id: Int) =
        noteDao.deleteNoteById(id)

    /**
     * Verifies if the cooldown of 60 seconds is respected.
     * Returns the remaining seconds to wait, or 0 if cooldown has expired.
     */
    suspend fun checkCooldown(): Long {
        val lastTimestamp = usageLogDao.getLastLogTimestamp() ?: return 0L
        val diff = System.currentTimeMillis() - lastTimestamp
        return if (diff < 60_000) {
            val remaining = (60_000 - diff) / 1000
            if (remaining <= 0) 1L else remaining
        } else {
            0L
        }
    }

    private fun getMidnightTimestamp(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /**
     * Returns the number of messages sent today since midnight.
     */
    suspend fun getUsageToday(modelName: String): Int {
        val midnight = getMidnightTimestamp()
        return usageLogDao.getUsageCountForModelSince(modelName, midnight)
    }

    /**
     * Logs a message usage event.
     */
    suspend fun logUsage(modelName: String) {
        usageLogDao.insertLog(UsageLogEntity(modelName = modelName))
    }
}
