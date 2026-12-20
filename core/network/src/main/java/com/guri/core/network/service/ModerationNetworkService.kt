package com.guri.core.network.service

import com.guri.core.model.BlockedUser
import com.guri.core.model.Report
import com.guri.core.model.Result
import kotlinx.coroutines.flow.Flow

interface ModerationNetworkService {

    /** Store a report for the project owner to review. */
    suspend fun submitReport(report: Report): Result<Unit>

    /** Add [user] to [ownerId]'s block list. */
    suspend fun blockUser(ownerId: String, user: BlockedUser): Result<Unit>

    /** Remove [blockedUserId] from [ownerId]'s block list. */
    suspend fun unblockUser(ownerId: String, blockedUserId: String): Result<Unit>

    /** [ownerId]'s block list, updated live. */
    fun observeBlockedUsers(ownerId: String): Flow<Result<List<BlockedUser>>>
}
