"""Keep one real account across signed upgrades and open Settings with the D-pad."""
import os
import re
import threading
import xml.etree.ElementTree as ET
from pathlib import Path
from tv_fixture import Fixture, ThreadingHTTPServer, adb, start, type_in, visible, version, CATEGORY

temp = Path(os.environ["RUNNER_TEMP"])
server = ThreadingHTTPServer(("127.0.0.1", 18888), Fixture)
threading.Thread(target=server.serve_forever, daemon=True).start()

def key(name):
    adb("shell", "input", "keyevent", "KEYCODE_" + name)

def focus():
    dump = adb("exec-out", "uiautomator", "dump", "/dev/tty")
    root = ET.fromstring(re.search(r"<hierarchy.*</hierarchy>", dump, re.S).group())
    node = next((n for n in root.iter("node") if n.get("focused") == "true"), None)
    return "" if node is None else node.get("content-desc") or node.get("text", "")

try:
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
    owner = adb("shell", "pm", "list", "packages", "-U", "net.streamnova.tv")
    for apk in (temp/"route-fixture/baseline.apk", temp/("StreamNovaTV-v"+os.environ["STREAMNOVA_VERSION"]+".apk")):
        assert "Success" in adb("install","-r",str(apk))
        start()
        visible("Explore Sports")
    assert version() == int(os.environ["STREAMNOVA_VERSION_CODE"])
    assert adb("shell", "pm", "list", "packages", "-U", "net.streamnova.tv") == owner
    key("DPAD_LEFT")
    order = ["Search","Home","Live TV","TV guide","Sports","Movies","Series","Favourites","Settings"]
    first = focus()
    for _ in range(3):
        if first in order:
            break
        key("DPAD_LEFT")
        first = focus()
    assert first in order, first
    for name in order[order.index(first)+1:]:
        key("DPAD_DOWN")
        assert focus() == name, name
    key("DPAD_DOWN")
    assert focus() == "Settings"
    key("DPAD_UP")
    assert focus() == "Favourites"
    key("DPAD_DOWN")
    key("DPAD_CENTER")
    visible("Live TV categories",click=True)
    visible("★ " + CATEGORY)
    key("BACK")
    visible("Account", click=True)
    visible("fixture")
    print("Signed in-place upgrade restored the fixture account. Sidebar Down, Up and OK opened Settings.")
finally:
    server.shutdown()
