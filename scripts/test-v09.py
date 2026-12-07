from pathlib import Path
base=Path("StreamNovaTV")
main=base/"app/src/main/java/net/streamnova/tv/MainActivity.java"
s=main.read_text()
old='''        sidebar.addView(manage,margins(-1,50,5));'''
new='''        sidebar.addView(manage,margins(-1,50,5));
        Button updates=button("↑ Check for updates",()->UpdateManager.check(this));
        sidebar.addView(updates,margins(-1,50,6));'''
if s.count(old)!=1:raise RuntimeError("Missing category manager to place update button")
s=s.replace(old,new)
old='        form.addView(login,margins(-1,54,8));'
new='''        LinearLayout actions=new LinearLayout(this);
        actions.addView(login,new LinearLayout.LayoutParams(0,-1,1));
        Button update=button("Check for updates",()->UpdateManager.check(this));
        actions.addView(update,new LinearLayout.LayoutParams(0,-1,1));
        form.addView(actions,margins(-1,54,8));'''
if s.count(old)!=1:raise RuntimeError("Missing sign-in actions")
main.write_text(s.replace(old,new))

manifest=base/"app/src/main/AndroidManifest.xml"
m=manifest.read_text()
marker='''    <uses-permission android:name="android.permission.INTERNET" />'''
if m.count(marker)!=1:raise RuntimeError("No internet permission anchor")
m=m.replace(marker,marker+'''
    <!-- Android 8+ requires user approval to install sideloaded updates. -->
    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />''')
marker='''    </application>'''
if m.count(marker)!=1:raise RuntimeError("No application close anchor")
placeholder="$"+"{applicationId}"
m=m.replace(marker,'''        <provider android:name="androidx.core.content.FileProvider"
            android:authorities="'''+placeholder+'''.updates"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/update_file_paths" />
        </provider>
'''+marker)
manifest.write_text(m)
xml=base/"app/src/main/res/xml/update_file_paths.xml"
xml.write_text('''<?xml version="1.0" encoding="utf-8"?>
<paths xmlns:android="http://schemas.android.com/apk/res/android">
    <cache-path name="streamnova_updates" path="updates/" />
</paths>
''')

gradle=base/"app/build.gradle"
g=gradle.read_text()
if "versionCode 8" not in g or "versionName '0.8.0-test'" not in g:
    raise RuntimeError("Expected v0.8 source before 0.9")
g=g.replace("versionCode 8","versionCode 9")
g=g.replace("versionName '0.8.0-test'","versionName '0.9.0'")
if "androidx.core:core:" not in g:
    g=g.replace("dependencies {","dependencies {\n    implementation 'androidx.core:core:1.17.0'",1)
gradle.write_text(g)

target=base/"app/src/main/java/net/streamnova/tv/UpdateManager.java"
target.write_text(Path("app-v09/UpdateManager.java").read_text())
print("v0.9 update check, signed-package verification, installer, manifest provider and versionCode 9")
