from pathlib import Path
base=Path("StreamNovaTV")
main=base/"app/src/main/java/net/streamnova/tv/MainActivity.java"
s=main.read_text()
def edit(old,new):
 global s
 if s.count(old)!=1: raise RuntimeError("Failed to find unique MainActivity anchor: "+old[:70])
 s=s.replace(old,new)
edit('    private boolean busy=false;','    private boolean busy=false;\n    private int connectAttempt=0;')
start=s.index('    private void connect(String server,String username,String password,boolean saved) {')
end=s.index('    private void showHome() {',start)
s=s[:start]+'''    private void connect(String server,String username,String password,boolean saved) {
        final int attempt=++connectAttempt;
        LinearLayout waiting=vertical();waiting.setBackgroundColor(BG);
        waiting.setGravity(Gravity.CENTER);
        TextView title=text("STREAMNOVA TV",36,WHITE,true);
        waiting.addView(title,margins(-2,72,12));
        TextView progress=text("Step 1/3: Checking your account…",20,MUTED,false);
        progress.setGravity(Gravity.CENTER);
        waiting.addView(progress,margins(-1,65,10));
        TextView hint=text("This may take a moment if your TV provider has a large channel list.",15,MUTED,false);
        hint.setGravity(Gravity.CENTER);
        waiting.addView(hint,margins(-1,45,12));
        Button cancel=button("Cancel and return to login",()->{
            if(attempt!=connectAttempt)return;
            connectAttempt++;
            showLogin("",server,username,password);
        });
        waiting.addView(cancel,margins(360,60,0));
        setContentView(waiting);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{
            if(attempt==connectAttempt) {
                connectAttempt++;
                showLogin("Connection timed out while loading your TV provider. Check the server address, then retry.",
                        server,username,password);
            }
        },150000);
        io.execute(()->{
            try {
                XtreamClient newClient=new XtreamClient(server,username,password);
                Models.Lineup newLineup=newClient.load(stage->
                        runOnUiThread(()->{if(attempt==connectAttempt)progress.setText(stage);}));
                runOnUiThread(()->{
                    if(attempt!=connectAttempt)return;
                    connectAttempt++;
                    try {
                        if(!saved)vault.save(username,password);
                        preferences.edit().putString("server",server).apply();
                        client=newClient;lineup=newLineup;selectedCategory="ALL";
                        showHome();loadGuide(false);
                    } catch(Exception e) {
                        showLogin("Unable to save your login. Please retry.",server,username,password);
                    }
                });
            } catch(Exception e) {
                String error=e.getMessage()==null?"Unable to connect to your TV provider":e.getMessage();
                runOnUiThread(()->{
                    if(attempt!=connectAttempt)return;
                    connectAttempt++;
                    showLogin(error,server,username,password);
                });
            }
        });
    }

'''+s[end:]
edit('''        for(Models.Channel ch:selected) addChannel(ch,favourites.contains(ch.id));''',
'''        // Do not inflate thousands of channel rows on the TV UI thread.
        // The complete lineup is retained; choose a category to narrow the list.
        final int visibleLimit=250;
        if(selected.size()>visibleLimit) {
            TextView note=text("Showing first "+visibleLimit+" of "+selected.size()+
                    " channels. Choose a category to narrow the list.",15,MUTED,false);
            note.setPadding(dp(10),dp(10),0,dp(14));
            channelColumn.addView(note);
        }
        for(int i=0;i<Math.min(visibleLimit,selected.size());i++) {
            Models.Channel ch=selected.get(i);
            addChannel(ch,favourites.contains(ch.id));
        }''')
edit('    private void showLogin(String error) {',
'''    private void showLogin(String error) {
        showLogin(error,preferences.getString("server",BuildConfig.DEFAULT_SERVER),"","");
    }
    private void showLogin(String error,String server,String oldUser,String oldPassword) {''')
edit('serverEntry.setText(preferences.getString("server",BuildConfig.DEFAULT_SERVER));',
     'serverEntry.setText(server);')
edit('EditText username=edit("Username",false);form.addView(username',
     'EditText username=edit("Username",false);username.setText(oldUser);form.addView(username')
edit('EditText password=edit("Password",true);form.addView(password',
     'EditText password=edit("Password",true);password.setText(oldPassword);form.addView(password')
main.write_text(s)
api=base/"app/src/main/java/net/streamnova/tv/XtreamClient.java"
t=api.read_text()
old='''    Models.Lineup load() throws Exception {
        String auth=get(endpoint(""),"Login API");'''
new='''    interface StageListener { void onStage(String message); }

    Models.Lineup load() throws Exception { return load(message -> {}); }

    Models.Lineup load(StageListener stage) throws Exception {
        stage.onStage("Step 1/3: Checking your account…");
        String auth=get(endpoint(""),"Login API");'''
if t.count(old)!=1: raise RuntimeError("Unexpected XtreamClient source")
t=t.replace(old,new)
old='''        JSONArray categories=getArray("get_live_categories");'''
new='''        stage.onStage("Step 2/3: Loading channel categories…");
        JSONArray categories=getArray("get_live_categories");'''
if t.count(old)!=1: raise RuntimeError("Categories anchor missing")
t=t.replace(old,new)
old='''        JSONArray channels=getArray("get_live_streams");'''
new='''        stage.onStage("Step 3/3: Downloading live channels and events…");
        JSONArray channels=getArray("get_live_streams");'''
if t.count(old)!=1: raise RuntimeError("Channels anchor missing")
t=t.replace(old,new)
api.write_text(t)
gradle=base/"app/build.gradle"
v=gradle.read_text()
if "versionCode 2" not in v: raise RuntimeError("Expected v0.2 source")
gradle.write_text(v.replace("versionCode 2","versionCode 3").replace("versionName '0.2.0-test'","versionName '0.3.0-test'"))
print("StreamNova TV v0.3 diagnostic and bounded-list patch applied")
