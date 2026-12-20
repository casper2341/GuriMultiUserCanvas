package com.guri.core.data.repository.impl

import com.guri.core.data.repository.ModerationRepository
import com.guri.core.model.BlockedUser
import com.guri.core.model.Report
import com.guri.core.model.Result
import com.guri.core.network.service.ModerationNetworkService
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModerationRepositoryImpl @Inject constructor(
    private val moderationNetworkService: ModerationNetworkService
) : ModerationRepository {

    override suspend fun submitReport(report: Report): Result<Unit> =
        moderationNetworkService.submitReport(report)

    override suspend fun blockUser(ownerId: String, user: BlockedUser): Result<Unit> =
        moderationNetworkService.blockUser(ownerId, user)

    override suspend fun unblockUser(ownerId: String, blockedUserId: String): Result<Unit> =
        moderationNetworkService.unblockUser(ownerId, blockedUserId)

    override fun observeBlockedUsers(ownerId: String): Flow<Result<List<BlockedUser>>> =
        moderationNetworkService.observeBlockedUsers(ownerId)
}
