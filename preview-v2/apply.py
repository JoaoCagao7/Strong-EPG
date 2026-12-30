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
change(gradle,"versionCode 53","versionCode 20002")
change(gradle,"versionName '1.9.1-preview.4'","versionName '2.0.0-preview.2'")
change(main/'AndroidManifest.xml','StreamNova Sync Preview','StreamNova 2 Preview')
for f in here.glob("collection_*.webp"):shutil.copy(f,main/"res/drawable-nodpi"/f.name)
for f in here.glob('*.java'):shutil.copy(f,src/f.name)
for asset,target in [('theme.xml','values/streamnova_theme.xml'),('nova_dialog.xml','drawable/nova_dialog.xml'),('tv_icon.xml','drawable/tv_icon.xml'),('ribbon.webp','drawable-nodpi/ribbon.webp'),('banner.webp','drawable-nodpi/streamnova_banner.webp')]:
    shutil.copy(here/asset,main/'res'/target)
change(src/'ReleaseNotes.java','ALL={','ALL={{"20002","2.0.0-preview.2","The new StreamNova","Discover films and series, explore the new guide and switch profiles in this separate preview."},')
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
