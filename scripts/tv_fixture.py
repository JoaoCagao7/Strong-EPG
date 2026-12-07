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
                if targets.intersection(normalized(node.get(field, "")) for field in ("text", "content-desc")):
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

