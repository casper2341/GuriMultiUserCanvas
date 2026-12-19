package com.guri.core.testing

import com.guri.core.data.repository.UserRepository
import com.guri.core.model.Result
import com.guri.core.model.User
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory [UserRepository]. Set the `*Result` fields to choose what each call returns. */
class FakeUserRepository(
    var currentUserResult: Result<User> = Result.success(User(id = "me", name = "Me"))
) : UserRepository {

    var signInResult: Result<User> = currentUserResult
    var signInCalls = 0
        private set

    private val currentUserFlow = MutableStateFlow(currentUserResult)

    override suspend fun getCurrentUser(): Result<User> = currentUserResult

    override suspend fun signInAnonymously(): Result<User> {
        signInCalls++
        return signInResult
    }

    override suspend fun signOut(): Result<Unit> = Result.success(Unit)

    override suspend fun updateUserProfile(user: User): Result<Unit> = Result.success(Unit)

    override suspend fun getUserById(userId: String): Result<User> = currentUserResult

    override fun observeCurrentUser(): Flow<Result<User>> = currentUserFlow
}
