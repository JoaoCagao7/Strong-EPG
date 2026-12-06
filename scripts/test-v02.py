from pathlib import Path

base = Path("StreamNovaTV")
main = base / "app/src/main/java/net/streamnova/tv/MainActivity.java"
s = main.read_text()

def change(old, new):
    global s
    if s.count(old) != 1:
        raise RuntimeError("Unexpected app source; unable to apply safe UI patch: " + old[:70])
    s = s.replace(old, new)

change('if(saved!=null) connect(saved.user,saved.password,true);',
       'if(saved!=null) connect(preferences.getString("server",BuildConfig.DEFAULT_SERVER),saved.user,saved.password,true);')
change('root.setPadding(dp(60),dp(30),dp(60),dp(22));',
       'root.setPadding(dp(35),dp(15),dp(35),dp(18));')
change('TextView server=text("Server: "+BuildConfig.DEFAULT_SERVER,15,MUTED,false);\n        form.addView(server,margins(-1,32,10));',
'''status=text(error,16,0xffffb5ae,true);
        status.setGravity(Gravity.CENTER);
        form.addView(status,margins(-1,-2,12));
        TextView serverLabel=text("Server URL — use exactly what UHF shows",14,MUTED,false);
        form.addView(serverLabel,margins(-1,25,5));
        EditText serverEntry=edit("Server address",false);
        serverEntry.setTextSize(17);
        serverEntry.setText(preferences.getString("server",BuildConfig.DEFAULT_SERVER));
        form.addView(serverEntry,margins(-1,48,10));''')
change('if (BuildConfig.DEFAULT_SERVER.startsWith("http://")) form.addView(consent,margins(-1,55,10));',
       'form.addView(consent,margins(-1,55,10));')
change('if (BuildConfig.DEFAULT_SERVER.startsWith("http://") && !consent.isChecked()) {',
       'if (serverEntry.getText().toString().trim().startsWith("http://") && !consent.isChecked()) {')
change('connect(username.getText().toString().trim(),password.getText().toString(),false);',
       'connect(serverEntry.getText().toString().trim(),username.getText().toString().trim(),password.getText().toString(),false);')
change('''        status=text(error,15,0xffffaeae,false);
        status.setGravity(Gravity.CENTER);
        form.addView(status,margins(-1,-2,0));
        setContentView(root);''',
'''        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);scroll.addView(root);
        setContentView(scroll);''')
change('private void connect(String username,String password,boolean saved) {',
       'private void connect(String server,String username,String password,boolean saved) {')
change('new XtreamClient(BuildConfig.DEFAULT_SERVER,username,password)',
       'new XtreamClient(server,username,password)')
change('if(!saved) vault.save(username,password);',
       '''if(!saved) vault.save(username,password);
                preferences.edit().putString("server",server).apply();''')
change('runOnUiThread(()->showLogin(error));',
       '''runOnUiThread(()->{
                    preferences.edit().putString("server",server).apply();
                    showLogin(error);
                });''')
main.write_text(s)

api = base / "app/src/main/java/net/streamnova/tv/XtreamClient.java"
t=api.read_text()
old='if (status != 200) throw new Exception("Server returned HTTP " + status + ". Check the supported Xtream API address.");'
new='if (status != 200) throw new Exception("The server returned HTTP " + status + " from the Xtream API. Check the exact server address and port in UHF.");'
if t.count(old)!=1: raise RuntimeError("Unexpected Xtream client")
api.write_text(t.replace(old,new))
gradle=base/"app/build.gradle"
v=gradle.read_text().replace("versionCode 1","versionCode 2").replace("versionName '0.1.0-test'","versionName '0.2.0-test'")
gradle.write_text(v)
print("Applied v0.2: editable server URL and visible error messages.")
