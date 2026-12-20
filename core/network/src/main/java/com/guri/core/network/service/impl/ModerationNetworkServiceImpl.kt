package com.guri.core.network.service.impl

import com.google.firebase.firestore.FirebaseFirestore
import com.guri.core.common.AppConstants
import com.guri.core.model.BlockedUser
import com.guri.core.model.Report
import com.guri.core.model.Result
import com.guri.core.network.service.ModerationNetworkService
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModerationNetworkServiceImpl @Inject constructor(
    private val firestore: FirebaseFirestore
) : ModerationNetworkService {

    private val reportsCollection = firestore.collection(AppConstants.FIREBASE_REPORTS_PATH)

    private fun blockedCollection(ownerId: String) = firestore
        .collection(AppConstants.FIREBASE_USERS_PATH)
        .document(ownerId)
        .collection(AppConstants.FIREBASE_BLOCKED_PATH)

    override suspend fun submitReport(report: Report): Result<Unit> {
        return try {
            val doc = reportsCollection.document()
            doc.set(report.copy(id = doc.id)).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.error(e)
        }
    }

    override suspend fun blockUser(ownerId: String, user: BlockedUser): Result<Unit> {
        return try {
            blockedCollection(ownerId).document(user.userId).set(user).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.error(e)
        }
    }

    override suspend fun unblockUser(ownerId: String, blockedUserId: String): Result<Unit> {
        return try {
            blockedCollection(ownerId).document(blockedUserId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.error(e)
        }
    }

    override fun observeBlockedUsers(ownerId: String): Flow<Result<List<BlockedUser>>> = callbackFlow {
        val registration = blockedCollection(ownerId).addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(Result.error(error))
                return@addSnapshotListener
            }
            val users = snapshot?.documents?.mapNotNull { it.toObject(BlockedUser::class.java) }.orEmpty()
            trySend(Result.success(users))
        }
        awaitClose { registration.remove() }
    }
}
