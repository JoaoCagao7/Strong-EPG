from pathlib import Path
base=Path("StreamNovaTV")
main=base/"app/src/main/java/net/streamnova/tv/MainActivity.java"
s=main.read_text()

def edit(old,new):
    global s
    if s.count(old)!=1:
        raise RuntimeError("v0.5 MainActivity patch anchor mismatch ("+str(s.count(old))+"): "+old[:110])
    s=s.replace(old,new)

edit('    private int channelPage=0;', '''    private int channelPage=0;
    private String cacheIdentity="";
    private long nextRefreshAttempt=0;
    private long nextGuideAttempt=0;
    private final android.os.Handler refreshTimer=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable refreshTick=new Runnable(){
        @Override public void run(){
            if(client!=null && lineup!=null){
                long now=System.currentTimeMillis();
                if(!busy && now>=nextRefreshAttempt && !LineupCache.fresh(getApplicationContext()))
                    refreshChannels();
                if(now>=nextGuideAttempt && !guide.isFresh(getApplicationContext()))
                    loadGuide(false);
            }
            refreshTimer.postDelayed(this,15*60*1000L);
        }
    };''')
edit('''        if(saved!=null) connect(preferences.getString("server",BuildConfig.DEFAULT_SERVER),saved.user,saved.password,true);
        else showLogin("");''',
'''        if(saved!=null){
            final String server=preferences.getString("server",BuildConfig.DEFAULT_SERVER);
            TextView loading=text("Opening StreamNova TV…",23,WHITE,true);
            loading.setBackgroundColor(BG);
            loading.setGravity(Gravity.CENTER);
            setContentView(loading);
            io.execute(()->{
                try {
                    String identity=LineupCache.identity(server,saved.user,saved.password);
                    Models.Lineup cached=LineupCache.load(getApplicationContext(),identity);
                    if(cached!=null){
                        guide.restore(getApplicationContext());
                        runOnUiThread(()->{
                            client=new XtreamClient(server,saved.user,saved.password);
                            lineup=cached;cacheIdentity=identity;selectedCategory="ALL";
                            showHome();
                            setStatus("Saved lineup ready • "+cached.channels.size()+" channels • updates every 4 hours");
                            if(!LineupCache.fresh(getApplicationContext()))refreshChannels();
                            if(!guide.isFresh(getApplicationContext()))loadGuide(false);
                        });
                    }else runOnUiThread(()->connect(server,saved.user,saved.password,true));
                }catch(Exception e){
                    runOnUiThread(()->connect(server,saved.user,saved.password,true));
                }
            });
        } else showLogin("");''')

edit('''                Models.Lineup newLineup=newClient.load(stage->
                        runOnUiThread(()->{if(attempt==connectAttempt)progress.setText(stage);}));''',
'''                Models.Lineup newLineup=newClient.load(stage->
                        runOnUiThread(()->{if(attempt==connectAttempt)progress.setText(stage);}));
                String identity=LineupCache.identity(server,username,password);
                try{LineupCache.save(getApplicationContext(),identity,newLineup);}
                catch(Exception ignored){}''')
edit('''                        client=newClient;lineup=newLineup;selectedCategory="ALL";
                        showHome();loadGuide(false);''',
'''                        client=newClient;lineup=newLineup;cacheIdentity=identity;selectedCategory="ALL";
                        nextRefreshAttempt=System.currentTimeMillis()+LineupCache.REFRESH_MS;
                        showHome();loadGuide(false);''')
edit('''            vault.clear();client=null;lineup=null;showLogin("");''',
'''            vault.clear();LineupCache.clear(getApplicationContext());
            client=null;lineup=null;cacheIdentity="";showLogin("");''')
edit('''        intent.putExtra("url",client.liveUrl(channel,lineup.streamExtension));
        intent.putExtra("channel",channel.name);startActivity(intent);''',
'''        String first="m3u8".equals(lineup.streamExtension)?"m3u8":"ts";
        String second="ts".equals(first)?"m3u8":"ts";
        intent.putExtra("url_ts",client.liveUrl(channel,first));
        intent.putExtra("url_hls",client.liveUrl(channel,second));
        if(lineup.playbackServer!=null && !lineup.playbackServer.isEmpty()){
            intent.putExtra("url_alt_ts",client.liveUrlAt(channel,first,lineup.playbackServer));
            intent.putExtra("url_alt_hls",client.liveUrlAt(channel,second,lineup.playbackServer));
        }
        intent.putExtra("channel",channel.name);startActivity(intent);''')
edit('''        busy=true;setStatus("Refreshing channel list and temporary NFL/PPV streams…");''',
'''        busy=true;
        nextRefreshAttempt=System.currentTimeMillis()+30*60*1000L;
        setStatus("Refreshing channel list and temporary NFL/PPV streams…");''')
edit('''                Models.Lineup updated=client.load();
                runOnUiThread(()->{''',
'''                Models.Lineup updated=client.load();
                try{LineupCache.save(getApplicationContext(),cacheIdentity,updated);}
                catch(Exception ignored){}
                runOnUiThread(()->{''')
edit('''                    lineup=updated;busy=false;selectedCategory=old;
                    showHome();setStatus(updated.channels.size()+" channels refreshed. Temporary events are up to date with the provider API.");
                    loadGuide(false);''',
'''                    lineup=updated;busy=false;selectedCategory=old;channelPage=0;
                    nextRefreshAttempt=System.currentTimeMillis()+LineupCache.REFRESH_MS;
                    showHome();
                    setStatus(updated.channels.size()+" channels refreshed • saved for next launch.");
                    if(!guide.isFresh(getApplicationContext()))loadGuide(false);''')
edit('''        setStatus("Loading programme information…");''',
'''        nextGuideAttempt=System.currentTimeMillis()+30*60*1000L;
        setStatus(guide.isFresh(getApplicationContext())?"Reading saved TV guide…":
                "Updating programme information…");''')
edit('''                    if(lineup!=null)renderChannels();
                    setStatus("TV guide loaded • "+snapshot.size()+" live streams • EPG updates independently");''',
'''                    if(lineup!=null)renderChannels();
                    nextGuideAttempt=System.currentTimeMillis()+LineupCache.REFRESH_MS;
                    setStatus("TV guide ready • saved programme schedule • refreshes every 4 hours");''')
edit('''    @Override protected void onDestroy() { io.shutdownNow();super.onDestroy(); }''',
'''    @Override protected void onResume(){
        super.onResume();
        refreshTimer.removeCallbacks(refreshTick);
        refreshTimer.postDelayed(refreshTick,15*60*1000L);
    }
    @Override protected void onPause(){
        refreshTimer.removeCallbacks(refreshTick);
        super.onPause();
    }
    @Override protected void onDestroy() {
        refreshTimer.removeCallbacks(refreshTick);
        io.shutdownNow();super.onDestroy();
    }''')
main.write_text(s)

models=base/"app/src/main/java/net/streamnova/tv/Models.java"
m=models.read_text()
if m.count('String streamExtension = "ts";')!=1:raise RuntimeError("Missing stream extension in Models")
models.write_text(m.replace('String streamExtension = "ts";','String streamExtension = "ts";\n        String playbackServer = "";'))

api=base/"app/src/main/java/net/streamnova/tv/XtreamClient.java"
a=api.read_text()
anchor='''        Models.Lineup result=new Models.Lineup();'''
if a.count(anchor)!=1:raise RuntimeError("Missing lineup creation")
a=a.replace(anchor,'''        Models.Lineup result=new Models.Lineup();
        // Some Xtream providers serve API traffic and video from different hosts/ports.
        JSONObject serverInfo=profile.optJSONObject("server_info");
        if(serverInfo!=null){
            String host=serverInfo.optString("url","").trim();
            String protocol=serverInfo.optString("server_protocol","http").toLowerCase(java.util.Locale.US);
            if(!"https".equals(protocol))protocol="http";
            if(host.startsWith("http://")||host.startsWith("https://")){
                try{
                    java.net.URL parsed=new java.net.URL(host);
                    protocol=parsed.getProtocol();
                    host=parsed.getHost();
                }catch(Exception ignored){host="";}
            }
            int port=serverInfo.optInt("port",0);
            if("https".equals(protocol))port=serverInfo.optInt("https_port",port);
            if(host.matches("[a-zA-Z0-9.-]+") && port>=0 && port<=65535)
                result.playbackServer=protocol+"://"+host+
                    (port>0 && port!=80 && port!=443?":"+port:"");
        }''',1)
anchor='''    String liveUrl(Models.Channel channel, String format) {'''
if a.count(anchor)!=1:raise RuntimeError("Missing liveUrl in Xtream client")
a=a.replace(anchor,'''    String liveUrlAt(Models.Channel channel,String format,String playbackServer) {
        String ext="m3u8".equals(format)?"m3u8":"ts";
        if(playbackServer==null || !playbackServer.matches("https?://[a-zA-Z0-9.-]+(?::[0-9]{1,5})?"))
            return liveUrl(channel,format);
        return playbackServer+"/live/"+enc(username).replace("+","%20")+"/"+
                enc(password).replace("+","%20")+"/"+enc(channel.id)+"."+ext;
    }

'''+anchor)
api.write_text(a)

gradle=base/"app/build.gradle"
v=gradle.read_text()
if "versionCode 4" not in v:raise RuntimeError("Expected v0.4 version")
gradle.write_text(v.replace("versionCode 4","versionCode 5").replace("versionName '0.4.0-test'","versionName '0.5.0-test'"))
print("v0.5 caching, four-hour refresh and alternate Xtream playback hosts applied.")
