import json,os,subprocess,time,threading
from pathlib import Path
import tv_fixture as tv
from urllib.parse import urlsplit,parse_qs
tv.PACKAGE="net.streamnova.tv.design.dev"
screen=Path(os.environ["RUNNER_TEMP"])/"screens"
import zipfile,re
media=zipfile.ZipFile(Path(__file__).parent/"hls-test.zip")
account={"limit":4,"active":0}
probe={"start":None,"outage":0,"misses":0,"delays":0}
class Demo(tv.Fixture):
    # Keep the socket open until the emulator has drained the ADB reverse tunnel.
    protocol_version="HTTP/1.1"
    def do_GET(self):
        url=urlsplit(self.path)
        if url.path=="/guide":
            import gzip
            def stamp(seconds):return time.strftime("%Y%m%d%H%M%S +0000",time.gmtime(seconds))
            rows=[]
            for offset in range(1,8):
                start=int(time.time()//86400+offset)*86400+17*3600
                for i,title in enumerate(["Premier League: Arsenal vs Chelsea","NHL: Boston Bruins vs Toronto Maple Leafs","NFL: Buffalo Bills vs Miami Dolphins"]):
                    rows.append(f'<programme channel="test{11+i}" start="{stamp(start+7200*i)}" stop="{stamp(start+7200*(i+1))}"><title>{title}</title></programme>')
            data=gzip.compress(("<tv>"+"".join(rows)+"</tv>").encode())
            self.send_response(200);self.send_header("Content-Length",str(len(data)));self.end_headers();self.wfile.write(data);return
        if url.path=="/player_api.php" and not parse_qs(url.query).get("action"):
            data=json.dumps({"user_info":{"auth":1,"status":"Active","max_connections":str(account["limit"]),"active_cons":str(account["active"])}}).encode()
            self.send_response(200);self.send_header("Content-Length",str(len(data)));self.end_headers();self.wfile.write(data);return
        if url.path=="/grid-original.mp4":
            data=(Path(__file__).parent/"grid-main.mp4").read_bytes()
            self.send_response(200);self.send_header("Content-Type","video/mp4");self.send_header("Content-Length",str(len(data)));self.end_headers();self.wfile.write(data);return
        if url.path.startswith("/grid/"):
            if url.path.endswith("16.mp4"):self.send_error(403);return
            file={"11.mp4":"grid0.mp4","13.mp4":"grid1.mp4","14.mp4":"grid2.mp4","15.mp4":"grid1.mp4"}.get(url.path.split("/")[-1],"test-pattern.mp4")
            data=(Path(__file__).parent/file).read_bytes()
            self.send_response(200);self.send_header("Content-Type","video/mp4");self.send_header("Content-Length",str(len(data)));self.end_headers();self.wfile.write(data);return
        if url.path=="/live-test.m3u8" or url.path.startswith("/ts7/"):
            if probe["start"] is None:probe["start"]=time.monotonic()
            if url.path=="/live-test.m3u8":
                if probe["outage"]>0:
                    probe["outage"]-=1;self.send_error(503);return
                first=min(100,int((time.monotonic()-probe["start"])/4))
                body=("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:4\n#EXT-X-MEDIA-SEQUENCE:"+str(first)+"\n"+
                    "".join("#EXTINF:4.0,\n/ts7/"+str(i)+".ts\n" for i in range(first,first+8))).encode()
                mime="application/vnd.apple.mpegurl"
            else:
                part=int(url.path.split("/")[-1][:-3])
                if part==10 and probe["misses"]<2:
                    probe["misses"]+=1;self.send_error(503);return
                if part in (13,22,31,40,49,58,67,76):
                    probe["delays"]+=1;time.sleep(2)
                body=media.read(str(part)+".ts");mime="video/mp2t"
            self.send_response(200);self.send_header("Content-Type",mime)
            self.send_header("Content-Length",str(len(body)));self.end_headers();self.wfile.write(body);return
        if url.path.startswith("/badge/"):
            import struct,zlib
            def chunk(k,d):return struct.pack(">I",len(d))+k+d+struct.pack(">I",zlib.crc32(k+d))
            color=bytes.fromhex(["ed2048","1683eb","00b994","9168ef","e39330"][int(url.path[-1])])
            pixels=b"".join(bytes([0])+b"".join(color+bytes([255]) if abs(x-16)+abs(y-16)<14 and abs(x-16)+abs(y-16)>5 else bytes(4) for x in range(32)) for y in range(32))
            body=bytes.fromhex("89504e470d0a1a0a")+chunk(b"IHDR",struct.pack(">IIBBBBB",32,32,8,6,0,0,0))+chunk(b"IDAT",zlib.compress(pixels))+chunk(b"IEND",b"")
            self.send_response(200);self.send_header("Content-Type","image/png");self.send_header("Content-Length",str(len(body)));self.end_headers();self.wfile.write(body);return
        if url.path=="/demo.mp4":
            data=(Path(__file__).parent/"test-pattern.mp4").read_bytes()
            self.send_response(200);self.send_header("Content-Type","video/mp4");self.send_header("Content-Length",str(len(data)));self.end_headers();self.wfile.write(data);return
        if url.path in ("/demo/1","/demo/2","/demo/3","/demo/4","/demo/5","/demo/6","/demo/7"):
            file=["collection_1.webp","collection_2.webp","art/F1/formula-one.webp","collection_0.webp","collection_2.webp","collection_1.webp","art/F1/formula-one.webp"][int(url.path[-1])-1]
            body=(Path(__file__).parent/file).read_bytes()
            self.send_response(200);self.send_header("Content-Type","image/webp");self.send_header("Content-Length",str(len(body)));self.end_headers();self.wfile.write(body);return
        if url.path=="/art/EPL/manchester-united.webp":
            body=(Path(__file__).parent/"art/EPL/manchester-united.webp").read_bytes()
            self.send_response(200);self.send_header("Content-Type","image/webp");self.send_header("Content-Length",str(len(body)));self.end_headers();self.wfile.write(body);return
        name=parse_qs(url.query).get("action",[""])[0]
        if url.path!="/player_api.php" or not name or name=="get_live_categories":
            return super().do_GET()
        titles=["Northern Lights","The Last Voyage","Crosswinds","Wild Tracks","Into the Deep","Altitude","Nightfall","Borderlands","Out Here","The Climb","Open Road","Blue Hour","Frost","The Island","Horizons","The Passage"]
        if name=="get_series":
            titles=["Polar Signal","The Coast Road","Race Weekend","Main Stage","Riviera","Icebound","The Line","Breakwater","Outside","In Transit","Earthrise","After Dark","Find Me","Orbit","Nowhere","Awake"]
        if name in ("get_series_info","get_vod_info"):
            series=name=="get_series_info"
            i=int(parse_qs(url.query).get("series_id" if series else "vod_id",["1"])[0])
            plot="A research team follows an unexplained transmission across the Arctic Circle." if series else "A driver returns to the circuit for one last chance at the championship."
            data={"info":{"backdrop_path":["http://127.0.0.1:18888/demo/"+str((i-1)%7+1)],"plot":plot,"year":"2026","genre":"Adventure","rating":"8.0","director":"Sam North","cast":"Eva Silva, Marco Alves"}}
            if series:
                data["episodes"]={str(season):[dict(id=100*season+j,episode_num=j,title=t,container_extension="mp4",info=dict(plot=desc,duration="00:44:00",rating="8.2",movie_image="http://127.0.0.1:18888/demo/"+str((j+4)%7+1))) for j,(t,desc) in enumerate([("First light","The team sets out from its winter base."),("Whiteout","A sudden storm forces the crew to turn back."),("Open water","A new route opens across the bay."),("Return","The first transmission arrives at dawn.")],1)] for season in [1,2,3]}
        elif name=="get_live_streams":
            data=[dict(stream_id=11+i,category_id="7",epg_channel_id="test"+str(11+i),name=title,stream_icon="http://127.0.0.1:18888/badge/"+str(i) if i<5 else "") for i,title in enumerate(["Trackside HD","Sport 2","North","Cinema","Planet","Local Plus"])]
        elif name.endswith("_categories"):data=[{"category_id":"8","category_name":"EN | Adventure"}]
        elif name in ("get_vod_streams","get_series"):
            data=[dict(stream_id=i+1,series_id=i+1,category_id="8",name=t,stream_icon=("http://127.0.0.1:18888/demo/"+str(i+1)) if i<7 else "",added=str(1760000000-i*15000),last_modified=str(1760000000-i*15000),genre="Adventure",rating="8.0",container_extension="mp4") for i,t in enumerate(titles)]
            for j,item in enumerate(data):
                item["trending_rank"]=(j+7)%10+1 if j<10 else 0
                item["rating"]=str(round(8.9-(j%5)*.3,1))
                if j<10:item["stream_icon"]="http://127.0.0.1:18888/demo/"+str(j%7+1)
            if name=="get_vod_streams":
                data.extend(dict(stream_id=i+1,name="Feature %05d (%04d)%s"%(i,1984+i%42," HD" if i%3==0 else ""),category_id="8",added=str(1760000000-i*15000)) for i in range(len(titles),39000))
        else:data={}
        body=json.dumps(data,separators=(',',':')).encode()
        if name=="get_vod_streams":print("Serving",len(data),"titles",len(body),"bytes")
        self.send_response(200)
        if name=="get_vod_streams" and "gzip" in self.headers.get("Accept-Encoding",""):
            import gzip
            body=gzip.compress(body,compresslevel=3)
            self.send_header("Content-Encoding","gzip")
        self.send_header("Content-type","application/json")
        self.send_header("Content-Length",str(len(body)))
        self.end_headers()
        for start in range(0,len(body),32768):
            self.wfile.write(body[start:start+32768])
            if len(body)>65536:time.sleep(.012)
server=tv.ThreadingHTTPServer(("127.0.0.1",18888),Demo)
threading.Thread(target=server.serve_forever,daemon=True).start()
def key(*names):
    for n in names:
        tv.adb("shell","input","keyevent","KEYCODE_"+n);time.sleep(.32)
def photo(name):
    time.sleep(.65)
    (screen/(name+".png")).write_bytes(subprocess.check_output(["adb","exec-out","screencap","-p"]))
    print(name,"captured")
def see(*labels):tv.visible(*labels,timeout=25)
try:
    print(tv.adb("shell","am","start","-W","-n",tv.PACKAGE+"/net.streamnova.tv.MainActivity"));time.sleep(2)
    if "mInputShown=true" in tv.adb("shell","dumpsys","input_method"):key("BACK")
    photo("login");see("Welcome back")
    tv.adb("shell","input","text","demo")
    if "mInputShown=true" in tv.adb("shell","dumpsys","input_method"):key("BACK")
    key("DPAD_DOWN")
    tv.adb("shell","input","text","sample")
    if "mInputShown=true" in tv.adb("shell","dumpsys","input_method"):key("BACK")
    tv.visible("Sign in",click=True,timeout=10)
    tv.visible("I understand",click=True,timeout=22);tv.visible("Single TV",click=True,timeout=12)
    see("Create your profile");see("Profile name");photo("profile")
    tv.adb("shell","input","text","Alex")
    if "mInputShown=true" in tv.adb("shell","dumpsys","input_method"):key("BACK")
    tv.visible("Royal Lion",click=True,timeout=10)
    tv.visible("Save profile",click=True,timeout=10)
    see("Man United vs Chelsea");time.sleep(3);photo("home")
    key("DPAD_RIGHT","DPAD_RIGHT","DPAD_RIGHT","DPAD_CENTER")
    see("Personalize Home");photo("personalize")
    key(*(["DPAD_DOWN"]*5+["DPAD_CENTER"]))
    see("Clear Continue Watching?");photo("confirm-clear")
    key("DPAD_CENTER");see("Continue Watching, Northern Lights")
    key("DPAD_LEFT","DPAD_LEFT","DPAD_LEFT")
    # Accessibility dumps wait for idle, which the one-second timer can prevent.
    key("F7")
    for _ in range(95):
        signals=tv.adb("logcat","-d","-s","NovaRender:I")
        if "Up next dialog visible" in signals:break
        time.sleep(.3)
    print(signals[-800:])
    assert "Profile and progress checks passed" in signals and "Up next dialog visible" in signals
    photo("up-next");key("DPAD_RIGHT","DPAD_CENTER");see("Ready when you are")
    key("BACK");see("Man United vs Chelsea")
    key("DPAD_LEFT");photo("navigation")
    key("DPAD_RIGHT","DPAD_DOWN","DPAD_DOWN","DPAD_RIGHT","DPAD_CENTER")
    see("Browse all")
    for _ in range(60):
        logs=tv.adb("logcat","-d","-s","StreamNovaMovies:I")
        if "Movies all shelves ready" in logs:break
        time.sleep(1)
    print(logs[-6800:]);time.sleep(1.5);photo("movies")
    populated="Movies count=39000" in logs and "Movies first shelf bound" in logs and "Movies all shelves ready" in logs
    if populated:see("Continue Watching","Recommended for you")
    key("DPAD_DOWN","DPAD_RIGHT","DPAD_RIGHT","DPAD_CENTER")
    see("Start over","Play movie");time.sleep(1);photo("movie-details")
    key("BACK");time.sleep(.5);photo("movie-return");see("Crosswinds")
    key("DPAD_DOWN");see("Trending movies, 1, Wild Tracks");time.sleep(1);photo("trending-movies")
    for mode,screen_name in [("F5","landscape"),("F6","grid")]:
        key("BACK");see("Man United vs Chelsea");key(mode);see("Browse all")
        time.sleep(2);key("DPAD_DOWN","DPAD_RIGHT");photo(screen_name)
    key("BACK");see("Man United vs Chelsea")
    key("DPAD_DOWN","DPAD_DOWN","DPAD_RIGHT","DPAD_RIGHT","DPAD_CENTER")
    see("Browse all");time.sleep(2);photo("series")
    key("DPAD_DOWN","DPAD_DOWN");see("Trending series, 1, Main Stage");time.sleep(1);photo("trending-series")
    key("DPAD_UP","DPAD_CENTER");see("Season 1");photo("series-details")
    key("DPAD_DOWN","DPAD_RIGHT","DPAD_DOWN","DPAD_DOWN");time.sleep(.5);photo("season")
    key("DPAD_CENTER");see("Play episode");see("Whiteout");photo("episode")
    key("BACK");see("Season 2");photo("episode-return");key("BACK")
    key("BACK");see("Man United vs Chelsea")
    key("DPAD_DOWN","DPAD_DOWN");photo("shortcuts");key("DPAD_CENTER")
    time.sleep(2);photo("guide")
    see("Trackside HD","Grand Prix qualifying")
    key("DPAD_DOWN");see("Hockey tonight");photo("guide-focus");key("DPAD_UP")
    key("BACK");photo("guide-menu")
    key(*(["DPAD_DOWN"]*7+["DPAD_CENTER"]));see("Switch profile");photo("settings")
    key("DPAD_RIGHT","DPAD_DOWN","DPAD_CENTER");see("Edit your profile");photo("edit-profile")
    key("BACK");see("Switch profile");key("DPAD_LEFT","DPAD_DOWN","DPAD_CENTER")
    see("Reduce motion");photo("appearance")
    key("DPAD_DOWN","DPAD_CENTER");see("Live TV categories");photo("categories")
    key(*(["DPAD_DOWN"]*4+["DPAD_CENTER"]));see("Movie & series subtitles");photo("audio-settings")
    key("DPAD_RIGHT","DPAD_DOWN","DPAD_DOWN","DPAD_CENTER");see("✓    Off");photo("subtitles")
    key("DPAD_DOWN","DPAD_CENTER");see("Movie & series subtitles   •   English")
    key("DPAD_CENTER","DPAD_UP","DPAD_CENTER");see("Movie & series subtitles   •   Off")
    key("BACK","BACK");see("Man United vs Chelsea")
    key("DPAD_RIGHT","DPAD_CENTER");see("Voice");see("Grand Prix qualifying");photo("search")
    key("DPAD_RIGHT","DPAD_CENTER");see("Open Road");see("The Coast Road");photo("search-groups")
    key("BACK");see("Type a name or use Voice")
    tv.adb("shell","input","text","the");see("The Last Voyage");see("On now    ·    1");photo("search-all")
    key("DPAD_RIGHT","DPAD_RIGHT","DPAD_RIGHT","DPAD_RIGHT","DPAD_RIGHT","DPAD_CENTER")
    see("5 results");photo("search-movies")
    assert "mInputShown=true" not in tv.adb("shell","dumpsys","input_method")
    key("DPAD_DOWN","DPAD_UP","BACK","BACK")
    see("Type a name or use Voice")
    tv.adb("shell","input","text","qxzzzxq");see("Clear search");photo("search-empty")
    key("BACK");see("Type a name or use Voice")
    print("Preview 8 profile edit, settings focus, caption choices, simulated voice, grouped search and empty state passed")
    key("BACK");see("Man United vs Chelsea");key("DPAD_LEFT","DPAD_DOWN","DPAD_DOWN","DPAD_CENTER");see("Sports Hub");see("Hockey, live now");see("Baseball");time.sleep(2);photo("sports")
    key("DPAD_UP","DPAD_RIGHT","DPAD_RIGHT","DPAD_RIGHT","DPAD_CENTER")
    see("Sports calendar");photo("sports-calendar")
    key("DPAD_DOWN","DPAD_DOWN","DPAD_DOWN","DPAD_CENTER")
    see("3 events");time.sleep(.5);photo("sports-date")
    key("DPAD_LEFT","DPAD_LEFT","DPAD_LEFT","DPAD_CENTER","DPAD_DOWN")
    key("DPAD_RIGHT","DPAD_RIGHT","DPAD_CENTER");see("1 live now     /     Upcoming");photo("hockey")
    key("DPAD_DOWN","DPAD_CENTER");see("Playing preview");photo("sports-video")
    tv.adb("logcat","-c")
    key("DPAD_CENTER")
    for _ in range(36):
        if "first frame ms=" in tv.adb("logcat","-d","-s","StreamNovaTune:I"):break
        time.sleep(.5)
    else:raise AssertionError("Sports full-screen frame not rendered")
    key("BACK");see("Sports Hub");see("1 live now     /     Upcoming")
    tv.adb("shell","input","keyevent","--longpress","KEYCODE_DPAD_CENTER")
    time.sleep(1);photo("broadcasts")
    assert "Broadcast picker focused" in tv.adb("logcat","-d","-s","NovaRender:I")
    def grid(signal):
        for _ in range(90):
            log=tv.adb("logcat","-d","-s","NovaGrid:I")
            if signal in log:return
            time.sleep(.25)
        raise AssertionError(signal+" missing "+log[-1000:])
    def addFeed(signal,offset=0,shot=None):
        key("DPAD_DOWN","DPAD_CENTER")
        if shot:photo(shot)
        key(*(["DPAD_DOWN"]*offset+["DPAD_CENTER"]))
        grid(signal);time.sleep(.4)
    key("DPAD_DOWN","DPAD_CENTER");grid("Selected 12 audible=1 count=1")
    account["limit"]=1
    addFeed("Account connection limit reached")
    account["limit"]=4
    addFeed("Frame 11 count=2",shot="channel-picker");photo("multiview-two")
    addFeed("Frame 13 count=3");photo("multiview-three")
    addFeed("Frame 14 count=4");photo("multiview-four")
    key("DPAD_LEFT");grid("Selected 13 audible=1 count=4")
    key("DPAD_CENTER");grid("Selected 13 audible=1 count=4 expanded=true");time.sleep(2);photo("multiview-expanded")
    tv.adb("logcat","-c");key("BACK");grid("Selected 13 audible=1 count=4 expanded=false")
    key("DPAD_DOWN","DPAD_CENTER");photo("replace-feed");key("DPAD_CENTER");grid("Frame 15 count=4")
    key("DPAD_DOWN","DPAD_CENTER","DPAD_DOWN","DPAD_CENTER")
    grid("Original channel kept playing");photo("multiview-recovery")
    key("BACK");grid("Returned to original player");time.sleep(.6);photo("original-channel")
    key("BACK");time.sleep(1);photo("sports-return");see("Sports Hub")
    print("Multiview passed: account cap, 2/3/4 frames, audio focus, expand, return, replace and rejected feed")

    key("DPAD_UP","DPAD_LEFT","DPAD_CENTER");see("All soccer");photo("soccer")
    key("DPAD_UP","DPAD_RIGHT","DPAD_CENTER");see("Manage teams   ·   1 followed   ·   Reminders Off");photo("teams");key("DPAD_DOWN","DPAD_DOWN","DPAD_CENTER");see("Reminders   ·   Off");photo("manage");tv.visible("Reminders   ·   Off",click=True,timeout=10);see("15 minutes before");photo("timing");key("BACK")
    key("BACK");see("Man United vs Chelsea")
    for test,mode in [("cold","F2"),("disk","F3"),("memory","F4")]:
        tv.adb("logcat","-c")
        key(mode)
        for _ in range(75):
            timings=tv.adb("logcat","-d","-s","StreamNovaMovies:I")
            if "Movies first row frame" in timings and "Movies all shelves ready" in timings:break
            time.sleep(.4)
        print("Catalogue measurement",test,timings[-1000:])
        assert "Movies first row frame" in timings and "Movies count=39000" in timings
        time.sleep(1)
        if mode=="F4":
            key(*(["DPAD_RIGHT"]*4+["DPAD_CENTER"]))
            see("Favourites, Northern Lights");time.sleep(.6);photo("movie-favourites")
        key("BACK");see("Man United vs Chelsea")
    key("F7");time.sleep(4);photo("reminder");assert "Team reminder displayed" in tv.adb("logcat","-d","-s","NovaRender:I");time.sleep(7);key("DPAD_CENTER");photo("movie-player");movieShown="Movie dock visible" in tv.adb("logcat","-d","-s","NovaRender:I")
    key("BACK","BACK");see("Man United vs Chelsea")
    tv.adb("logcat","-c");key("F8")
    def probeLogs():
        return tv.adb("logcat","-d","-s","StreamNovaTune:I","StreamNovaProbe:I")
    def waitFor(message,limit=27):
        deadline=time.monotonic()+limit
        while time.monotonic()<deadline:
            lines=probeLogs()
            if message in lines:return
            time.sleep(.8)
        raise AssertionError(message+" missing "+lines[-550:])
    waitFor("HLS rewind pos=")
    key("DPAD_CENTER");time.sleep(1);photo("live-player");liveShown="Live dock visible" in tv.adb("logcat","-d","-s","NovaRender:I")
    samples=[]
    for checkpoint in (35,90,150,210,270,306):
        time.sleep(max(0,checkpoint-(time.monotonic()-probe["start"])))
        lines=probeLogs()
        samples=re.findall(r"HLS rewind pos=(\d+) buffer=(\d+) frames=(-?\d+) stalls=(\d+) retries=(\d+)",lines)
        print("Live check",checkpoint,probe,samples[-1:] ,flush=True)
        if "action=" in lines or not samples:raise AssertionError(lines[-1200:])
    assert probe["misses"]==2 and probe["delays"]==8
    assert int(samples[-1][0])>=294000 and int(samples[-1][2])>3000 and samples[-1][3:]==("0","0")
    print("Five minute HLS test passed",samples[-1], [l for l in lines.splitlines() if "first frame ms=" in l])
    key("DPAD_CENTER","DPAD_RIGHT","DPAD_RIGHT","DPAD_RIGHT","DPAD_CENTER")
    waitFor("Visible: Playback details");photo("playback-details");key("BACK")
    def rewindSample(paused,guide=False,scan=False,minimum=0,maximum=999999,after=None):
        deadline=time.monotonic()+12
        while time.monotonic()<deadline:
            report=tv.adb("logcat","-d","-s","RewindCheck:I")
            result=re.findall(r"session=(\d+) paused=(\w+) guide=(\w+) scan=(\w+) available=(\d+) lag=(\d+) played=(\d+)",report)
            if result:
                session,p,g,s,avail,lag,played=result[-1]
                if ((p,g,s)==tuple(str(b).lower() for b in (paused,guide,scan)) and minimum<=int(lag)<=maximum
                        and (after is None or int(avail)>after)):
                    print("Rewind check",result[-1],flush=True)
                    return int(session),int(avail),int(lag),int(played)
            time.sleep(.45)
        raise AssertionError(report[-950:])
    def rewindFiles():
        return tv.adb("shell","run-as",tv.PACKAGE,"ls","-1","cache/live-rewind").strip()
    def cleared():
        for _ in range(20):
            if not rewindFiles():return
            time.sleep(.25)
        raise AssertionError("Old rewind folder retained")
    currentFolder=rewindFiles()
    assert currentFolder and " " not in currentFolder and "\n" not in currentFolder
    # Open live controls, pause and browse the same channel in the guide.
    key("DPAD_CENTER","DPAD_LEFT","DPAD_LEFT","DPAD_CENTER")
    tune,available,_,pausedPosition=rewindSample(True,minimum=2100)
    assert available>290000
    waitFor("Badge fits PAUSED");photo("paused")
    key("DPAD_RIGHT","DPAD_RIGHT","DPAD_CENTER")
    waitFor("Visible: Full screen")
    _,_,_,inGuide=rewindSample(True,guide=True,after=available+3200)
    assert abs(pausedPosition-inGuide)<1000
    photo("guide-paused")
    key("DPAD_CENTER")
    same,_,_,returned=rewindSample(True,after=available+3200)
    assert same==tune and abs(returned-pausedPosition)<1000 and currentFolder==rewindFiles()
    key("DPAD_LEFT");rewindSample(True,scan=True);key("BACK")
    _,_,_,cancelled=rewindSample(True)
    assert abs(cancelled-pausedPosition)<1000
    # Step back twice, forward once, then confirm. Playback must restart behind live.
    key("DPAD_LEFT","DPAD_LEFT","DPAD_RIGHT")
    rewindSample(True,scan=True);photo("rewind-step");key("DPAD_CENTER")
    _,_,lag,replayed=rewindSample(False,minimum=13000)
    assert replayed<pausedPosition-3500
    key("DPAD_CENTER");waitFor("Badge fits REPLAY");photo("replay")
    key("DPAD_LEFT","DPAD_CENTER")
    _,_,_,atLive=rewindSample(False,maximum=1500)
    assert atLive>replayed+9000 and currentFolder==rewindFiles()
    waitFor("Badge fits LIVE");photo("go-live");key("BACK")
    print("Rewind remote checks passed",tune,available,lag,atLive,flush=True)
    # A longer manifest interruption exhausts the recorder retry budget.
    probe["outage"]=3
    waitFor("Direct HLS pos=")
    cleared();time.sleep(34)
    lines=probeLogs()
    direct=re.findall(r"Direct HLS pos=(\d+) buffer=(\d+) frames=(-?\d+) stalls=(\d+) retries=(\d+)",lines)
    print("Fallback check",direct[:1],direct[-1:],[l for l in lines.splitlines() if "action=" in l or "first frame ms=" in l])
    assert probe["outage"]==0 and "action=DIRECT" in lines
    assert len(direct)>=25 and int(direct[-1][2])-int(direct[0][2])>280 and direct[0][3:]==direct[-1][3:]
    key("DPAD_CENTER","DPAD_RIGHT","DPAD_RIGHT","DPAD_CENTER")
    waitFor("Visible: Recently watched");photo("recent-channels")
    tv.adb("logcat","-c");key("DPAD_CENTER");waitFor("Direct stream pos=")
    key("DPAD_CENTER");waitFor("Visible: Hockey tonight");photo("switched-live")
    key("DPAD_CENTER");time.sleep(1);photo("guide-live");waitFor("Visible: Full screen")
    print("remote checks",populated,movieShown,liveShown)
    key("BACK","BACK")
    tv.adb("shell","am","start","-W","--activity-clear-top","--activity-single-top","-n",tv.PACKAGE+"/net.streamnova.tv.MainActivity")
    time.sleep(1)
    # New channel starts with an empty history. Exit and switching both release the files.
    def newLive():
        tv.adb("logcat","-c")
        probe.update(start=None,outage=0,misses=0,delays=0)
        key("F8");waitFor("HLS rewind pos=")
        _,length,_,_=rewindSample(False)
        assert length<12000 and currentFolder!=rewindFiles()
    newLive()
    tv.adb("logcat","-c")
    key("DPAD_UP");waitFor("Direct stream pos=");cleared()
    tv.adb("shell","am","start","-W","--activity-clear-top","--activity-single-top","-n",tv.PACKAGE+"/net.streamnova.tv.MainActivity")
    time.sleep(1)
    newLive()
    tv.adb("shell","am","start","-W","--activity-clear-top","--activity-single-top","-n",tv.PACKAGE+"/net.streamnova.tv.MainActivity")
    cleared()
    print("Rewind cleanup passed on fallback, channel switch and exit")
    key("F9")
    tv.adb("shell","am","force-stop",tv.PACKAGE)
    print(tv.adb("shell","am","start","-W","-n",tv.PACKAGE+"/net.streamnova.tv.MainActivity"))
    time.sleep(4);photo("profiles")
    print([ln for ln in tv.adb("shell","dumpsys","window","windows").splitlines() if "mCurrentFocus=" in ln])
    key("DPAD_RIGHT");time.sleep(.5);photo("highlight")
    key("DPAD_CENTER");time.sleep(4);photo("switched")
    print([ln for ln in tv.adb("logcat","-d","-s","ActivityManager:I","WindowManager:W","InputDispatcher:W").splitlines() if "ANR" in ln or "timed out" in ln or "not responding" in ln][-12:])
    signals=tv.adb("logcat","-d","-s","NovaRender:I")
    print(signals[-800:])
    assert "Profile confirmed" in signals
    assert populated and movieShown and liveShown
    # Trim decoded assets, then verify the persisted sign-in and picker on a cold process.
    trim=tv.adb("shell","am","send-trim-memory",tv.PACKAGE,"RUNNING_LOW")
    assert "Error" not in trim,trim
    see("Personalize")
    tv.adb("shell","am","force-stop",tv.PACKAGE)
    tv.adb("shell","am","start","-W","-n",tv.PACKAGE+"/net.streamnova.tv.MainActivity")
    see("Who’s watching?")
    key("DPAD_CENTER")
    see("Personalize")
    print("Low memory and cold reopen passed")
    print("Design preview smoke passed")
except Exception:
    print(tv.adb("logcat","-d","-s","NovaGrid:I","StreamNovaTune:I","NovaRender:I")[-2200:])
    print([ln for ln in tv.adb("shell","dumpsys","window","windows").splitlines() if "mCurrentFocus=" in ln or "Window #" in ln][:12])
    print(tv.adb("logcat","-d","-s","StreamNovaTune:I","StreamNovaProbe:I")[-1200:])
    print(tv.adb("logcat","-d","-s","RewindCheck:I")[-1200:])
    photo("check");print(tv.adb("logcat","-d","-s","StreamNovaMovies:I")[-1400:])
    print(tv.adb("logcat","-d","-s","AndroidRuntime:E")[-5000:])
    raise
finally:server.shutdown()
