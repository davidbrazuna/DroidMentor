package com.davidbrazuna.droidmentor.data.local

import com.davidbrazuna.droidmentor.domain.ChatMessage

/** Converts a database row into the domain model used by the UI. */
fun MessageEntity.toDomain(): ChatMessage =
    ChatMessage(author = author, text = text, id = id)

/** Converts a domain message into a database row of the given conversation. */
fun ChatMessage.toEntity(conversationId: Long): MessageEntity =
    MessageEntity(
        id = id,
        conversationId = conversationId,
        author = author,
        text = text,
        createdAt = System.currentTimeMillis(),
    )
