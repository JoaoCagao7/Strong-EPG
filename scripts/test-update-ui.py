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
    # An existing customer install discovers the new version on launch.
    visible("Update available — "+sys.argv[2])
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
    for attempt in range(3):
        try:
            visible("Welcome back","Sign in","Password",timeout=8)
            break
        except RuntimeError:
            print(adb("shell","dumpsys","activity","activities")[-1400:],flush=True)
            print(adb("logcat","-b","crash","-d")[-4500:],flush=True)
            if attempt==2:raise
            adb("shell","am","force-stop","net.streamnova.tv")
            print(adb("shell","am","start","-W","-n","net.streamnova.tv/.MainActivity"),flush=True)
print(f"Installed customer version code {EXPECTED} using the public updater.")
