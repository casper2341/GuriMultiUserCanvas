package com.guri.core.network

import com.guri.core.model.Result
import com.guri.core.network.service.impl.UserNetworkServiceImpl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** UserNetworkServiceImpl against the emulators: anonymous sign-in and the users/{uid} profile. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UserNetworkServiceImplTest {

    @Before
    fun skipWithoutEmulators() = FirebaseEmulator.assumeRunning()

    private fun FirebaseEmulator.users() = UserNetworkServiceImpl(auth, firestore)

    @Test
    fun signInAnonymously_storesAProfileOthersCanRead() = FirebaseEmulator.runOnEmulators {
        val phone = FirebaseEmulator.newPhone()
        val bob = FirebaseEmulator.signedInUser()

        // Writes the profile straight after signing in. With a plain set() this hung about half
        // the time: the write reached Firestore before it had heard about the new user.
        val me = phone.users().signInAnonymously().get()

        assertEquals(phone.uid, me.id)
        assertTrue(me.name.startsWith("User-"))
        // isAnonymous must read back true (an is-prefixed Boolean: see CLAUDE.md).
        val seenByBob = bob.users().getUserById(me.id).get()
        assertEquals(me, seenByBob)
        assertTrue(seenByBob.isAnonymous)
    }

    @Test
    fun getCurrentUser_withNoProfileYet_makesOne() = FirebaseEmulator.runOnEmulators {
        val phone = FirebaseEmulator.signedInUser() // signed in straight through Auth, no users/{uid} yet

        val me = phone.users().getCurrentUser().get()

        assertEquals(me, phone.users().getUserById(phone.uid).get())
    }

    @Test
    fun withNobodySignedIn_thereIsNoCurrentUser() = FirebaseEmulator.runOnEmulators {
        assertTrue(FirebaseEmulator.newPhone().users().getCurrentUser() is Result.Error)
    }

    @Test
    fun aProfile_canOnlyBeChangedByItsOwner() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val aliceProfile = alice.users().getCurrentUser().get()

        alice.users().updateUserProfile(aliceProfile.copy(name = "Alice")).get()
        bob.users().updateUserProfile(aliceProfile.copy(name = "Mallory")).assertRefused()

        assertEquals("Alice", bob.users().getUserById(alice.uid).get().name)
    }

    @Test
    fun observeCurrentUser_followsProfileChanges() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val profile = alice.users().getCurrentUser().get()

        alice.users().updateUserProfile(profile.copy(name = "Alice")).get()

        assertEquals("Alice", alice.users().observeCurrentUser().awaitValue { it.name == "Alice" }.name)
    }

    @Test
    fun observeCurrentUser_afterSignOut_saysNobody() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        alice.users().getCurrentUser().get()
        val updates = alice.users().observeCurrentUser()
        updates.awaitValue { it.id == alice.uid }

        alice.users().signOut().get()

        updates.awaitError()
    }

    @Test
    fun signOut_endsTheSession() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()

        alice.users().signOut().get()

        assertTrue(alice.users().getCurrentUser() is Result.Error)
    }
}
