"""Drive the production update flow on a disposable TV emulator."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "net.streamnova.tv"
EXPECTED = int(sys.argv[1])


def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, timeout=30)


def visible(label, tap=False, timeout=90):
    end = time.monotonic() + timeout
    labels = []
    while time.monotonic() < end:
        dump = adb("exec-out", "uiautomator", "dump", "/dev/tty")
        if "<hierarchy" not in dump or "</hierarchy>" not in dump:
            time.sleep(1)
            continue
        xml = dump[dump.index("<hierarchy"):dump.index("</hierarchy>") + len("</hierarchy>")]
        nodes = list(ET.fromstring(xml).iter("node"))
        labels = [n.get("text", "") for n in nodes if n.get("text")]
        for node in nodes:
            if node.get("text", "").strip().casefold() != label.casefold():
                continue
            if tap:
                x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
                adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))
            return
        time.sleep(1)
    raise RuntimeError(f"Did not reach {label!r}. Visible labels: {labels}")


def version():
    info = adb("shell", "dumpsys", "package", PACKAGE)
    return int(re.search(r"\bversionCode=(\d+)", info).group(1))


def start():
    adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")


if version() >= EXPECTED:
    raise RuntimeError("A lower version must be installed first")
start()
visible("Check for updates", tap=True)
visible("Download & install", tap=True)
visible("Install", tap=True)
deadline = time.monotonic() + 90
while version() != EXPECTED:
    if time.monotonic() >= deadline:
        raise RuntimeError("Android did not install the published version")
    time.sleep(1)
start()
visible("Check for updates", tap=True)
visible("You're up to date")
print(f"Verified in-app update, Android installer and current-version response for code {EXPECTED}.")
