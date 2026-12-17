package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

@Entity(tableName = "chat_projects")
data class ChatProjectEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val instructions: String = "",
    val colorIndex: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_sessions",
    foreignKeys = [
        ForeignKey(
            entity = ChatProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["projectId"])]
)
data class ChatSessionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val title: String,
    val projectId: String? = null,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["sessionId"])]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val role: String, // "user" or "model"
    val text: String,
    val attachmentsJson: String = "[]",
    val sourcesJson: String = "[]",
    val feedback: Int = 0, // 0 = none, 1 = good, -1 = bad
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class ChatAttachment(
    val id: String = UUID.randomUUID().toString(),
    val localPath: String,
    val mimeType: String,
    val isVideo: Boolean,
    val isAudio: Boolean = false,
    val durationMs: Long? = null,
    val sizeBytes: Long = 0L
)

object AttachmentSerializer {
    fun toJson(attachments: List<ChatAttachment>): String {
        if (attachments.isEmpty()) return "[]"
        val array = JSONArray()
        attachments.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("localPath", item.localPath)
                put("mimeType", item.mimeType)
                put("isVideo", item.isVideo)
                put("isAudio", item.isAudio)
                if (item.durationMs != null) {
                    put("durationMs", item.durationMs)
                }
                put("sizeBytes", item.sizeBytes)
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun fromJson(raw: String): List<ChatAttachment> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        ChatAttachment(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            localPath = obj.optString("localPath", ""),
                            mimeType = obj.optString("mimeType", "image/jpeg"),
                            isVideo = obj.optBoolean("isVideo", false),
                            isAudio = obj.optBoolean("isAudio", false),
                            durationMs = if (obj.has("durationMs")) obj.optLong("durationMs") else null,
                            sizeBytes = obj.optLong("sizeBytes", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

data class ChatSourceLink(
    val title: String,
    val url: String
)

object SourceLinkSerializer {
    fun toJson(sources: List<ChatSourceLink>): String {
        if (sources.isEmpty()) return "[]"
        val array = JSONArray()
        sources.forEach { item ->
            val obj = JSONObject().apply {
                put("title", item.title)
                put("url", item.url)
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun fromJson(raw: String): List<ChatSourceLink> {
        if (raw.isBlank() || raw == "[]") return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val url = obj.optString("url", "").trim()
                    if (url.isNotEmpty()) {
                        add(
                            ChatSourceLink(
                                title = obj.optString("title", url).ifBlank { url },
                                url = url
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
