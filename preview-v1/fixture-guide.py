"""Seed a disposable TV emulator with the same cached guide schema used in production."""
import gzip
import json
import os
import subprocess
import time
from pathlib import Path

def adb(*args):
    return subprocess.check_output(["adb",*args],text=True).strip()

package="net.streamnova.tv.preview"
adb("root")
adb("wait-for-device")
if adb("shell","id","-u")!="0":
    print("Read-only emulator: exercising empty-guide fallback")
    raise SystemExit(0)
target=f"/data/user/0/{package}"
uid=adb("shell","stat","-c","%u",target)
assert uid.isdigit() and int(uid)>=10000
now=int(time.time()//1800)*1800000
rows={}
for station,title in [("one","Hockey Central"),("two","Sports Desk"),("three","Toronto vs Boston"),("four","Toronto vs Boston")]:
    rows[station]=[[title,now,now+1800000,"Coverage from the rink."],["Evening highlights",now+1800000,now+7200000,"Tonight's games and interviews."]]
local=Path(os.environ["RUNNER_TEMP"])/"streamnova-guide-parsed-v2.json.gz"
with gzip.open(local,"wt") as f:json.dump({"version":2,"names":{},"shows":rows},f)
adb("shell","mkdir","-p",target+"/files")
adb("push",str(local),target+"/files/"+local.name)
adb("shell","chown","-R",uid+":"+uid,target+"/files")
adb("shell","restorecon","-R",target+"/files")
print("Seeded the disposable emulator with a two-hour schedule")
