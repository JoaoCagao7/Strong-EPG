from pathlib import Path
import re
base=Path("StreamNovaTV")
src=Path("app-v07/PlayerActivity.java")
dest=base/"app/src/main/java/net/streamnova/tv/PlayerActivity.java"
assert src.is_file() and dest.is_file()
dest.write_text(src.read_text())
gradle=base/"app/build.gradle"
v=gradle.read_text()
if "versionCode 6" not in v or "versionName '0.6.0-test'" not in v:
    raise RuntimeError("Expected v0.6 app before v0.7 playback patch")
if "media3-exoplayer-hls" not in v:
    m=re.search(r'''implementation\s*['"]androidx\.media3:media3-exoplayer:([^'"]+)['"]''',v)
    if not m:raise RuntimeError("Unable to determine Media3 version for HLS playback")
    hls="    implementation 'androidx.media3:media3-exoplayer-hls:"+m.group(1)+"'"
    v=v.replace(m.group(0),m.group(0)+"\n"+hls,1)
    print("Added matching Media3 HLS playback dependency "+m.group(1))
v=v.replace("versionCode 6","versionCode 7").replace("versionName '0.6.0-test'","versionName '0.7.0-test'")
gradle.write_text(v)
print("v0.7: diagnostics overlay hides during playback, HLS first with TS fallback, tuned buffering.")
