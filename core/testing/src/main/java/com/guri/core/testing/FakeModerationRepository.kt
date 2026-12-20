package com.guri.core.testing

import com.guri.core.data.repository.ModerationRepository
import com.guri.core.model.BlockedUser
import com.guri.core.model.Report
import com.guri.core.model.Result
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * In-memory [ModerationRepository]. Blocking and unblocking update [blockedUsers] (as Firestore
 * would), so a test sees the change flow back. Set a `*Error` field to make that call fail.
 */
class FakeModerationRepository : ModerationRepository {

    /** Every owner's block list; assign to push a live update. */
    val blockedUsers = MutableStateFlow<Result<List<BlockedUser>>>(Result.success(emptyList()))

    val submittedReports = mutableListOf<Report>()
    val observedOwners = mutableListOf<String>()

    var reportError: Throwable? = null
    var blockError: Throwable? = null
    var unblockError: Throwable? = null

    override suspend fun submitReport(report: Report): Result<Unit> {
        reportError?.let { return Result.error(it) }
        submittedReports += report
        return Result.success(Unit)
    }

    override suspend fun blockUser(ownerId: String, user: BlockedUser): Result<Unit> {
        blockError?.let { return Result.error(it) }
        blockedUsers.value = Result.success(current().filterNot { it.userId == user.userId } + user)
        return Result.success(Unit)
    }

    override suspend fun unblockUser(ownerId: String, blockedUserId: String): Result<Unit> {
        unblockError?.let { return Result.error(it) }
        blockedUsers.value = Result.success(current().filterNot { it.userId == blockedUserId })
        return Result.success(Unit)
    }

    override fun observeBlockedUsers(ownerId: String): Flow<Result<List<BlockedUser>>> {
        observedOwners += ownerId
        return blockedUsers
    }

    private fun current(): List<BlockedUser> = (blockedUsers.value as? Result.Success)?.data.orEmpty()
}
