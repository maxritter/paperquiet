#!/usr/bin/env python3
"""Verify two real, consecutive Gentle Buzz pulses while a different app has focus."""

import argparse
import re
import subprocess
import time

PACKAGE = "net.maxritter.paperquiet"
STRENGTHS = {
    "Soft": {"durations": (24, 34, 48, 34), "fallback": (110,)},
    "Clear": {"durations": (32, 44, 96, 52, 36), "fallback": (210,)},
}


def pulses(history, uid, package=PACKAGE):
    """Only completed Paperquiet Gentle Buzz pulses, never other-app feedback."""
    for row in history.splitlines():
        if f"| {package} (uid={uid}," not in row or "usage: TOUCH" not in row:
            continue
        columns = [part.strip() for part in row.split("|")]
        if len(columns) < 3 or columns[2] != "finished" or "played: " not in row:
            continue
        played = row.split("played: ", 1)[1].split("|")[0]
        steps = re.findall(r"Step=(\d+)ms\(amplitude=(\d+(?:[,.]\d+)?)", played)
        durations = tuple(int(ms) for ms, _ in steps)
        if not durations:
            continue
        for label, spec in STRENGTHS.items():
            if durations == spec["durations"] or durations == spec["fallback"]:
                yield columns[0], label


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial", help="explicit adb serial")
    parser.add_argument("--minutes", type=int, default=1, choices=(1, 2, 5, 10))
    parser.add_argument("--strength", choices=tuple(STRENGTHS))
    parser.add_argument(
        "--public", action="store_true", help="Check the direct-download build"
    )
    args = parser.parse_args()
    package = PACKAGE + (".direct" if args.public else "")

    def shell(command):
        return subprocess.check_output(
            ["adb", "-s", args.serial, "shell", command], text=True, timeout=12
        ).strip()

    user = int(shell("am get-current-user"))
    lines = shell(f"pm list packages -U --user {user} {package}")
    match = re.search(rf"^package:{re.escape(package)} uid:(\d+)$", lines, re.MULTILINE)
    if not match:
        raise SystemExit("Paperquiet is not installed for the active Android user.")
    uid = int(match[1])

    def history():
        return pulses(
            shell(f"dumpsys vibrator_manager | grep -F '{package} ' || true"),
            uid,
            package,
        )

    def check_screen():
        policy = shell("dumpsys window policy | grep 'showing='")
        power = shell("dumpsys power | grep 'mWakefulness='")
        if "showing=false" not in policy or "mWakefulness=Awake" not in power:
            raise SystemExit("Unlock the phone and keep it awake for the entire check.")
        # A first-run tooltip can own the window while the app stays in front.
        focus = shell("dumpsys activity activities | grep 'topResumedActivity='")
        if f" u{user} " not in focus or "/" not in focus or PACKAGE in focus:
            raise SystemExit("Keep another app open for the entire check.")

    interval = 60 * args.minutes
    check_screen()
    seen = set(history())
    deadline = time.monotonic() + 2 * interval + 10
    first = None
    print("Waiting for two new pulses outside Paperquiet...", flush=True)
    while time.monotonic() < deadline:
        time.sleep(2)
        check_screen()
        for event in history():
            if event in seen:
                continue
            seen.add(event)
            stamp, strength = event
            if args.strength and strength != args.strength:
                raise SystemExit(f"Expected {args.strength}, observed {strength}.")
            print(f"{stamp}  {strength} completed", flush=True)
            hour, minute, second = stamp.split()[-1].split(":")
            now = int(hour) * 3600 + int(minute) * 60 + float(second)
            if first is not None:
                seconds = (now - first) % 86400
                if abs(seconds - interval) > 2:
                    raise SystemExit(
                        f"Expected {interval} s, observed {seconds:.3f} s."
                    )
                print(f"PASS  {seconds:.3f} s between completed pulses")
                return
            first = now
    raise SystemExit(
        "Missing completed pulses. Check the interval, active modes and haptics."
    )


if __name__ == "__main__":
    main()
