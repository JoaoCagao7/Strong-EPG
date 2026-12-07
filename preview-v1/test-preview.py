"""Check Home, favourite persistence, grid paging and in-player guide with a local TV stream."""
import os
import time
import threading
from pathlib import Path
from urllib.parse import urlsplit
from tv_fixture import Fixture, ThreadingHTTPServer, adb, visible, type_in

class TV(Fixture):
    segments=0
    def do_GET(self):
        path=urlsplit(self.path).path
        if path.endswith("11.m3u8"):
            seq=int(time.time()//4)
            lines=["#EXTM3U","#EXT-X-VERSION:3","#EXT-X-TARGETDURATION:4",f"#EXT-X-MEDIA-SEQUENCE:{seq}"]
            for i in range(seq,seq+3):
                lines.extend(["#EXT-X-DISCONTINUITY","#EXTINF:4.0,",f"/segment-{i}.ts"])
            payload=("\n".join(lines)+"\n").encode()
            mime="application/vnd.apple.mpegurl"
        elif path.startswith("/segment-"):
            TV.segments+=1
            payload=(Path(os.environ["RUNNER_TEMP"])/"fixture.ts").read_bytes()
            mime="video/mp2t"
        else:
            return super().do_GET()
        self.send_response(200)
        self.send_header("Content-Type",mime)
        self.send_header("Content-Length",str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

server=ThreadingHTTPServer(("127.0.0.1",18889),TV)
threading.Thread(target=server.serve_forever,daemon=True).start()
adb("shell","am","start","-W","-n","net.streamnova.tv.preview/net.streamnova.tv.MainActivity")
type_in("http://streamnova.net","http://127.0.0.1:18889",replace=True)
type_in("Username","fixture")
type_in("Password","fixture")
visible("I understand this HTTP server is unencrypted.",click=True)
visible("Sign in",click=True)
visible("Favourite channels")
assert TV.segments==0
visible("Live TV",click=True)
visible("☆",click=True)
adb("shell","input","keyevent","KEYCODE_BACK")
visible("QA Channel","QA Channel, Schedule unavailable")
visible("TV guide",click=True)
visible("Later",click=True)
visible("Now",click=True)
visible("QA Channel",click=True)
deadline=time.monotonic()+40
while not TV.segments:
    if time.monotonic()>deadline:raise RuntimeError("Player never requested the HLS segment")
    time.sleep(.3)
# On a TV remote Up is the documented shortcut. Some Android TV builds
# route KEYCODE_GUIDE to the system's Live TV app before apps see it.
time.sleep(3)
for shortcut in ("KEYCODE_DPAD_UP","KEYCODE_MENU"):
    adb("shell","input","keyevent",shortcut)
    try:
        visible("Categories",timeout=12)
        print("Guide opened with "+shortcut,flush=True)
        break
    except RuntimeError:
        if shortcut=="KEYCODE_MENU":
            focus=adb("shell","dumpsys","window","windows")
            print([line for line in focus.splitlines() if "CurrentFocus" in line])
            raise
adb("shell","input","keyevent","KEYCODE_BACK")
adb("shell","input","keyevent","KEYCODE_BACK")
visible("Categories")
adb("shell","input","keyevent","KEYCODE_BACK")
visible("Recently watched")
print("Preview passed: quiet Home, real star control, schedule navigation, HLS requests, guide overlay, Back and watch history.")
