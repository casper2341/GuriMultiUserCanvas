# Play Store listing kit

Everything here is ready to paste or upload in Play Console → Grow users → Store presence → Main store listing.

## Text

**App name** (26 of 30 characters)
```
Guri Canvas: Draw Together
```

**Short description** (71 of 80 characters)
```
Draw together live with friends and family, and play Guess the drawing.
```

**Full description**
```
Guri Canvas is a shared drawing board for friends and family. Make a room, invite people with a link or a QR code, and draw on the same canvas at the same time, wherever everyone is.

DRAW TOGETHER, LIVE
• Every stroke shows up on everyone's screen as it's drawn
• See where each person is drawing, with their name beside their pen
• Pen, marker, eraser, lines, rectangles, circles and text
• A full palette of colours and five brush sizes
• Undo and redo your own strokes

INVITE IN SECONDS
• Share a link, or let someone scan the QR code from your screen
• Or just tell them the room code
• No sign-up: open the app and you're in

PLAY GUESS THE DRAWING
• Take turns drawing a secret word while everyone else guesses
• Guess fast for more points; the drawer scores when people get it
• Play 1, 2 or 3 rounds, then play again or go back to free drawing

CHAT WHILE YOU DRAW
• A chat panel right next to the canvas

KEEP WHAT YOU MAKE
• Save the drawing, or share it as an image to any app

SAFE AND IN YOUR CONTROL
• Report or block anyone; blocked people's drawings and messages disappear for you
• The host can lock the room and remove people
• No ads, no tracking
```

## Graphics

| Asset | File | Play's requirement |
|---|---|---|
| App icon | `play-icon-512.png` | 512 × 512, 32-bit PNG |
| Feature graphic | `feature-graphic-1024x500.png` | 1024 × 500, PNG or JPEG, no alpha |
| Phone screenshots | `screenshot-1.png` … `screenshot-6.png` | 2 to 8, 1080 × 1920 (9:16) |

Screenshot order: 1 draw together · 2 invite · 3 Guess the drawing · 4 chat · 5 dark mode · 6 report and block.

## Other listing fields

- **Category:** Art & Design (or Casual if you want it with games).
- **Tags:** drawing, multiplayer, family.
- **Contact email:** the same address as in the privacy policy.
- **Privacy policy:** `https://gurimultiusercanvas.web.app/privacy.html` (once deployed).

## Regenerating the graphics

The icon's source is `icon.svg`, the same shapes as the app's adaptive icon (`app/src/main/res/drawable/ic_launcher_*.xml`). The graphics are rendered from it and from `docs/screenshots/` (made by `ScreenshotTest`):

```
node docs/store/make_store.js "$PWD"
python3 -c "
import tempfile, os
from PIL import Image
t = tempfile.gettempdir()
for d in ['mdpi','hdpi','xhdpi','xxhdpi','xxxhdpi']:
    for n in ['ic_launcher','ic_launcher_round']:
        Image.open(os.path.join(t, f'{n}_{d}.png')).save(f'app/src/main/res/mipmap-{d}/{n}.webp', 'WEBP', lossless=True)
p = 'docs/store/play-icon-512.png'; Image.open(p).convert('RGBA').save(p)"
```

It needs Playwright (with Chromium) and the Roboto font installed.
