"""Check Home, favourite persistence, grid paging and in-player guide with a local TV stream."""
import os
import time
import threading
from pathlib import Path
from urllib.parse import urlsplit,parse_qs
import json
import subprocess
from tv_fixture import Fixture, ThreadingHTTPServer, adb, visible, type_in

class TV(Fixture):
    segments=0
    tuned=set()
    vod=set()
    def do_GET(self):
        path=urlsplit(self.path).path
        action=parse_qs(urlsplit(self.path).query).get("action",[""])[0]
        replies={
            "get_live_streams":[{"stream_id":11,"category_id":"7","name":"QA Channel"},{"stream_id":12,"category_id":"7","name":"QA Sports Two"},{"stream_id":13,"category_id":"7","name":"NHL | Toronto vs Boston | Canada"},{"stream_id":14,"category_id":"7","name":"NHL | Toronto vs Boston | US"}],
            "get_vod_streams":[{"stream_id":31,"name":"Alpine Journey","container_extension":"mp4"}],
            "get_vod_info":{"info":{"plot":"A winter journey."}},
            "get_series":[{"series_id":41,"name":"Harbour Street"}],
            "get_series_info":{"episodes":{"1":[{"id":"42","title":"The Return","container_extension":"mp4"}]}}
        }
        base="http://127.0.0.1:18889/art/"
        for channel,epg in zip(replies["get_live_streams"],["one","two","three","four"]):
            channel["epg_channel_id"]=epg
            channel["stream_icon"]=base+epg+".webp"
        replies["get_vod_streams"][0]["stream_icon"]=base+"mountains.webp"
        replies["get_series"][0]["cover"]=base+"stadium.webp"
        if path.startswith("/art/"):
            art="aurora.webp" if path.endswith("mountains.webp") else "stadium.webp" if path.endswith(("four.webp","stadium.webp")) else "ice.webp"
            payload=(Path("preview-v1")/art).read_bytes();mime="image/webp"
        elif path=="/player_api.php" and action in replies:
            payload=json.dumps(replies[action]).encode();mime="application/json"
        elif path.endswith(("11.m3u8","12.m3u8")):
            TV.tuned.add(path.rsplit("/",1)[-1])
            seq=int(time.time()//4)
            lines=["#EXTM3U","#EXT-X-VERSION:3","#EXT-X-TARGETDURATION:4",f"#EXT-X-MEDIA-SEQUENCE:{seq}"]
            for i in range(seq,seq+3):
                lines.extend(["#EXT-X-DISCONTINUITY","#EXTINF:4.0,",f"/segment-{i}.ts"])
            payload=("\n".join(lines)+"\n").encode()
            mime="application/vnd.apple.mpegurl"
        elif path.startswith(("/movie/","/series/")):
            TV.vod.add(path.rsplit("/",1)[-1]);payload=(Path(os.environ["RUNNER_TEMP"])/"fixture.mp4").read_bytes();mime="video/mp4"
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
visible("Match details")
visible("Live channels")
visible("Toronto vs Boston")
with (Path(os.environ["RUNNER_TEMP"])/"preview-home.png").open("wb") as screen:
    subprocess.run(["adb","exec-out","screencap","-p"],stdout=screen,check=True)
assert TV.segments==0
visible("Live TV",click=True)
visible("☆")
with (Path(os.environ["RUNNER_TEMP"])/"tv-live.png").open("wb") as screen:
    subprocess.run(["adb","exec-out","screencap","-p"],stdout=screen,check=True)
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
def key(name):
    adb("shell","input","keyevent","KEYCODE_"+name)
def wait_tune(name):
    end=time.monotonic()+30
    while name not in TV.tuned:
        if time.monotonic()>end:raise RuntimeError("Missing tune "+name)
        time.sleep(.4)
def shot(name):
    with (Path(os.environ["RUNNER_TEMP"])/("tv-"+name+".png")).open("wb") as f:
        subprocess.run(["adb","exec-out","screencap","-p"],stdout=f,check=True)
key("DPAD_UP");wait_tune("12.m3u8")
time.sleep(1);TV.tuned.clear();key("DPAD_DOWN");wait_tune("11.m3u8")
time.sleep(1);key("DPAD_CENTER");visible("TV guide");shot("player")
visible("TV guide",click=True);visible("Categories");shot("guide")
key("BACK")
# The guide is a separate window on the player. Wait for window focus to
# return before sending a second physical key through the input dispatcher.
end=time.monotonic()+15
while time.monotonic()<end:
    windows=adb("shell","dumpsys","window","windows")
    current=next((line for line in windows.splitlines() if "mCurrentFocus=" in line),"")
    if "PlayerActivity" in current:break
    time.sleep(.2)
time.sleep(.5)
key("BACK");visible("Categories")
visible("Sports",click=True);visible("NFL");shot("sports")
visible("Match details",click=True);visible("Choose broadcast");visible("NHL | Toronto vs Boston | Canada   ·   QA Sports");shot("broadcast");key("BACK")
visible("Movies",click=True);visible("Movie details");shot("movies");visible("Movie details",click=True);visible("A winter journey.");visible("Play movie",click=True)
end=time.monotonic()+25
while "31.mp4" not in TV.vod and time.monotonic()<end:time.sleep(.2)
assert "31.mp4" in TV.vod
key("BACK")
visible("Series",click=True);visible("Choose season");shot("series");visible("Choose season",click=True);visible("Season 1",click=True);visible("The Return",click=True)
end=time.monotonic()+25
while "42.mp4" not in TV.vod and time.monotonic()<end:time.sleep(.2)
assert "42.mp4" in TV.vod
key("BACK")
visible("Search",click=True);type_in("Search channels, programmes, movies and series","Alpine");visible("Alpine Journey");shot("search")
visible("Home",click=True);visible("Recently watched")
print("TV remote tuning, guide, movie detail, series episodes and universal search passed.")
