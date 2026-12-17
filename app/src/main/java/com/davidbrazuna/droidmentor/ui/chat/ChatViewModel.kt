package com.davidbrazuna.droidmentor.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.davidbrazuna.droidmentor.DroidMentorApp
import com.davidbrazuna.droidmentor.data.ChatRepository
import com.davidbrazuna.droidmentor.domain.ChatError
import com.davidbrazuna.droidmentor.domain.ChatMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the chat screen needs to draw itself. */
data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val input: String = "",
    val isSending: Boolean = false,
    val isOnline: Boolean = true,
    val error: ChatError? = null,
) {
    val canSend: Boolean get() = input.isNotBlank() && !isSending && isOnline
}

class ChatViewModel(
    private val repository: ChatRepository,
) : ViewModel() {

    private val conversationId = MutableStateFlow<Long?>(null)
    private val input = MutableStateFlow("")
    private val isSending = MutableStateFlow(false)
    private val error = MutableStateFlow<ChatError?>(null)

    init {
        viewModelScope.launch {
            conversationId.value = repository.getOrCreateConversation()
        }
    }

    // Starts observing once the conversation is known; switches if the id ever changes
    @OptIn(ExperimentalCoroutinesApi::class)
    private val messages: Flow<List<ChatMessage>> = conversationId
        .filterNotNull()
        .flatMapLatest { id -> repository.observeMessages(id) }

    // The screen state is the combination of the database, the network and local UI state
    val uiState: StateFlow<ChatUiState> = combine(
        messages, input, isSending, repository.isOnline, error,
    ) { messages, input, isSending, isOnline, error ->
        ChatUiState(messages, input, isSending, isOnline, error)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChatUiState(),
    )

    fun onInputChange(text: String) {
        input.value = text
        error.value = null
    }

    fun onSend() {
        val id = conversationId.value ?: return
        val state = uiState.value
        if (!state.canSend) return

        val text = state.input.trim()
        input.value = ""
        isSending.value = true
        error.value = null

        viewModelScope.launch {
            // Messages reach the screen through the database Flow, not from this call
            val failure = repository.sendMessage(id, text)
            isSending.value = false
            if (failure != null) {
                error.value = failure
                input.value = text // give the text back, so the user can retry
            }
        }
    }

    companion object {
        /** Builds the ViewModel with its dependencies from the Application (service locator). */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as DroidMentorApp
                ChatViewModel(app.chatRepository)
            }
        }
    }
}
