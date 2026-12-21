package com.guri.core.common

/**
 * Invite links to a room.
 *
 * A link is `https://gurimultiusercanvas.web.app/join/{code}`. It is served by Firebase Hosting (the
 * files are in `firebase/` at the repository root), and once `assetlinks.json` there lists the app's
 * signing fingerprint, Android opens it straight in the app. Until then, or on a phone without the
 * app, the link shows a web page with the code and an "Open in Guri Canvas" button, which uses the
 * `guricanvas://join/{code}` scheme.
 *
 * Both forms are declared as intent filters on `MainActivity`: change [HOST] and [SCHEME] together
 * with `app/src/main/AndroidManifest.xml` and `firebase/`.
 */
object RoomInvite {
    const val HOST = "gurimultiusercanvas.web.app"
    const val SCHEME = "guricanvas"
    private const val JOIN = "join"

    private val linkPattern = Regex(
        "^(?:https?://${Regex.escape(HOST)}/$JOIN/|${Regex.escape(SCHEME)}://$JOIN/)([^/?#]+)/?(?:[?#].*)?$",
        RegexOption.IGNORE_CASE
    )

    /** The link that opens [code]'s room. */
    fun link(code: String): String = "https://$HOST/$JOIN/$code"

    /** A code as a person reads it: groups of three, "ABC-DEF-GHJ". */
    fun displayCode(code: String): String = code.chunked(3).joinToString("-")

    /** What the "Share invite" button sends. */
    fun message(roomName: String?, code: String): String {
        val room = roomName?.takeIf { it.isNotBlank() }?.let { " in \u201C$it\u201D" }.orEmpty()
        return "Come draw with me$room on Guri Canvas! Tap to join: ${link(code)}\n" +
            "Or open the app, tap Join a Room and enter ${displayCode(code)}."
    }

    /**
     * The room code in an invite link, either form, or in a code someone typed with dashes or spaces.
     * Returns null for anything else, so a stray link can't put junk into the join screen.
     */
    fun codeFrom(text: String?): String? {
        val trimmed = text?.trim().orEmpty()
        val raw = linkPattern.find(trimmed)?.groupValues?.get(1) ?: trimmed
        val code = raw.replace("-", "").replace(" ", "").uppercase()
        val isCode = code.length == AppConstants.ROOM_CODE_LENGTH &&
            code.all { it in AppConstants.ROOM_CODE_CHARS }
        return code.takeIf { isCode }
    }
}
