"""Exercise the real in-place update with a synthetic account."""
from tv_fixture import Fixture, ThreadingHTTPServer, adb, threading, time, visible, version, start, type_in, CATEGORY
import sys
EXPECTED = int(sys.argv[1])

baseline=version()
if baseline >= EXPECTED:
    raise RuntimeError("A lower version must be installed first")
server = ThreadingHTTPServer(("127.0.0.1", 18888), Fixture)
threading.Thread(target=server.serve_forever, daemon=True).start()
start()
if baseline<=9:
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
else:
    # A newly published feed can still be cached at the CDN, or the new emulator
    # may not have working Wi-Fi on its first launch. Exercise the actual onStart
    # check again in each interval, using the same public URL as customers.
    for attempt in range(8):
        try:
            visible("Update available — "+sys.argv[2], timeout=35)
            break
        except RuntimeError:
            if attempt==7:raise
            adb("shell","am","force-stop","net.streamnova.tv")
            start()
visible("Download & install", click=True)
visible("Install", "Update", click=True)
deadline = time.monotonic() + 90
while version() != EXPECTED:
    if time.monotonic() >= deadline:
        raise RuntimeError("Android did not install the published version")
    time.sleep(1)
server.shutdown()
# Some TV installers return to Home after replacing the running app.
# The version check above already confirmed installation.
start()
if baseline<=9:
    visible("Live TV",click=True)
    visible("★ " + CATEGORY)
    visible("Settings",click=True)
    visible("App & updates",click=True)
    visible("Check for updates",click=True)
    visible("You're up to date")
else:
    # The package installer either exposes Open or returns to Home.
    for attempt in range(4):
        tree=adb("exec-out","uiautomator","dump","/dev/tty").lower()
        if 'text="open"' in tree and "installed" in tree:
            visible("Open",click=True)
        else:
            start()
        try:
            visible("Welcome back","Sign in","Username","Password",timeout=7)
            break
        except RuntimeError:
            if attempt==3:raise
            time.sleep(1)
print(f"Installed customer version code {EXPECTED} using the public updater.")
