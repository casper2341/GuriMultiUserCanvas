package com.guri.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoomInviteTest {

    @Test
    fun link_pointsAtTheJoinPage() {
        assertEquals("https://gurimultiusercanvas.web.app/join/ABCDEFGHJ", RoomInvite.link("ABCDEFGHJ"))
    }

    @Test
    fun codeFrom_readsTheWebLink() {
        assertEquals("ABCDEFGHJ", RoomInvite.codeFrom("https://gurimultiusercanvas.web.app/join/ABCDEFGHJ"))
        assertEquals("ABCDEFGHJ", RoomInvite.codeFrom("https://gurimultiusercanvas.web.app/join/abcdefghj/"))
        assertEquals("ABCDEFGHJ", RoomInvite.codeFrom("https://gurimultiusercanvas.web.app/join/ABC-DEF-GHJ?utm=x"))
    }

    @Test
    fun codeFrom_readsTheAppScheme() {
        assertEquals("ABCDEFGHJ", RoomInvite.codeFrom("guricanvas://join/ABCDEFGHJ"))
    }

    @Test
    fun codeFrom_acceptsATypedCode() {
        assertEquals("ABCDEFGHJ", RoomInvite.codeFrom(" abc-def ghj "))
    }

    @Test
    fun codeFrom_rejectsEverythingElse() {
        assertNull(RoomInvite.codeFrom(null))
        assertNull(RoomInvite.codeFrom(""))
        assertNull(RoomInvite.codeFrom("ABCDEFGH"))  // too short
        assertNull(RoomInvite.codeFrom("ABCDEFGH0"))  // 0 is never in a code
        assertNull(RoomInvite.codeFrom("https://example.com/join/ABCDEFGHJ"))
        assertNull(RoomInvite.codeFrom("https://gurimultiusercanvas.web.app/rooms/ABCDEFGHJ"))
    }

    @Test
    fun message_namesTheRoomAndCarriesLinkAndCode() {
        assertEquals(
            "Come draw with me in \u201CSketch\u201D on Guri Canvas! Tap to join: " +
                "https://gurimultiusercanvas.web.app/join/ABCDEFGHJ\n" +
                "Or open the app, tap Join a Room and enter ABC-DEF-GHJ.",
            RoomInvite.message("Sketch", "ABCDEFGHJ")
        )
        assertEquals(true, RoomInvite.message(null, "ABCDEFGHJ").startsWith("Come draw with me on Guri Canvas!"))
    }
}
