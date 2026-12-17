package com.davidbrazuna.droidmentor.domain

/** Errors the app shows to the user, independent of the API being used. */
sealed interface ChatError {
    data object Offline : ChatError
    data object InvalidApiKey : ChatError
    data object RateLimited : ChatError
    data class ServerError(val code: Int) : ChatError
    data object Blocked : ChatError
    data object Unknown : ChatError
}
