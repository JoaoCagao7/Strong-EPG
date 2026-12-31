"""Install only in a disposable preview project assembled by preview-v1."""
from pathlib import Path
import sys,shutil
here=Path(__file__).resolve().parent
app=Path(sys.argv[1])/'app'
main=app/'src/main'
src=main/'java/net/streamnova/tv'
def change(p,a,b):
    original=p.read_text()
    assert original.count(a)==1,(p,a)
    p.write_text(original.replace(a,b))
gradle=app/'build.gradle'
change(gradle,"applicationId 'net.streamnova.tv.syncpreview'","applicationId 'net.streamnova.tv.design'")
change(gradle,"versionCode 53","versionCode 20014")
change(gradle,"versionName '1.9.1-preview.4'","versionName '2.0.0-preview.9'")
change(main/'AndroidManifest.xml','StreamNova Sync Preview','StreamNova 2 Preview')
for f in here.glob("collection_*.webp"):shutil.copy(f,main/"res/drawable-nodpi"/f.name)
shutil.copy(here/"faceoff.webp",main/"res/drawable-nodpi/faceoff.webp")
for f in here.glob('*.java'):shutil.copy(f,src/f.name)
for asset,target in [('theme.xml','values/streamnova_theme.xml'),('nova_dialog.xml','drawable/nova_dialog.xml'),('tv_icon.xml','drawable/tv_icon.xml'),('ribbon.webp','drawable-nodpi/ribbon.webp'),('banner.webp','drawable-nodpi/streamnova_banner.webp')]:
    shutil.copy(here/asset,main/'res'/target)
change(src/'ReleaseNotes.java','ALL={','ALL={{"20014","2.0.0-preview.9","Release candidate","Live TV now monitors your original channel during Multiview. If it needs to reconnect, the grid closes first. Signing out also discards late channel and guide updates."},{"20013","2.0.0-preview.8.2","Sports and Multiview","Open Calendar in Sports to browse guide dates. Hold OK on a live game for Multiview. Add feeds within your account and TV limits. Move to change audio, press OK to expand and Back to return. Save movies to Favourites."},{"20012","2.0.0-preview.8.1","Your Home and library","Select Personalize on Home to arrange rows. Hold OK on a series to save it to a collection on this TV. Manage Continue Watching without losing your place. Adjust Up next in Settings."},{"20011","2.0.0-preview.8","Settings and search","Manage profiles, captions and playback from Settings. Search across channels, programmes, movies and series. Use a filter to see every match."},{"20010","2.0.0-preview.7.1","Live rewind","Pause a supported live channel. Press Left or Right to choose a moment, OK to play or Back to cancel. Go live returns to the broadcast. Changing channels clears rewind."},{"20009","2.0.0-preview.7","Live TV playback","Switch channels without reopening the player. Press OK during Live TV for Recent and Stats. Playback details show startup, buffer and interruptions for this tune."},')
change(src/'HelpCenter.java','topic(box,"Live TV and rewind",7,"Live TV options",','topic(box,"Live TV and rewind",7,"Live TV",')
change(src/'HelpCenter.java','topic(box,"Movies, series and playback",4,"Playback",','topic(box,"Movies, series and playback",4,"Movies & series",')
change(src/'HelpCenter.java','from TVmaze in Playback','from TVmaze in Movies & series')
change(src/'HelpCenter.java','Set automatic playback in Playback.','Set automatic playback and the Up next countdown in Movies & series.')
change(src/'HelpCenter.java','Recently watched is saved on this device.','Removing a title from Continue Watching keeps it in the library. Save movies to Favourites.')
change(src/'HelpCenter.java','Choose a sport and look for an event by airtime. If an event is missing, browse the channels directly.','Choose a sport or open Calendar for another guide date. Live indicators follow guide times. Hold OK on a live event for Multiview.')
change(src/'HelpCenter.java','During Live TV, open Multiview. Choose Add channel, a category and then a channel.','During Live TV, press OK and choose More, then Multiview. Use Add channel to choose another feed.')
change(src/'HelpCenter.java','Each feed uses a provider connection. Try Automatic or fewer feeds if video stutters. Full screen removes the grid quality limit.','Each feed uses one connection. Stay within your account and TV limits. If the original channel needs to reconnect, the player closes the grid first.')
change(src/'SportsCache.java','in.readInt()!=3','in.readInt()!=4')
change(src/'SportsCache.java','out.writeInt(3);','out.writeInt(4);')
# The emulator runs a debug-only build, with no customer login or upstream provider.
change(gradle,'debug {',"""debug {
            buildConfigField 'String', 'DEFAULT_SERVER', '"http://127.0.0.1:18888"'
            buildConfigField 'String', 'EPG_URL', '"http://127.0.0.1:18888/guide"'
            """)
debug=app/'src/debug/res/xml'
debug.mkdir(exist_ok=True,parents=True)
(debug/'network_security_config.xml').write_text('<network-security-config><base-config cleartextTrafficPermitted="false"/><domain-config cleartextTrafficPermitted="true"><domain>127.0.0.1</domain></domain-config></network-security-config>')
from venue_list import generate
generate(here/'art',src)
for path,label in [('F1/formula-one.webp','match_f1'),('UCL/champions-league.webp','match_ucl')]:
    shutil.copy(here/'art'/path,main/'res/drawable-nodpi'/(label+'.webp'))
# Ask the same authenticated route for available connections only when adding a feed.
change(src/"XtreamClient.java","    private String get(String address) throws Exception {","""
    int gridBudget(int local,boolean replacing)throws Exception{
        HttpURLConnection connection=openApi(endpoint(""),4000,5000);
        try(InputStream in=connection.getInputStream(); ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] part=new byte[4096];
            for(int n;(n=in.read(part))!=-1;){
                if(bytes.size()+n>262144)return -1;
                bytes.write(part,0,n);
            }
            JSONObject user=new JSONObject(bytes.toString("UTF-8")).optJSONObject("user_info");
            if(user==null||user.optInt("auth",0)!=1||!"Active".equalsIgnoreCase(user.optString("status","Active")))return -1;
            return GridBudget.remaining(user.optInt("max_connections",-1),user.optInt("active_cons",-1),local,replacing);
        }finally{connection.disconnect();}
    }
    private String get(String address) throws Exception {""")
# The release variant has no synthetic events.
for variant in ['debug','release']:
    folder=app/'src'/variant/'java/net/streamnova/tv'
    folder.mkdir(parents=True,exist_ok=True)
    demo="""if(source.channels.size()==6 && "Trackside HD".equals(source.channels.get(0).name)){
        if(!SportPage.Index.classify("Indian Premier League: Royals vs Super Kings").equals(java.util.EnumSet.of(SportPage.Sport.CRICKET)))throw new AssertionError("Cricket overlaps soccer");
        if(!SportPage.Index.classify("MotoGP Grand Prix").equals(java.util.EnumSet.of(SportPage.Sport.RACING)))throw new AssertionError("MotoGP overlaps F1");
        if(!SportPage.Index.classify("UFC Fight Night").contains(SportPage.Sport.MMA))throw new AssertionError("MMA");
        if(!SportPage.Index.classify("WNBA Basketball").equals(java.util.EnumSet.of(SportPage.Sport.BASKETBALL)))throw new AssertionError("Basketball overlaps NBA");
        if(GridBudget.remaining(1,0,1,false)!=0||GridBudget.remaining(2,2,1,false)!=0||
           GridBudget.remaining(4,4,4,true)!=1||GridBudget.remaining(-1,1,1,false)!=-1||
           GridBudget.limit(PerformancePolicy.LIGHT)!=2||GridBudget.limit(PerformancePolicy.BALANCED)!=3||
           GridBudget.limit(PerformancePolicy.PREMIUM)!=4)throw new AssertionError("Grid limits");
        index.events.clear();
        long now=System.currentTimeMillis();
        SportPage.Event game=new SportPage.Event("Man United vs Chelsea",now-1800000,now+5400000);
        game.feeds.add(source.channels.get(0));
        if(game.onAir(game.start-1)||!game.onAir(game.start)||game.onAir(game.end))throw new AssertionError("Live window");
        game.feeds.clear();
        if(game.onAir(now))throw new AssertionError("Missing channel");
        game.leagues.add("Premier League");game.sports.add(SportPage.Sport.SOCCER);
        game.feeds.add(source.channels.get(0));index.events.add(game);
        String[] pairs={"Toronto Maple Leafs vs Montreal Canadiens","Toronto Raptors vs Boston Celtics","Buffalo Bills vs Miami Dolphins","Toronto Blue Jays vs New York Yankees","Indian Premier League: Royals vs Super Kings"};
        SportPage.Sport[] categories={SportPage.Sport.NHL,SportPage.Sport.NBA,SportPage.Sport.NFL,SportPage.Sport.MLB,SportPage.Sport.CRICKET};
        for(int j=0;j<pairs.length;j++){
            long start=j<3?now-1200000+j*60000:now+5400000+j*60000;
            SportPage.Event other=new SportPage.Event(pairs[j],start,start+7200000);
            other.sports.add(categories[j]);other.leagues.add(categories[j].title);other.feeds.add(source.channels.get(j+1));index.events.add(other);
        }
        SportPage.Event soon=new SportPage.Event("Arsenal vs Man Utd",now+780000,now+7800000);
        soon.leagues.add("Premier League");soon.sports.add(SportPage.Sport.SOCCER);
        soon.feeds.add(source.channels.get(0));index.events.add(soon);
    }""" if variant=='debug' else ''
    watched="""if(host.watchAccount().contains("_profile_")||h.store.contains("fixture81"))return;
    h.store.edit().putBoolean("fixture81",true).apply();
    host.getSharedPreferences("tv_settings",0).edit().putStringSet("teams/"+host.watchAccount(),java.util.Collections.singleton("Manchester United")).apply();String[] titles={"Northern Lights","The Last Voyage","Crosswinds"};
    h.store.edit().putBoolean("fav/Movie/1",true).putBoolean("fav/Movie/4",true).apply();
    int[] progress={55,25,81};
    android.content.SharedPreferences.Editor edit=h.store.edit();
    for(int i=0;i<3;i++){
        String id="Movie/"+(i+1);
        edit.putString("name/"+id,titles[i]).putString("category/"+id,"8")
            .putLong("position/"+id,progress[i]*60000L).putLong("length/"+id,6000000L)
            .putLong("recent/"+id,System.currentTimeMillis()-i*60000L)
            .putString("art/"+id,"http://127.0.0.1:18888/demo/"+(i+1));
    }
    edit.apply();""" if variant=='debug' else ''
    listings="""if(ch==null)return original;
        int i=Integer.parseInt(ch.id)-11;
        if(i<0||i>4)return original;
        String[][] schedule={
            {"Grand Prix qualifying","Race analysis","Inside the paddock"},
            {"Hockey tonight","Toronto v Montréal","Overtime"},
            {"Local news","Late edition","World report"},
            {"The Last Voyage","On set","Cinema stories"},
            {"Deep ocean","Wild tracks","The coast"}};
        String[] info={"The field competes for pole position in the final session of the weekend.","Coverage from the rink, including lineups and match analysis.","Regional news and weather.","An expedition heads north in the last weeks of summer.","Exploring the hidden world beneath the waves."};
        long min=60000L,base=System.currentTimeMillis()/1800000L*1800000L;
        long split=base+new int[]{60,30,45,90,60}[i]*min;
        return java.util.Arrays.asList(new Models.Programme(schedule[i][0],base-15*min,split,info[i]),
            new Models.Programme(schedule[i][1],split,split+45*min),
            new Models.Programme(schedule[i][2],split+45*min,base+180*min));""" if variant=="debug" else "return original;"
    liveTest='if("11".equals(id)||"12".equals(id)){intent.putExtra("url_ts","http://127.0.0.1:18888/demo.mp4");intent.removeExtra("url_hls");intent.removeExtra("url_alt_hls");intent.removeExtra("url_alt_ts");}' if variant=="debug" else ""
    sportsTest='intent.putExtra("url_ts","http://127.0.0.1:18888/demo.mp4");intent.removeExtra("url_hls");intent.removeExtra("url_alt_hls");intent.removeExtra("url_alt_ts");' if variant=="debug" else ''
    # A continuously updating player has no idle accessibility snapshot.
    # Check visible TextViews directly in the emulator, with no provider logging.
    probe="""static void probe(android.view.View root){
        if(root==null)return;
        root.postDelayed(()->scan(root),450);
        root.postDelayed(()->scan(root),1400);
    }
    static void scan(android.view.View v){
        if(!v.isShown()||!v.getGlobalVisibleRect(new android.graphics.Rect()))return;
        if(v instanceof android.widget.TextView){
            String value=((android.widget.TextView)v).getText().toString();
            switch(value){
                case "Playback details": case "Recently watched": case "Hockey tonight": case "Full screen":
                    android.util.Log.i("StreamNovaProbe","Visible: "+value);
            }
        }else if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)v;
            for(int k=0;k<group.getChildCount();k++)scan(group.getChildAt(k));
        }
    }""" if variant=="debug" else "static void probe(android.view.View root){}"
    voice="""static android.content.Intent voice(){
        return new android.content.Intent().putStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS,
            new java.util.ArrayList<>(java.util.Arrays.asList(" ", " road ")));
    }""" if variant=="debug" else "static android.content.Intent voice(){return null;}"
    (folder/'GuideFixture.java').write_text('package net.streamnova.tv; final class GuideFixture {'+voice+probe+' static void liveTest(android.content.Intent intent,String id){'+liveTest+'} static void sportPlayer(android.content.Intent intent){'+sportsTest+'} static void prepare(SportPage.Index index,Models.Lineup source){'+demo+'} static void history(WatchHistory h,MainActivity host){'+watched+'} static java.util.List<Models.Programme> listings(Models.Channel ch, java.util.List<Models.Programme> original){'+listings+'}}')
import subprocess,tempfile
with tempfile.TemporaryDirectory() as directory:
    health=Path(directory)/'LiveHealthTest.java'
    shutil.copy(here/'LiveHealthTest.txt',health)
    rewind=Path(directory)/'RewindTest.java'
    shutil.copy(here/'RewindTest.txt',rewind)
    subprocess.run(['javac','-encoding','UTF-8','-d',directory,str(rewind),str(src/'RewindWindow.java'),str(src/'SeekSession.java'),str(src/'LiveHealth.java'),str(health),str(src/'ProviderRoute.java'),str(src/'LiveBuffer.java'),str(here.parent/'preview-v1/instrumentation/BufferTest.java')],check=True)
    for cls in ['LiveHealthTest','BufferTest','RewindTest']:
        subprocess.run(['java','-cp',directory,'net.streamnova.tv.'+cls],check=True)
    test=Path(directory)/'VenueCheck.java'
    shutil.copy(here/'VenueCheck.txt',test)
    subprocess.run(['javac','-encoding','UTF-8','-d',directory,str(src/'VenueList.java'),str(src/'VenueMap.java'),str(test)],check=True)
    subprocess.run(['java','-cp',directory,'net.streamnova.tv.VenueCheck'],check=True)
shutil.copy(here/'portraits.webp',main/'res/drawable-nodpi/portraits.webp')
house=src/'TvHouse.java'
# Keep the original six-value avatar field readable by older paired TVs.
assert house.read_text().count("avatar>=6")==2
house.write_text(house.read_text().replace("avatar>=6","avatar>=Avatar.names.length"))
change(house,'.put("avatar",avatars().optInt(id,0))','.put("avatar",avatars().optInt(id,0)%6).put("portrait",avatars().optInt(id,0))')
change(house,'group.optInt("avatar",0)','group.optInt("portrait",group.optInt("avatar",0))')
change(house,'group.put("stars",new JSONArray(stars));',"""
            group.put("stars",new JSONArray(stars));
            group.put("teams",new JSONArray(new TreeSet<>(tv.getStringSet("teams/"+scope,Collections.emptySet()))));
            group.put("lead",tv.getInt("lead/"+scope,0));""")
change(house,'config.putStringSet("favourites/"+target,ids);',"""
                config.putStringSet("favourites/"+target,ids);
                JSONArray teams=group.optJSONArray("teams");
                if(teams!=null){
                    Set<String> picks=new HashSet<>();
                    for(int j=0;j<teams.length();j++)picks.add(teams.getString(j));
                    int lead=group.optInt("lead",0);
                    config.putStringSet("teams/"+target,picks).putInt("lead/"+target,lead==5||lead==15||lead==30?lead:0);
                }""")
# Controller checks run only on the local emulator source set.
for variant in ['debug','release']:
    folder=app/'src'/variant/'java/net/streamnova/tv'
    code="""if(menu==null||rows==null||rows.channels.isEmpty())return false;
        if(key==android.view.KeyEvent.KEYCODE_F2||key==android.view.KeyEvent.KEYCODE_F3){
            Catalogue cat=host.catalogue(true);
            cat.release();
            if(key==android.view.KeyEvent.KEYCODE_F2)cat.clearDebugDisk();
            host.getSharedPreferences("tv_settings",0).edit().putInt(LibraryPage.layoutKey(host,"Movies"),0).apply();
            host.browseLibrary(true);return true;
        }
        if(key>=android.view.KeyEvent.KEYCODE_F4&&key<=android.view.KeyEvent.KEYCODE_F6){
            int mode=key-android.view.KeyEvent.KEYCODE_F4;
            host.getSharedPreferences("tv_settings",0).edit().putInt(LibraryPage.layoutKey(host,"Movies"),mode).apply();
            host.browseLibrary(true);return true;
        }
        if(key==android.view.KeyEvent.KEYCODE_F7&&!host.getSharedPreferences("test",0).getBoolean("testedNext",false)){
            host.getSharedPreferences("test",0).edit().putBoolean("testedNext",true).apply();
            WatchHistory h=new WatchHistory(host,"test-81"),other=new WatchHistory(host,"test-81-other");
            h.store.edit().clear().apply();other.store.edit().clear().apply();
            for(int i=1;i<=16;i++){
                String id="Movie/"+i;
                android.content.Intent data=new android.content.Intent().putExtra("watch_title",id).putExtra("watch_media",id);
                h.record(data,i*1000,false);other.record(data,i*1000,false);
            }
            h.dismiss(java.util.Collections.singletonList("Movie/1"));
            if(h.unfinished().size()!=15||h.position("Movie/1")!=1000||h.recent("Movie/1")==0)throw new AssertionError();
            h.dismiss(h.unfinished());
            if(!h.unfinished().isEmpty()||other.unfinished().size()!=16||h.position("Movie/16")!=16000)throw new AssertionError();
            android.content.Intent ep=new android.content.Intent(host,PlayerActivity.class)
                .putExtra("url","http://127.0.0.1:18888/demo.mp4").putExtra("vod",true)
                .putExtra("channel","Polar Signal").putExtra("next_episode","S1 E3 • Open water")
                .putExtra("watch_account","test-81").putExtra("watch_title","Series/1")
                .putExtra("watch_media","Episode/102").putExtra("watch_episode","S1 E2")
                .putExtra("next_key","Episode/103").putExtra("next_label","S1 E3").putExtra("watch_position",61000L);
            h.record(ep,0,true);
            if(!h.completed("Episode/102")||!h.onShelf("Series/1","Episode/103")||!"Episode/103".equals(h.lastEpisode("Series/1")))throw new AssertionError();
            h.dismiss(h.unfinished());h.record(ep,1000,false);
            if(!h.onShelf("Series/1","Episode/102"))throw new AssertionError();
            android.util.Log.i("NovaRender","Profile and progress checks passed");
            host.startActivity(ep);return true;
        }
        if(key==android.view.KeyEvent.KEYCODE_F9){
            try{
                String previous=menu.home.selected();
                if(menu.home.profiles().length()==1){
                    menu.home.saveProfile(null,"Jordan",1);
                    menu.home.saveProfile(null,"Sam",5);
                    menu.home.saveProfile(null,"Chris",13);
                    menu.home.confirm(previous);
                }
                return true;
            }catch(Exception e){throw new RuntimeException(e);}
        }
        if(key!=android.view.KeyEvent.KEYCODE_F7&&key!=android.view.KeyEvent.KEYCODE_F8)return false;
        if(key==android.view.KeyEvent.KEYCODE_F7)
            host.getSharedPreferences("tv_settings",0).edit().putStringSet("teams/"+host.watchAccount(),java.util.Collections.singleton("Manchester United")).putInt("lead/"+host.watchAccount(),15).apply();
        MainActivity.playerHost=new java.lang.ref.WeakReference<>(host);
        android.content.Intent launch=new android.content.Intent(host,PlayerActivity.class);
        if(key==android.view.KeyEvent.KEYCODE_F8){
            host.selectRecent(rows.channels.get(0));host.remember(rows.channels.get(1).id);host.remember(rows.channels.get(0).id);
            launch.putExtra("url","http://127.0.0.1:18888/live-test.m3u8");
        }else launch.putExtra("url","http://127.0.0.1:18888/demo.mp4");
        launch.putExtra("channel",key==android.view.KeyEvent.KEYCODE_F7?"Beyond the Grid":"Trackside HD");
        launch.putExtra("channel_id",rows.channels.get(0).id);
        launch.putExtra("vod",key==android.view.KeyEvent.KEYCODE_F7);host.startActivity(launch);return true;
    """ if variant=='debug' else ''
    (folder/'DockFixture.java').write_text('package net.streamnova.tv; final class DockFixture {static boolean handle(MainActivity host,int key,HouseMenu menu,Models.Lineup rows){'+(code or 'return false;')+'}}')

# The archived 1.9.1 announcement is inherited from the base project.
for file in src.rglob("*.java"):
    text=file.read_text()
    clean=text.replace("Adult profiles and TV sync","Profiles and TV sync").replace("Create an adult profile","Create a profile")
    if clean!=text:file.write_text(clean)
    assert "adult profile" not in clean.lower(), file.name
