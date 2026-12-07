"""Exercise the real sign-in, category preferences, feed and Android installer."""
import json
import re
import subprocess
import sys
import threading
import time
import xml.etree.ElementTree as ET
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit

PACKAGE = "net.streamnova.tv"
EXPECTED = int(sys.argv[1])
CATEGORY = "QA Sports"


class Fixture(BaseHTTPRequestHandler):
    def do_GET(self):
        url = urlsplit(self.path)
        if url.path != "/player_api.php":
            self.send_error(404)
            return
        action = parse_qs(url.query).get("action", [""])[0]
        replies = {
            "": {"user_info": {"auth": 1, "status": "Active"}},
            "get_live_categories": [{"category_id": "7", "category_name": CATEGORY}],
            "get_live_streams": [{"stream_id": 11, "category_id": "7", "name": "QA Channel"}],
        }
        body = json.dumps(replies[action]).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, fmt, *args):
        pass


def adb(*args):
    return subprocess.check_output(["adb", *args], text=True, timeout=30)


def normalized(text):
    return " ".join(text.split()).casefold()


def click_node(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
    adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))


def visible(*labels, click=False, timeout=75):
    end = time.monotonic() + timeout
    targets = {normalized(label) for label in labels}
    seen = []
    while time.monotonic() < end:
        dump = adb("exec-out", "uiautomator", "dump", "/dev/tty")
        if "<hierarchy" in dump and "</hierarchy>" in dump:
            xml = dump[dump.index("<hierarchy"):dump.index("</hierarchy>") + len("</hierarchy>")]
            nodes = list(ET.fromstring(xml).iter("node"))
            seen = [n.get("text", "") for n in nodes if n.get("text")]
            for node in nodes:
                if normalized(node.get("text", "")) in targets:
                    if click:
                        click_node(node)
                    return
        time.sleep(1)
    raise RuntimeError(f"Could not find {labels}. Visible labels: {seen}")


def type_in(label, value, replace=False):
    visible(label, click=True)
    if replace:
        adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
        adb("shell", "input", "keyevent", *(["KEYCODE_DEL"] * len(label)))
    adb("shell", "input", "text", value)
    if "mInputShown=true" in adb("shell", "dumpsys", "input_method"):
        adb("shell", "input", "keyevent", "KEYCODE_BACK")


def version():
    info = adb("shell", "dumpsys", "package", PACKAGE)
    return int(re.search(r"\bversionCode=(\d+)", info).group(1))


def start():
    adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")


if version() >= EXPECTED:
    raise RuntimeError("A lower version must be installed first")
server = ThreadingHTTPServer(("127.0.0.1", 18888), Fixture)
threading.Thread(target=server.serve_forever, daemon=True).start()
start()
type_in("http://streamnova.net", "http://127.0.0.1:18888", replace=True)
type_in("Username", "fixture")
type_in("Password", "fixture")
visible("I understand this HTTP server is unencrypted.", click=True)
visible("Sign in", click=True)
visible("⚙ Manage categories", click=True)
visible(CATEGORY, click=True)
visible("★ Add to favourite categories", click=True)
visible("Close", click=True)
visible("★ " + CATEGORY)
print("Saved a favourite category through the app UI using a local provider fixture.", flush=True)
visible("↑ Check for updates", click=True)
visible("Download & install", click=True)
visible("Install", "Update", click=True)
deadline = time.monotonic() + 90
while version() != EXPECTED:
    if time.monotonic() >= deadline:
        raise RuntimeError("Android did not install the published version")
    time.sleep(1)
server.shutdown()
start()
visible("★ " + CATEGORY)
visible("↑ Check for updates", click=True)
visible("You're up to date")
print(f"Verified the retained login, cached lineup, favourite and updater for code {EXPECTED}.")
