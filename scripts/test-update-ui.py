"""Exercise the real in-place update with a synthetic account."""
from tv_fixture import Fixture, ThreadingHTTPServer, adb, threading, time, visible, version, start, type_in, CATEGORY
import sys
EXPECTED = int(sys.argv[1])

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
visible("Open",click=True)
visible("Live TV",click=True)
visible("★ " + CATEGORY)
visible("Settings",click=True)
visible("App & updates",click=True)
visible("Check for updates",click=True)
visible("You're up to date")
print(f"Verified the retained login, cached lineup, favourite and updater for code {EXPECTED}.")
