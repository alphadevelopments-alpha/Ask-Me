package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllSessions(): Flow<List<ChatSessionEntity>>

    @Query(
        """
        SELECT * FROM chat_sessions
        WHERE INSTR(LOWER(title), LOWER(:query)) > 0
           OR id IN (
               SELECT DISTINCT sessionId FROM chat_messages
               WHERE INSTR(LOWER(text), LOWER(:query)) > 0
           )
        ORDER BY isPinned DESC, updatedAt DESC
        """
    )
    fun searchSessions(query: String): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSessionById(sessionId: String): ChatSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(session: ChatSessionEntity)

    @Query("UPDATE chat_sessions SET title = :title WHERE id = :sessionId")
    suspend fun updateSessionTitle(sessionId: String, title: String)

    @Query("UPDATE chat_sessions SET isPinned = :isPinned WHERE id = :sessionId")
    suspend fun updateSessionPinned(sessionId: String, isPinned: Boolean)

    @Query("UPDATE chat_sessions SET updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun updateSessionUpdatedAt(sessionId: String, updatedAt: Long)

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("DELETE FROM chat_sessions")
    suspend fun deleteAllSessions()

    @Query("SELECT * FROM chat_projects ORDER BY updatedAt DESC")
    fun observeAllProjects(): Flow<List<ChatProjectEntity>>

    @Query("SELECT * FROM chat_projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: String): ChatProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ChatProjectEntity)

    @Query("UPDATE chat_projects SET name = :name, instructions = :instructions, colorIndex = :colorIndex, updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun updateProject(
        projectId: String,
        name: String,
        instructions: String,
        colorIndex: Int,
        updatedAt: Long
    )

    @Query("UPDATE chat_projects SET updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun updateProjectUpdatedAt(projectId: String, updatedAt: Long)

    @Query("DELETE FROM chat_projects WHERE id = :projectId")
    suspend fun deleteProject(projectId: String)

    @Query("UPDATE chat_sessions SET projectId = :projectId WHERE id = :sessionId")
    suspend fun updateSessionProject(sessionId: String, projectId: String?)

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    fun observeMessagesForSession(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC")
    suspend fun getMessagesForSessionOnce(sessionId: String): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity)

    @Query("UPDATE chat_messages SET feedback = :feedback WHERE id = :messageId")
    suspend fun updateMessageFeedback(messageId: String, feedback: Int)

    @Query("DELETE FROM chat_messages WHERE id = :messageId")
    suspend fun deleteMessageById(messageId: String)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId AND createdAt >= :fromTimestamp")
    suspend fun deleteMessagesFrom(sessionId: String, fromTimestamp: Long)
}
