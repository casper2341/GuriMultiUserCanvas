package com.guri.gurimultiusercanvas.ui.theme

import androidx.compose.ui.graphics.Color

// Brand palette: a "poster paint" trio — vivid enough to feel playful for kids,
// deliberately mid-toned (not neon/pastel) so it still reads as a polished, adult-friendly app.
val Tangerine = Color(0xFFF2603D)
val TangerineLight = Color(0xFFFF9270)
val Turquoise = Color(0xFF00A99D)
val TurquoiseLight = Color(0xFF4DE0C9)
val Marigold = Color(0xFFFFB703)
val MarigoldLight = Color(0xFFFFCB4D)

// Light scheme
// The light roles are deeper tones of the brand trio, not the brand colours themselves:
// at full brightness, white text on Tangerine/Turquoise and Tangerine text on cream fall
// below WCAG AA (4.5:1). Each tone below is the brand hue darkened just enough to pass
// on white, the cream background and the beige surfaceVariant.
val LightPrimary = Color(0xFFC7310D)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFFFE0D4)
val LightOnPrimaryContainer = Color(0xFF7A2E12)

val LightSecondary = Color(0xFF00776F)
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFC9F3EC)
val LightOnSecondaryContainer = Color(0xFF00332C)

// Marigold deepened to 3:1 on surfaceVariant, the minimum for icons (the host star).
val LightTertiary = Color(0xFFB07E00)
val LightOnTertiary = Color(0xFF241800)
val LightTertiaryContainer = Color(0xFFFFE8B0)
val LightOnTertiaryContainer = Color(0xFF3D2900)

val LightBackground = Color(0xFFFFF8F0)
val LightOnBackground = Color(0xFF2B2640)
val LightSurface = Color(0xFFFFFFFF)
val LightOnSurface = Color(0xFF2B2640)
val LightSurfaceVariant = Color(0xFFF3E9DD)
val LightOnSurfaceVariant = Color(0xFF5B5470)
// Dark enough for the small text drawn in it ("Offline", chat timestamps).
val LightOutline = Color(0xFF72638D)
// Material 3.5+ draws outlined-button borders in outlineVariant: kept as dark as outline, so a
// button's edge stays visible on the cream background (3:1).
val LightOutlineVariant = LightOutline

// Containers (dialogs, sheets, menus, raised cards). Material used to tint raised surfaces with the
// primary colour by elevation; since Material 3.5 components read these roles instead, so they
// hold the same tints: white with primary at the old 1, 3 and 6 dp strengths.
val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
val LightSurfaceContainerLow = Color(0xFFFCF4F3)
val LightSurfaceContainer = Color(0xFFFAEEEB)
val LightSurfaceContainerHigh = Color(0xFFF9E9E5)
val LightSurfaceContainerHighest = LightSurfaceVariant

val LightError = Color(0xFFCD2617)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFFDAD4)
val LightOnErrorContainer = Color(0xFF5F1408)

// Dark scheme
val DarkPrimary = TangerineLight
val DarkOnPrimary = Color(0xFF4A1500)
val DarkPrimaryContainer = Color(0xFF7A3418)
val DarkOnPrimaryContainer = Color(0xFFFFDBC9)

val DarkSecondary = TurquoiseLight
val DarkOnSecondary = Color(0xFF00382F)
val DarkSecondaryContainer = Color(0xFF005046)
val DarkOnSecondaryContainer = Color(0xFFA6F5E7)

val DarkTertiary = MarigoldLight
val DarkOnTertiary = Color(0xFF402D00)
val DarkTertiaryContainer = Color(0xFF5C4200)
val DarkOnTertiaryContainer = Color(0xFFFFE8B0)

val DarkBackground = Color(0xFF1C1930)
val DarkOnBackground = Color(0xFFECE6FA)
val DarkSurface = Color(0xFF262244)
val DarkOnSurface = Color(0xFFECE6FA)
val DarkSurfaceVariant = Color(0xFF423C5C)
val DarkOnSurfaceVariant = Color(0xFFC9C1DE)
val DarkOutline = Color(0xFF8B84A8)
val DarkOutlineVariant = DarkOutline

// The dark surface with the dark primary at the old 1, 3 and 6 dp strengths (see the light ones).
val DarkSurfaceContainerLowest = DarkBackground
val DarkSurfaceContainerLow = Color(0xFF312846)
val DarkSurfaceContainer = Color(0xFF382B48)
val DarkSurfaceContainerHigh = Color(0xFF3D2E49)
val DarkSurfaceContainerHighest = DarkSurfaceVariant

val DarkError = Color(0xFFFF8A80)
val DarkOnError = Color(0xFF4E0002)
val DarkErrorContainer = Color(0xFF7A1000)
val DarkOnErrorContainer = Color(0xFFFFDAD4)
