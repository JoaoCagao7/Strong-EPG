package net.streamnova.tv;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** TV-first, remote-operated live channel browser. */
public final class MainActivity extends Activity {
    private static final int BG=0xff09090c, PANEL=0xff1d1d22,
            WHITE=Color.WHITE, MUTED=0xffbabac3;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final GuideRepository guide=new GuideRepository();
    private CredentialVault vault;
    private SharedPreferences preferences;
    private XtreamClient client;
    private Models.Lineup lineup;
    private String selectedCategory="ALL";
    private TextView status, channelHeading;
    private LinearLayout categoryColumn;
    private boolean busy=false;

    private int connectAttempt=0;
    private CategorySettings categorySettings;
    private String categorySettingsIdentity="";
    private CategorySettings categories() {
        if(categorySettings==null || !cacheIdentity.equals(categorySettingsIdentity)){
            categorySettings=new CategorySettings(this,cacheIdentity);
            categorySettingsIdentity=cacheIdentity;
        }
        return categorySettings;
    }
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
    };
    private androidx.recyclerview.widget.RecyclerView channelList;
    private ChannelRows channelRows;
    private final Map<String,Button> categoryButtons=new HashMap<>();
    private final Map<String,String> categoryNames=new HashMap<>();

    @Override protected void attachBaseContext(android.content.Context base){
        android.content.res.Configuration source=base.getResources().getConfiguration();
        // Some TV boxes report a desktop-sized workspace at 1080p. Bound the
        // layout width while keeping the user's font scale and larger display settings.
        if(source.screenWidthDp>1040 && source.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){
            android.content.res.Configuration tv=new android.content.res.Configuration(source);
            float factor=source.screenWidthDp/960f;
            tv.densityDpi=Math.round(source.densityDpi*factor);
            tv.screenWidthDp=960;tv.screenHeightDp=Math.round(source.screenHeightDp/factor);
            tv.smallestScreenWidthDp=Math.min(tv.screenWidthDp,tv.screenHeightDp);
            base=base.createConfigurationContext(tv);
        }
        super.attachBaseContext(base);
    }

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);Diagnostics.install(this);
        TvPerformance.begin();
        applyPerformance();
        if(savedInstanceState!=null){
            restoreKey=savedInstanceState.getString("media_key","");
            restoringAccount=savedInstanceState.getString("media_owner","");
        }
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        vault=new CredentialVault(this);
        preferences=getSharedPreferences("tv_settings",MODE_PRIVATE);
        CredentialVault.Credentials saved=vault.load();
        if(saved!=null){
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

                        runOnUiThread(()->{
                            client=new XtreamClient(this,server,saved.user,saved.password);
                            lineup=cached;cacheIdentity=identity;selectedCategory="ALL";
                            initialPage(true);

                            if(!LineupCache.fresh(getApplicationContext()))refreshChannels();
                            loadGuide(false);
                        });
                    }else runOnUiThread(()->connect(server,saved.user,saved.password,true));
                }catch(Exception e){
                    runOnUiThread(()->connect(server,saved.user,saved.password,true));
                }
            });
        } else showLogin("");
    }

    private int dp(int value) { return (int)(value*getResources().getDisplayMetrics().density+0.5f); }

    private GradientDrawable background(int colour,int radius) {
        GradientDrawable shape=new GradientDrawable();shape.setColor(colour);
        shape.setCornerRadius(dp(radius));return shape;
    }

    private TextView text(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);
        if (bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);return t;
    }

    private LinearLayout vertical() { LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);return col; }

    private LinearLayout.LayoutParams margins(int w,int h,int b) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));p.bottomMargin=dp(b);return p;
    }

    private Button button(String label,Runnable onClick) {
        Button b=new Button(this);b.setText(label);b.setTextColor(WHITE);b.setTextSize(16);
        b.setAllCaps(false);b.setMinHeight(dp(50));
        b.setPadding(dp(16),dp(7),dp(16),dp(7));
        new TvDesign(this).focus(b,PANEL);
        b.setOnClickListener(v->onClick.run());return b;
    }

    private EditText edit(String hint,boolean password) {
        EditText e=new EditText(this);
        e.setHint(hint);e.setTextColor(WHITE);e.setHintTextColor(MUTED);
        e.setTextSize(21);e.setSingleLine(true);e.setPadding(dp(18),dp(10),dp(18),dp(10));
        e.setInputType(password?InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD:
                InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_NORMAL);
        new TvDesign(this).focus(e,PANEL);
        return e;
    }

    private void showLogin(String error) {
        showLogin(error,preferences.getString("server",BuildConfig.DEFAULT_SERVER),"","");
    }
    private void showLogin(String error,String server,String oldUser,String oldPassword) {
        android.widget.FrameLayout root=new android.widget.FrameLayout(this);
        android.widget.ImageView art=new android.widget.ImageView(this);
        art.setImageResource(R.drawable.stadium);art.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        root.addView(art,-1,-1);new TvDesign(this).shade(root);
        LinearLayout form=vertical();form.setGravity(Gravity.CENTER_VERTICAL);
        form.setPadding(dp(32),dp(10),dp(32),dp(10));form.setBackgroundColor(0x8009090c);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(form);
        root.addView(scroll,dp(Math.min(440,getResources().getConfiguration().screenWidthDp/2)),-1);
        form.addView(new TvDesign(this).wordmark(23));form.addView(text("Welcome back",28,WHITE,true),margins(-1,52,4));
        status=text(error,15,0xffffb5ae,false);form.addView(status);
        EditText username=edit("Username",false);username.setText(oldUser);form.addView(username,margins(-1,50,8));
        EditText password=edit("Password",true);password.setText(oldPassword);form.addView(password,margins(-1,50,4));
        CheckBox show=new CheckBox(this);show.setText("Show password");show.setTextColor(WHITE);
        show.setOnCheckedChangeListener((v,on)->{password.setTransformationMethod(on?null:android.text.method.PasswordTransformationMethod.getInstance());password.setSelection(password.length());});
        form.addView(show,margins(-1,38,6));
        Button submit=button("Sign in",()->{
            if(username.getText().toString().trim().isEmpty()||password.length()==0){showError("Enter your username and password.");return;}
            connect(server,username.getText().toString().trim(),password.getText().toString(),false);
        });new TvDesign(this).focus(submit,0xffb40d2b);form.addView(submit,margins(-1,50,0));setContentView(root);username.requestFocus();
    }

    private void showError(String message) { if(status!=null)status.setText(message); }

    private void connect(String server,String username,String password,boolean saved) {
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
                XtreamClient newClient=new XtreamClient(this,server,username,password);
                Models.Lineup newLineup=newClient.load(stage->
                        runOnUiThread(()->{if(attempt==connectAttempt)progress.setText(stage);}));
                String identity=LineupCache.identity(server,username,password);
                try{LineupCache.save(getApplicationContext(),identity,newLineup);}
                catch(Exception ignored){}
                runOnUiThread(()->{
                    if(attempt!=connectAttempt)return;
                    connectAttempt++;
                    try {
                        if(!saved)vault.save(username,password);
                        preferences.edit().putString("server",server).apply();
                        client=newClient;lineup=newLineup;cacheIdentity=identity;selectedCategory="ALL";
                        nextRefreshAttempt=System.currentTimeMillis()+LineupCache.REFRESH_MS;
                        initialPage(saved);loadGuide(false);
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

    private enum Screen { HOME,LIVE,GUIDE,SPORTS,MOVIES,SERIES,SEARCH,SETTINGS }
    private Screen screen=Screen.HOME;
    PreviewGuide grid;
    private String lastChannel="";
    private static final int PREVIEW_PLAYER=731;
    static java.lang.ref.WeakReference<MainActivity> playerHost=new java.lang.ref.WeakReference<>(null);

    private void applyPerformance(){
        PerformancePolicy policy=TvPerformance.configure(this);
        guide.configure(policy);
    }
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        if(level<TRIM_MEMORY_RUNNING_LOW)return;
        TvPerformance.trim();
        guide.trim();
        if(level!=TRIM_MEMORY_UI_HIDDEN||TvPerformance.current()==PerformancePolicy.LIGHT){
            if(movies!=null)movies.release();
            if(series!=null)series.release();
        }
    }
    @Override public void onLowMemory(){
        super.onLowMemory();
        onTrimMemory(TRIM_MEMORY_COMPLETE);
    }

    private void showHome(){
        screen=Screen.HOME;grid=null;
        List<Models.Channel> fav=new ArrayList<>(),recent=new ArrayList<>();
        Set<String> restricted=new HashSet<>();
        CategorySettings prefs=categories();
        Set<String> saved=favourites();
        Map<String,Models.Channel> remembered=new HashMap<>();
        String historyValue=preferences.getString("recent_"+cacheIdentity,"");
        String[] history=historyValue.isEmpty()?new String[0]:historyValue.split(",");
        Set<String> ids=new HashSet<>(java.util.Arrays.asList(history));
        if(!saved.isEmpty()||!ids.isEmpty()){
            for(Models.Category cat:lineup.categories)if(Discovery.adult(cat.name))restricted.add(cat.id);
            for(Models.Channel c:lineup.channels){
                if(!saved.contains(c.id)&&!ids.contains(c.id))continue;
                if(prefs.hidden(c.categoryId)||restricted.contains(c.categoryId)
                        ||Discovery.adult(c.name)||Discovery.adult(guide.nowText(c)))continue;
                if(saved.contains(c.id)&&fav.size()<24)fav.add(c);
                if(ids.contains(c.id))remembered.put(c.id,c);
            }
            for(String id:history)if(remembered.containsKey(id))recent.add(remembered.get(id));
        }
        PreviewHome home=new PreviewHome(this);
        mount(home.build(fav,recent,guide,()->navigate(Screen.GUIDE),()->{selectedCategory="ALL";showLive();},()->navigate(Screen.SPORTS),
                (ch,list)->playFrom(ch,list)));
        status=home.progress;setStatus(guideStatus);
        home.progress.post(TvPerformance::ready);
    }
    LibraryPage library;
    private Catalogue movies,series;
    private String catalogueAccount="",playingKey="",restoreKey="";
    private boolean restoreAuto;
    Catalogue catalogue(boolean movie){
        if(!catalogueAccount.equals(cacheIdentity)||movies==null){
            catalogueAccount=cacheIdentity;
            movies=new Catalogue(getCacheDir(),cacheIdentity,true);
            series=new Catalogue(getCacheDir(),cacheIdentity,false);
        }
        return movie?movies:series;
    }
    private void clearCatalogues(){
        catalogue(true).invalidate();catalogue(false).invalidate();movies=series=null;
    }
    void markMedia(LibraryPage.Entry e){playingKey=e.key();}
    void openMedia(String key,boolean autoplay){
        if(lineup==null){restoreKey=key;restoreAuto=autoplay;return;}
        navigate(key.startsWith("Movie/")?Screen.MOVIES:Screen.SERIES);
        library.openSaved(key.substring(key.indexOf('/')+1),autoplay);
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        if(!playingKey.isEmpty()&&library!=null){
            out.putString("media_key",playingKey);out.putString("media_owner",cacheIdentity);
        }
    }
    private String restoringAccount="";
    private void initialPage(boolean existingLogin){
        // The 1.6 channel stars were device-wide. Only the previously signed-in
        // playlist can claim them, once, before switching to per-playlist storage.
        if(preferences.contains("favourites")){
            SharedPreferences.Editor edit=preferences.edit();
            if(existingLogin&&!preferences.contains(favouriteKey()))
                edit.putStringSet(favouriteKey(),new HashSet<>(preferences.getStringSet("favourites",Collections.emptySet())));
            if(!existingLogin)edit.putStringSet("legacy_unassigned_stars",new HashSet<>(preferences.getStringSet("favourites",Collections.emptySet())));
            edit.remove("favourites").apply();
        }
        if(foreground)GuideReminders.activate(this,watchAccount());
        if(!restoreKey.isEmpty()&&cacheIdentity.equals(restoringAccount)){
            String key=restoreKey;restoreKey="";openMedia(key,restoreAuto);
        }else showHome();
    }
    private SportPage sportsPage;
    private List<Models.Channel> tuneList=java.util.Collections.emptyList(), liveSelection=tuneList;
    private static final String[] sections={"Home","Live TV","TV guide","Sports","Movies","Series","Search","Settings"};
    private View activeTab;
    void focusActiveTab(){if(activeTab!=null)activeTab.requestFocus();}
    private NavigationRail rail;
    private LivePanel livePanel;
    boolean inForeground(){return foreground;}
    void openLive(Models.Channel channel){
        List<Models.Channel> source=liveSelection.contains(channel)?liveSelection:multiChannels("ALL");
        playFrom(channel,source);
    }
    private void mount(View body){
        if(livePanel!=null&&screen!=Screen.LIVE){livePanel.close();livePanel=null;}
        FrameLayout shell=new FrameLayout(this){
            @Override public void requestChildFocus(View child,View focused){
                super.requestChildFocus(child,focused);
                if(child==body&&rail!=null)rail.track(null,focused);
            }
        };shell.setBackgroundColor(TvDesign.INK);
        FrameLayout.LayoutParams area=new FrameLayout.LayoutParams(-1,-1);area.leftMargin=dp(54);shell.addView(body,area);
        if(screen!=Screen.GUIDE&&screen!=Screen.SPORTS&&preferences.getBoolean("clock",true)){
            TextClock clock=new TextClock(this);clock.setTextSize(14);clock.setTextColor(WHITE);
            clock.setShadowLayer(5,1,2,Color.BLACK);clock.setFormat12Hour("h:mm a");clock.setFormat24Hour("HH:mm");
            clock.setGravity(Gravity.CENTER);FrameLayout.LayoutParams position=new FrameLayout.LayoutParams(dp(94),dp(36),Gravity.RIGHT);
            position.rightMargin=dp(10);shell.addView(clock,position);
        }
        rail=new NavigationRail(this,body,sections,screen.ordinal(),index->{
            if(index<sections.length){navigate(Screen.values()[index]);return;}
            new android.app.AlertDialog.Builder(this).setTitle("My favourites")
                .setItems(new String[]{"Favourite channels","Favourite movies","Favourite series"},(d,i)->{
                    if(i==0){selectedCategory="FAV";navigate(Screen.LIVE);}
                    else{navigate(i==1?Screen.MOVIES:Screen.SERIES);library.showFavourites();}
                }).show();
        });
        activeTab=rail.active;shell.addView(rail,dp(54),-1);
        setContentView(shell);
    }
    private void navigate(Screen to){
        pendingMatch=null;
        if(to!=Screen.SPORTS)sportsPage=null;
        if(library!=null){library.close();library=null;}grid=null;playingKey="";
        switch(to){
            case HOME:showHome();break;
            case LIVE:showLive();break;
            case GUIDE:showGrid();break;
            case SETTINGS:settings(0);break;
            case SPORTS:showSports();break;
            default:
                screen=to;List<Models.Channel> available=new ArrayList<>();
                if(to==Screen.SEARCH){
                    CategorySettings visibility=categories();
                    for(Models.Channel c:lineup.channels)if(!visibility.hidden(c.categoryId))available.add(c);
                }
                library=new LibraryPage(this,client,available,guide,ch->playFrom(ch,available));
                mount(library.open(sections[to.ordinal()]));
        }
    }
    private final java.util.concurrent.ExecutorService sportsWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private java.util.concurrent.Future<?> sportsTask;
    private long sportsGeneration,openStarted;
    private SportPage.Index sportsIndex;
    private Models.Channel pendingMatch;
    private boolean rebuildRequested;
    private void invalidateSports(){
        sportsGeneration++;
        if(sportsTask!=null)sportsTask.cancel(true);
        sportsTask=null;sportsIndex=null;sportsPage=null;pendingMatch=null;rebuildRequested=false;
    }
    private void showSports(){openSports(null);}
    private void openSports(Models.Channel selected){
        screen=Screen.SPORTS;grid=null;pendingMatch=selected;
        openStarted=android.os.SystemClock.elapsedRealtime();
        if(sportsIndex!=null){displaySports(sportsIndex,"memory");return;}
        mount(new TvDesign(this).label("   Loading sports…",19,WHITE,true));
        prepareSports(false);
    }
    private void displaySports(SportPage.Index index,String source){
        SportPage.Sport sport=sportsPage==null?SportPage.Sport.ALL:sportsPage.selected;
        String league=sportsPage==null?"All soccer":sportsPage.subleague;
        if(sportsPage==null||sportsPage.index!=index||!sportsPage.root.isAttachedToWindow()){
            sportsPage=new SportPage(this,index,ch->playFrom(ch,index.channels),sport,league);
            mount(sportsPage.root);
        }
        if(openStarted!=0){
            long start=openStarted;openStarted=0;
            sportsPage.root.post(()->android.util.Log.i("StreamNovaSports","open "+source+" ms="+(android.os.SystemClock.elapsedRealtime()-start)));
        }
        if(pendingMatch!=null){
            long now=System.currentTimeMillis();
            for(SportPage.Event event:index.events)if(event.start<=now&&event.end>now&&event.feeds.contains(pendingMatch)){
                sportsPage.choose(event);pendingMatch=null;break;
            }
        }
    }
    private void prepareSports(boolean refresh){
        if(lineup==null||isDestroyed())return;
        if(sportsTask!=null){if(refresh)rebuildRequested=true;return;}
        if(!refresh&&sportsIndex!=null)return;
        Models.Lineup source=lineup;
        String account=cacheIdentity;
        long generation=sportsGeneration;
        Set<String> hidden=new HashSet<>();
        for(Models.Category cat:source.categories)if(categories().hidden(cat.id))hidden.add(cat.id);
        sportsTask=sportsWorker.submit(()->{
            try{
                long began=android.os.SystemClock.elapsedRealtime();
                SportsCache disk=new SportsCache(getApplicationContext(),account,source,hidden);
                SportPage.Index restored=refresh?null:disk.read();
                boolean guideReady=guide.hasSchedule();
                SportPage.Index index=restored!=null?restored:new SportPage.Index(source,hidden,guide);
                if(Thread.currentThread().isInterrupted())return;
                String path=restored!=null?"restore":"build";
                android.util.Log.i("StreamNovaSports",path+" ms="+(android.os.SystemClock.elapsedRealtime()-began));
                runOnUiThread(()->{
                    if(isDestroyed()||generation!=sportsGeneration||lineup!=source)return;
                    sportsIndex=index;sportsTask=null;
                    if(screen==Screen.SPORTS)displaySports(index,path);
                    if(rebuildRequested){rebuildRequested=false;prepareSports(true);}
                });
                if(restored==null&&guideReady)disk.write(index);
            }catch(RuntimeException ex){
                Diagnostics.record(MainActivity.this,"Sports",ex);
                runOnUiThread(()->{
                    if(isDestroyed()||generation!=sportsGeneration)return;
                    sportsTask=null;
                    if(rebuildRequested){rebuildRequested=false;prepareSports(true);}
                    else if(screen==Screen.SPORTS&&sportsIndex==null)
                        mount(new TvDesign(this).action("Sports unavailable  •  Retry",this::showSports));
                });
            }
        });
    }
    List<Models.Channel> broadcasts(String id){
        if(sportsPage!=null)for(SportPage.Event event:sportsPage.events){
            if(event.start>System.currentTimeMillis()||event.end<System.currentTimeMillis())continue;
            for(Models.Channel ch:event.feeds)if(ch.id.equals(id))return event.feeds;
        }
        return java.util.Collections.emptyList();
    }
    Models.Channel channelById(String id){for(Models.Channel c:lineup.channels)if(c.id.equals(id))return c;return null;}
    String stream(Models.Channel ch,String ext){return client.liveUrl(ch,ext);}
    Models.Programme programmeAt(Models.Channel channel,long time){
        if(channel==null)return null;
        List<Models.Programme> shows=guide.forChannel(channel);
        if(shows!=null)for(Models.Programme p:shows)if(p.start<=time&&p.end>time)return p;
        return null;
    }
    List<Models.Category> liveGroups(){
        List<Models.Category> groups=new ArrayList<>();CategorySettings prefs=categories();
        groups.add(new Models.Category("ALL","All channels"));groups.add(new Models.Category("FAV","★ Favourite channels"));
        for(Models.Category cat:prefs.ordered(lineup.categories,false))
            groups.add(new Models.Category(cat.id,(prefs.starred(cat.id)?"★  ":"")+prefs.name(cat)));
        return groups;
    }
    List<Models.Channel> multiChannels(String id){
        List<Models.Channel> out=new ArrayList<>();Set<String> fav=favourites();
        for(Models.Channel ch:lineup.channels)if(!categories().hidden(ch.categoryId)&&
            (id.equals("ALL")||id.equals("FAV")&&fav.contains(ch.id)||categories().contains(id,ch.categoryId)))out.add(ch);
        categories().sortMergedChannels(id,out);
        return out;
    }
    String schedule(String id){
        for(Models.Channel c:tuneList)if(c.id.equals(id)){
            String next=guide.nextText(c);return guide.nowText(c)+(next.isEmpty()?"":"    •    Next: "+next);
        }return "";
    }
    Models.Channel adjacent(String id,int direction){
        int n=tuneList.size();
        for(int i=0;i<n;i++)if(tuneList.get(i).id.equals(id)){
            for(int step=1;step<=n;step++){Models.Channel ch=tuneList.get((i+step*direction+n)%n);if(!categories().hidden(ch.categoryId))return ch;}
        }
        return null;
    }
    private void playFrom(Models.Channel ch,List<Models.Channel> source){tuneList=source;play(ch);}
    List<Models.Channel> recentChannels(String current) {
        List<Models.Channel> recent = new ArrayList<>();
        for (String id : preferences.getString("recent_"+cacheIdentity,"").split(",")) {
            if (id.isEmpty() || id.equals(current)) continue;
            Models.Channel ch = channelById(id);
            if (ch != null && !categories().hidden(ch.categoryId)) recent.add(ch);
            if (recent.size() == 10) break;
        }
        return recent;
    }
    void selectRecent(Models.Channel channel) {
        for (Models.Channel member : tuneList) if (member.id.equals(channel.id)) return;
        tuneList = multiChannels("ALL");
    }
    void remember(String id){
        lastChannel=id;
        if(livePanel!=null)livePanel.followPlayback(id);
        String key="recent_"+cacheIdentity;
        java.util.LinkedHashSet<String> history=new java.util.LinkedHashSet<>();
        history.add(id);
        for(String old:preferences.getString(key,"").split(","))if(!old.isEmpty()&&history.size()<12)history.add(old);
        preferences.edit().putLong("tuned/"+cacheIdentity+"/"+id,System.currentTimeMillis()).putString(key,android.text.TextUtils.join(",",history)).apply();
    }
    PreviewGuide makeGrid(Activity owner,String channel,PreviewHome.Watch watch,Runnable back){
        final PreviewGuide[] current=new PreviewGuide[1];
        current[0]=new PreviewGuide(owner,guide,lineup,categories(),favourites(),channel,ch->{tuneList=current[0].channels;watch.play(ch);},back);
        return current[0];
    }
    private void showGrid(){
        screen=Screen.GUIDE;
        grid=makeGrid(this,lastChannel,ch->play(ch,true),this::showHome);
        GuideReminders.activate(this, watchAccount());
        mount(grid.root);
    }
    private void repaintScreen(){
        if(screen==Screen.HOME)showHome();else if(screen==Screen.GUIDE)showGrid();else if(screen==Screen.LIVE)showLive();else if(screen==Screen.SPORTS)showSports();
    }
    @Override public void onBackPressed(){
        if(rail!=null&&rail.isAttachedToWindow()&&rail.exit())return;
        if(lineup!=null&&screen!=Screen.HOME){navigate(Screen.HOME);return;}
        super.onBackPressed();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==SearchPad.MIC&&library!=null)library.microphone(grants.length>0&&grants[0]==android.content.pm.PackageManager.PERMISSION_GRANTED);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==SearchPad.VOICE&&library!=null)library.voice(result==RESULT_OK?data:null);
        if(request==LibraryPage.EPISODE_REQUEST){
            if(library!=null)library.returnEpisode(result==RESULT_OK);
            else if(!restoreKey.isEmpty())restoreAuto=result==RESULT_OK;
        }
        if(request==PREVIEW_PLAYER&&result==RESULT_OK&&lineup!=null&&data!=null){
            String id=data.getStringExtra("tune");
            for(Models.Channel channel:lineup.channels)if(channel.id.equals(id)){play(channel);break;}
        }
    }

    private boolean guideLoading=false;
    private String guideStatus="";
    void updateVisibleChannels(){
        if(screen!=Screen.LIVE||channelList==null)return;
        for(int i=0;i<channelList.getChildCount();i++){
            androidx.recyclerview.widget.RecyclerView.ViewHolder holder=channelList.getChildViewHolder(channelList.getChildAt(i));
            if(holder instanceof ChannelRow)((ChannelRow)holder).updateListing();
        }
    }
    private void showLive(){
        if(livePanel!=null)livePanel.close();
        screen=Screen.LIVE;grid=null;
        LinearLayout main=vertical();main.setBackgroundColor(BG);main.setPadding(dp(18),dp(8),dp(18),dp(4));
        LinearLayout heading=new LinearLayout(this);main.addView(heading,-1,dp(49));
        heading.addView(text("Live TV",28,WHITE,true),dp(155),-1);
        status=text("",14,MUTED,false);heading.addView(status,new LinearLayout.LayoutParams(0,-1,1));
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout sidebar=vertical();sidebar.setPadding(0,0,dp(6),0);
        
        LinearLayout.LayoutParams sideParams=new LinearLayout.LayoutParams(dp(176),-1);
        sideParams.rightMargin=dp(7);content.addView(sidebar,sideParams);
        TextView catHeader=text("Categories",16,WHITE,true);catHeader.setPadding(dp(9),0,0,0);
        sidebar.addView(catHeader,margins(-1,36,5));
        ScrollView categoriesScroll=new ScrollView(this);categoriesScroll.setFillViewport(false);
        categoryColumn=vertical();categoriesScroll.addView(categoryColumn);
        sidebar.addView(categoriesScroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout channelArea=vertical();
        channelHeading=text("ALL CHANNELS",15,WHITE,true);
        channelHeading.setSingleLine();channelArea.addView(channelHeading,margins(-1,36,5));
        channelList=new androidx.recyclerview.widget.RecyclerView(this);
        channelList.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(this));
        channelList.setItemAnimator(null);
        channelRows=new ChannelRows();channelList.setAdapter(channelRows);
        channelArea.addView(channelList,new LinearLayout.LayoutParams(-1,0,1));
        content.addView(channelArea,new LinearLayout.LayoutParams(0,-1,1));
        int panelWidth=Math.min(490,(getResources().getConfiguration().screenWidthDp-90)*47/100);
        livePanel=new LivePanel(this,guide,panelWidth);content.addView(livePanel.root,dp(panelWidth),-1);
        main.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        mount(main);renderCategories();renderChannels();setStatus(guideStatus);
        Button selected=categoryButtons.get(selectedCategory);
        if(selected!=null)selected.requestFocus();
    }
    private void setStatus(String message){
        if(message.startsWith("EPG"))guideStatus=message;
        if(screen==Screen.SETTINGS&&settingsTab==1&&status!=null){status.setText(message);return;}
        if((screen==Screen.LIVE||screen==Screen.HOME)&&status!=null&&lineup!=null){
            boolean loading=guideLoading&&guideStatus.startsWith("EPG loading");
            status.setVisibility(loading?View.VISIBLE:View.GONE);if(loading)status.setText(guideStatus);
        }
    }

    private static final String RECENT_LIVE="streamnova:recent";
    private void renderCategories() {
        if(categoryColumn==null || lineup==null)return;
        categoryColumn.removeAllViews();
        categoryButtons.clear();
        categoryNames.clear();
        for(Models.Category group:liveGroups()){
            addCategory(group.id,group.name);
            if("FAV".equals(group.id))addCategory(RECENT_LIVE,"Recently watched");
        }
    }

    private void addCategory(String id,String name) {
        Button button=button(name,()->{
            String previous=selectedCategory;
            if(id.equals(previous))return;
            selectedCategory=id;
            updateCategoryMark(previous);updateCategoryMark(id);renderChannels();
        });
        if(!id.equals("ALL")&&!id.equals("FAV")&&!RECENT_LIVE.equals(id))button.setOnLongClickListener(v->{
            new android.app.AlertDialog.Builder(this).setTitle(name).setItems(new String[]{"Move to top","Hide category"},(d,i)->{
                CategorySettings prefs=categories();
                if(i==0){
                    List<Models.Category> visible=prefs.ordered(lineup.categories,false);
                    if(!visible.isEmpty()&&!visible.get(0).id.equals(id))
                        prefs.moveTogether(Collections.singleton(id),visible.get(0).id,lineup.categories);
                }else{
                    prefs.setHidden(id,true);if(id.equals(selectedCategory))selectedCategory="ALL";
                    invalidateSports();prepareSports(true);
                }
                renderCategories();renderChannels();
                Button target=categoryButtons.get(i==0?id:selectedCategory);if(target!=null)target.requestFocus();
            }).setNegativeButton("Cancel",null).show();return true;
        });
        button.setMinHeight(0);button.setTextSize(14);button.setSingleLine();button.setEllipsize(android.text.TextUtils.TruncateAt.END);button.setPadding(dp(9),0,dp(5),0);button.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
        categoryButtons.put(id,button);categoryNames.put(id,name);
        updateCategoryMark(id);categoryColumn.addView(button,margins(-1,39,3));
    }

    private void updateCategoryMark(String id){
        Button b=categoryButtons.get(id);
        if(b==null)return;
        b.setOnFocusChangeListener(null);new TvDesign(this).focus(b,id.equals(selectedCategory)?0xffbd1233:0);
        b.setSelected(id.equals(selectedCategory));
    }

    private CategorySettings managementPrefs;
    private List<Models.Category> managed;
    CategorySettings mediaPrefs(boolean movie){return new CategorySettings(this,cacheIdentity+(movie?"/movies":"/series"));}
    private int settingsTab;
    private void settings(int tab){settings(tab,-1);}
    private void settings(int tab,int restoreRow){
        screen=Screen.SETTINGS;settingsTab=tab;status=null;manageRequest++;
        TvDesign ui=new TvDesign(this);LinearLayout page=vertical();page.setBackgroundColor(BG);page.setPadding(dp(25),dp(8),dp(25),dp(10));
        page.addView(ui.label("Settings",28,WHITE,true),-1,dp(54));
        LinearLayout split=new LinearLayout(this);page.addView(split,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout menu=vertical();ScrollView side=new ScrollView(this);side.addView(menu);split.addView(side,dp(238),-1);
        View divider=new View(this);divider.setBackgroundColor(0xff29292d);split.addView(divider,dp(1),-1);
        LinearLayout options=vertical();options.setPadding(dp(25),0,0,dp(10));
        ScrollView detail=new ScrollView(this);detail.addView(options);split.addView(detail,new LinearLayout.LayoutParams(0,-1,1));
        String[] tabs={"Manage categories","Guide & refresh","App & updates","Account","Playback","Help","Appearance","Live TV options","Audio & subtitles","Multiview","Storage & cache","Diagnostics","Performance"};
        TextView[] links=new TextView[tabs.length];
        for(int pos:new int[]{3,6,12,7,1,4,0,2,5,8,9,10,11}){
            TextView link=ui.action(tabs[pos],()->settings(pos));links[pos]=link;
            link.setGravity(Gravity.CENTER_VERTICAL);link.setPadding(dp(14),0,0,0);
            ui.focus(link,pos==tab?0xff2b2b31:0);if(pos==tab)link.setTextColor(0xffff8997);
            menu.addView(link,margins(222,36,2));
        }
        options.addView(ui.label(tabs[tab],23,WHITE,true),-1,dp(46));
        String[] descriptions={"Choose, hide, rename and reorder categories for each library.","Update programme listings and channel information.","View the installed version and check update availability.","Manage the playlist signed in on this device.","Set how playback works with your remote.","Choose a topic for remote control tips.","Adjust the interface on this television.","Preview a channel with OK, then press OK again to watch full screen.","Set movie and series defaults. You can still switch tracks during playback.","Choose the quality of simultaneous feeds for this device.","Clear temporary files without removing your account, favourites or history.","Review device details and the last reported playback errors.","Set artwork, background loading and memory limits for this TV."};
        TextView desc=ui.label(descriptions[tab],14,MUTED,false);desc.setPadding(0,0,0,dp(15));options.addView(desc);
        if(tab==0){
            for(String kind:new String[]{"Live TV","Movie","Series"})options.addView(ui.action(kind+" categories",()->manage(kind)),margins(-1,48,6));
        }else if(tab==1){
            long time=guide.lastRefresh(this);options.addView(ui.label(time==0?"Guide has not refreshed":"Last guide refresh  •  "+java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(time)),15,MUTED,false));
            options.addView(ui.action("Refresh TV guide",()->loadGuide(true)),margins(-1,46,4));
            options.addView(ui.action("Refresh channels and events",()->{clearCatalogues();refreshChannels();}),margins(-1,46,4));
            status=ui.label(guideStatus,14,MUTED,false);options.addView(status);
        }else if(tab==2){
            options.addView(ui.label("Version "+BuildConfig.VERSION_NAME,20,WHITE,true));
            if(getPackageName().equals("net.streamnova.tv"))options.addView(ui.action("Check for updates",()->UpdateManager.check(this)),margins(-1,48,5));
            else options.addView(ui.label("Preview updates are installed with Downloader.",15,MUTED,false));
            SharedPreferences support=getSharedPreferences("support",0);
            options.addView(ui.action("Diagnostics",()->new android.app.AlertDialog.Builder(this).setTitle("Diagnostics")
                .setMessage(android.os.Build.MODEL+"  •  Android "+android.os.Build.VERSION.RELEASE+"\n"+support.getString("last","No recorded app failure")+"\n"+support.getString("player","")+"\n"+support.getString("liveStart","")+"\n"+support.getString("stalls","")+"\n"+support.getString("multiview","")).setPositiveButton("Close",null).show()),margins(-1,48,5));
        }else if(tab==5){
            String[] topics={"Live TV and rewind","Multiview","Favourites and categories","Guide and updates","Movies, series and search"};
            String[] instructions={
                "Back opens the mini guide. Press Back again to leave or double-tap Back from full screen for the previous channel. Up and Down change channels. Press OK to pause, resume or go live. The bar spans the scheduled programme. Its red section shows the recording available on this device. Press Left or Right to scan at 10×, 30× or 60×. Press Up while scanning for manual positioning. Press OK to play or Back to cancel. Without guide data, the bar spans only the recording. Changing channel clears the buffer.",
                "Press OK in live TV and choose Multiview. Choose Add channel, pick a live TV category, then a channel. Move the highlight to hear that tile. OK enlarges it and Back returns to the grid. Each feed uses a provider connection. Set Multiview quality under Playback. Automatic adjusts to the device and playback performance. Enlarging a feed removes the grid limit. Quality choices depend on the provider.",
                "Use the star beside a live channel to put it on Home. In Settings, open Manage categories and choose Live TV, Movie or Series. Choose what I see to select categories by country or search, then review and save. Hold OK on a Live TV category to hide it or move it to the top. Select multiple keeps selections across searches. Press Right for actions. Merge selected combines categories into one A–Z list. Select a merged category to edit or unmerge it. Open Hidden categories to restore one or several categories. Choose Sort for custom, alphabetical or playlist order. Select a category to rename it or move it to a position.",
                "In the guide, press OK once to preview a channel and again to watch full screen. Highlighting alone never tunes. Settings offers a manual guide refresh. StreamNova checks for updates when opened. Choose Download & install and approve the Android installation prompt. You can also check under App & updates.",
                "From Browse all, press Right for Favourites and history. Use Search in the sidebar to find a title. From a category, press Down for posters or Up for the featured title. Press OK during playback for audio, subtitles, speed and picture size. Select Episodes to switch episodes. Left and Right scan at 10×, 30× or 60×. Press OK then Up to select the timeline. Tap or hold Left or Right for manual positioning. OK confirms and Back cancels. Hold OK on a channel, movie or series for more options. Recently watched remembers movies and episodes you play on this device. Open a partially watched title to resume or start over. Search can show All, Live TV, Series or Movies."
            };
            for(int i=0;i<topics.length;i++){final int n=i;options.addView(ui.action(topics[i],()->new android.app.AlertDialog.Builder(this)
                .setTitle(topics[n]).setMessage(instructions[n]).setPositiveButton("Close",null).show()),margins(-1,46,4));}
        }else if(tab==4||tab==7||tab==9){
            if(tab!=9){
                choice(options,"Live rewind","rewind_minutes",new String[]{"Off","10 minutes","30 minutes","60 minutes"},new int[]{0,10,30,60},30);
                choice(options,"Rewind step","seek_seconds",new String[]{"5 seconds","10 seconds","30 seconds"},new int[]{5,10,30},10);
            }
            if(tab==4){
                toggleSetting(options,"Auto-play next episode","autoplay",true);
                toggleSetting(options,"Resume playback","resume_enabled",true);
                choice(options,"Picture size","picture_mode",new String[]{"Fit","Zoom","Stretch"},null,0);
            }
            if(tab!=7)choice(options,"Multiview quality","multiview_quality",GridPolicy.NAMES,null,0);
            options.addView(ui.label(tab==9?"Automatic adapts to available resources. Full screen removes the grid limit.":"Live rewind uses up to 512 MB. Changing channels clears the buffer.",14,MUTED,false));
        }else if(tab==6){
            toggleSetting(options,"Reduce motion","reduce_motion",TvPerformance.current()==PerformancePolicy.LIGHT);
            toggleSetting(options,"Show clock","clock",true);
        }else if(tab==8){
            choice(options,"Preferred audio",PlaybackTools.AUDIO,PlaybackTools.AUDIO_LABELS,null,0);
            choice(options,"Default subtitles",PlaybackTools.TEXT,PlaybackTools.TEXT_LABELS,null,0);
            toggleSetting(options,"Remember audio per movie or episode",PlaybackTools.REMEMBER,true);
            choice(options,"Subtitle size","caption_size",new String[]{"Small","Medium","Large","Extra large"},null,1);
            choice(options,"Subtitle appearance","caption_theme",new String[]{"White outline","White on black","Yellow outline"},null,0);
        }else if(tab==10){
            options.addView(ui.action("Clear artwork  •  "+ChannelArt.bytes()/1024+" KB",()->{ChannelArt.clear(this);settings(10);}),margins(-1,46,6));
            options.addView(ui.action("Clear movie and series cache",()->new android.app.AlertDialog.Builder(this)
                .setTitle("Clear catalogues?").setMessage("Movies and series will download again the next time you open them.")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,i)->{clearCatalogues();Toast.makeText(this,"Catalogues cleared",Toast.LENGTH_SHORT).show();}).show()),margins(-1,46,6));
        }else if(tab==12){
            choice(options,"Performance mode",PerformancePolicy.KEY,PerformancePolicy.LABELS,null,0);
            options.addView(ui.label(TvPerformance.status(),15,WHITE,false),margins(-1,-2,12));
            options.addView(ui.label("Automatic uses your device’s capabilities. Low memory may limit your choice. Full-screen resolution stays unrestricted.",14,MUTED,false),margins(-1,-2,12));
        }else if(tab==11){
            SharedPreferences support=getSharedPreferences("support",0);
            for(String line:new String[]{android.os.Build.MODEL+"  •  Android "+android.os.Build.VERSION.RELEASE,"StreamNova "+BuildConfig.VERSION_NAME,
                    support.getString("last","No recorded app failure"),support.getString("player",""),support.getString("liveStart",""),support.getString("stalls",""),support.getString("multiview","")})
                if(!line.isEmpty())options.addView(ui.label(line,16,WHITE,false),margins(-1,-2,12));
        }else{
            CredentialVault.Credentials account=vault.load();if(account!=null)options.addView(ui.label(account.user,17,WHITE,true));
            options.addView(ui.action("Sign out",()->{if(busy||guideLoading){android.widget.Toast.makeText(this,"A refresh is finishing. Try again shortly.",0).show();return;}
                ChannelArt.clear(this);clearCatalogues();GuideReminders.stop();invalidateSports();guide.clearMemory();vault.clear();LineupCache.clear(this);lastChannel="";liveSelection=Collections.emptyList();client=null;lineup=null;sportsPage=null;tuneList=Collections.emptyList();cacheIdentity="";status=null;showLogin("");}),margins(-1,46,4));
        }
        mount(page);links[tab].requestFocus();
        // Moving between the two columns should not jump to an unrelated row.
        links[tab].setOnKeyListener((v,k,e)->{
            if(k!=android.view.KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            if(e.getAction()==android.view.KeyEvent.ACTION_DOWN)options.requestFocus(View.FOCUS_DOWN);
            return true;
        });
        for(int i=0;i<options.getChildCount();i++){
            View option=options.getChildAt(i);
            if(!option.isFocusable())continue;
            option.setOnKeyListener((v,k,e)->{
                if(k!=android.view.KeyEvent.KEYCODE_DPAD_LEFT)return false;
                if(e.getAction()==android.view.KeyEvent.ACTION_DOWN)links[tab].requestFocus();
                return true;
            });
        }
        if(restoreRow>=0&&restoreRow<options.getChildCount()){
            View restored=options.getChildAt(restoreRow);
            restored.setFocusableInTouchMode(true);restored.requestFocus();
        }
    }
    private void toggleSetting(LinearLayout options,String title,String key,boolean initial){
        TvDesign ui=new TvDesign(this);
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(12),0,dp(12),0);
        ui.focus(row,0xff141418);row.addView(ui.label(title,16,WHITE,true),new LinearLayout.LayoutParams(0,-1,1));
        int index=options.getChildCount();
        Switch state=new Switch(this);state.setChecked(preferences.getBoolean(key,initial));state.setClickable(false);state.setFocusable(false);
        state.setTrackTintList(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{0xffed1e41,0xff55555e}));
        state.setThumbTintList(android.content.res.ColorStateList.valueOf(WHITE));row.addView(state);
        row.setContentDescription(title+(state.isChecked()?", on":", off"));
        row.setOnClickListener(v->{state.toggle();preferences.edit().putBoolean(key,state.isChecked()).apply();
            row.setContentDescription(title+(state.isChecked()?", on":", off"));if(settingsTab==6)settings(6,index);});
        options.addView(row,margins(-1,46,4));
    }
    private void choice(LinearLayout options,String title,String key,String[] names,int[] values,int initial){
        TvDesign ui=new TvDesign(this);
        int current=preferences.getInt(key,initial),position=0;
        for(int i=0;i<names.length;i++)if(current==(values==null?i:values[i]))position=i;
        final int checked=position;
        final int currentTab=settingsTab, rowIndex=options.getChildCount();
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(12),0,dp(12),0);
        ui.focus(row,0xff141418);row.setContentDescription(title+"   •   "+names[checked]);
        row.addView(ui.label(title,16,WHITE,true),new LinearLayout.LayoutParams(0,-1,1));
        row.addView(ui.label(names[checked]+"     ›",15,TvDesign.MIST,false));
        row.setOnClickListener(v->new android.app.AlertDialog.Builder(this).setTitle(title)
            .setSingleChoiceItems(names,checked,(d,i)->{preferences.edit().putInt(key,values==null?i:values[i]).apply();if(PerformancePolicy.KEY.equals(key))applyPerformance();d.dismiss();settings(currentTab,rowIndex);}).show());
        options.addView(row,margins(-1,46,4));
    }
    private int manageRequest;
    private void manage(String kind){
        final int request=++manageRequest;
        if(kind.equals("Live TV")){managementPrefs=categories();managed=lineup.categories;showManageCategories();return;}
        boolean movie=kind.equals("Movie");final XtreamClient source=client;
        mediaWorker.execute(()->{
            try{List<Models.Category> groups=source.mediaGroups(movie);runOnUiThread(()->{
                if(!isDestroyed()&&request==manageRequest&&source==client&&screen==Screen.SETTINGS&&settingsTab==0){managementPrefs=mediaPrefs(movie);managed=groups;showManageCategories();}
            });}catch(Exception e){runOnUiThread(()->android.widget.Toast.makeText(this,"Categories unavailable",0).show());}
        });
    }
    private final ExecutorService mediaWorker=Executors.newSingleThreadExecutor();
    private void showManageCategories() {
        if(lineup==null)return;
        new BulkCategories(this,managementPrefs,managed,this::manageCategory,this::changedCategories).show();
    }

    private void manageCategory(Models.Category category) {
        CategorySettings prefs=managementPrefs;
        String[] actions={
            "Rename category",
            prefs.starred(category.id)?"Remove from favourite categories":"★ Add to favourite categories",
            prefs.hidden(category.id)?"Show category":"Hide category",
            "Move up",
            "Move down",
            "Restore original name",
            "Move to position…"
        };
        boolean merged=prefs.isMerged(category.id);
        List<String> choices=new ArrayList<>();
        if(merged){
            choices.add("Edit merged category");choices.add("Unmerge category");
        }
        Collections.addAll(choices,actions);
        new android.app.AlertDialog.Builder(this)
            .setTitle(prefs.name(category))
            .setItems(choices.toArray(new String[0]),(dialog,index)->{
                if(merged&&index==0){editMerge(prefs,category);return;}
                if(merged&&index==1){
                    new android.app.AlertDialog.Builder(this).setTitle("Unmerge category?")
                        .setMessage("The source categories will return with their saved names and preferences.")
                        .setPositiveButton("Unmerge",(d,w)->{prefs.unmerge(category.id);changedCategories();})
                        .setNegativeButton("Cancel",(d,w)->showManageCategories()).show();return;
                }
                int action=merged?index-2:index;
                if(action==0){
                    EditText input=edit("Category name",false);
                    input.setText(prefs.name(category));
                    input.selectAll();
                    new android.app.AlertDialog.Builder(this)
                        .setTitle("Rename category")
                        .setView(input)
                        .setPositiveButton("Save",(d,w)->{
                            prefs.rename(category.id,input.getText().toString());
                            changedCategories();
                        })
                        .setNegativeButton("Cancel",(d,w)->showManageCategories()).show();
                }else{
                    if(action==1)prefs.setStarred(category.id,!prefs.starred(category.id));
                    else if(action==2)prefs.setHidden(category.id,!prefs.hidden(category.id));
                    else if(action==3)prefs.move(category.id,-1,managed);
                    else if(action==4)prefs.move(category.id,1,managed);
                    else if(action==5)prefs.resetName(category.id);
                    else if(action==6){
                        List<Models.Category> targets=prefs.customSection(category.id,managed);
                        String[] labels=new String[targets.size()];
                        int current=0;
                        for(int i=0;i<labels.length;i++){
                            Models.Category c=targets.get(i);labels[i]=(i+1)+". "+prefs.name(c);
                            if(c.id.equals(category.id))current=i;
                        }
                        new android.app.AlertDialog.Builder(this).setTitle("Move "+prefs.name(category)+" to position")
                            .setSingleChoiceItems(labels,current,(d,i)->{
                                d.dismiss();prefs.place(category.id,targets.get(i).id,managed);changedCategories();
                            }).setNegativeButton("Back",(d,w)->showManageCategories()).show();
                        return;
                    }
                    changedCategories();
                }
            }).setNegativeButton("Back",(dialog,which)->showManageCategories()).show();
    }

    private void editMerge(CategorySettings prefs,Models.Category group){
        Set<String> members=prefs.members(group.id);
        List<Models.Category> choices=new ArrayList<>();
        for(Models.Category c:managed)if(members.contains(c.id)||(!prefs.hidden(c.id)&&prefs.groupFor(c.id).equals(c.id)))choices.add(c);
        String[] labels=new String[choices.size()];boolean[] checked=new boolean[choices.size()];
        for(int i=0;i<labels.length;i++){Models.Category c=choices.get(i);labels[i]=prefs.name(c);checked[i]=members.contains(c.id);}
        android.app.AlertDialog picker=new android.app.AlertDialog.Builder(this)
            .setTitle("Edit merged category").setMultiChoiceItems(labels,checked,(d,i,on)->{
                String id=choices.get(i).id;if(on)members.add(id);else members.remove(id);
                ((android.app.AlertDialog)d).getButton(-1).setEnabled(members.size()>=2);
            }).setPositiveButton("Save",(d,w)->{prefs.changeMembers(group.id,members);changedCategories();})
            .setNegativeButton("Cancel",(d,w)->showManageCategories()).create();
        picker.show();
    }

    private void changedCategories(){
        if(managementPrefs==categories()){
            selectedCategory=categories().groupFor(selectedCategory);
            if(selectedCategory.startsWith("merged:")&&!categories().isMerged(selectedCategory))selectedCategory="ALL";
            invalidateSports();prepareSports(true);
        }
        if(!"ALL".equals(selectedCategory) && !"FAV".equals(selectedCategory)
            && categories().hidden(selectedCategory))selectedCategory="ALL";


        showManageCategories();
    }

    private String favouriteKey(){return "favourites/"+cacheIdentity;}
    private Set<String> favourites() {
        return new HashSet<>(preferences.getStringSet(favouriteKey(),Collections.emptySet()));
    }

    private void renderChannels() {
        if(channelList==null||lineup==null)return;
        if(RECENT_LIVE.equals(selectedCategory)){
            Set<String> excluded=new HashSet<>();
            for(Models.Category cat:lineup.categories)if(Discovery.adult(cat.name))excluded.add(cat.id);
            liveSelection=new ArrayList<>();
            for(Models.Channel ch:recentChannels(""))
                if(!excluded.contains(ch.categoryId)&&!Discovery.adult(ch.name)&&!Discovery.adult(guide.nowText(ch)))liveSelection.add(ch);
        }else liveSelection=multiChannels(selectedCategory);
        livePanel.highlight(liveSelection.isEmpty()?null:liveSelection.get(0));
        String heading=RECENT_LIVE.equals(selectedCategory)?"RECENTLY WATCHED":"ALL".equals(selectedCategory)?"ALL CHANNELS":
                "FAV".equals(selectedCategory)?"FAVOURITES":selectedCategoryName();
        channelHeading.setText(heading+"  ("+liveSelection.size()+")");
        channelRows.stars=favourites();
        channelRows.notifyDataSetChanged();
        channelList.scrollToPosition(0);
    }

    boolean isFavourite(String id){return favourites().contains(id);}
    void toggleFavourite(String id){
        Set<String> saved=favourites();
        if(!saved.add(id))saved.remove(id);
        preferences.edit().putStringSet(favouriteKey(),saved).apply();
        if(screen==Screen.HOME){showHome();return;}
        if(screen==Screen.GUIDE&&grid!=null){grid.favourites.clear();grid.favourites.addAll(saved);}
        if(screen!=Screen.LIVE||channelRows==null)return;
        channelRows.stars=saved;
        for(int i=0;i<liveSelection.size();i++)if(id.equals(liveSelection.get(i).id)){
            if("FAV".equals(selectedCategory)&&!saved.contains(id)){
                liveSelection=new ArrayList<>(liveSelection);
                liveSelection.remove(i);channelRows.notifyItemRemoved(i);
                channelHeading.setText("FAVOURITES  ("+liveSelection.size()+")");
            }else channelRows.notifyItemChanged(i);
            break;
        }
    }
    String favouriteLabel(String id){return isFavourite(id)?"Remove from favourites":"Add to favourites";}
    void channelOptions(Models.Channel channel,Runnable play){
        channelOptions(channel,play,false);
    }
    void channelOptions(Models.Channel channel,Runnable play,boolean recent){
        List<String> options=new ArrayList<>(java.util.Arrays.asList("Play",favouriteLabel(channel.id),"View in TV guide"));
        if(recent)options.add("Remove from recently watched");
        TitleMenu.show(this,channel.display,options,screen==Screen.SEARCH,(d,i)->{
                    if(i==0)play.run();
                    else if(i==1)toggleFavourite(channel.id);
                    else if(i==2){lastChannel=channel.id;navigate(Screen.GUIDE);}
                    else{
                        String key="recent_"+cacheIdentity;
                        List<String> ids=new ArrayList<>(java.util.Arrays.asList(preferences.getString(key,"").split(",")));
                        ids.remove(channel.id);preferences.edit().putString(key,android.text.TextUtils.join(",",ids)).apply();showHome();
                    }
                });
    }
    String watchAccount(){return cacheIdentity;}

    private String selectedCategoryName() {
        for(Models.Category category:categories().ordered(lineup.categories,false))
            if(category.id.equals(selectedCategory))
                return categories().name(category).toUpperCase(Locale.US);
        return "CHANNELS";
    }

    private final class ChannelRow extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
        final LinearLayout info;
        final android.widget.ImageView logo;
        final TextView name,now;final ProgressBar elapsed;
        final Button star;
        Models.Channel channel;
        ChannelRow(LinearLayout row){
            super(row);
            TvDesign ui=new TvDesign(MainActivity.this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setLayoutParams(new androidx.recyclerview.widget.RecyclerView.LayoutParams(-1,dp(57)));
            info=new LinearLayout(MainActivity.this);info.setGravity(Gravity.CENTER_VERTICAL);
            info.setPadding(dp(6),0,dp(6),0);ui.focus(info,0);info.setFocusableInTouchMode(true);
            row.addView(info,new LinearLayout.LayoutParams(0,dp(54),1));
            logo=new ImageView(MainActivity.this);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            info.addView(logo,dp(47),dp(34));
            LinearLayout lines=vertical();lines.setGravity(Gravity.CENTER_VERTICAL);lines.setPadding(dp(8),0,0,0);
            name=ui.label("",14,WHITE,true);name.setSingleLine();
            now=ui.label("",12,MUTED,false);now.setSingleLine();
            lines.addView(name,-1,dp(20));lines.addView(now,-1,dp(18));elapsed=(ProgressBar)ui.meter(0);lines.addView(elapsed,-1,dp(4));
            info.addView(lines,new LinearLayout.LayoutParams(0,-1,1));
            info.setOnFocusChangeListener((v,focused)->{if(focused&&livePanel!=null)livePanel.highlight(channel);});
            info.setOnClickListener(v->{if(livePanel!=null)livePanel.select(channel);});
            info.setOnLongClickListener(v->{v.requestFocus();channelOptions(channel,()->playFrom(channel,liveSelection));return true;});
            star=button("",()->toggleFavourite(channel.id));star.setPadding(0,0,0,0);ui.focus(star,0);row.addView(star,margins(32,46,0));
        }
        void bind(Models.Channel next,boolean saved){
            channel=next;info.setContentDescription(next.display);name.setText(next.display);
            updateListing();
            logo.setImageDrawable(null);ChannelArt.load(next.logo,logo);
            star.setText(saved?"★":"☆");star.setContentDescription(favouriteLabelForRow(saved,next.display));
        }
        void updateListing(){
            Models.Channel next=channel;if(next==null)return;
            long time=System.currentTimeMillis();Models.Programme p=programmeAt(next,time);
            elapsed.setProgress(p==null?0:(int)(100*(time-p.start)/Math.max(1,p.end-p.start)));
            String current=guide.liveListing(next);
            now.setText(guideLoading&&current.equals("Schedule unavailable")?"":current);
        }
        private String favouriteLabelForRow(boolean saved,String name){
            return (saved?"Remove from favourites: ":"Add to favourites: ")+name;
        }
    }
    private final class ChannelRows extends androidx.recyclerview.widget.RecyclerView.Adapter<ChannelRow>{
        Set<String> stars=Collections.emptySet();
        public int getItemCount(){return liveSelection.size();}
        public ChannelRow onCreateViewHolder(android.view.ViewGroup parent,int type){return new ChannelRow(new LinearLayout(MainActivity.this));}
        public void onBindViewHolder(ChannelRow row,int pos){
            Models.Channel ch=liveSelection.get(pos);row.bind(ch,stars.contains(ch.id));
        }
    }

    private void play(Models.Channel channel){play(channel,false);}
    private void play(Models.Channel channel,boolean preview) {
        GuideReminders.activate(this,watchAccount());
        if(livePanel!=null)livePanel.pause();
        remember(channel.id);
        playerHost=new java.lang.ref.WeakReference<>(this);
        if(client==null||lineup==null)return;
        startActivityForResult(liveIntent(channel).putExtra("guide_preview",preview),PREVIEW_PLAYER);
    }
    Intent liveIntent(Models.Channel channel){
        Intent intent=new Intent(this,PlayerActivity.class);
        String first="m3u8".equals(lineup.streamExtension)?"m3u8":"ts";
        String second="ts".equals(first)?"m3u8":"ts";
        intent.putExtra("url_ts",client.liveUrl(channel,first));
        intent.putExtra("url_hls",client.liveUrl(channel,second));
        if(lineup.playbackServer!=null && !lineup.playbackServer.isEmpty()){
            intent.putExtra("url_alt_ts",client.liveUrlAt(channel,first,lineup.playbackServer));
            intent.putExtra("url_alt_hls",client.liveUrlAt(channel,second,lineup.playbackServer));
        }
        intent.putExtra("channel",channel.display);intent.putExtra("channel_id",channel.id);return intent;
    }

    private void refreshChannels() {
        if(busy || client==null)return;
        busy=true;
        nextRefreshAttempt=System.currentTimeMillis()+30*60*1000L;
        setStatus("Refreshing channel list and temporary NFL/PPV streams…");
        final String old=selectedCategory;
        io.execute(()->{
            try {
                Models.Lineup updated=client.load();
                try{LineupCache.save(getApplicationContext(),cacheIdentity,updated);}
                catch(Exception ignored){}
                runOnUiThread(()->{
                    invalidateSports();lineup=updated;prepareSports(false);busy=false;selectedCategory=old;
                    nextRefreshAttempt=System.currentTimeMillis()+LineupCache.REFRESH_MS;
                    repaintScreen();
                    setStatus(updated.channels.size()+" channels refreshed • saved for next launch.");
                    if(System.currentTimeMillis() >= nextGuideAttempt && !guide.isFresh(getApplicationContext()))loadGuide(false);
                });
            } catch(Exception e) {
                String error=e.getMessage()==null?"Unable to refresh channels":e.getMessage();
                runOnUiThread(()->{busy=false;setStatus("Refresh failed: "+error);});
            }
        });
    }

    private void loadGuide(boolean force) {
        if(client==null || lineup==null||guideLoading)return;
        prepareSports(false);guideLoading=true;
        final List<Models.Channel> snapshot=lineup.channels;
        nextGuideAttempt=System.currentTimeMillis()+30*60*1000L;
        setStatus("EPG loading 0%");
        io.execute(()->{
            try {
                guide.refresh(getApplicationContext(),snapshot,force,percentage->
                    runOnUiThread(()->setStatus(percentage>=100?
                        "EPG ready":"EPG loading "+percentage+"%")));
                runOnUiThread(()->{
                    guideLoading=false;
                    if(lineup!=null){
                        prepareSports(true);warmGuide();
                        if(screen==Screen.LIVE){
                            livePanel.refresh();
                        }
                        else if(grid!=null)grid.render();
                        else if(screen==Screen.HOME)showHome();
                    }
                    // Cache age determines expiry. Keep the retry delay if only stale data was available.
                    if (guide.isFresh(getApplicationContext())) {
                        nextGuideAttempt = 0;
                        setStatus("EPG ready");
                    } else {
                        setStatus("Using saved TV guide • Will retry automatically");
                    }
                });
            } catch(Exception e) {
                runOnUiThread(()->{guideLoading=false;setStatus("EPG unavailable • Select Refresh guide to retry");});
            }
        });
    }

    private int updateGeneration;
    private int offeredVersion;
    @Override protected void onStart(){
        super.onStart();
        if(!getPackageName().equals("net.streamnova.tv"))return;
        int generation=++updateGeneration;
        java.util.concurrent.ExecutorService check=Executors.newSingleThreadExecutor();
        check.execute(()->{
            try{
                org.json.JSONObject feed=UpdateManager.fetchFeed();
                if(feed.getInt("versionCode")>BuildConfig.VERSION_CODE)runOnUiThread(()->{
                    if(!isDestroyed()&&!isFinishing()&&generation==updateGeneration&&feed.optInt("versionCode")!=offeredVersion){
                        if(UpdateManager.offer(this,feed))offeredVersion=feed.optInt("versionCode");
                    }
                });
            }catch(Exception ignored){}finally{check.shutdown();}
        });
    }
    @Override protected void onStop(){if(library!=null)library.stopListening();updateGeneration++;super.onStop();}
    private boolean foreground;
    private void warmGuide(){
        if(!foreground||lineup==null||!guide.hasSchedule())return;
        if(grid!=null||TvPerformance.current()==PerformancePolicy.LIGHT)return;
        List<Models.Channel> rows=new ArrayList<>();
        CategorySettings prefs=categories();
        for(Models.Channel ch:lineup.channels){
            if(!prefs.hidden(ch.categoryId))rows.add(ch);
            if(rows.size()==PreviewGuide.ROWS)break;
        }
        guide.preload(this,rows);
    }
    @Override protected void onResume(){
        super.onResume();foreground=true;warmGuide();if(livePanel!=null)livePanel.resume();
        if(lineup!=null)GuideReminders.activate(this,watchAccount());
        if(library!=null)library.returnFromPlayback();
        refreshTimer.removeCallbacks(refreshTick);
        refreshTimer.post(refreshTick);
    }
    @Override protected void onPause(){
        foreground=false;if(livePanel!=null)livePanel.pause();guide.cancelWarm();
        refreshTimer.removeCallbacks(refreshTick);
        GuideReminders.pause();
        super.onPause();
    }
    @Override protected void onDestroy() {
        refreshTimer.removeCallbacks(refreshTick);
        if(library!=null)library.close();mediaWorker.shutdownNow();sportsWorker.shutdownNow();io.shutdownNow();super.onDestroy();
    }
}
