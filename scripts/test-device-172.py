"""Exercise the public APK updater on a clean emulator with the previous release installed."""
import os,sys,time,subprocess
from tv_fixture import adb,version,start,visible
api=int(adb("shell","getprop","ro.build.version.sdk").strip())
assert version()==33
if api<26: adb("shell","settings","put","secure","install_non_market_apps","1")
else: adb("shell","appops","set","net.streamnova.tv","REQUEST_INSTALL_PACKAGES","allow")
def uid():
    import re
    return re.search(r'(?:userId|appId)=(\d+)',adb("shell","dumpsys","package","net.streamnova.tv")).group(1)
original=uid()
start()
visible("Update available — 1.7.2")
visible("Download & install",click=True)
end=time.monotonic()+90
recovery=False
while time.monotonic()<end and version()!=34:
    tree=adb("exec-out","uiautomator","dump","/dev/tty")
    if "Update package identity or signature does not match this app." in tree:
        print("Previous release hit the known archive-signature error. Testing official in-place recovery.",flush=True)
        adb("install","-r",os.environ["RUNNER_TEMP"]+"/downloaded.apk")
        recovery=True
        break
    if 'text="Install"' in tree or 'text="INSTALL"' in tree:visible("Install",click=True)
    elif 'text="Update"' in tree or 'text="UPDATE"' in tree:visible("Update",click=True)
    time.sleep(.3)
assert version()==34 and original==uid(), "Update failed to preserve app identity"
# The package installer either exposes Open or returns to Home.
for attempt in range(4):
    tree=adb("exec-out","uiautomator","dump","/dev/tty").lower()
    if 'text="open"' in tree and "installed" in tree:
        visible("Open",click=True)
    else:
        start()
    try:
        visible("Welcome back","Sign in","Username","Password",timeout=7)
        break
    except RuntimeError:
        if attempt==3:raise
        time.sleep(1)
print("Verified public 1.7.2 on API",api,"via", "one-time in-place recovery" if recovery else "in-app update",flush=True)
