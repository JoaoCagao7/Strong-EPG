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
    groups=[{"category_id":str(i),"category_name":("4K-TOP" if i==150 else "PT | Cinema" if i==77 else "Collection "+str(i))} for i in range(1,151)]
    large=[{"stream_id":1000+i,"category_id":"8","name":"Regional "+str(i),"epg_channel_id":"regional"+str(i)} for i in range(4,15004)]
    for pos,name in enumerate(["PT | Sport TV 1","PT | DAZN 2","PT | RTP 1","Formula 1","NBA TV","UEFA Champions League","Premier League","PT | Benfica TV"]):
        large[pos]["name"]=name
    real_uhd=False
    mountains=0
    catalogue_requests={"get_vod_streams":0,"get_series":0}
    jitter=False
    segments=0
    tuned=set()
    vod=set()
    def do_GET(self):
        path=urlsplit(self.path).path
        action=parse_qs(urlsplit(self.path).query).get("action",[""])[0]
        replies={
            "get_live_categories":[{"category_id":"7","category_name":"QA Sports"},{"category_id":"8","category_name":"Regional"}],
            "get_vod_categories":self.groups,"get_series_categories":self.groups,
            "get_live_streams":[{"stream_id":11,"category_id":"7","name":"CA EN: QA Channel"},{"stream_id":12,"category_id":"7","name":"QA Sports Two"},{"stream_id":13,"category_id":"7","name":"NHL | Toronto vs Boston | Canada"},{"stream_id":14,"category_id":"7","name":"NHL | Toronto vs Boston | US"}],
            "get_vod_streams":[{"stream_id":31,"name":"4K:TOP - Alpine Journey","category_id":"150","container_extension":"mp4"},{"stream_id":32,"name":"HD - Alpine Journey","category_id":"1","container_extension":"mp4"}],
            "get_vod_info":{"info":{"plot":"A winter journey.","rating":"8.3","cast":"River Park","director":"Jamie Lee","genre":"Adventure","year":"2026"}},
            "get_series":[{"series_id":41,"name":"4K-NF - Harbour Street","category_id":"150"},{"series_id":43,"name":"HD - Harbour Street","category_id":"1"}],
            "get_series_info":{"episodes":{"1":[{"id":("44" if "series_id=43" in self.path else "42"),"episode_num":1,"title":"The Return","container_extension":"mp4"}]}}
        }
        if action in ("get_vod_streams","get_series"):
            TV.catalogue_requests[action]+=1
            movie=action=="get_vod_streams"
            for i in range(40):
                replies[action].append({("stream_id" if movie else "series_id"):201+i,
                    "name":("Grid Movie " if movie else "Grid Series ")+str(i),"category_id":"2","container_extension":"mp4"})
        if action=="get_vod_streams":
            replies[action][-1].update(is_adult=1,added="1999999999",popularity=100)
        base="http://127.0.0.1:18889/art/"
        for channel,epg in zip(replies["get_live_streams"],["one","two","three","four"]):
            channel["epg_channel_id"]=epg
            channel["stream_icon"]=base+epg+".webp"
        if action=="get_live_streams":replies[action].extend(self.large)
        replies["get_vod_streams"][0].update(stream_icon=base+"mountains.webp",backdrop_path=[base+"mountains.webp"],genre="Adventure",cast="River Park",added="1720000000")
        replies["get_series_info"]["info"]={"plot":"A detective returns to the coast.","genre":"Drama","backdrop_path":[base+"stadium.webp"]}
        replies["get_series_info"]["episodes"]["1"][0]["info"]={"movie_image":base+"mountains.webp","plot":"The town wakes to a storm.","duration":"44 min"}
        replies["get_series"][0]["cover"]=base+"stadium.webp"
        if action=="get_series_info" and "series_id=201" in self.path:
            replies[action]["episodes"]["1"]=[
                {"id":"901","title":"First chapter","episode_num":1,"container_extension":"mp4"},
                {"id":"902","title":"Next chapter","episode_num":2,"container_extension":"mp4"}]
            seasons=replies[action]["episodes"]
            seasons["1"].extend({"id":str(900+n),"title":"Chapter "+str(n),"episode_num":n,"container_extension":"mp4"} for n in range(3,25))
            seasons["1"][0]["episode_info"]=json.dumps({"overview":"A ferry returns after the storm.","duration_secs":2640,"air_date":"2026-08-12"})
            seasons["1"][2]["metadata"]={"markers":[{"type":"recap","start":0,"end":19}]}
            seasons["2"]=[{"id":str(950+n),"title":"Return "+str(n),"episode_num":n,"container_extension":"mp4"} for n in range(1,23)]
        if path.startswith("/art/"):
            if path.endswith("mountains.webp"):TV.mountains+=1
            art="aurora.webp" if path.endswith("mountains.webp") else "stadium.webp" if path.endswith(("four.webp","stadium.webp")) else "ice.webp"
            payload=(Path("preview-v1")/art).read_bytes();mime="image/webp"
        elif path=="/player_api.php" and action in replies:
            payload=json.dumps(replies[action]).encode();mime="application/json"
        elif path.endswith(("11.m3u8","12.m3u8","13.m3u8","14.m3u8")):
            TV.tuned.add(path.rsplit("/",1)[-1])
            seq=int(time.time()//4)
            lines=["#EXTM3U","#EXT-X-VERSION:3","#EXT-X-TARGETDURATION:4",f"#EXT-X-MEDIA-SEQUENCE:{seq}"]
            for i in range(seq,seq+3):
                lines.extend(["#EXT-X-DISCONTINUITY","#EXTINF:4.0,",f"/segment-{i}.ts"])
            payload=("\n".join(lines)+"\n").encode()
            mime="application/vnd.apple.mpegurl"
        elif path.startswith(("/movie/","/series/")):
            TV.vod.add(path.rsplit("/",1)[-1]);base=Path(os.environ["RUNNER_TEMP"])
            if path.endswith("901.mp4"):payload=(base/"episode-short.mp4").read_bytes()
            elif self.real_uhd and path.endswith("31.mp4"):payload=(base/"fixture-2160p.mp4").read_bytes()
            elif path.endswith("44.mp4"):payload=(base/"tracks.mp4").read_bytes()
            elif path.endswith(("31.mp4","42.mp4")):payload=b"fixture format failure"
            else:payload=(base/"fixture.mp4").read_bytes()
            mime="video/mp4"
        elif path.startswith("/segment-"):
            TV.segments+=1
            if TV.jitter and int(path.split("-")[-1].split(".")[0])%9==0:
                time.sleep(2.5)
            payload=(Path(os.environ["RUNNER_TEMP"])/"fixture.ts").read_bytes()
            mime="video/mp2t"
        else:
            return super().do_GET()
        seek=self.headers.get("Range","")
        if mime=="video/mp4" and seek.startswith("bytes="):
            bounds=seek[6:].split("-",1);start=int(bounds[0] or "0")
            end=min(len(payload)-1,int(bounds[1]) if bounds[1] else len(payload)-1)
            if start>end:self.send_error(416);return
            self.send_response(206);self.send_header("Content-Range",f"bytes {start}-{end}/{len(payload)}")
            payload=payload[start:end+1]
        else:self.send_response(200)
        self.send_header("Content-Type",mime)
        self.send_header("Content-Length",str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

server=ThreadingHTTPServer(("127.0.0.1",18889),TV)
threading.Thread(target=server.serve_forever,daemon=True).start()
def key(name):
    adb("shell","input","keyevent","KEYCODE_"+name)
def blue_frame(seconds,red=False):
    end=time.monotonic()+seconds
    while time.monotonic()<end:
        png=subprocess.check_output(["adb","exec-out","screencap","-p"],timeout=10)
        colour=subprocess.run(["ffmpeg","-hide_banner","-loglevel","error","-f","image2pipe","-i","pipe:0",
              "-vf","crop=32:32,scale=1:1","-frames:v","1","-f","rawvideo","-pix_fmt","rgb24","pipe:1"],
              input=png,stdout=subprocess.PIPE,check=True,timeout=10).stdout
        if len(colour)==3:
            if red and colour[0]>160 and max(colour[1:])<80:return True
            if not red and colour[2]>160 and max(colour[:2])<80:return True
        time.sleep(.25)
    return False
def shot(name):
    with (Path(os.environ["RUNNER_TEMP"])/("tv-"+name+".png")).open("wb") as f:
        subprocess.run(["adb","exec-out","screencap","-p"],stdout=f,check=True)
import xml.etree.ElementTree as ET
def section_link(label):
    # Search filters and page headings can share the same text as a rail destination.
    import re
    deadline=time.monotonic()+40
    while time.monotonic()<deadline:
        tree=adb("exec-out","uiautomator","dump","/dev/tty")
        if "<hierarchy" not in tree:continue
        root=ET.fromstring(tree[tree.index("<hierarchy"):tree.index("</hierarchy>")+len("</hierarchy>")])
        for node in root.iter("node"):
            if node.get("content-desc")==label and node.get("clickable")=="true":
                a,b,c,d=map(int,re.findall(r"\d+",node.get("bounds")))
                if a<110:
                    adb("shell","input","tap",str((a+c)//2),str((b+d)//2))
                    return
        time.sleep(.3)
    raise RuntimeError("Navigation rail unavailable: "+label)
def focused(label,prefix=False):
    end=time.monotonic()+10
    actual=""
    while time.monotonic()<end:
        tree=adb("exec-out","uiautomator","dump","/dev/tty")
        if "<hierarchy" in tree and "</hierarchy>" in tree:
            root=ET.fromstring(tree[tree.index("<hierarchy"):tree.index("</hierarchy>")+len("</hierarchy>")])
            actual=next((n.get("text") or n.get("content-desc","") for n in root.iter("node") if n.get("focused")=="true"),"")
            if actual==label or (prefix and actual.startswith(label)):return
        time.sleep(.25)
    raise RuntimeError("Expected D-pad focus on "+label+", observed "+str(actual))

def check_guide():
    # The actual app, synthetic 15k-channel lineup, two category boundaries and
    # an HLS stream served on loopback. No provider access or production install.
    def tree():
        xml=adb("exec-out","uiautomator","dump","/dev/tty")
        return ET.fromstring(xml[xml.index("<hierarchy"):xml.index("</hierarchy>")+len("</hierarchy>")])
    def station(name):
        until=time.monotonic()+12
        desc=""
        while time.monotonic()<until:
            desc=next((n.get("content-desc","") for n in tree().iter("node") if n.get("focused")=="true"),"")
            if desc.startswith(name+", "):return
            time.sleep(.3)
        raise AssertionError((name,desc))
    def header(group):
        visible("LIVE TV    /    "+group,timeout=20)
    def categories():
        key("DPAD_LEFT");visible("OK or →   Open category",timeout=10)
    def home():
        key("BACK");focused("Live TV")
        key("DPAD_UP");focused("Home");key("DPAD_CENTER");visible("Explore Sports",timeout=20)
    def restart():
        adb("shell","am","force-stop","net.streamnova.tv.preview")
        adb("shell","am","start","-W","-n","net.streamnova.tv.preview/net.streamnova.tv.MainActivity")
        visible("Explore Sports",timeout=25)
    visible("Explore Sports",timeout=30)
    assert all(n.get("content-desc")!="TV guide" for n in tree().iter("node"))
    section_link("Live TV");header("All channels  (15004)")
    visible("Hockey Central",timeout=30);station("QA Channel")
    key("DPAD_RIGHT");focused("Evening highlights");key("DPAD_LEFT");station("QA Channel")
    categories();visible("Regional",click=True)
    header("Regional  (15000)")
    for _ in range(26):
        key("DPAD_DOWN");time.sleep(.13)
    station("Regional 30")
    categories();shot("deep-category-panel")
    key("DPAD_RIGHT");station("Regional 30")
    print("Left and Right restored the original row after two page boundaries.",flush=True)
    categories();key("DPAD_UP");key("DPAD_RIGHT")
    header("QA Sports  (4)");station("QA Channel")
    assert not TV.tuned,"Browsing started a stream"
    key("DPAD_CENTER");visible("Full screen",timeout=15);header("QA Sports  (4)")
    station("QA Channel");shot("guide-preview")
    key("DPAD_CENTER");assert blue_frame(22),"Second OK did not enlarge video"
    TV.tuned.clear();key("DPAD_UP")
    deadline=time.monotonic()+24
    while "12.m3u8" not in TV.tuned and time.monotonic()<deadline:time.sleep(.25)
    assert "12.m3u8" in TV.tuned and blue_frame(18),"Could not change channel"
    key("BACK");visible("Full screen",timeout=12);header("QA Sports  (4)");station("QA Sports Two")
    shot("guide-return")
    categories();key("BACK");station("QA Sports Two")
    key("BACK");focused("Live TV");shot("guide-side-menu")
    count=TV.segments
    deadline=time.monotonic()+16
    while TV.segments==count and time.monotonic()<deadline:time.sleep(.25)
    assert TV.segments>count,"Playback stopped behind the menu"
    key("DPAD_RIGHT");station("QA Sports Two");home()
    section_link("Live TV");header("QA Sports  (4)");station("QA Sports Two")
    visible("Later",click=True);time.sleep(.6)
    restart();section_link("Live TV");header("QA Sports  (4)");station("QA Sports Two")
    visible("Hockey Central",timeout=20)
    print("Live TV passed two-press preview, fullscreen retune, Back, main menu, warm and cold restoration at Now.",flush=True)

# Check the two-episode flow before the longer navigation suite. A touch on a
# focusable-in-touch-mode poster highlights it. Use the remote to open it.
adb("shell","am","start","-W","-n","net.streamnova.tv.preview/net.streamnova.tv.MainActivity")
type_in("Username","fixture")
type_in("Password","fixture")
visible("Sign in",click=True)
if os.getenv("GUIDE_ONLY")=="true":
    check_guide()
    server.shutdown()
    raise SystemExit(0)
section_link("Search");type_in("Search channels, programmes, movies and series","Grid")
visible("Filter: Series",click=True);visible("40 titles")
visible("Grid Series 0",click=True);focused("Grid Series 0");key("DPAD_CENTER")
visible("First chapter");visible("Next chapter");focused("Play S1 E1")
visible("Add to favourites",click=True);visible("Remove from favourites",click=True)
visible("Add to favourites");visible("Play S1 E1")
visible("Mark season as watched",click=True);visible("Play S2 E1")
# Season 1's toggle reverses the same batch. Returning focus to the first tab selects it.
visible("Season 1",click=True);visible("Mark season as unwatched",click=True)
# Explicitly choose the first episode to check nested metadata and reversible status.
visible("Season 1",click=True);visible("First chapter",click=True)
tree=adb("exec-out","uiautomator","dump","/dev/tty")
assert all(value in tree for value in ("A ferry returns after the storm.","44 min","2026-08-12")),tree[-2000:]
visible("Mark as watched",click=True);visible("Mark as unwatched",click=True);visible("Mark as watched")
key("BACK")
visible("Grid Series 0",click=True);key("DPAD_CENTER")
visible("Season 1",click=True);key("DPAD_UP");focused("Play S1 E1")
key("DPAD_DOWN");focused("Season 1");key("DPAD_DOWN");focused("First chapter")
adb("shell","input","keyevent",*(["20"]*23));focused("Chapter 24");shot("episode-24")
adb("shell","input","keyevent",*(["19"]*24));focused("Season 1")
key("DPAD_RIGHT");focused("Season 2");key("DPAD_DOWN");focused("Return 1")
adb("shell","input","keyevent",*(["20"]*21));focused("Return 22");shot("episode-22")
adb("shell","input","keyevent",*(["19"]*22));focused("Season 2")
key("DPAD_LEFT");focused("Season 1");key("DPAD_UP");focused("Play S1 E1");key("DPAD_CENTER")
print("Rapid remote traversal of 24 and 22 episodes passed.",flush=True)
visible("Play now","Up next • S1 E2 • Next chapter",timeout=25);shot("up-next")
deadline=time.monotonic()+25
while "902.mp4" not in TV.vod and time.monotonic()<deadline:time.sleep(.3)
assert {"901.mp4","902.mp4"}<=TV.vod and blue_frame(10),"Autoplay did not open and render the next episode"
print("::notice title=Android TV autoplay::Up next countdown played the second episode and rendered video.",flush=True)
def next_probe(probe):
    report=adb("shell","am","instrument","-w","-e","probe",probe,"net.streamnova.fixture/.QualityProbe")
    assert "quality=passed" in report,report
key("DPAD_CENTER");time.sleep(.35);shot("next-controls");next_probe("nextControl");key("BACK")
time.sleep(38);next_probe("nextOverlay");shot("next-overlay");key("DPAD_CENTER")
end=time.monotonic()+15
while "903.mp4" not in TV.vod and time.monotonic()<end:time.sleep(.3)
assert "903.mp4" in TV.vod and blue_frame(8)
next_probe("skipRecap")
assert blue_frame(7,red=True),"Skip recap did not seek beyond the marked section"
print("Next episode and marker-based skip recap rendered the expected frames.",flush=True)
# Restore the untouched test fixture so the other tests start without any watch history.
assert "Success" in adb("shell","pm","clear","net.streamnova.tv.preview")
assert "fixture=ready" in adb("shell","am","instrument","-w","net.streamnova.fixture/.SeedGuide")
TV.vod.clear()
TV.catalogue_requests={"get_vod_streams":0,"get_series":0}
adb("shell","am","start","-W","-n","net.streamnova.tv.preview/net.streamnova.tv.MainActivity")
with (Path(os.environ["RUNNER_TEMP"])/"tv-signin.png").open("wb") as screen:
    subprocess.run(["adb","exec-out","screencap","-p"],stdout=screen,check=True)
type_in("Username","fixture")
type_in("Password","fixture")
visible("Sign in",click=True)
def check_home(returning=False):
    visible("STREAMNOVA SPORTS");visible("Explore Sports");visible("Live TV");visible("My favourites")
    tree=adb("exec-out","uiautomator","dump","/dev/tty")
    assert not any(x in tree for x in ('text="Live now"','text="Live channels"','text="Live & Upcoming Sports"','FEATURED MOVIE','FEATURED SERIES'))
    if returning:
        assert tree.index('text="My favourites"')<tree.index('text="Recently watched"')<tree.index('text="Continue Watching"')
        assert "Continue Watching, Alpine Journey" in tree
    else:visible("☆   Choose favourite channels")
    # The upper right must contain actual art even before the first catalogue request.
    frame=subprocess.check_output(["adb","exec-out","screencap","-p"],timeout=10)
    region=subprocess.run(["ffmpeg","-hide_banner","-loglevel","error","-f","image2pipe","-i","pipe:0",
        "-vf","crop=iw*0.34:ih*0.19:iw*0.59:ih*0.10,scale=48:20","-frames:v","1","-f","rawvideo","-pix_fmt","gray","pipe:1"],
        input=frame,stdout=subprocess.PIPE,check=True).stdout
    assert len(region)==960 and max(region)-min(region)>45,"Missing Home banner"
check_home()
focused("Explore Sports");key("DPAD_CENTER");visible("NFL");focused("All sports")
key("DPAD_DOWN");focused("Watch event")
key("DPAD_DOWN");focused("On now, ",prefix=True);shot("sports-down")
key("DPAD_UP");focused("Watch event");key("DPAD_UP");focused("All sports")
section_link("Home");check_home()
assert not any(TV.catalogue_requests.values()),TV.catalogue_requests
print("Built-in Home banner and remote-only Explore Sports → Watch event → On now and back passed.",flush=True)
with (Path(os.environ["RUNNER_TEMP"])/"preview-home.png").open("wb") as screen:
    subprocess.run(["adb","exec-out","screencap","-p"],stdout=screen,check=True)
assert TV.segments==0
section_link("Settings");visible("Help",click=True);visible("Live TV and rewind",click=True);visible("Close",click=True)
visible("Playback",click=True);visible("Auto-play next episode, on");shot("playback-settings")
for setting in ("Auto-play next episode","Resume playback"):
    visible(setting+", on",click=True);visible(setting+", off",click=True);visible(setting+", on")
visible("Picture size   •   Fit",click=True);visible("Zoom",click=True)
visible("Picture size   •   Zoom",click=True);visible("Fit",click=True);visible("Picture size   •   Fit")
visible("Multiview quality   •   Automatic",click=True);visible("High Quality",click=True)
visible("Multiview quality   •   High Quality",click=True);visible("Automatic",click=True)
visible("Rewind step   •   10 seconds",click=True);visible("5 seconds",click=True);visible("Rewind step   •   5 seconds")
visible("Manage categories",click=True);visible("Movie categories")
with (Path(os.environ["RUNNER_TEMP"])/"tv-settings.png").open("wb") as screen:
    subprocess.run(["adb","exec-out","screencap","-p"],stdout=screen,check=True)
section_link("Live TV")
visible("Categories");visible("NBA · Toronto Raptors vs Boston Celtics")
shot("live")
# The grid replaces the old list. Station and programme cells support held OK.
adb("shell","input","keyevent","--longpress","KEYCODE_DPAD_CENTER")
visible("Add to favourites",click=True)
visible("Categories",click=True);visible("QA Sports",click=True)
visible("LIVE TV    /    QA Sports  (4)")
visible("Later",click=True)
visible("Now",click=True)
visible("Evening highlights",click=True)
visible("Remind me in app",click=True)
visible("Evening highlights",click=True)
visible("Remove reminder",click=True)
assert TV.segments==0,"Guide tuned on highlight"
visible("QA Channel",click=True);visible("Full screen");shot("manual-preview")
visible("QA Channel",click=True)
deadline=time.monotonic()+40
while not TV.segments:
    if time.monotonic()>deadline:raise RuntimeError("Player never requested the HLS segment")
    time.sleep(.3)
def control(probe):
    result=adb("shell","am","instrument","-w","-e","probe",probe,"net.streamnova.fixture/.QualityProbe")
    assert "quality=passed" in result,result
def check_vod_badge():
    result=adb("shell","am","instrument","-w","net.streamnova.fixture/.QualityProbe")
    assert "quality=passed" in result,result
def wait_tune(name):
    end=time.monotonic()+30
    while name not in TV.tuned:
        if time.monotonic()>end:raise RuntimeError("Missing tune "+name)
        time.sleep(.4)
key("DPAD_UP");wait_tune("12.m3u8")
time.sleep(1);TV.tuned.clear();adb("logcat","-c")
TV.jitter=True
key("DPAD_DOWN");wait_tune("11.m3u8")
assert blue_frame(12),"Live channel did not render"
start_segments=TV.segments
time.sleep(183)
TV.jitter=False
report=adb("logcat","-d","-s","StreamNovaTune:I")
print("Three-minute jitter playback:",report,flush=True)
assert "HLS rewind ready ms=" in report and "first frame ms=" in report
assert "rebuffer ms=" not in report and TV.segments>=start_segments+40 and blue_frame(5),report
time.sleep(2);key("DPAD_LEFT");time.sleep(.5)
assert 'text="TV guide"' not in adb("exec-out","uiautomator","dump","/dev/tty")
key("DPAD_RIGHT");time.sleep(1);key("DPAD_CENTER");time.sleep(.8);key("DPAD_CENTER");visible("TV guide");visible("320×180 · SD");shot("player")
visible("Pause",click=True);visible("Resume")
count=TV.segments
deadline=time.monotonic()+16
while TV.segments<count+2 and time.monotonic()<deadline:time.sleep(.2)
assert TV.segments>=count+2,"Recording stopped while paused"
visible("Rewind timeline",click=True);key("DPAD_LEFT");time.sleep(.4);key("BACK");key("DPAD_CENTER");visible("Go Live",click=True);visible("Pause")
visible("Multiview",click=True);visible("QA Channel, playing, sound on")
tiles=["QA Sports Two","NHL | Toronto vs Boston | Canada","NHL | Toronto vs Boston | US"]
for name in tiles:
    visible("Add channel",click=True);visible("★ Favourite channels");visible("QA Sports",click=True);visible(name,click=True);visible(name+", playing, sound on")
for name in ["QA Channel"]+tiles[:-1]:visible(name+", playing, muted")
shot("multiview")
key("DPAD_LEFT");visible(tiles[1]+", playing, sound on");visible(tiles[2]+", playing, muted")
key("DPAD_CENTER");visible(tiles[1]+", playing, sound on");key("BACK");visible("Exit Multiview",click=True)
time.sleep(2);key("DPAD_CENTER");visible("TV guide",click=True);visible("Categories");shot("guide")
visible("Categories",click=True);visible("Regional",click=True);time.sleep(.7)
for _ in range(27):
    key("DPAD_DOWN");time.sleep(.13)
xml=adb("exec-out","uiautomator","dump","/dev/tty")
assert "3/1250" in xml,"Guide failed to cross two page boundaries"
shot("continuous-guide")
for _ in range(18):
    key("DPAD_UP");time.sleep(.13)
xml=adb("exec-out","uiautomator","dump","/dev/tty")
assert "1/1250" in xml,"Could not navigate back to page one"
key("DPAD_LEFT");visible("OK or →   Open category");shot("category-drawer")
key("DPAD_RIGHT");visible("LIVE TV    /    Regional  (15000)")
visible("Full screen",click=True);time.sleep(.7)
key("BACK");visible("Full screen");visible("Recent");visible("Jump to date")
visible("LIVE TV    /    QA Sports  (4)")
count=TV.segments
deadline=time.monotonic()+15
while TV.segments==count and time.monotonic()<deadline:time.sleep(.2)
assert TV.segments>count,"Preview stopped receiving live segments"
visible("Jump to date",click=True);visible("Tomorrow morning");key("BACK")
visible("Recent",click=True);visible("Recently watched");key("BACK")
key("BACK");focused("Live TV");key("DPAD_DOWN");focused("Sports");key("DPAD_CENTER");visible("NFL");shot("sports")
visible("On now");visible("Watch event")
assert 'text="Portuguese Sports"' not in adb("exec-out","uiautomator","dump","/dev/tty")
assert 'text="UFC"' not in adb("exec-out","uiautomator","dump","/dev/tty")
visible("NBA",click=True);visible("Celtics vs Knicks");shot("sports-nba")
basketball=adb("exec-out","uiautomator","dump","/dev/tty")
assert not any(x in basketball for x in ["Duke","Kentucky","Fever","Aces","Miocic"])
visible("Soccer",click=True);visible("Liga Portugal",click=True);visible("Portuguese channels")
visible("RTP 1");visible("Sport TV 1")
visible("Benfica vs Porto");shot("sports-portuguese")
visible("Watch event",click=True);visible("Sport TV 1   ·   Regional");visible("DAZN 2   ·   Regional");key("BACK")
visible("NHL",click=True);visible("Watch event",click=True);visible("Choose broadcast");visible("NHL | Toronto vs Boston | Canada   ·   QA Sports");shot("broadcast");key("BACK")
visible("F1",click=True);visible("Practice at Monza");visible("Event details");shot("sports-quiet")
visible("Event details",click=True);visible("Back",click=True)
visible("Soccer",click=True);visible("Premier League",click=True);visible("United vs Arsenal")
visible("LIVE   •   Matchweek 14");shot("sports-soccer")
assert "Rajasthan Royals" not in adb("exec-out","uiautomator","dump","/dev/tty")
visible("UEFA",click=True);visible("Roma vs Sporting");shot("sports-uefa")
visible("Serie A",click=True);visible("No scheduled events")
section_link("Search");visible("Filter: Live TV",click=True);type_in("Search channels, programmes, movies and series","Roma")
visible("Upcoming");visible("Roma vs Sporting",click=True);key("DPAD_CENTER")
visible("Remind me in app",click=True);shot("search-upcoming");key("DPAD_CENTER")
visible("Remove reminder",click=True)
print("Upcoming programme found and its in-app reminder set and removed from Search.",flush=True)
section_link("Movies");visible("Movie details")
# The initial remote target is the pinned shortcut. Verify each focus transition
# before sending OK, so activating an adjacent top navigation item cannot pass.
def traverse_categories(section):
    focused("Browse all");key("DPAD_RIGHT");focused("All "+section.lower())
    # Drive the real Android input path through recycled/offscreen chips, including fast repeats.
    for shelf in ("Favourites","Recently Added" if section=="Movies" else "Recently Updated","Continue Watching","Recently watched"):
        key("DPAD_RIGHT");focused(shelf)
    for _ in range(5):adb("shell","input","keyevent",*(["22"]*30))
    focused("4K-TOP")
    assert 'text="4K-TOP"' in adb("exec-out","uiautomator","dump","/dev/tty"),"Final chip is offscreen"
    adb("shell","input","keyevent","--longpress","22");focused("4K-TOP")
    tree=adb("exec-out","uiautomator","dump","/dev/tty")
    assert not any(x in tree for x in ['text="Popular"','text="Trending"','Find a title'])
    key("DPAD_CENTER");visible("1 title");focused("4K-TOP")
    if section=="Series":
        key("DPAD_UP");focused("Choose season");key("DPAD_DOWN");focused("4K-TOP")
    key("DPAD_LEFT");focused("Collection 149")
    key("DPAD_RIGHT");focused("4K-TOP")
    key("DPAD_DOWN")
    visible("Alpine Journey" if section=="Movies" else "Harbour Street")
    xml=adb("exec-out","uiautomator","dump","/dev/tty")
    root=ET.fromstring(xml[xml.index("<hierarchy"):xml.index("</hierarchy>")+len("</hierarchy>")])
    assert any(n.get("focused")=="true" and n.get("content-desc") in ("Alpine Journey","Harbour Street") for n in root.iter("node"))
    print(section+": traversed 150 categories, held Right at the boundary and entered the selected catalogue.")
traverse_categories("Movies")
section_link("Series");visible("42 titles");traverse_categories("Series")
section_link("Movies");visible("41 titles")
focused("Browse all");key("DPAD_UP");focused("Movies");shot("rail");key("DPAD_RIGHT");focused("Browse all");key("DPAD_UP");focused("Movies");key("DPAD_CENTER");visible("41 titles")
focused("Browse all");key("DPAD_RIGHT");focused("All movies");adb("shell","input","keyevent",*(["22"]*5));focused("Collection 1")
key("DPAD_CENTER");visible("1 title");focused("Collection 1")
adb("shell","input","keyevent",*(["21"]*5));focused("All movies");key("DPAD_LEFT");focused("Browse all");key("DPAD_CENTER")
type_in("Find a category","TOP");shot("categories");visible("4K-TOP",click=True)
visible("1 title");shot("movies");visible("Movie details",click=True);visible("A winter journey.");visible("Quality");visible("Cast   River Park");shot("movie-details");visible("Play movie",click=True)
end=time.monotonic()+25
while "31.mp4" not in TV.vod and time.monotonic()<end:time.sleep(.2)
assert "31.mp4" in TV.vod
visible("Play HD version",click=True)
end=time.monotonic()+25
while "32.mp4" not in TV.vod and time.monotonic()<end:time.sleep(.2)
assert "32.mp4" in TV.vod and blue_frame(12),"No rendered 720p movie frame"
check_vod_badge()
assert blue_frame(18,red=True),"Movie did not reach its second scene"
key("DPAD_RIGHT");key("DPAD_RIGHT");key("DPAD_RIGHT");time.sleep(.4)
shot("scrub")
control("forward")
key("DPAD_LEFT");time.sleep(.3)
control("reverse")
key("BACK")
assert blue_frame(5,red=True),"Cancel lost playback"
key("DPAD_CENTER");key("DPAD_UP");key("DPAD_CENTER");key("DPAD_RIGHT");control("manual");shot("manual-seek")
key("DPAD_LEFT");key("BACK")
assert blue_frame(5,red=True),"Manual cancel lost playback"
key("DPAD_CENTER");time.sleep(.4);shot("premium")
control("audio");visible("Subtitle timing   •   0 ms");key("BACK")
key("BACK")
key("BACK")
visible("Movie details",click=True);visible("Start over");visible("Play HD version",click=True)
assert blue_frame(6,red=True),"Resume started before the saved scene"
key("BACK")
section_link("Series");visible("Choose season");shot("series");visible("Choose season",click=True);visible("Season 1",click=True);visible("The town wakes to a storm.");shot("series-details");visible("The Return",click=True);visible("Play episode");shot("episode-info");visible("Play episode",click=True)
end=time.monotonic()+25
while "42.mp4" not in TV.vod and time.monotonic()<end:time.sleep(.2)
assert "42.mp4" in TV.vod
visible("Play HD version",click=True)
end=time.monotonic()+25
while "44.mp4" not in TV.vod and time.monotonic()<end:time.sleep(.2)
assert "44.mp4" in TV.vod and blue_frame(12),"No rendered 720p episode frame"
check_vod_badge()
key("DPAD_CENTER");control("audio");visible("Audio track",click=True)
visible("French  ·  2 ch","French  ·  1 ch","French",click=True,timeout=12)
control("audio");visible("Subtitles",click=True);visible("English",click=True)
control("audio");visible("Subtitle timing   •   0 ms",click=True)
visible("250 ms later",click=True,timeout=12)
control("audio");visible("Subtitle timing   •   +250 ms");key("BACK")
control("episodes");visible("S1 E1   The Return");shot("episode-picker");key("BACK")
key("BACK");time.sleep(1.2);shot("captions")
assert blue_frame(5,red=True),"Track change interrupted video"
key("BACK")
section_link("Search");type_in("Search channels, programmes, movies and series","River");visible("No matches")
section_link("Movies");visible("Continue Watching",click=True);visible("Continue Watching, Alpine Journey");shot("movie-shelves")
visible("Recently Added",click=True);visible("Recently Added, Alpine Journey")
assert "Recently Added, Grid Movie 39" not in adb("exec-out","uiautomator","dump","/dev/tty")
assert max(TV.catalogue_requests.values())==1,TV.catalogue_requests
print("Titles only, cached catalogues and filtered discovery passed.",flush=True)
section_link("Search");type_in("Search channels, programmes, movies and series","Alpine");visible("Alpine Journey");shot("search")
section_link("Home");check_home(True);shot("returning-home")
key("DPAD_DOWN");key("DPAD_DOWN");key("DPAD_DOWN");focused("Continue Watching, ",prefix=True);visible("Recently watched");shot("combined-history")
section_link("Settings");visible("Movie categories",click=True)
visible("Collection 1",click=True);visible("Hide category",click=True);visible("Hidden categories (1)")
assert "Collection 1  (hidden)" not in adb("exec-out","uiautomator","dump","/dev/tty")
key("BACK");section_link("Movies");visible("41 titles")
section_link("Series");visible("42 titles")
section_link("Settings");visible("Movie categories",click=True);visible("Hidden categories (1)",click=True);visible("Collection 1  (hidden)",click=True)
visible("Show category",click=True);visible("Select multiple");visible("Collection 1");key("BACK");section_link("Movies");visible("41 titles")
# Save a draft across country and text filters. Undo restores the previous visibility.
section_link("Settings");visible("Movie categories",click=True);visible("Choose what I see",click=True)
visible("Start empty",click=True);visible("All countries",click=True);visible("Portugal",click=True)
visible("Select all in list",click=True);visible("Review (1)")
visible("Portugal",click=True);visible("All countries",click=True);type_in("Search categories","TOP")
visible("4K-TOP",click=True);visible("Review (2)",click=True);visible("2 visible · 148 hidden");visible("Save",click=True)
visible("Hidden categories (148)");visible("Undo visibility",click=True)
visible("Collection 1");assert "Hidden categories (148)" not in adb("exec-out","uiautomator","dump","/dev/tty")
key("BACK")
# Selections survive changing the query and remain scoped to the relevant catalogue.
section_link("Settings");visible("Movie categories",click=True);focused("Select multiple");key("DPAD_CENTER")
type_in("Find a category","Collection");visible("Collection 1",click=True)
type_in("Collection","TOP",replace=True);visible("4K-TOP",click=True);visible("Actions (2)",click=True);visible("Hide selected",click=True)
visible("Hidden categories (2)",click=True);visible("Select multiple",click=True)
visible("Collection 1  (hidden)",click=True);type_in("Find a category","TOP");visible("4K-TOP  (hidden)",click=True);visible("Actions (2)",click=True);visible("Restore selected",click=True)
visible("Collection 1",click=True);visible("Rename category",click=True)
type_in("Collection 1","Weekend",replace=True);visible("Save",click=True)
visible("Weekend",click=True);visible("Restore original name",click=True);visible("Collection 1");key("BACK")
# Move two movie categories ahead of another category and inspect the saved order.
visible("Movie categories",click=True);visible("Select multiple",click=True)
visible("Collection 2",click=True);visible("Collection 3",click=True)
visible("Actions (2)",click=True);focused("Move together");shot("category-actions")
import re
dump=adb("exec-out","uiautomator","dump","/dev/tty")
nodes=ET.fromstring(dump[dump.index("<hierarchy"):dump.index("</hierarchy>")+len("</hierarchy>")])
for label in ["Move together","Hide selected","Cancel","Actions (2)"]:
    node=next(n for n in nodes.iter("node") if n.get("text")==label)
    x1,y1,x2,y2=map(int,re.findall(r"\d+",node.get("bounds")))
    assert 0<x1<x2<1920 and 0<y1<y2<1080,(label,node.get("bounds"))
    if label=="Move together":
        # Verify the bright outline against the darker interior of the new focus style.
        rgb=subprocess.check_output(["ffmpeg","-loglevel","error","-i",str(Path(os.environ["RUNNER_TEMP"])/"tv-category-actions.png"),
            "-vf",f"crop=2:2:{x1+12}:{(y1+y2)//2},scale=1:1","-frames:v","1","-f","rawvideo","-pix_fmt","rgb24","pipe:1"])
        edge=subprocess.check_output(["ffmpeg","-loglevel","error","-i",str(Path(os.environ["RUNNER_TEMP"])/"tv-category-actions.png"),
            "-vf",f"crop=2:2:{x1}:{(y1+y2)//2},scale=1:1","-frames:v","1","-f","rawvideo","-pix_fmt","rgb24","pipe:1"])
        assert min(edge)>140 and min(edge)>max(rgb)+70,(list(edge),list(rgb))
visible("Move together",click=True);visible("Move to end");visible("Collection 1",click=True);visible("Select multiple")
tree=adb("exec-out","uiautomator","dump","/dev/tty")
assert tree.index('text="Collection 2"')<tree.index('text="Collection 3"')<tree.index('text="Collection 1"')
key("BACK")
# Merge sources in the manager, reopen the app, tune the merged list and undo the projection.
visible("Live TV categories",click=True);visible("Select multiple",click=True)
visible("Regional",click=True);visible("QA Sports",click=True);visible("Actions (2)",click=True)
visible("Merge selected",click=True);type_in("Category name","Combined");visible("Merge",click=True)
visible("Combined");key("BACK")
adb("shell","am","force-stop","net.streamnova.tv.preview")
assert "expired=yes" in adb("shell","am","instrument","-w","-e","expireArt","yes","net.streamnova.fixture/.SeedGuide")
TV.mountains=0
adb("shell","am","start","-W","-n","net.streamnova.tv.preview/net.streamnova.tv.MainActivity")
check_home(True);shot("cold-home")
assert TV.mountains>0,"No attempt to recover pre-upgrade artwork from saved catalogue"
section_link("Live TV");visible("Categories",click=True);visible("Combined",click=True);visible("LIVE TV    /    Combined  (15004)")
tree=adb("exec-out","uiautomator","dump","/dev/tty")
assert tree.index('text="Formula 1"')<tree.index('text="NBA TV"'),"Merged channels are not sorted"
section_link("Sports");visible("NHL",click=True);visible("Toronto vs Boston")
section_link("Settings");visible("Live TV categories",click=True);visible("Combined",click=True)
visible("Edit merged category",click=True);visible("Regional");visible("Cancel",click=True)
visible("Combined",click=True);visible("Unmerge category",click=True);visible("Unmerge",click=True)
visible("QA Sports");visible("Regional");key("BACK")
print("Live category merge survived restart, sorted channels A–Z and kept sports listings; unmerge restored sources.")
# A hidden source must disappear even after a warm return or process restart.
visible("Live TV categories",click=True);visible("Select multiple",click=True)
visible("QA Sports",click=True);visible("Actions (1)",click=True);visible("Hide selected",click=True);visible("Select multiple");visible("Hidden categories (1)");key("BACK")
section_link("Sports");visible("NHL",click=True);visible("No scheduled events")
visible("Soccer",click=True);visible("Premier League",click=True);visible("United vs Arsenal")
adb("shell","am","force-stop","net.streamnova.tv.preview")
adb("shell","am","start","-W","-n","net.streamnova.tv.preview/net.streamnova.tv.MainActivity")
section_link("Sports");visible("NHL",click=True);visible("No scheduled events")
section_link("Settings");visible("Movie categories",click=True);visible("Collection 2")
tree=adb("exec-out","uiautomator","dump","/dev/tty")
assert tree.index('text="Collection 2"')<tree.index('text="Collection 3"')<tree.index('text="Collection 1"')
key("BACK");visible("Live TV categories",click=True);visible("Hidden categories (1)",click=True);visible("Select multiple",click=True)
visible("QA Sports  (hidden)",click=True);visible("Actions (1)",click=True);visible("Restore selected",click=True);visible("Select multiple");visible("QA Sports");key("BACK")
section_link("Sports");visible("NHL",click=True);visible("Toronto vs Boston")
section_link("Movies")
TV.real_uhd=True
visible("Movie details",click=True);visible("Start over");assert "Resume from" in adb("exec-out","uiautomator","dump","/dev/tty")
visible("Start over",click=True)
if blue_frame(7):print("Rendered a 3840 × 2160 HEVC Main fixture on Android TV emulator.")
else:
    visible("Play HD version",timeout=10)
    print("Emulator could not render the 2160p fixture and displayed the matching HD option.")
key("BACK")
# The source EPG, media and credentials are all disposable fixtures.
section_link("Series");visible("Continue Watching");visible("Recently watched");visible("Choose season",click=True)
visible("Start episode over")
assert "Resume S1 E1 from" in adb("exec-out","uiautomator","dump","/dev/tty")
visible("Add to favourites",click=True);visible("Remove from favourites");key("BACK")
# The rail picker and series shortcut share a visible name. Exercise each route.
section_link("Favourites");visible("My favourites");visible("Favourite series",click=True)
visible("Favourites, Harbour Street")
section_link("Series");visible("42 titles");focused("Browse all")
key("DPAD_RIGHT");focused("All series");key("DPAD_RIGHT");focused("Favourites");key("DPAD_CENTER");visible("Favourites, Harbour Street")
key("DPAD_DOWN");focused("Favourites, Harbour Street");key("DPAD_UP");focused("Favourites")
print("Favourites picker and remote-only Series shortcuts both restored the saved title.")
section_link("Search");type_in("Search channels, programmes, movies and series","Alpine")
visible("Filter: Live TV",click=True);visible("No matches")
visible("Filter: Movies",click=True);visible("Alpine Journey")
visible("Filter: Series",click=True);visible("No matches")
section_link("Settings");visible("Live TV categories",click=True)
visible("Sort",click=True);visible("Playlist order",click=True);visible("Select multiple",click=True)
visible("Regional",click=True);visible("Actions (1)");key("BACK");visible("Keep selecting",click=True)
visible("Actions (1)");key("BACK");visible("Discard",click=True);visible("Select multiple");key("BACK")
section_link("Live TV");visible("Categories",click=True);visible("All channels",click=True);visible("QA Channel")
# Open channel actions, then scroll beyond the old 35-row boundary.
import re
def hold(label):
    dump=adb("exec-out","uiautomator","dump","/dev/tty")
    tree=ET.fromstring(dump[dump.index("<hierarchy"):dump.index("</hierarchy>")+len("</hierarchy>")])
    node=next(n for n in tree.iter("node") if label in (n.get("text"),n.get("content-desc")))
    x1,y1,x2,y2=map(int,re.findall(r"\d+",node.get("bounds")))
    x,y=str((x1+x2)//2),str((y1+y2)//2)
    adb("shell","input","swipe",x,y,x,y,"900")
hold("QA Channel");visible("View in TV guide");visible("Remove from favourites");key("BACK")
# After Back, the same row takes the next remote key. Verify the held OK
# release cannot activate Play, then cross the former 35-row page boundary.
time.sleep(.4)
adb("shell","input","keyevent","--longpress","KEYCODE_DPAD_CENTER")
visible("View in TV guide");key("BACK");time.sleep(.4)
for _ in range(44):
    key("DPAD_DOWN");time.sleep(.10)
dump=adb("exec-out","uiautomator","dump","/dev/tty")
assert max([int(n) for n in re.findall(r'Regional (\d+)',dump)]+[0])>35,"Remote stopped at the old channel boundary"
for section,prefix in (("Movies","Grid Movie "),("Series","Grid Series ")):
    section_link(section);visible("Browse all",click=True);visible("Collection 2",click=True)
    visible("40 titles");visible(prefix+"2",click=True);key("DPAD_UP");focused("Collection 2")
    key("DPAD_DOWN");visible(prefix+"2");hold(prefix+"2");visible("Open");key("BACK")
    adb("shell","input","keyevent",*(["20"]*16))
    time.sleep(.4)
    def poster_focus():
        xml=adb("exec-out","uiautomator","dump","/dev/tty")
        nodes=ET.fromstring(xml[xml.index("<hierarchy"):xml.index("</hierarchy>")+len("</hierarchy>")])
        return next((n.get("content-desc","") for n in nodes.iter("node") if n.get("focused")=="true"),"")
    current=poster_focus()
    assert current.startswith(prefix) and int(current[len(prefix):])>=35,current
    shot("fast-"+section)
    key("DPAD_CENTER");visible("Play movie" if section=="Movies" else "Season 1");key("BACK")
    assert poster_focus()==current,"Back lost the focused poster"
section_link("Live TV");visible("Categories",click=True);visible("QA Sports",click=True)
TV.tuned.clear()
visible("QA Channel");assert not TV.tuned,"Highlight started playback"
key("DPAD_CENTER");wait_tune("11.m3u8");visible("Full screen");shot("live-preview")
key("DPAD_CENTER");assert blue_frame(15),"Second press did not open full screen"
TV.tuned.clear();key("DPAD_UP");wait_tune("12.m3u8")
assert blue_frame(15),"No video after changing channels in full screen"
key("BACK");visible("Full screen");visible("LIVE TV    /    QA Sports  (4)")
key("DPAD_LEFT");visible("OK or →   Open category");key("DPAD_RIGHT")
key("BACK");focused("Live TV");key("DPAD_UP");focused("Home");key("DPAD_CENTER")
visible("Explore Sports");section_link("Live TV");visible("LIVE TV    /    QA Sports  (4)")
visible("Categories",click=True);visible("Recently watched",click=True);visible("QA Sports Two");shot("recent-live")
visible("Categories",click=True);visible("All channels",click=True);visible("QA Channel")
print("Two-click Live TV, full-screen channel changes and restoring the category passed.",flush=True)
visible("Categories",click=True)
hold("Regional")
visible("Move to top",click=True);visible("Regional")
xml=adb("exec-out","uiautomator","dump","/dev/tty")
assert xml.index('text="Regional"')<xml.index('text="QA Sports"')
hold("Regional");visible("Hide category",click=True);visible("Categories")
section_link("Settings");visible("Live TV categories",click=True);visible("Hidden categories (1)",click=True)
visible("Regional  (hidden)");key("BACK")
# Back first exits the hidden-only filter. A second Back closes category management.
visible("Hidden categories (1)");key("BACK");visible("Live TV categories")
# A second local fixture playlist reuses the same channel IDs but must not inherit stars or history.
visible("Account",click=True);visible("Sign out",click=True)
type_in("Username","fixture2");type_in("Password","fixture")
visible("Sign in",click=True)
section_link("Live TV");visible("LIVE TV    /    All channels  (15004)")
hold("QA Channel");visible("Add to favourites");key("BACK")
visible("Categories",click=True);visible("Recently watched",click=True);visible("LIVE TV    /    Recently watched  (0)")
section_link("Favourites");visible("Favourite series",click=True);visible("Favourites   •   No titles yet")
print("Second account using identical provider IDs did not inherit favourites or recent channels.",flush=True)
print("Tested country selection, review, undo, sidebar shortcuts, clean channel names and controls-only live and VOD resolution.")
print("Movies and Series passed continuous remote scrolling and exact poster focus on Back.")
print("Verified film and episode progress after process restart, title favourites, filtered search, bulk selection recovery, long press, and continuous scrolling.")
print(adb("logcat","-d","-s","StreamNovaTune:I")[-1200:])
logs=(Path(os.environ["RUNNER_TEMP"])/"navigation-timings.log").read_text(errors="replace")
logs+=adb("logcat","-d","-s","StreamNovaGuide:I","StreamNovaSports:I")
assert "open memory ms=" in logs and "StreamNovaSports: restore ms=" in logs,logs
assert "match and parse ms=" in logs and "save ms=" in logs,logs
for line in logs.splitlines():
    if " ms=" in line:print(line)
print("15,004 channels, 120,032 programme records and 150 categories per catalogue. TV remote tuning, guide, movie detail, series episodes and universal search passed.")
