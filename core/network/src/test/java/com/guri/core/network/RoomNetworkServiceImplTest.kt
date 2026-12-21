package com.guri.core.network

import com.guri.core.common.AppConstants
import com.guri.core.model.Result
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.tasks.await
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** RoomNetworkServiceImpl against the emulators, with the real rules: what two phones would see. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomNetworkServiceImplTest {

    @Before
    fun skipWithoutEmulators() = FirebaseEmulator.assumeRunning()

    @Test
    fun createRoom_storesTheRoomItsCodeClaimAndTheCanvasLock() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val code = uniqueCode()

        val room = alice.rooms().createRoom(alice.newRoom(code)).get()

        assertEquals(code, room.code)
        assertEquals(listOf(alice.uid), room.participantIds)
        val stored = alice.rooms().getRoomByCode(code).get()
        assertEquals(room.id, stored.id)
        assertTrue(stored.isActive)
        assertFalse(stored.isLocked)
        val claim = alice.firestore.collection(AppConstants.FIREBASE_ROOM_CODES_PATH).document(code).get().await()
        assertEquals(room.id, claim.getString("roomId"))
        val canvas = alice.database.getReference(AppConstants.FIREBASE_CANVAS_PATH).child(room.id).get().await()
        assertEquals(alice.uid, canvas.child("creatorId").value)
        assertEquals(false, canvas.child("isLocked").value)
    }

    @Test
    fun createRoom_withACodeAlreadyTaken_getsAFreshOne() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val code = uniqueCode()
        alice.rooms().createRoom(alice.newRoom(code)).get()

        val bobsRoom = bob.rooms().createRoom(bob.newRoom(code)).get()

        assertTrue(bobsRoom.code != code)
        assertEquals(bobsRoom.id, bob.rooms().getRoomByCode(bobsRoom.code).get().id)
    }

    @Test
    fun createRoom_twoPhonesWithTheSameCodeAtOnce_neverShareIt() = FirebaseEmulator.runOnEmulators {
        // The race the old query-then-write had: both phones checked the code, then both wrote it.
        val phones = List(4) { FirebaseEmulator.signedInUser() }
        val code = uniqueCode()

        val rooms = phones.map { phone -> async { phone.rooms().createRoom(phone.newRoom(code)).get() } }.awaitAll()

        assertEquals("every room has its own code", rooms.size, rooms.map { it.code }.toSet().size)
        assertEquals("exactly one got the code they asked for", 1, rooms.count { it.code == code })
    }

    @Test
    fun createRoom_withNoCode_makesOne() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()

        val room = alice.rooms().createRoom(alice.newRoom()).get()

        assertEquals(AppConstants.ROOM_CODE_LENGTH, room.code.length)
        assertTrue(room.code.all { it in AppConstants.ROOM_CODE_CHARS })
    }

    @Test
    fun joinAndLeave_updateTheParticipantList() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.rooms().createRoom(alice.newRoom(uniqueCode())).get()

        val joined = bob.rooms().joinRoom(room.id, bob.uid, "Bob", null).get()
        assertFalse(joined.isAdmin)
        assertEquals(listOf(alice.uid, bob.uid), bob.rooms().getRoomById(room.id).get().participantIds)

        bob.rooms().leaveRoom(room.id, bob.uid).get()
        assertEquals(listOf(alice.uid), alice.rooms().getRoomById(room.id).get().participantIds)
    }

    @Test
    fun aLockedRoom_refusesNewcomers() = FirebaseEmulator.runOnEmulators {
        val alice = FirebaseEmulator.signedInUser()
        val bob = FirebaseEmulator.signedInUser()
        val room = alice.rooms().createRoom(alice.newRoom(uniqueCode())).get()
        alice.rooms().setRoomLocked(room.id, true).get()

        val result = bob.rooms().joinRoom(room.id, bob.uid, "Bob", null)

        assertTrue(result is Result.Error)
        assertEquals(listOf(alice.uid), alice.rooms().getRoomById(room.id).get().participantIds)
    }
}
