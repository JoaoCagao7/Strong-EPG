"""Keep one real account across signed upgrades and open Settings with the D-pad."""
import json
import gzip
import time
from urllib.parse import parse_qs, urlsplit
import os
import re
import threading
import xml.etree.ElementTree as ET
from pathlib import Path
from tv_fixture import Fixture, ThreadingHTTPServer, adb, start, visible, version

temp = Path(os.environ["RUNNER_TEMP"])
# Hold the movie response until a series is actually open. A serial search
# or a details request on the catalogue queue cannot pass this test.
movies_ready = threading.Event()
movies_requested = threading.Event()
requests = {"get_vod_streams": 0, "get_series": 0}

class SearchFixture(Fixture):
    art_requests = 0
    def do_GET(self):
        if self.path=="/shared.webp":
            SearchFixture.art_requests+=1
            time.sleep(.2)
            body=Path("preview-v1/ice.webp").read_bytes()
            self.send_response(200)
            self.send_header("Content-Type","image/webp")
            self.send_header("Content-Length",str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return
        action = parse_qs(urlsplit(self.path).query).get("action", [""])[0]
        print("Fixture action",action,flush=True)
        if action in requests:
            requests[action] += 1
            movie = action == "get_vod_streams"
            if movie:
                movies_requested.set()
                if not movies_ready.wait(60):
                    self.send_error(503)
                    return
                if requests[action]==1:
                    self.send_response(200)
                    self.send_header("Content-Length","2000")
                    self.end_headers()
                    self.wfile.write(b'[{"stream_id":12,"name":"Incomplete"},')
                    self.close_connection=True
                    return
            count = 33000 if movie else 12000
            field = "stream_id" if movie else "series_id"
            reply = [{field: i+1, "category_id": "7", "name": f"Catalogue item {i}",
                      "year":"2024", "genre":"Drama"} for i in range(count)]
            reply[-1]["name"] = "Needle Movie" if movie else "Needle Series"
            kind = "Movie" if movie else "Series"
            for index in range(6):
                reply[index]["name"] = f"Spider {kind} {index+1}"
                if movie:
                    reply[index]["stream_icon"]="http://127.0.0.1:18888/shared.webp"
        elif action in ("get_series_categories","get_vod_categories"):
            reply = [{"category_id":"7","category_name":"Drama"}]
        elif action == "get_series_info":
            reply = {"info":{}, "episodes":{"1":[{"id":12345,"episode_num":1,"title":"Opening Scene","info":{"overview":"Fixture episode synopsis","duration_secs":1740,"air_date":"2026-11-30","rating":"7.2"}}]}}
        elif action == "get_vod_info":
            reply = {"info":{"plot":"Test film"}}
        else:
            return super().do_GET()
        data = json.dumps(reply).encode()
        self.send_response(200)
        if "gzip" in self.headers.get("Accept-Encoding",""):
            data = gzip.compress(data)
            self.send_header("Content-Encoding","gzip")
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

server = ThreadingHTTPServer(("127.0.0.1", 18888), SearchFixture)
threading.Thread(target=server.serve_forever, daemon=True).start()

def key(name):
    adb("shell", "input", "keyevent", "KEYCODE_" + name)

def focus():
    # A TV transition can leave UIAutomator without a window for one frame.
    deadline=time.monotonic()+20
    while time.monotonic()<deadline:
        dump=adb("exec-out","uiautomator","dump","/dev/tty")
        tree=re.search(r"<hierarchy.*</hierarchy>",dump,re.S)
        if tree:
            root=ET.fromstring(tree.group())
            node=next((n for n in root.iter("node") if n.get("focused")=="true"),None)
            if node is not None:
                return node.get("content-desc") or node.get("text","")
        time.sleep(.3)
    if tree:
        for item in root.iter("node"):
            label=item.get("content-desc","")
            if label.startswith("Filter: ") or label.startswith("Spider "):
                print("Control",label,item.get("bounds"),"focusable",item.get("focusable"),
                      "selected",item.get("selected"),flush=True)
    else:
        print("UI dump failed",dump[:140],flush=True)
    raise RuntimeError("No focused TV control after navigation")

try:
    start()
    report = adb("shell","am","instrument","-w","net.streamnova.routecheck/net.streamnova.tv.AccountUi")
    assert "ui=ok" in report, report
    visible("★")
    owner = adb("shell", "pm", "list", "packages", "-U", "net.streamnova.tv")
    baseline = os.environ.get("MEASURE_BASELINE")=="true"
    label = "1.7.5" if baseline else os.environ["STREAMNOVA_VERSION"]
    print("Android TV 9 measurements",label,flush=True)
    apks = [temp/"route-fixture/baseline.apk"]
    if not baseline:
        apks.append(temp/("StreamNovaTV-v"+os.environ["STREAMNOVA_VERSION"]+".apk"))
    for apk in apks:
        assert "Success" in adb("install","-r",str(apk))
        start()
        if apk == apks[0] and int(json.loads(Path("updates/stable.json").read_text())["versionCode"]) >= 49:
            # Android TV uses remote navigation, including on devices without touch.
            visible("Set up your TVs",timeout=35)
            visible("I understand",timeout=10)
            key("DPAD_CENTER")
            visible("Primary TV",timeout=12)
            visible("Secondary TV",timeout=10)
            assert focus()=="Single TV",focus()
            key("DPAD_CENTER")
            visible("Create your adult profile",timeout=12)
            def hide_keyboard():
                if "mInputShown=true" in adb("shell","dumpsys","input_method"):
                    key("BACK")
                    time.sleep(.6)
            hide_keyboard()
            assert focus()=="Profile name",focus()
            key("DPAD_DOWN")
            assert focus()=="Star",focus()
            key("DPAD_RIGHT")
            assert focus()=="Diamond",focus()
            key("DPAD_CENTER")
            visible("Avatar   •   Diamond",timeout=10)
            assert focus()=="Save profile",focus()
            key("DPAD_CENTER")
            visible("Create your adult profile",timeout=10)
            assert focus()=="Profile name",focus()
            adb("shell","input","text","Taylor")
            hide_keyboard()
            visible("Taylor",timeout=10)
            key("DPAD_DOWN")
            assert focus()=="Diamond",focus()
            key("DPAD_DOWN")
            assert focus()=="Save profile",focus()
            key("DPAD_CENTER")
            visible("Explore Sports",timeout=20)
            print("Required notice, three TV roles, blank-name rejection, adult name and avatar passed.",flush=True)
            adb("shell","am","force-stop","net.streamnova.tv")
            start()
        visible("Explore Sports")
        visible("My favourites")
        visible("QA Channel","QA Channel, Schedule unavailable")
    assert version() == int(os.environ["STREAMNOVA_VERSION_CODE"])
    assert adb("shell", "pm", "list", "packages", "-U", "net.streamnova.tv") == owner
    def memory(stage):
        info=adb("shell","dumpsys","meminfo","net.streamnova.tv")
        pss=re.search(r"(?m)^\s*TOTAL\s+(\d+)",info)
        print("Memory", label,stage,"PSS KB",pss.group(1) if pss else "unavailable",flush=True)
    def restart():
        adb("shell","am","force-stop","net.streamnova.tv")
        launch=adb("shell","am","start","-W","-n","net.streamnova.tv/.MainActivity")
        visible("Explore Sports")
        return re.search(r"TotalTime: (\d+)", launch).group(1)
    if os.environ.get("PREVIEW_QA")=="true":
        print("Process starts ms", label,[restart() for _ in range(3)],flush=True)
        memory("Home")
    key("DPAD_LEFT")
    order = ["Search","Home","Live TV","Sports","Movies","Series","Favourites","Settings"]
    if baseline:order.insert(3,"TV guide")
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
    visible("Live TV categories")
    print("Signed in-place upgrade preserved the saved login and favourite channel. Sidebar Down, Up and OK opened Settings.")
    def probe(mode):
        report = adb("shell","am","instrument","-w","-e","search",mode,
                     "net.streamnova.routecheck/net.streamnova.tv.AccountUi")
        print(report, flush=True)
        assert "ui=ok" in report, report

    if not baseline and os.environ["STREAMNOVA_VERSION"] in ("1.8.7","1.8.8","1.9.0","1.9.1","1.9.2"):
        releases=json.loads(Path("preview-v1/releases.json").read_text())
        assert releases[0][:2]==[int(os.environ["STREAMNOVA_VERSION_CODE"]),os.environ["STREAMNOVA_VERSION"]]
        def unread_entry(index):
            _,version_name,title,_=releases[index]
            return f"v{version_name}   •   {title}   •   Unread"
        def expect_help(label):
            actual=focus()
            print("Help focus",actual,flush=True)
            assert actual.startswith(label), (label,actual)
        probe("help")
        expect_help("Help")
        key("DPAD_CENTER")
        visible("Remote shortcuts",timeout=15)
        key("DPAD_RIGHT")
        expect_help(f"What’s New   •   {len(releases)} unread")
        key("DPAD_CENTER")
        visible("Mark all read",timeout=15)
        expect_help(unread_entry(0))
        key("DPAD_CENTER")
        key("DPAD_DOWN")
        expect_help(unread_entry(1))
        key("BACK")
        expect_help(f"What’s New   •   {len(releases)-1} unread")
        key("DPAD_DOWN")
        expect_help("Remote shortcuts")
        key("DPAD_CENTER")
        expect_help("OK. Open player controls")
        key("DPAD_DOWN")
        expect_help("Hold OK")
        key("BACK")
        expect_help("Remote shortcuts")
        print("Help guide navigation and independent read flags passed.",flush=True)
    probe("series")
    if not baseline and os.environ["STREAMNOVA_VERSION"] in ("1.8.7","1.8.8","1.9.0","1.9.1","1.9.2"):
        visible("Fixture episode synopsis",timeout=12)
    assert movies_requested.is_set()
    movies_ready.set()
    key("BACK")
    visible("Needle Movie",timeout=32)
    visible("Needle Series")
    probe("refine")
    # Relaunch with an existing disk cache, including the last item of each source.
    time.sleep(2)
    adb("shell","am","force-stop","net.streamnova.tv")
    start()
    visible("Explore Sports")
    probe("cached")
    probe("posters")

    def expect(label):
        actual = focus()
        assert actual == label, f"Expected {label}, focused {actual}"

    # Use the remote for the rest of the run. A screen tap switches Android
    # into touch mode and can open a title instead of highlighting the poster.
    expect("Spider Movie 2")
    key("DPAD_DOWN")
    expect("Spider Movie 5")
    key("DPAD_UP")
    expect("Spider Movie 2")
    key("DPAD_UP")
    expect("Filter: Movies")
    first_row = ["Spider Movie 1", "Spider Movie 2", "Spider Movie 3"]
    for target in (0,2):
        key("DPAD_DOWN")
        current = first_row.index(focus())
        for _ in range(abs(current-target)):
            key("DPAD_RIGHT" if current<target else "DPAD_LEFT")
        expect(first_row[target])
        key("DPAD_UP")
        expect("Filter: Movies")
    key("DPAD_LEFT")
    expect("Filter: Series")
    key("DPAD_CENTER")
    visible("Spider Series 1")
    expect("Filter: Series")
    key("DPAD_DOWN")
    poster = focus()
    assert poster in ("Spider Series 1","Spider Series 2","Spider Series 3"),poster
    key("DPAD_UP")
    expect("Filter: Series")
    key("DPAD_LEFT")
    expect("Filter: Live TV")
    key("DPAD_LEFT")
    expect("Filter: All")
    key("DPAD_RIGHT")
    expect("Filter: Live TV")
    key("DPAD_RIGHT")
    expect("Filter: Series")
    print("Search remote passed all three columns, second row, Movies to Series, return to the active filter and all four filter buttons.")
    assert requests == {"get_vod_streams":2, "get_series":1},requests
    print("45,000 titles. Opened series while movies were blocked, recovered one truncated movie response and restored search without duplicate downloads.")
    memory("Search")
    print("Six identical movie posters, HTTP requests",label,SearchFixture.art_requests,flush=True)
    if not baseline:
        assert SearchFixture.art_requests==1,SearchFixture.art_requests
    if not baseline and os.environ.get("PREVIEW_QA")=="true":
        def performance(expected):
            restart()
            probe("performance/"+expected)
            expect("Performance")
            key("DPAD_CENTER")
            visible("Performance mode   •   "+expected,timeout=15)
            key("DPAD_RIGHT")
            expect("Performance mode   •   "+expected)
            key("DPAD_CENTER")
            visible("Balanced",timeout=12)
            key("DPAD_DOWN" if expected=="Automatic" else "DPAD_UP")
            key("DPAD_CENTER")
        performance("Automatic")
        visible("Performance mode   •   Lightweight",timeout=15)
        performance("Lightweight")
        visible("Performance mode   •   Automatic",timeout=15)
        print("Manual Lightweight persisted across a process restart, then restored Automatic.")
except Exception:
    print(adb("logcat","-d","-s","StreamNovaSearch:W","AndroidRuntime:E")[-3500:])
    raise
finally:
    movies_ready.set()
    server.shutdown()
