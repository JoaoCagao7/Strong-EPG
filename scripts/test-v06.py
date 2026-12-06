from pathlib import Path
base=Path("StreamNovaTV/app/src/main")
manifest=base/"AndroidManifest.xml"
config=base/"res/xml/network_security_config.xml"
m=manifest.read_text()
c=config.read_text()
old_attr='android:usesCleartextTraffic="false"'
if m.count(old_attr)!=1:raise RuntimeError("Expected restrictive cleartext manifest attribute")
m=m.replace(old_attr,'android:usesCleartextTraffic="true"')
old_base='<base-config cleartextTrafficPermitted="false" />'
if c.count(old_base)!=1:raise RuntimeError("Expected restrictive cleartext base-config")
c=c.replace(old_base,'<base-config cleartextTrafficPermitted="true" />')
c=c.replace('    <!-- Legacy IPTV origin only. HTTPS is strongly preferred before customer release. -->',
'''    <!-- Prototype Xtream playback can redirect to provider hosts other than the login domain.
         The app's playback host is not necessarily its authenticated API hostname. -->''')
manifest.write_text(m)
config.write_text(c)
assert 'android:usesCleartextTraffic="true"' in manifest.read_text()
assert '<base-config cleartextTrafficPermitted="true" />' in config.read_text()
gradle=Path("StreamNovaTV/app/build.gradle")
g=gradle.read_text()
if "versionCode 5" not in g or "versionName '0.5.0-test'" not in g:
    raise RuntimeError("Expected v0.5 base project")
gradle.write_text(g.replace("versionCode 5","versionCode 6").replace("versionName '0.5.0-test'","versionName '0.6.0-test'"))
print("v0.6: confirmed HTTP video playback permitted for provider destinations")
