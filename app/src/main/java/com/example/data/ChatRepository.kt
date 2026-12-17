package com.example.data

import com.example.data.local.AttachmentSerializer
import com.example.data.local.ChatAttachment
import com.example.data.local.ChatDao
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatProjectEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.ChatSourceLink
import com.example.data.local.SourceLinkSerializer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class ChatRepository(
    private val chatDao: ChatDao,
    private val attachmentsDir: File
) {
    fun observeAllProjects(): Flow<List<ChatProjectEntity>> {
        return chatDao.observeAllProjects()
    }

    suspend fun getProjectById(projectId: String): ChatProjectEntity? {
        return chatDao.getProjectById(projectId)
    }

    suspend fun createProject(
        name: String,
        instructions: String,
        colorIndex: Int
    ): ChatProjectEntity {
        val now = System.currentTimeMillis()
        val project = ChatProjectEntity(
            name = name.trim(),
            instructions = instructions.trim(),
            colorIndex = colorIndex,
            createdAt = now,
            updatedAt = now
        )
        chatDao.upsertProject(project)
        return project
    }

    suspend fun updateProject(
        projectId: String,
        name: String,
        instructions: String,
        colorIndex: Int
    ) {
        val cleanName = name.trim()
        if (cleanName.isNotEmpty()) {
            chatDao.updateProject(
                projectId = projectId,
                name = cleanName,
                instructions = instructions.trim(),
                colorIndex = colorIndex,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    suspend fun updateProjectTimestamp(projectId: String, timestamp: Long = System.currentTimeMillis()) {
        chatDao.updateProjectUpdatedAt(projectId, timestamp)
    }

    suspend fun deleteProject(projectId: String) {
        chatDao.deleteProject(projectId)
    }

    suspend fun moveSessionToProject(sessionId: String, projectId: String?) {
        chatDao.updateSessionProject(sessionId, projectId)
        if (projectId != null) {
            chatDao.updateProjectUpdatedAt(projectId, System.currentTimeMillis())
        }
    }

    fun observeSessions(query: String): Flow<List<ChatSessionEntity>> {
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) {
            chatDao.observeAllSessions()
        } else {
            chatDao.searchSessions(trimmed)
        }
    }

    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>> {
        return chatDao.observeMessagesForSession(sessionId)
    }

    suspend fun getMessagesOnce(sessionId: String): List<ChatMessageEntity> {
        return chatDao.getMessagesForSessionOnce(sessionId)
    }

    suspend fun getSessionById(sessionId: String): ChatSessionEntity? {
        return chatDao.getSessionById(sessionId)
    }

    suspend fun createOrUpdateSession(session: ChatSessionEntity) {
        chatDao.upsertSession(session)
    }

    suspend fun renameSession(sessionId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isNotEmpty()) {
            chatDao.updateSessionTitle(sessionId, clean)
        }
    }

    suspend fun toggleSessionPinned(sessionId: String, isPinned: Boolean) {
        chatDao.updateSessionPinned(sessionId, isPinned)
    }

    suspend fun updateSessionTimestamp(sessionId: String, timestamp: Long = System.currentTimeMillis()) {
        chatDao.updateSessionUpdatedAt(sessionId, timestamp)
    }

    suspend fun deleteSession(sessionId: String) {
        val messages = chatDao.getMessagesForSessionOnce(sessionId)
        chatDao.deleteSession(sessionId)
        withContext(Dispatchers.IO) {
            messages.forEach { msg ->
                AttachmentSerializer.fromJson(msg.attachmentsJson).forEach { attachment ->
                    runCatching { File(attachment.localPath).delete() }
                }
            }
        }
    }

    suspend fun clearAllHistory() {
        chatDao.deleteAllSessions()
        withContext(Dispatchers.IO) {
            attachmentsDir.listFiles()?.forEach { file ->
                runCatching { file.delete() }
            }
        }
    }

    suspend fun saveMessage(
        sessionId: String,
        role: String,
        text: String,
        attachments: List<ChatAttachment> = emptyList(),
        sources: List<ChatSourceLink> = emptyList(),
        isError: Boolean = false,
        createdAt: Long = System.currentTimeMillis()
    ): ChatMessageEntity {
        val entity = ChatMessageEntity(
            sessionId = sessionId,
            role = role,
            text = text,
            attachmentsJson = AttachmentSerializer.toJson(attachments),
            sourcesJson = SourceLinkSerializer.toJson(sources),
            isError = isError,
            createdAt = createdAt
        )
        chatDao.insertMessage(entity)
        chatDao.updateSessionUpdatedAt(sessionId, createdAt)
        return entity
    }

    suspend fun updateMessageFeedback(messageId: String, feedback: Int) {
        chatDao.updateMessageFeedback(messageId, feedback)
    }

    suspend fun deleteMessageById(messageId: String) {
        chatDao.deleteMessageById(messageId)
    }

    suspend fun deleteMessagesFrom(sessionId: String, fromTimestamp: Long) {
        chatDao.deleteMessagesFrom(sessionId, fromTimestamp)
    }
}
