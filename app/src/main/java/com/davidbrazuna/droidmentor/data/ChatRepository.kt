package com.davidbrazuna.droidmentor.data

import com.davidbrazuna.droidmentor.data.local.ChatDao
import com.davidbrazuna.droidmentor.data.local.ConversationEntity
import com.davidbrazuna.droidmentor.data.local.toDomain
import com.davidbrazuna.droidmentor.data.local.toEntity
import com.davidbrazuna.droidmentor.data.network.NetworkMonitor
import com.davidbrazuna.droidmentor.data.remote.GeminiError
import com.davidbrazuna.droidmentor.data.remote.GeminiResult
import com.davidbrazuna.droidmentor.data.remote.GeminiService
import com.davidbrazuna.droidmentor.data.remote.toContent
import com.davidbrazuna.droidmentor.domain.Author
import com.davidbrazuna.droidmentor.domain.ChatError
import com.davidbrazuna.droidmentor.domain.ChatMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Single source of truth for the chat. The UI always reads messages from the
 * database; the network only adds new messages to it.
 */
class ChatRepository(
    private val dao: ChatDao,
    private val geminiService: GeminiService,
    private val networkMonitor: NetworkMonitor,
) {

    /** Emits whether the device is online, to update the UI live. */
    val isOnline: Flow<Boolean> = networkMonitor.isOnlineFlow

    /** The conversation to show: the latest one, or a new one if there is none. */
    suspend fun getOrCreateConversation(): Long =
        dao.latestConversationId()
            ?: dao.insertConversation(ConversationEntity(title = "New conversation"))

    /** The messages of a conversation, always read from the database. */
    fun observeMessages(conversationId: Long): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { entities -> entities.map { it.toDomain() } }

    /** Saves the user's message, asks Gemini and saves the reply. Returns null on success. */
    suspend fun sendMessage(conversationId: Long, text: String): ChatError? {
        // Fail fast without network, instead of waiting for a timeout
        if (!networkMonitor.isOnline()) return ChatError.Offline

        // Saved first, so it shows up on screen immediately through the Flow
        val userMessage = ChatMessage(author = Author.USER, text = text)
        dao.insertMessage(userMessage.toEntity(conversationId))

        // The API is stateless: send the whole conversation, read from the database
        val history = observeMessages(conversationId).first().map { it.toContent() }

        return when (val result = geminiService.generate(history, SYSTEM_INSTRUCTION)) {
            is GeminiResult.Success -> {
                val reply = ChatMessage(author = Author.MENTOR, text = result.text)
                dao.insertMessage(reply.toEntity(conversationId))
                null
            }
            is GeminiResult.Failure -> {
                // Remove the unanswered message, so the history keeps alternating roles
                dao.deleteMessage(userMessage.id)
                result.error.toChatError()
            }
        }
    }

    private fun GeminiError.toChatError(): ChatError = when (this) {
        GeminiError.NoNetwork -> ChatError.Offline
        GeminiError.InvalidApiKey -> ChatError.InvalidApiKey
        GeminiError.RateLimited -> ChatError.RateLimited
        is GeminiError.ServerError -> ChatError.ServerError(code)
        GeminiError.Blocked -> ChatError.Blocked
        is GeminiError.Unknown -> ChatError.Unknown
    }

    private companion object {
        const val SYSTEM_INSTRUCTION =
            "You are DroidMentor, a senior Android engineer and mentor. " +
                "Give clear, practical advice on Android development best practices, " +
                "with short Kotlin examples when useful."
    }
}
