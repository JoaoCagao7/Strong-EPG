"""Apply the private preview after the v0.9 source has been assembled."""
import shutil
import sys
from pathlib import Path

production=len(sys.argv)==3 and sys.argv[2]=="--production"
if len(sys.argv) not in (2,3) or (len(sys.argv)==3 and not production):
    raise SystemExit("apply.py PROJECT [--production]")

if production:
    raise SystemExit('Preview branch only. Use streamnova-tv-app for production.')

overlay=Path(__file__).resolve().parent
app=Path(sys.argv[1]).resolve()/"app"
src=app/"src/main/java/net/streamnova/tv"

def change(path, old, new):
    text=path.read_text()
    if text.count(old)!=1:
        raise RuntimeError(f"Unexpected source at {path.name}: {old[:65]}")
    path.write_text(text.replace(old,new))

for name in ("MediaFields", "HelpCenter", "PerformancePolicy", "TvPerformance", "XtreamClient", "ProviderRoute", "DeviceRoute", "ProviderMedia", "MainActivity", "PlayerActivity", "GuideRepository", "Diagnostics", "LibraryPage",
             "PlaybackTools", "SeekSession", "GridPolicy", "Catalogue", "Discovery", "Cinema", "GuideReminders", "ChannelLabels", "VisibleCategories", "VideoQuality", "SportsListing", "TitleMenu", "LocalTransfer", "PhoneExport", "KidsPage", "KidsRules", "Household", "TvHouse", "HouseMenu", "WatchHistory", "ProgrammeBar", "LiveBuffer", "RewindSource", "EpisodeInfo", "EpisodeLookup", "MultiView", "SportsCache", "BulkCategories", "RemoteGrid", "MediaCategories", "SportsFilter", "SportPage", "DetailSheet", "PreviewHome", "PreviewGuide", "TvDesign", "ChannelArt", "NavigationRail", "SearchPad"):
    shutil.copy(overlay/(name+".java"),src/(name+".java"))
manifest=app/"src/main/AndroidManifest.xml"
internet='<uses-permission android:name="android.permission.INTERNET" />'
change(manifest, internet, internet+'\n    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />\n    <uses-permission android:name="android.permission.RECORD_AUDIO" />\n    <uses-feature android:name="android.hardware.microphone" android:required="false" />\n    <queries><intent><action android:name="android.speech.RecognitionService" /></intent></queries>')
values=app/"src/main/res/values"
values.mkdir(exist_ok=True)
shutil.copy(overlay/"theme.xml",values/"streamnova_theme.xml")
change(app/"src/main/AndroidManifest.xml","@android:style/Theme.Material.NoActionBar","@style/StreamNovaTheme")
resources=app/"src/main/res/drawable-nodpi"
resources.mkdir(exist_ok=True)
shutil.copy(overlay/"stadium.webp",resources/"stadium.webp")
for image in overlay.glob("sport_*.webp"):
    shutil.copy(image,resources/image.name)
for image in (overlay/"badges").glob("*.webp"):
    shutil.copy(image,resources/("badge_"+image.name))
change(src/"CategorySettings.java","    void setHidden(String id", """    void setHidden(java.util.Collection<String> ids,boolean value){
        previousVisibility.clear();
        if(value)hidden.addAll(ids);else hidden.removeAll(ids);
        save();
    }
    void setHidden(String id""")
change(src/"CategorySettings.java","compareNames(a.name,b.name)","compareNames(a.display,b.display)")
gradle=app/"build.gradle"
if not production:
    change(gradle,"applicationId 'net.streamnova.tv'","applicationId 'net.streamnova.tv.preview'")
change(gradle,"versionCode 9","versionCode 48" if production else "versionCode 52")
change(gradle,"versionName '0.9.0'","versionName '1.9.0'" if production else "versionName '1.9.2-preview.1'")
if not production:
    change(app/"src/main/AndroidManifest.xml",'android:label="StreamNova TV"','android:label="StreamNova Preview"')
shutil.copy(overlay/"ice.webp",resources/"ice.webp")
change(src/"XtreamClient.java","    interface StageListener", (overlay/"CatalogApi.inc").read_text()+"\n    interface StageListener")
models=src/"Models.java"
change(models,"final String epgId;","final String display;\n        final String epgId;")
change(models,"this.epgId=epgId;","this.display=ChannelLabels.display(name); this.epgId=epgId;")
change(models,'final String title;','final String title;\n        final String description,subtitle;')
change(models,'Programme(String title, long start, long end) {','Programme(String title,long start,long end){this(title,start,end,"");}\n        Programme(String title, long start, long end,String description){this(title,start,end,description,\"\");}\n        Programme(String title,long start,long end,String description,String subtitle){\n            this.subtitle=subtitle;this.description=description;')
change(models,"final String description,subtitle;",'final String description,subtitle; String genre="";')
shutil.copy(overlay/"tv_icon.xml",app/"src/main/res/drawable/tv_icon.xml")
shutil.copy(overlay/("official-banner.webp" if production else "banner.webp"),resources/"streamnova_banner.webp")
change(app/"src/main/AndroidManifest.xml",'android:banner="@drawable/tv_banner"','android:banner="@drawable/streamnova_banner"')
change(gradle, "dependencies {", "dependencies {\n    implementation 'com.google.zxing:core:3.4.1'\n    implementation 'androidx.recyclerview:recyclerview:1.4.0'")

change(src/"UpdateManager.java","    private static JSONObject fetchFeed()", (overlay/"UpdateOffer.inc").read_text()+"    static JSONObject fetchFeed()")

# Keep the in-app history and update notification on one source of truth.
import json, re
notes=json.loads((overlay/"releases.json").read_text())
code=int(re.search(r"versionCode (\d+)",gradle.read_text())[1])
version=re.search(r"versionName '([^']+)'",gradle.read_text())[1]
if production and notes[0][:2]!=[code,version]:
    raise RuntimeError("Add a Help release entry matching the new build before publishing.")
if any(a[0]<=b[0] for a,b in zip(notes,notes[1:])):
    raise RuntimeError("Release codes must descend without duplicates")
rows=[]
for number,name,title,details in notes:
    if not title.strip() or not details.strip():raise RuntimeError("Incomplete release notes")
    if number<=code:
        rows.append("{"+",".join(json.dumps(str(x),ensure_ascii=False) for x in (number,name,title,details))+"}")
(src/"ReleaseNotes.java").write_text("package net.streamnova.tv;\nfinal class ReleaseNotes { static final String[][] ALL={\n"+",\n".join(rows)+"\n}; }\n")
