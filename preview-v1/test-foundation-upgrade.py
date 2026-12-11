"""Install the signed production variant over the public foundation build on the test TV."""
import os
import threading
from pathlib import Path
from tv_fixture import Fixture, ThreadingHTTPServer, adb, start, version, visible, type_in, CATEGORY

temp=Path(os.environ["RUNNER_TEMP"])
assert version()==9
uid=adb("shell","pm","list","packages","-U","net.streamnova.tv")
server=ThreadingHTTPServer(("127.0.0.1",18888),Fixture)
threading.Thread(target=server.serve_forever,daemon=True).start()
start()
type_in("http://streamnova.net","http://127.0.0.1:18888",replace=True)
type_in("Username","fixture")
type_in("Password","fixture")
visible("I understand this HTTP server is unencrypted.",click=True)
visible("Sign in",click=True)
visible("⚙ Manage categories",click=True)
visible(CATEGORY,click=True)
visible("★ Add to favourite categories",click=True)
visible("Close",click=True)
visible("★ "+CATEGORY)
import json
baseline=json.loads(Path("updates/stable.json").read_text())["versionCode"]
if 9 < baseline < 35:
    assert "Success" in adb("install","-r",str(temp/"baseline.apk"))
    assert version()==baseline
    start();visible("Live TV",click=True);visible("★ "+CATEGORY)
assert "Success" in adb("install","-r",str(temp/"production-v1.apk"))
assert version()==35
assert adb("shell","pm","list","packages","-U","net.streamnova.tv")==uid
start();visible("Live TV",click=True);visible("★ "+CATEGORY)
visible("Settings",click=True);visible("App & updates",click=True);visible("Check for updates")
server.shutdown()
print("Signed v0.9 to production v1 upgrade retained the account, category and app UID.")
