package com.example.data.local

import com.example.data.ai.MarkdownResponseParser
import com.example.data.ai.StructuredJsonCodec
import com.example.model.AppLanguage
import com.example.model.ChatMessageItem
import com.example.model.WorkMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SessionRepository(private val dao: SessionDao) {
    val sessions: Flow<List<ChatSessionEntity>> = dao.observeSessions()

    fun observeMessages(sessionId: Long): Flow<List<ChatMessageItem>> {
        return dao.observeMessages(sessionId).map { list ->
            list.map { it.toDomain() }
        }
    }

    suspend fun getMessagesSnapshot(sessionId: Long): List<ChatMessageItem> {
        return dao.getMessagesSnapshot(sessionId).map { it.toDomain() }
    }

    suspend fun createSession(title: String, mode: WorkMode, language: AppLanguage): Long {
        val now = System.currentTimeMillis()
        return dao.insertSession(
            ChatSessionEntity(
                title = title.take(60).ifBlank { "New workspace" },
                mode = mode.name,
                language = language.name,
                createdAt = now,
                updatedAt = now,
                messageCount = 0
            )
        )
    }

    suspend fun addMessage(
        sessionId: Long,
        role: String,
        rawContent: String,
        structuredJson: String = "",
        attachmentNames: List<String> = emptyList(),
        isError: Boolean = false,
        mode: WorkMode,
        language: AppLanguage
    ): Long {
        val now = System.currentTimeMillis()
        val msgId = dao.insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = role,
                rawContent = rawContent,
                structuredJson = structuredJson,
                attachmentNamesCsv = attachmentNames.joinToString("|"),
                timestamp = now,
                isError = isError
            )
        )
        dao.touchSession(sessionId, now, mode.name, language.name)
        return msgId
    }

    suspend fun updateTitle(sessionId: Long, title: String) {
        dao.updateSessionTitle(sessionId, title.take(60).ifBlank { "Workspace" })
    }

    suspend fun deleteMessage(messageId: Long) = dao.deleteMessageById(messageId)

    suspend fun deleteSession(sessionId: Long) = dao.deleteSession(sessionId)

    suspend fun clearAll() = dao.clearAllSessions()

    private fun ChatMessageEntity.toDomain(): ChatMessageItem {
        val structured = if (role == "model" && !isError) {
            if (structuredJson.isNotBlank()) {
                StructuredJsonCodec.parse(structuredJson)
                    ?: MarkdownResponseParser.parse(rawContent)
            } else {
                MarkdownResponseParser.parse(rawContent)
            }
        } else {
            null
        }
        val names = if (attachmentNamesCsv.isBlank()) {
            emptyList()
        } else {
            attachmentNamesCsv.split("|").filter { it.isNotBlank() }
        }
        return ChatMessageItem(
            id = id,
            sessionId = sessionId,
            role = role,
            rawContent = rawContent,
            structured = structured,
            attachmentNames = names,
            timestamp = timestamp,
            isError = isError
        )
    }
}
