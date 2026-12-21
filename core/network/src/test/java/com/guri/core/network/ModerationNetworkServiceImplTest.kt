package com.guri.core.network

import com.guri.core.common.AppConstants
import com.guri.core.model.BlockedUser
import com.guri.core.model.Report
import com.guri.core.network.service.impl.ModerationNetworkServiceImpl
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** ModerationNetworkServiceImpl against the emulators: reports nobody can read back, personal block lists. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ModerationNetworkServiceImplTest {

    @Before
    fun skipWithoutEmulators() = FirebaseEmulator.assumeRunning()

    private fun FirebaseEmulator.moderation() = ModerationNetworkServiceImpl(firestore)

    @Test
    fun aReport_isStored_butNotReadable() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()

        alice.moderation().submitReport(
            Report(reporterId = alice.uid, reportedUserId = bob.uid, reportedUserName = "Bob", roomId = "r1",
                reason = Report.Reason.SPAM, details = "Same word, fifty times", messageId = "m1", messageText = "buy now")
        ).get()

        val readBack = runCatching { alice.firestore.collection(AppConstants.FIREBASE_REPORTS_PATH).get().await() }
        assert(readBack.isFailure) { "reports are for the owner's console only" }
    }

    @Test
    fun aReport_aboutYourself_orInSomeoneElsesName_isRefused() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()

        alice.moderation().submitReport(Report(reporterId = alice.uid, reportedUserId = alice.uid)).assertRefused()
        alice.moderation().submitReport(Report(reporterId = bob.uid, reportedUserId = alice.uid)).assertRefused()
    }

    @Test
    fun blockAndUnblock_updateTheLiveList() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val blocked = BlockedUser(userId = bob.uid, userName = "Bob", blockedAt = 1_000)

        alice.moderation().blockUser(alice.uid, blocked).get()
        assertEquals(listOf(blocked), alice.moderation().observeBlockedUsers(alice.uid).awaitValue { it.isNotEmpty() })

        alice.moderation().unblockUser(alice.uid, bob.uid).get()
        alice.moderation().observeBlockedUsers(alice.uid).awaitValue { it.isEmpty() }
    }

    @Test
    fun aBlockList_isPrivate() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        alice.moderation().blockUser(alice.uid, BlockedUser(userId = bob.uid, userName = "Bob")).get()

        bob.moderation().observeBlockedUsers(alice.uid).awaitError()
        bob.moderation().unblockUser(alice.uid, bob.uid).assertRefused()
    }
}
