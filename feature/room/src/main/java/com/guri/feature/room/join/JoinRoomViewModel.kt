package com.guri.feature.room.join

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.guri.core.common.RoomInvite
import com.guri.core.data.repository.RoomRepository
import com.guri.core.data.repository.UserRepository
import com.guri.core.model.Result
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class JoinRoomUiState(
    val code: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val joinedRoomId: String? = null
)

@HiltViewModel
class JoinRoomViewModel @Inject constructor(
    private val roomRepository: RoomRepository,
    private val userRepository: UserRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(JoinRoomUiState())
    val uiState: StateFlow<JoinRoomUiState> = _uiState.asStateFlow()

    init {
        // Opened from an invite link: fill in its code and join straight away. The argument is
        // removed once used, so a screen recreated after process death doesn't join a second time.
        val invitedCode = RoomInvite.codeFrom(savedStateHandle.get<String>(INVITE_CODE_ARG))
        savedStateHandle.remove<String>(INVITE_CODE_ARG)
        if (invitedCode != null) {
            onCodeChanged(invitedCode)
            joinRoom()
        }
    }

    fun onCodeChanged(code: String) {
        _uiState.value = _uiState.value.copy(code = code.uppercase(), errorMessage = null)
    }

    fun joinRoom() {
        // The lobby shows the code in groups ("ABC-DEF-GHJ") and people type or paste it like
        // that, or paste the whole invite link: codeFrom reads the bare code out of any of them.
        // Anything else is looked up as typed, so it still ends in "Room not found".
        val typed = _uiState.value.code.trim()
        val code = RoomInvite.codeFrom(typed) ?: typed
        if (code.isEmpty()) {
            _uiState.value = _uiState.value.copy(errorMessage = "Enter a room code")
            return
        }

        _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
        viewModelScope.launch {
            val userResult = userRepository.getCurrentUser()
            if (userResult !is Result.Success) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "You need to be signed in to join a room"
                )
                return@launch
            }
            val user = userResult.data

            val roomResult = roomRepository.getRoomByCode(code)
            if (roomResult !is Result.Success) {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Room not found")
                return@launch
            }
            val room = roomResult.data

            when (val joinResult = roomRepository.joinRoom(room.id, user.id, user.name, user.photoUrl)) {
                is Result.Success -> _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    joinedRoomId = room.id
                )
                is Result.Error -> _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = joinResult.exception.message ?: "Failed to join room"
                )
                Result.Loading -> Unit
            }
        }
    }

    fun onNavigatedToRoom() {
        _uiState.value = _uiState.value.copy(joinedRoomId = null)
    }

    companion object {
        /** The optional `join_room?code={code}` navigation argument an invite link fills in. */
        const val INVITE_CODE_ARG = "code"
    }
}
