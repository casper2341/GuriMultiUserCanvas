#!/usr/bin/env python3
"""Drive an Android emulator through adb and uiautomator, for the two-phone test.

ui.py <serial> texts                                every visible text / content description, with its centre
ui.py <serial> find <text>                          only the elements whose text or description contains <text>
ui.py <serial> tap <text-or-description> [index]   tap the [index]th element (default 0) containing <text>
ui.py <serial> tapxy <x> <y>
ui.py <serial> longpress <x> <y>                    hold for 900 ms (chat message menu)
ui.py <serial> type <text>                          type into the focused field
ui.py <serial> swipe <x1> <y1> <x2> <y2> [ms]       draw a stroke on the canvas
ui.py <serial> back
ui.py <serial> shot <name>                          screenshot to $GURI_SHOTS/<name>.png (default /tmp/guri)

Matching ignores case. Compose exposes a Text's text and an Icon's contentDescription, so
"tap Chat" finds the chat icon and "tap Send guess" the game's send button.
"""
import os
import re
import shlex
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

SHOTS = os.environ.get("GURI_SHOTS", "/tmp/guri")


def adb(serial, *args):
    return subprocess.run(["adb", "-s", serial, *args], capture_output=True)


def shell(serial, command):
    # adb joins its arguments into one device shell command line, so quote it ourselves.
    return adb(serial, "shell", command)


def dump(serial):
    for _ in range(3):
        shell(serial, "uiautomator dump /sdcard/ui.xml")
        out = adb(serial, "shell", "cat", "/sdcard/ui.xml").stdout.decode("utf-8", "replace")
        if out.strip().startswith("<?xml"):
            return ET.fromstring(out)
        time.sleep(1)  # the dump fails while the screen is animating
    raise SystemExit("could not dump the UI (is the emulator awake and unlocked?)")


def nodes(serial):
    for n in dump(serial).iter("node"):
        label = (n.get("text") or "") + " | " + (n.get("content-desc") or "")
        b = re.findall(r"\d+", n.get("bounds", ""))
        if len(b) == 4:
            x1, y1, x2, y2 = map(int, b)
            yield label, (x1 + x2) // 2, (y1 + y2) // 2


def main():
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)
    serial, cmd, *rest = sys.argv[1:]
    if cmd == "texts":
        for label, x, y in nodes(serial):
            if label.strip(" |"):
                print(f"{x},{y}  {label}")
    elif cmd == "find":
        for label, x, y in nodes(serial):
            if rest[0].lower() in label.lower():
                print(f"{x},{y}  {label}")
    elif cmd == "tap":
        want = rest[0].lower()
        index = int(rest[1]) if len(rest) > 1 else 0
        found = [(label, x, y) for label, x, y in nodes(serial) if want in label.lower()]
        if len(found) <= index:
            print("NOT FOUND:", rest[0])
            sys.exit(1)
        label, x, y = found[index]
        shell(serial, f"input tap {x} {y}")
        print(f"tapped '{label.strip(' |')}' at {x},{y}")
    elif cmd == "tapxy":
        shell(serial, f"input tap {int(rest[0])} {int(rest[1])}")
    elif cmd == "longpress":
        x, y = int(rest[0]), int(rest[1])
        shell(serial, f"input swipe {x} {y} {x} {y} 900")
    elif cmd == "type":
        # `input text` takes %s for a space; everything else is quoted for the device shell.
        shell(serial, "input text " + shlex.quote(rest[0].replace(" ", "%s")))
    elif cmd == "swipe":
        ms = int(rest[4]) if len(rest) > 4 else 300
        x1, y1, x2, y2 = (int(v) for v in rest[:4])
        shell(serial, f"input swipe {x1} {y1} {x2} {y2} {ms}")
    elif cmd == "back":
        shell(serial, "input keyevent 4")
    elif cmd == "shot":
        os.makedirs(SHOTS, exist_ok=True)
        path = os.path.join(SHOTS, f"{rest[0]}.png")
        with open(path, "wb") as f:
            f.write(adb(serial, "exec-out", "screencap", "-p").stdout)
        print(path)
    else:
        raise SystemExit(__doc__)


if __name__ == "__main__":
    main()
