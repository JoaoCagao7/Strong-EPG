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
change(gradle,"versionCode 53","versionCode 20003")
change(gradle,"versionName '1.9.1-preview.4'","versionName '2.0.0-preview.3'")
change(main/'AndroidManifest.xml','StreamNova Sync Preview','StreamNova 2 Preview')
for f in here.glob("collection_*.webp"):shutil.copy(f,main/"res/drawable-nodpi"/f.name)
for f in here.glob('*.java'):shutil.copy(f,src/f.name)
for asset,target in [('theme.xml','values/streamnova_theme.xml'),('nova_dialog.xml','drawable/nova_dialog.xml'),('tv_icon.xml','drawable/tv_icon.xml'),('ribbon.webp','drawable-nodpi/ribbon.webp'),('banner.webp','drawable-nodpi/streamnova_banner.webp')]:
    shutil.copy(here/asset,main/'res'/target)
change(src/'ReleaseNotes.java','ALL={','ALL={{"20003","2.0.0-preview.3","The new StreamNova","Try 16 new portraits, floating live and on-demand playback controls, and faster movie browsing."},')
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
# The release variant has no synthetic events.
for variant in ['debug','release']:
    folder=app/'src'/variant/'java/net/streamnova/tv'
    folder.mkdir(parents=True,exist_ok=True)
    demo="""if(source.channels.size()==1 && "QA Channel".equals(source.channels.get(0).name)){
        index.events.clear();
        long now=System.currentTimeMillis();
        SportPage.Event game=new SportPage.Event("Man United vs Chelsea",now-1800000,now+5400000);
        game.leagues.add("Premier League");game.sports.add(SportPage.Sport.SOCCER);
        game.feeds.add(source.channels.get(0));index.events.add(game);
    }""" if variant=='debug' else ''
    watched="""String[] titles={"Northern Lights","The Last Voyage","Crosswinds"};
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
    (folder/'GuideFixture.java').write_text('package net.streamnova.tv; final class GuideFixture {static void prepare(SportPage.Index index,Models.Lineup source){'+demo+'} static void history(WatchHistory h){'+watched+'}}')
import subprocess,tempfile
with tempfile.TemporaryDirectory() as directory:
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
# Controller checks run only on the local emulator source set.
for variant in ['debug','release']:
    folder=app/'src'/variant/'java/net/streamnova/tv'
    code="""if(menu==null||rows==null||rows.channels.isEmpty())return false;
        if(key==android.view.KeyEvent.KEYCODE_F9){
            try{
                String previous=menu.home.selected();
                if(menu.home.profiles().length()==1){
                    menu.home.saveProfile(null,"Jordan",1);
                    menu.home.saveProfile(null,"Sam",5);
                    menu.home.saveProfile(null,"Chris",12);
                    menu.home.confirm(previous);
                }
                menu.picker();return true;
            }catch(Exception e){throw new RuntimeException(e);}
        }
        if(key!=android.view.KeyEvent.KEYCODE_F7&&key!=android.view.KeyEvent.KEYCODE_F8)return false;
        MainActivity.playerHost=new java.lang.ref.WeakReference<>(host);
        android.content.Intent launch=new android.content.Intent(host,PlayerActivity.class);
        launch.putExtra("url","http://127.0.0.1:18888/demo.mp4");
        launch.putExtra("channel",key==android.view.KeyEvent.KEYCODE_F7?"Beyond the Grid":"Trackside HD");
        launch.putExtra("channel_id",rows.channels.get(0).id);
        launch.putExtra("vod",key==android.view.KeyEvent.KEYCODE_F7);host.startActivity(launch);return true;
    """ if variant=='debug' else ''
    (folder/'DockFixture.java').write_text('package net.streamnova.tv; final class DockFixture {static boolean handle(MainActivity host,int key,HouseMenu menu,Models.Lineup rows){'+(code or 'return false;')+'}}')
