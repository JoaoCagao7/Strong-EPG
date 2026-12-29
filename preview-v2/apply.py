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
change(gradle,"versionCode 53","versionCode 20001")
change(gradle,"versionName '1.9.1-preview.4'","versionName '2.0.0-preview.1'")
change(main/'AndroidManifest.xml','StreamNova Sync Preview','StreamNova 2 Preview')
for f in here.glob("collection_*.webp"):shutil.copy(f,main/"res/drawable-nodpi"/f.name)
for f in here.glob('*.java'):shutil.copy(f,src/f.name)
for asset,target in [('theme.xml','values/streamnova_theme.xml'),('nova_dialog.xml','drawable/nova_dialog.xml'),('tv_icon.xml','drawable/tv_icon.xml'),('ribbon.webp','drawable-nodpi/ribbon.webp'),('banner.webp','drawable-nodpi/streamnova_banner.webp')]:
    shutil.copy(here/asset,main/'res'/target)
change(src/'ReleaseNotes.java','ALL={','ALL={{"20001","2.0.0-preview.1","The new StreamNova","Discover films and series, explore the new guide and switch profiles in this separate preview."},')
# The emulator runs a debug-only build, with no customer login or upstream provider.
change(gradle,'debug {',"""debug {
            buildConfigField 'String', 'DEFAULT_SERVER', '"http://127.0.0.1:18888"'
            buildConfigField 'String', 'EPG_URL', '"http://127.0.0.1:18888/guide"'
            """)
debug=app/'src/debug/res/xml'
debug.mkdir(exist_ok=True,parents=True)
(debug/'network_security_config.xml').write_text('<network-security-config><base-config cleartextTrafficPermitted="false"/><domain-config cleartextTrafficPermitted="true"><domain>127.0.0.1</domain></domain-config></network-security-config>')
