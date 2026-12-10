#!/usr/bin/env python3
"""Write the public update manifest only after a verified, signed APK is published."""
import hashlib
import json
import pathlib
import sys

if len(sys.argv)!=5:
    raise SystemExit("Usage: publish_update_feed.py VERSION_CODE VERSION TAG SIGNED_APK")

version_code=int(sys.argv[1]); version=sys.argv[2];tag=sys.argv[3]
apk=pathlib.Path(sys.argv[4])
if version_code<9 or not apk.is_file() or apk.stat().st_size<10000:
    raise SystemExit("Missing or invalid signed APK")
url=f"https://github.com/JoaoCagao7/Strong-EPG/releases/download/{tag}/StreamNovaTV-v{version}.apk"
digest=hashlib.sha256(apk.read_bytes()).hexdigest()
manifest={
    "schema":1,
    "versionCode":version_code,
    "version":version,
    "apkUrl":url,
    "sha256":digest,
    "notes":"Fixes in-app update verification on Android 9 and affected Fire TV devices. If your older version rejects this update, install the official APK once over the existing app with Downloader. Your login, favourites and settings carry over."
}
directory=pathlib.Path("updates")
directory.mkdir(exist_ok=True)
path=directory/"stable.json"
# Never publish the feed before the GitHub release file is uploaded.
path.write_text(json.dumps(manifest,indent=2)+"\n",encoding="utf-8")
print(f"Created signed update feed for version {version}; checksum {digest[:16]}…")
