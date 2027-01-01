#!/usr/bin/env python3
"""Exercise the minified website package in an isolated English-language AVD."""

import argparse
import re
import shlex
import subprocess
import time
from pathlib import Path
from xml.etree import ElementTree

APP = "net.maxritter.paperquiet.direct"
NAMESPACE = "net.maxritter.paperquiet"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("serial", help="An emulator-NNNN serial, never a physical phone")
parser.add_argument("apk", type=Path)
parser.add_argument("--api", required=True, type=int, choices=[35, 36, 37])
parser.add_argument(
    "--update",
    action="store_true",
    help="Verify existing setup survives an upgrade",
)
args = parser.parse_args()
out = Path("build/assessment") / f"android-{args.api}"
out.mkdir(parents=True, exist_ok=True)


def adb(*command, binary=False):
    data = subprocess.check_output(
        ["adb", "-s", args.serial, *command],
        timeout=150 if command[0] == "install" else 70,
    )
    return data if binary else data.decode().strip()


def shell(*args):
    return adb("shell", shlex.join(str(x) for x in args))


def shot(tag):
    (out / f"{tag}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))


def screen():
    for _ in range(3):
        data = adb("exec-out", "uiautomator", "dump", "/dev/tty")
        if "<hierarchy" in data and "</hierarchy>" in data:
            tree = ElementTree.fromstring(
                data[data.index("<hierarchy") : data.index("</hierarchy>") + 12]
            )
            return [n.attrib for n in tree.iter("node") if n.attrib["package"] == APP]
        time.sleep(0.5)
    raise RuntimeError("UI hierarchy did not settle")


def find(pattern, tap=False, scroll=False, last=False):
    for attempt in range(5):
        nodes = screen()
        for node in reversed(nodes) if last else nodes:
            label = node.get("text") or node.get("content-desc", "")
            if re.fullmatch(pattern, label, re.IGNORECASE):
                x, y, right, bottom = map(int, re.findall(r"\d+", node["bounds"]))
                if right <= x or bottom <= y:
                    continue
                if tap:
                    shell("input", "tap", (x + right) // 2, (y + bottom) // 2)
                    time.sleep(0.45)
                return node
        if scroll and attempt:
            shell(
                "input",
                "swipe",
                width // 2,
                height * 3 // 4,
                width // 2,
                height // 4,
                420,
            )
        time.sleep(0.45)
    raise RuntimeError(
        f"No {pattern} in " + str([n["text"][:54] for n in nodes if n.get("text")][:24])
    )


def click(pattern, scroll=False, last=False):
    return find(pattern, tap=True, scroll=scroll, last=last)


def long_click(pattern):
    node = find(pattern)
    x, y, right, bottom = map(int, re.findall(r"\d+", node["bounds"]))
    cx, cy = (x + right) // 2, (y + bottom) // 2
    shell("input", "swipe", cx, cy, cx, cy, 900)
    time.sleep(0.55)
    return node


def home():
    shell("input", "keyevent", "KEYCODE_HOME")
    time.sleep(0.5)
    find("All apps")


def start():
    shell("am", "start", "-W", "-n", f"{APP}/{NAMESPACE}.MainActivity")
    time.sleep(1)


def role():
    return shell(
        "cmd", "role", "get-role-holders", "--user", "0", "android.app.role.HOME"
    ).splitlines()


def run():
    installed = shell("pm", "list", "packages", APP).splitlines()
    if args.update != (f"package:{APP}" in installed):
        raise SystemExit(
            "Use a fresh AVD, or --update for an existing installation. No data erased."
        )
    original = role()
    old_tone = shell("cmd", "uimode", "night").split(": ")[-1]
    try:
        if "Success" not in adb(
            "install", "--no-streaming", "--no-incremental", "-r", str(args.apk)
        ):
            raise RuntimeError("Installation failed")
        shell("input", "keyevent", "KEYCODE_WAKEUP")
        shell("wm", "dismiss-keyguard")
        shell("cmd", "uimode", "night", "no")
        start()
        if not args.update:
            find("Set up Paperquiet")
            shot("welcome")
            click("Preview first")
            find("All apps")
            if role() != original:
                raise RuntimeError("Preview changed the default launcher")
            shell("am", "force-stop", APP)
            start()
        find("All apps")
        print(
            "PASS  free access persists through "
            + ("update" if args.update else "cold restart")
        )
        shell(
            "cmd",
            "package",
            "set-home-activity",
            "--user",
            "0",
            f"{APP}/{NAMESPACE}.MainActivity",
        )
        if role() != [APP]:
            raise RuntimeError("Could not select the public launcher")
        home()
        shot("home")
        long_click("Clock")
        find("App options")
        find("Replace on Home")
        shot("app_options")
        click("Replace on Home")
        find("Replace Clock")
        shot("replace_favorite")
        click("Contacts", scroll=True)
        find("Contacts")
        long_click("Contacts")
        click("Replace on Home")
        click("Clock", scroll=True)
        find("Clock")
        click("All apps")
        find("Search apps")
        shot("apps")
        # Tap top of the A-Z LetterRail ("C") to filter All apps to letter C only
        rail = find("Jump to a letter")
        rx, ry, rright, rbottom = map(int, re.findall(r"\d+", rail["bounds"]))
        shell("input", "tap", (rx + rright) // 2, ry + 36)
        time.sleep(0.45)
        find("Calendar")
        if any(n.get("text") == "Files" for n in screen()):
            raise RuntimeError("Letter filter C still showed Files")
        shot("apps_filtered")
        click("All apps")
        find("Files", scroll=True)
        click("Search apps")
        shell("input", "text", "pqnomatch999")
        find("No matching apps.")
        click("Clear")
        find("Search apps")
        home()
        click("Settings")
        find("Favorites")
        find("Appearance")
        shot("settings")
        if any(
            "trial" in n.get("text", "").lower()
            or "license" in n.get("text", "").lower()
            for n in screen()
        ):
            raise RuntimeError("Unexpected purchase controls in beta")
        click("Favorites")
        find("Search apps")
        shot("favorites")
        shell("input", "keyevent", "KEYCODE_BACK")
        click("Gentle Buzz")
        find("Feel a pulse")
        find("Every minute in Buzz apps · resets after 2 min.")
        click("5 min")
        click("Soft")
        click("Clear")
        click("1 min")
        shot("buzz")
        shell("input", "keyevent", "KEYCODE_BACK")
        click("App grayscale")
        find("Search apps")
        click("Color", scroll=True)
        find("On doom-scroll")
        shot("grayscale")
        shell("input", "keyevent", "KEYCODE_BACK")
        click("Permissions", scroll=True)
        find("Android Modes")
        shot("permissions")
        shell("input", "keyevent", "KEYCODE_BACK")
        click("Appearance")
        find("Alignment")
        shot("appearance")
        click("Center")
        home()
        shot("book_centered")
        click("Settings")
        click("Appearance")
        click("Bare")
        home()
        shot("bare")
        click("Settings")
        click("Appearance")
        click("Book")
        home()
        print("PASS  Home, search, settings, favorites, Gentle Buzz (1 min default), grayscale, Book/Bare, Alignment")
        shell("cmd", "uimode", "night", "yes")
        time.sleep(0.8)
        home()
        shot("dark")
        services = shell("dumpsys", "activity", "services", APP)
        if "BuzzService" not in services:
            raise RuntimeError("Expected BuzzService to run")
        for removed in ("FlipService", "PaperOverlay", "PracticeService"):
            if removed in services:
                raise RuntimeError(f"Unexpected removed service {removed}")
        if APP in shell("logcat", "-b", "crash", "-d", "-t", "250"):
            raise RuntimeError("Crash buffer mentions this package")
        print("PASS  dark mode, BuzzService active, zero crashes")
        click("Settings")
        click("Language", scroll=True)
        click("Deutsch", scroll=True)
        time.sleep(1)
        shell("am", "force-stop", APP)
        start()
        find("Alle Apps")
        shot("startseite")
        click("Einstellungen")
        click("Über Paperquiet", scroll=True)
        find(r"Version \d+\.\d+\.\d+.*")
        find("Max Ritter")
        shot("about")
        shell("input", "keyevent", "KEYCODE_BACK")
        click("Sprache", scroll=True)
        click("System", scroll=True)
        time.sleep(1)
        home()
        print("PASS  German cold start, About and system locale restoration")
    except Exception:
        shot("failure")
        raise
    finally:
        if original and role() != original:
            shell(
                "cmd",
                "role",
                "add-role-holder",
                "--user",
                "0",
                "android.app.role.HOME",
                original[0],
            )
            if role() != original:
                raise RuntimeError("Could not restore the AVD home role")
        if old_tone in ("auto", "yes", "no"):
            shell("cmd", "uimode", "night", old_tone)


if __name__ == "__main__":
    if (
        not re.fullmatch(r"emulator-\d+", args.serial)
        or shell("getprop", "ro.kernel.qemu") != "1"
    ):
        raise SystemExit("Only isolated emulators are supported")
    if shell("am", "get-current-user") != "0" or shell(
        "getprop", "ro.build.version.sdk"
    ) != str(args.api):
        raise SystemExit("Unexpected Android user or version")
    width, height = map(int, re.findall(r"(\d+)x(\d+)", shell("wm", "size"))[-1])
    run()
