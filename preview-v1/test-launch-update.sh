#!/usr/bin/env bash
# Only run on the disposable Actions emulator, after testing the actual production APK.
set -euo pipefail
: "${GITHUB_ACTIONS:?}"
src="$RUNNER_TEMP/update-ui-test"
cp -a "$RUNNER_TEMP/production" "$src"
python3 - "$src" <<'PY'
import sys
from pathlib import Path
p=Path(sys.argv[1])/'app/src/main/java/net/streamnova/tv/UpdateManager.java'
s=p.read_text()
a=s.index('    static JSONObject fetchFeed()');b=s.index('    private static void download',a)
s=s[:a]+'''    static JSONObject fetchFeed() throws Exception {
        return new JSONObject().put("versionCode",999).put("version","QA upcoming version")
            .put("apkUrl",RELEASE_PREFIX+"fixture/tv.apk").put("sha256",new String(new char[64]).replace((char)0,'a'));
    }

'''+s[b:]
p.write_text(s)
PY
gradle --no-daemon -p "$src" :app:assembleRelease
"$ANDROID_HOME/build-tools/35.0.0/apksigner" sign --ks "$RUNNER_TEMP/preview-qa.p12" --ks-pass pass:android --out "$RUNNER_TEMP/update-prompt-qa.apk" "$src/app/build/outputs/apk/release/app-release-unsigned.apk"
adb uninstall net.streamnova.tv
adb install "$RUNNER_TEMP/update-prompt-qa.apk"
PYTHONPATH=scripts python3 - <<'PY'
from tv_fixture import start,visible
start()
visible("Update available — QA upcoming version")
visible("Download & install")
visible("Later",click=True)
visible("Sign in")
print("Launch detected a simulated newer release, offered the installer and allowed postponing.")
PY
