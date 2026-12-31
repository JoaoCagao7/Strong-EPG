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
    private volatile XtreamClient client;
    private Models.Lineup lineup;
    private TextView status;
    private boolean busy=false;

    private volatile int connectAttempt=0;
    private final android.os.Handler loginTimer=new android.os.Handler(android.os.Looper.getMainLooper());
    private void finishAttempt(){
        connectAttempt++;
        loginTimer.removeCallbacksAndMessages(null);
    }
    private boolean closing(){return isFinishing()||isDestroyed();}
    private boolean active(XtreamClient source){return source==client&&!closing();}
    private CategorySettings categorySettings;
    private String categorySettingsIdentity="";
    private CategorySettings categories() {
        if(categorySettings==null || !watchAccount().equals(categorySettingsIdentity)){
            categorySettings=new CategorySettings(this,watchAccount());
            categorySettingsIdentity=watchAccount();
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
            setContentView(Glass.load(this,"Opening your library…"));
            io.execute(()->{
                try {
                    String identity=LineupCache.identity(server,saved.user,saved.password);
                    Models.Lineup cached=LineupCache.load(getApplicationContext(),identity);
                    if(cached!=null){

                        runOnUiThread(()->{
                            if(closing())return;
                            client=new XtreamClient(this,server,saved.user,saved.password);
                            lineup=cached;cacheIdentity=identity;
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
        currentHome=null;
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                |android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
        android.widget.FrameLayout root=new android.widget.FrameLayout(this);
        android.widget.ImageView art=new android.widget.ImageView(this);
        art.setImageResource(R.drawable.ribbon);art.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        root.addView(art,-1,-1);new TvDesign(this).shade(root);
        LinearLayout form=vertical();form.setGravity(Gravity.CENTER_VERTICAL);
        form.setPadding(dp(29),dp(18),dp(29),dp(18));form.setBackground(Glass.pane(this));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(form);
        FrameLayout.LayoutParams loginPos=new FrameLayout.LayoutParams(dp(Math.min(411,getResources().getConfiguration().screenWidthDp/2)),dp(Math.min(416,getResources().getConfiguration().screenHeightDp-32)),Gravity.CENTER_VERTICAL);
        loginPos.leftMargin=dp(54);root.addView(scroll,loginPos);Glass.entrance(scroll);
        form.addView(new TvDesign(this).wordmark(19));form.addView(text("Welcome back",32,WHITE,true),margins(-1,52,4));
        status=text(error,15,0xffffb5ae,false);form.addView(status);
        EditText username=edit("Username",false);username.setText(oldUser);form.addView(username,margins(-1,50,8));
        EditText password=edit("Password",true);password.setText(oldPassword);form.addView(password,margins(-1,50,4));
        CheckBox show=new CheckBox(this);
        // Single-line EditText can swallow vertical arrows after typing on a TV remote.
        View.OnKeyListener fieldNavigation=(v,key,event)->{
            View next=key==android.view.KeyEvent.KEYCODE_DPAD_DOWN?(v==username?password:show):
                key==android.view.KeyEvent.KEYCODE_DPAD_UP&&v==password?username:null;
            if(next==null)return false;
            if(event.getAction()==android.view.KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)next.requestFocusFromTouch();
            return true;
        };
        username.setOnKeyListener(fieldNavigation);password.setOnKeyListener(fieldNavigation);
        show.setText("Show password");show.setTextColor(WHITE);
        show.setOnCheckedChangeListener((v,on)->{password.setTransformationMethod(on?null:android.text.method.PasswordTransformationMethod.getInstance());password.setSelection(password.length());});
        form.addView(show,margins(-1,38,6));
        Button submit=button("Sign in",()->{
            if(username.getText().toString().trim().isEmpty()||password.length()==0){showError("Enter your username and password.");return;}
            connect(server,username.getText().toString().trim(),password.getText().toString(),false);
        });Glass.accent(submit);form.addView(submit,margins(-1,50,0));setContentView(root);username.requestFocus();
    }

    private void showError(String message) { if(status!=null)status.setText(message); }

    private void connect(String server,String username,String password,boolean saved) {
        if(closing())return;
        loginTimer.removeCallbacksAndMessages(null);
        final int attempt=++connectAttempt;
        LinearLayout waiting=vertical();waiting.setBackground(Glass.night());
        waiting.setGravity(Gravity.CENTER);

        waiting.addView(new TvDesign(this).wordmark(30),margins(-2,72,12));
        TextView progress=text("Checking your account…",20,MUTED,false);
        progress.setGravity(Gravity.CENTER);
        waiting.addView(progress,margins(-1,65,10));
        ProgressBar stageBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        stageBar.setMax(3);stageBar.setProgress(1);stageBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Glass.RED));
        waiting.addView(stageBar,margins(330,8,8));
        TextView hint=text("Large channel lists can take a moment to load.",15,MUTED,false);
        hint.setGravity(Gravity.CENTER);
        waiting.addView(hint,margins(-1,45,12));
        Button cancel=button("Cancel and return to login",()->{
            if(attempt!=connectAttempt||closing())return;
            finishAttempt();
            showLogin("",server,username,password);
        });
        waiting.addView(cancel,margins(360,60,0));
        setContentView(waiting);
        loginTimer.postDelayed(()->{
            if(attempt==connectAttempt&&!closing()) {
                finishAttempt();
                showLogin("The connection timed out. Check your network and sign in again.",
                        server,username,password);
            }
        },150000);
        io.execute(()->{
            try {
                XtreamClient newClient=new XtreamClient(this,server,username,password);
                Models.Lineup newLineup=newClient.load(stage->
                        runOnUiThread(()->{if(attempt==connectAttempt&&!closing()){
                            if(stage.startsWith("Step 2/3"))stageBar.setProgress(2);
                            if(stage.startsWith("Step 3/3"))stageBar.setProgress(3);
                            progress.setText(stage.replaceFirst("^Step [123]/3: *",""));
                        }}));
                String identity=LineupCache.identity(server,username,password);
                if(attempt!=connectAttempt)return;
                try{LineupCache.save(getApplicationContext(),identity,newLineup);}
                catch(Exception ignored){}
                runOnUiThread(()->{
                    if(attempt!=connectAttempt||closing())return;
                    finishAttempt();
                    try {
                        if(!saved)vault.save(username,password);
                        preferences.edit().putString("server",server).apply();
                        client=newClient;lineup=newLineup;cacheIdentity=identity;
                        nextRefreshAttempt=System.currentTimeMillis()+LineupCache.REFRESH_MS;
                        initialPage(saved);loadGuide(false);
                    } catch(Exception e) {
                        showLogin("Unable to save your login. Please retry.",server,username,password);
                    }
                });
            } catch(Exception e) {
                String error=Maintenance.message(e,"Unable to connect to your TV provider");
                runOnUiThread(()->{
                    if(attempt!=connectAttempt||closing())return;
                    finishAttempt();
                    showLogin(error,server,username,password);
                });
            }
        });
    }

    private enum Screen { HOME,LIVE,SPORTS,MOVIES,SERIES,SEARCH,SETTINGS }
    private Screen screen=Screen.HOME;
    private PreviewGuide grid;
    // Browsing a different group must not change the fullscreen channel ring.
    private String playbackCategory;
    private static final String RECENT_LIVE="streamnova:recent";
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

    @Override public boolean onKeyDown(int key,android.view.KeyEvent e){
        if((key==android.view.KeyEvent.KEYCODE_SEARCH||key==android.view.KeyEvent.KEYCODE_VOICE_ASSIST)&&lineup!=null&&foreground){
            if(e.getRepeatCount()==0){
                if(screen!=Screen.SEARCH)navigate(Screen.SEARCH);
                if(key==android.view.KeyEvent.KEYCODE_VOICE_ASSIST&&library!=null)library.voiceButton();
            }
            return true;
        }
        if(BuildConfig.DEBUG&&DockFixture.handle(this,key,house,lineup))return true;
        return super.onKeyDown(key,e);
    }
    void refreshHome(){if(screen==Screen.HOME)showHome();}
    private void showHome(){
        screen=Screen.HOME;grid=null;
        List<Models.Channel> fav=new ArrayList<>(),recent=new ArrayList<>();
        Set<String> restricted=new HashSet<>();
        CategorySettings prefs=categories();
        Set<String> saved=favourites();
        Map<String,Models.Channel> remembered=new HashMap<>();
        String historyValue=preferences.getString("recent_"+watchAccount(),"");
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
        currentHome=home;
        mount(home.build(fav,recent,guide,()->navigate(Screen.LIVE),()->openGroup("ALL",""),()->navigate(Screen.SPORTS),
                (ch,list)->{playbackCategory=list==fav?"FAV":RECENT_LIVE;tuneList=guideChannels(playbackCategory);play(ch);}));
        home.present(sportsIndex);
        if(sportsIndex==null)prepareSports(false);
        status=home.progress;setStatus(guideStatus);
        home.progress.post(TvPerformance::ready);
        home.progress.postDelayed(()->{
            if(currentHome==home&&screen==Screen.HOME&&foreground&&client!=null&&house!=null&&house.home.ready())warmLibraries(home);
        },120);
        home.progress.post(()->{if(home.progress.isShown())HelpCenter.announce(this);});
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
    private void warmLibraries(PreviewHome home){
        Catalogue films=catalogue(true),shows=catalogue(false);
        XtreamClient provider=client;
        boolean compact=TvPerformance.compactBuffer(this);
        mediaWorker.execute(()->{
            try{films.warm(provider,compact);}catch(Exception ignored){/* Foreground can retry. */}
            if(Thread.currentThread().isInterrupted())return;
            runOnUiThread(()->{
                if(isDestroyed()||!foreground||currentHome!=home||client!=provider||mediaWorker.isShutdown())return;
                mediaWorker.execute(()->{
                    try{shows.warm(provider,compact);}catch(Exception ignored){/* Keep saved titles. */}
                });
            });
        });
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
            out.putString("media_key",playingKey);out.putString("media_owner",watchAccount());
        }
    }
    private String restoringAccount="";
    private void initialPage(boolean existingLogin){
        if(house!=null)house.close();
        house=new HouseMenu(this,cacheIdentity);house.resume();
        // The 1.6 channel stars were device-wide. Only the previously signed-in
        // playlist can claim them, once, before switching to per-playlist storage.
        if(preferences.contains("favourites")){
            SharedPreferences.Editor edit=preferences.edit();
            if(existingLogin&&!preferences.contains(favouriteKey()))
                edit.putStringSet(favouriteKey(),new HashSet<>(preferences.getStringSet("favourites",Collections.emptySet())));
            if(!existingLogin)edit.putStringSet("legacy_unassigned_stars",new HashSet<>(preferences.getStringSet("favourites",Collections.emptySet())));
            edit.remove("favourites").apply();
        }
        house.start(this::afterSetup);
    }
    private void afterSetup(){
        if(foreground)GuideReminders.activate(this,watchAccount());
        if(!restoreKey.isEmpty()&&watchAccount().equals(restoringAccount)){
            String key=restoreKey;restoreKey="";openMedia(key,restoreAuto);
        }else {showHome();}
    }
    private PreviewHome currentHome;
    void profileBadge(LinearLayout row){
        try{
            String key=house.home.selected();
            String name=house.home.profiles().getString(key);
            int i=house.home.avatars().optInt(key,0);
            ImageView image=new ImageView(this);
            image.setImageDrawable(new Avatar(this,i,29));
            row.addView(image,dp(29),dp(29));
            TextView who=new TvDesign(this).label("  "+name,15,WHITE,true);
            who.setSingleLine();who.setMaxWidth(dp(133));row.addView(who);
        }catch(Exception unavailable){row.setVisibility(View.GONE);}
    }
    void openFixture(SportPage.Event e){
        long now=System.currentTimeMillis();
        if(e.start<=now&&e.end>now&&sportsIndex!=null&&sportsIndex.events.contains(e)&&!e.feeds.isEmpty()){
            if(e.feeds.size()==1)playFrom(e.feeds.get(0),sportsIndex.channels);
            else openSports(e.feeds.get(0));
        }else showSports();
    }
    private SportPage sportsPage;
    private List<Models.Channel> tuneList=java.util.Collections.emptyList();
    static final int LIVE_INDEX=Screen.LIVE.ordinal();
    static final String[] sections={"Home","Live TV","Sports","Movies","Series","Search","Settings"};
    private View activeTab;
    void focusActiveTab(){if(activeTab!=null)activeTab.requestFocus();}
    private NavigationRail rail;
    boolean inForeground(){return foreground;}
    private void mount(View body){
        if(screen!=Screen.HOME)currentHome=null;
        if(screen!=Screen.SETTINGS)preferencesPanel=null;
        FrameLayout shell=new FrameLayout(this){
            @Override public void requestChildFocus(View child,View focused){
                super.requestChildFocus(child,focused);
                if(child==body&&rail!=null)rail.track(null,focused);
            }
        };shell.setBackground(Glass.ambient(this));
        FrameLayout.LayoutParams area=new FrameLayout.LayoutParams(-1,-1);area.leftMargin=dp(70);shell.addView(body,area);
        if(screen!=Screen.LIVE&&screen!=Screen.SPORTS&&preferences.getBoolean("clock",true)){
            TextClock clock=new TextClock(this);clock.setTextSize(14);clock.setTextColor(WHITE);
            clock.setShadowLayer(5,1,2,Color.BLACK);clock.setFormat12Hour("h:mm a");clock.setFormat24Hour("HH:mm");
            clock.setGravity(Gravity.CENTER);FrameLayout.LayoutParams position=new FrameLayout.LayoutParams(dp(94),dp(36),Gravity.RIGHT);
            position.topMargin=dp(6);position.rightMargin=dp(14);clock.setBackground(Glass.surface(this,0xb026242c,0x98111115,0x28ffffff,22));shell.addView(clock,position);
        }
        rail=new NavigationRail(this,body,sections,screen.ordinal(),this::selectSection);
        activeTab=rail.active;Glass.insetRail(shell,rail,54);
        setContentView(shell);
    }
    private void selectSection(int index){
        if(index<0||index>sections.length)return;
        if(index<sections.length){navigate(Screen.values()[index]);return;}
        new android.app.AlertDialog.Builder(this).setTitle("My favourites")
            .setItems(new String[]{"Favourite channels","Favourite movies","Favourite series"},(d,i)->{
                if(i==0)openGroup("FAV","");
                else{navigate(i==1?Screen.MOVIES:Screen.SERIES);library.showFavourites();}
            }).show();
    }
    void openSearch(){navigate(Screen.SEARCH);}
    void browseLibrary(boolean films){navigate(films?Screen.MOVIES:Screen.SERIES);}
    private void navigate(Screen to){
        if(grid!=null)grid.savePosition();
        pendingMatch=null;
        if(to!=Screen.SPORTS)sportsPage=null;
        if(library!=null){library.close();library=null;}grid=null;playingKey="";
        switch(to){
            case HOME:showHome();break;
            case LIVE:showGrid();break;
            case SETTINGS:settings(3);break;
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
    SportPage.Index sportsIndex;
    private Models.Channel pendingMatch;
    private boolean rebuildRequested;
    private void invalidateSports(){
        if(currentHome!=null)currentHome.present(null);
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
    // Parse just the requested local date from the existing guide on the sports worker.
    // Never expand the always-resident Home index to an entire week.
    java.util.concurrent.Future<?> sportsDay(long from,long until,java.util.function.Consumer<SportPage.Index> ready){
        Models.Lineup source=lineup;
        long generation=sportsGeneration;
        Set<String> hidden=new HashSet<>();
        for(Models.Category cat:source.categories)if(categories().hidden(cat.id))hidden.add(cat.id);
        return sportsWorker.submit(()->{
            SportPage.Index result=null;
            try{
                GuideRepository window=new GuideRepository();
                window.readWindow(getApplicationContext(),source.channels,from,until);
                result=new SportPage.Index(source,hidden,window,from,until);
                for(SportPage.Event event:result.events){
                    if(Thread.currentThread().isInterrupted())return;
                    event.resolve();
                }
            }catch(Exception unavailable){result=null;}
            if(Thread.currentThread().isInterrupted())return;
            SportPage.Index day=result;
            runOnUiThread(()->{
                if(!isDestroyed()&&source==lineup&&generation==sportsGeneration)ready.accept(day);
            });
        });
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
                GuideFixture.prepare(index,source);
                for(SportPage.Event match:index.events){
                    if(Thread.currentThread().isInterrupted())return;
                    match.resolve();
                }
                String path=restored!=null?"restore":"build";
                android.util.Log.i("StreamNovaSports",path+" ms="+(android.os.SystemClock.elapsedRealtime()-began));
                runOnUiThread(()->{
                    if(isDestroyed()||generation!=sportsGeneration||lineup!=source)return;
                    sportsIndex=index;sportsTask=null;
                    if(screen==Screen.HOME&&currentHome!=null)currentHome.present(index);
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
        // A sports index entry is a candidate. Recheck the current guide for
        // each channel so stale times, replays and unrelated shows cannot be offered.
        long now=System.currentTimeMillis();
        if(sportsIndex!=null)for(SportPage.Event event:sportsIndex.events){
            if(!event.onAir(now)||event.feeds.size()<2)continue;
            boolean included=false;
            for(Models.Channel ch:event.feeds)if(ch.id.equals(id)){included=true;break;}
            if(!included)continue;
            List<Models.Channel> valid=new ArrayList<>();
            java.util.Set<String> seen=new java.util.HashSet<>();
            for(Models.Channel ch:event.feeds){
                if(categories().hidden(ch.categoryId)||!seen.add(ch.id))continue;
                Models.Programme p=programmeAt(ch,now);
                if(p==null||Math.abs(p.start-event.start)>120000)continue;
                String title=SportsListing.label(p.title,p.subtitle==null?"":p.subtitle,p.description==null?"":p.description);
                if(SportPage.displayTitle(title).equalsIgnoreCase(event.name))valid.add(ch);
            }
            if(valid.size()>1&&valid.stream().anyMatch(ch->ch.id.equals(id)))return valid;
        }
        return java.util.Collections.emptyList();
    }
    Models.Channel channelById(String id){for(Models.Channel c:lineup.channels)if(c.id.equals(id))return c;return null;}
    XtreamClient gridClient(){return client;}
    String stream(Models.Channel ch,String ext){return client.liveUrl(ch,ext);}
    Models.Programme programmeAt(Models.Channel channel,long time){
        if(channel==null)return null;
        List<Models.Programme> shows=GuideFixture.listings(channel,guide.forChannel(channel));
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
    private void playFrom(Models.Channel ch,List<Models.Channel> source){
        playbackCategory=null;tuneList=source;play(ch);
    }
    List<Models.Channel> recentChannels(String current) {
        List<Models.Channel> recent = new ArrayList<>();
        for (String id : preferences.getString("recent_"+watchAccount(),"").split(",")) {
            if (id.isEmpty() || id.equals(current)) continue;
            Models.Channel ch = channelById(id);
            if (ch != null && !categories().hidden(ch.categoryId)) recent.add(ch);
            if (recent.size() == 10) break;
        }
        return recent;
    }
    void selectRecent(Models.Channel channel) {
        for (Models.Channel member : tuneList) if (member.id.equals(channel.id)) return;
        playbackCategory=categories().groupFor(channel.categoryId);
        tuneList=multiChannels(playbackCategory);
    }
    void remember(String id){
        Models.Channel ch=channelById(id);
        if(ch!=null)saveGuide(playbackCategory==null?categories().groupFor(ch.categoryId):playbackCategory,id);
        String key="recent_"+watchAccount();
        java.util.LinkedHashSet<String> history=new java.util.LinkedHashSet<>();
        history.add(id);
        for(String old:preferences.getString(key,"").split(","))if(!old.isEmpty()&&history.size()<12)history.add(old);
        preferences.edit().putLong("tuned/"+watchAccount()+"/"+id,System.currentTimeMillis()).putString(key,android.text.TextUtils.join(",",history)).apply();
    }
    void saveGuide(String group,String channel){
        if(lineup==null||cacheIdentity.isEmpty())return;
        preferences.edit().putString("guide_group/"+watchAccount(),group)
            .putString("guide_station/"+watchAccount(),channel).apply();
    }
    private void openGroup(String group,String id){
        if(grid!=null){grid.cancelSave();grid=null;}
        saveGuide(group,id);
        navigate(Screen.LIVE);
    }
    List<Models.Category> guideGroups(){
        List<Models.Category> groups=liveGroups();
        groups.add(2,new Models.Category(RECENT_LIVE,"Recently watched"));
        return groups;
    }
    List<Models.Channel> guideChannels(String group){
        if(!RECENT_LIVE.equals(group))return multiChannels(group);
        Set<String> excluded=new HashSet<>();
        for(Models.Category cat:lineup.categories)if(Discovery.adult(cat.name))excluded.add(cat.id);
        List<Models.Channel> recent=new ArrayList<>();
        for(Models.Channel ch:recentChannels(""))
            if(!excluded.contains(ch.categoryId)&&!Discovery.adult(ch.name)&&!Discovery.adult(guide.nowText(ch)))recent.add(ch);
        return recent;
    }
    void editGroup(String id,boolean hide){
        CategorySettings prefs=categories();
        if(hide){
            prefs.setHidden(id,true);
            invalidateSports();prepareSports(true);
        }else{
            List<Models.Category> visible=prefs.ordered(lineup.categories,false);
            if(!visible.isEmpty()&&!visible.get(0).id.equals(id))
                prefs.moveTogether(Collections.singleton(id),visible.get(0).id,lineup.categories);
        }
    }
    void guideTune(PreviewGuide source,Models.Channel channel){
        playbackCategory=source.filter;
        tuneList=source.channels;
        saveGuide(playbackCategory,channel.id);
    }
    PreviewGuide makeGrid(Activity owner,String channel,PreviewHome.Watch watch,Runnable back){
        boolean playing=owner!=this;
        String group=playing?playbackCategory:preferences.getString("guide_group/"+watchAccount(),"ALL");
        String target=playing?channel:preferences.getString("guide_station/"+watchAccount(),"");
        return new PreviewGuide(owner,this,guide,categories(),group,target,watch,back);
    }
    private void showGrid(){
        screen=Screen.LIVE;status=null;
        grid=makeGrid(this,"",ch->play(ch,true),this::focusActiveTab);
        GuideReminders.activate(this,watchAccount());
        mount(grid.root);
    }
    private void repaintScreen(){
        if(screen==Screen.HOME)showHome();
        else if(screen==Screen.LIVE&&foreground){if(grid!=null)grid.savePosition();showGrid();}
        else if(screen==Screen.SPORTS)showSports();
    }
    @Override public void onBackPressed(){
        if(rail!=null&&rail.isAttachedToWindow()&&rail.exit())return;
        if(screen==Screen.SETTINGS&&preferencesPanel!=null&&preferencesPanel.back())return;
        if(screen==Screen.SEARCH&&library!=null&&library.backToInput())return;
        if(grid!=null&&rail!=null){focusActiveTab();return;}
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
            if(data.hasExtra("section")){
                // The player owns the newer guide. Do not let a paused grid save over it.
                if(grid!=null){grid.cancelSave();grid=null;}
                int index=data.getIntExtra("section",LIVE_INDEX);
                if(index==sections.length)navigate(Screen.LIVE);
                selectSection(index);
                return;
            }
            String id=data.getStringExtra("tune");
            for(Models.Channel channel:lineup.channels)if(channel.id.equals(id)){play(channel);return;}
        }
        if(request==PREVIEW_PLAYER&&grid!=null&&lineup!=null){
            grid.cancelSave();showGrid();
        }
    }

    private boolean guideLoading=false;
    private String guideStatus="";
    private void setStatus(String message){
        if(message.startsWith("EPG"))guideStatus=message;
        if(foreground&&hasWindowFocus()&&(message.startsWith("Refresh failed")||message.startsWith("EPG unavailable")))
            Glass.notice(this,"Refresh failed. Retry in Settings › Guide & refresh.");
        if(screen==Screen.SETTINGS&&settingsTab==1&&status!=null){status.setText(message);return;}
        if((screen==Screen.LIVE||screen==Screen.HOME)&&status!=null&&lineup!=null){
            boolean loading=guideLoading&&guideStatus.startsWith("EPG loading");
            status.setVisibility(loading?View.VISIBLE:View.GONE);if(loading)status.setText(guideStatus);
        }
    }

    private CategorySettings managementPrefs;
    private List<Models.Category> managed;
    CategorySettings mediaPrefs(boolean movie){return new CategorySettings(this,watchAccount()+(movie?"/movies":"/series"));}
    private int settingsTab;
    private SettingsPanel preferencesPanel;
    private void settings(int tab){settings(tab,-1);}
    private void settings(int tab,int restoreRow){
        screen=Screen.SETTINGS;settingsTab=tab;status=null;manageRequest++;
        SettingsPanel ui=preferencesPanel=new SettingsPanel(this,tab,this::settings);
        LinearLayout page=ui.page,options=ui.options;
        TextView[] links=ui.links;links[tab].setSelected(true);
        String[] descriptions={"Choose, hide, rename and reorder categories for each library.","Update programme listings and channel information.","View the installed version and check update availability.","Manage who watches and how this TV syncs.","Set how playback works with your remote.","Press Right to browse guides and release notes. Press Left to return to Settings.","Adjust the interface on this television.","Pause supported channels and rewind video saved since tuning in.","Choose subtitle defaults for live channels and on-demand titles separately.","Choose the quality of simultaneous feeds for this device.","Clear temporary files without removing your account, favourites or history.","Review device details and the last reported playback errors.","Set artwork, background loading and memory limits for this TV."};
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
            else options.addView(ui.label("This preview installs separately from your regular StreamNova app.",15,MUTED,false));
            new HelpCenter(this,this::settings).historyButton(options);
            options.addView(ui.action("Diagnostics",()->settings(11)),margins(-1,46,4));
        }else if(tab==5){
            new HelpCenter(this,this::settings).topics(options);
        }else if(tab==4||tab==7||tab==9){
            if(tab==7){
                choice(options,"Live rewind","rewind_minutes",new String[]{"Off","10 minutes","30 minutes","60 minutes"},new int[]{0,10,30,60},30);
                choice(options,"Rewind step","seek_seconds",new String[]{"5 seconds","10 seconds","30 seconds"},new int[]{5,10,30},10);
            }
            if(tab==4){
                toggleSetting(options,"Auto-play next episode","autoplay",true);
                choice(options,"Next episode countdown","next_seconds",new String[]{"5 seconds","10 seconds","15 seconds","30 seconds"},new int[]{5,10,15,30},10);
                toggleSetting(options,"Resume playback","resume_enabled",true);
                toggleSetting(options,"Auto-fill episodes from TVmaze",EPISODE_AUTO,DEFAULT_EPISODE_AUTO);
                options.addView(ui.label("Sends the series title or IMDb ID to TVmaze for missing season details. TVmaze data under CC BY-SA.",14,MUTED,false));
                choice(options,"Picture size","picture_mode",new String[]{"Fit","Zoom","Stretch"},null,0);
            }
            if(tab==9)choice(options,"Multiview quality","multiview_quality",GridPolicy.NAMES,null,0);
            if(tab!=4)options.addView(ui.label(tab==9?"Automatic adapts to available resources. Full screen removes the grid limit.":"Up to 512 MB per channel. Changing channels clears rewind.",14,MUTED,false));
        }else if(tab==6){
            toggleSetting(options,"Reduce motion","reduce_motion",TvPerformance.current()==PerformancePolicy.LIGHT);
            for(String section:new String[]{"Movies","Series"})
                choice(options,section+" layout",LibraryPage.layoutKey(this,section),LibraryPage.LAYOUTS,null,0);
            toggleSetting(options,"Show clock","clock",true);
            toggleSetting(options,"Team reminders on this TV","team_alerts",true);
            toggleSetting(options,"Home   ·   Continue Watching","homeResume/"+watchAccount(),true);
            toggleSetting(options,"Home   ·   My favourites","homeStars/"+watchAccount(),true);
            toggleSetting(options,"Home   ·   Recently watched","homeRecent/"+watchAccount(),true);
            options.addView(ui.action("Sports artwork credits",()->{
                CharSequence[] lines=new CharSequence[VenueMap.all.size()];
                for(int i=0;i<lines.length;i++)lines[i]=VenueMap.all.get(i).credit.split("  [|]  ",2)[0];
                new android.app.AlertDialog.Builder(this).setTitle("Sports artwork • Crops and gradients")
                    .setItems(lines,(dialog,which)->new android.app.AlertDialog.Builder(this)
                        .setTitle("Source and licence").setMessage(VenueMap.all.get(which).credit.replace("  |  ","\n\n"))
                        .setPositiveButton("Done",null).show()).setNegativeButton("Back",null).show();
            }),margins(-1,46,4));
        }else if(tab==8){
            choice(options,"Preferred audio",PlaybackTools.AUDIO,PlaybackTools.AUDIO_LABELS,null,0);
            toggleSetting(options,"Start Live TV with subtitles off","live_subtitles_off",true);
            choice(options,"Movie & series subtitles",PlaybackTools.TEXT,PlaybackTools.TEXT_LABELS,null,0);
            toggleSetting(options,"Remember audio per movie or episode",PlaybackTools.REMEMBER,true);
            choice(options,"Subtitle size","caption_size",new String[]{"Small","Medium","Large","Extra large"},null,1);
            choice(options,"Subtitle appearance","caption_theme",new String[]{"White outline","White on black","Yellow outline"},null,0);
        }else if(tab==10){
            options.addView(ui.action("Clear artwork  •  "+ChannelArt.bytes()/1024+" KB",()->{VenueImages.clear(this);ChannelArt.clear(this);settings(10,2);Glass.notice(this,"Artwork cache cleared");}),margins(-1,46,6));
            options.addView(ui.action("Clear movie and series cache",()->new android.app.AlertDialog.Builder(this)
                .setTitle("Clear catalogues?").setMessage("Movies and series will download again the next time you open them.")
                .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,i)->{clearCatalogues();Glass.notice(this,"Movie and series cache cleared");}).show()),margins(-1,46,6));
        }else if(tab==12){
            choice(options,"Performance mode",PerformancePolicy.KEY,PerformancePolicy.LABELS,null,0);
            options.addView(ui.label(TvPerformance.status(),15,WHITE,false),margins(-1,-2,12));
            options.addView(ui.label("Automatic uses your device’s capabilities. Low memory may limit your choice. Full-screen resolution stays unrestricted.",14,MUTED,false),margins(-1,-2,12));
        }else if(tab==11){
            SharedPreferences support=getSharedPreferences("support",0);
            for(String line:new String[]{android.os.Build.MODEL+"  •  Android "+android.os.Build.VERSION.RELEASE,"StreamNova "+BuildConfig.VERSION_NAME,
                    support.getString("last","No recorded app failure"),support.getString("player",""),support.getString("liveHealth",support.getString("liveStart","")),support.getString("stalls",""),support.getString("multiview","")})
                if(!line.trim().isEmpty()){
                    TextView item=ui.label(line,15,WHITE,false);
                    item.setPadding(dp(14),dp(10),dp(14),dp(10));ui.focus(item,0x7315151a);
                    options.addView(item,margins(-1,-2,6));
                }
        }else{
            ui.account(house);
            CredentialVault.Credentials account=vault.load();
            if(account!=null)options.addView(ui.label("Signed in as "+account.user,14,MUTED,false),margins(-1,32,4));
            options.addView(ui.action("Sign out",()->{
                android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("Sign out of this TV?")
                    .setMessage("You’ll need your username and password to sign in again.")
                    .setNegativeButton("Cancel",null).setPositiveButton("Sign out",(d,i)->{
                if(busy||guideLoading){Glass.notice(this,"Refresh in progress. Try again shortly.");return;}
                VenueImages.clear(this);ChannelArt.clear(this);clearCatalogues();GuideReminders.stop();house.close();house=null;invalidateSports();guide.clearMemory();vault.clear();LineupCache.clear(this);playbackCategory=null;client=null;busy=false;guideLoading=false;nextGuideAttempt=0;lineup=null;sportsPage=null;tuneList=Collections.emptyList();cacheIdentity="";status=null;preferencesPanel=null;showLogin("");}).show();
                dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).requestFocus();
            }),margins(-1,43,4));
        }
        for(int i=0;i<options.getChildCount();i++){
            View opt=options.getChildAt(i);
            if(opt instanceof TextView&&opt.isClickable()){
                TextView btn=(TextView)opt;ui.focus(btn,0x741b1a22);
                btn.setGravity(Gravity.CENTER_VERTICAL);btn.setPadding(dp(21),0,dp(18),0);
                btn.setContentDescription(btn.getText());btn.setText(btn.getText()+"    ›");
            }
        }
        mount(page);links[tab].requestFocus();
        // Moving between the two columns should not jump to an unrelated row.
        for(int t=0;t<links.length;t++){
            int destination=t;
            links[t].setOnKeyListener((v,k,e)->{
            if(k!=android.view.KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            if(e.getAction()==android.view.KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){
                if(destination!=tab)settings(destination);
                LinearLayout list=preferencesPanel.options;
                for(int i=0;i<list.getChildCount();i++)if(list.getChildAt(i).isFocusable()&&list.getChildAt(i).requestFocus())break;
            }
            return true;
            });
        }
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
    private static final String EPISODE_AUTO="episode_auto";
    private static final boolean DEFAULT_EPISODE_AUTO=true;
    boolean autoEpisodeDetails(){
        return preferences.getBoolean(EPISODE_AUTO,DEFAULT_EPISODE_AUTO);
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
        row.setOnClickListener(v->{if(java.util.Arrays.asList(TvHouse.OPTIONS).contains(key)&&mirrored())return;state.toggle();preferences.edit().putBoolean(key,state.isChecked()).apply();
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
        row.setOnClickListener(v->SettingsPanel.choose(this,title,names,checked,i->{if(java.util.Arrays.asList(TvHouse.OPTIONS).contains(key)&&mirrored())return;preferences.edit().putInt(key,values==null?i:values[i]).apply();if(PerformancePolicy.KEY.equals(key))applyPerformance();settings(currentTab,rowIndex);}));
        options.addView(row,margins(-1,46,4));
    }
    private int manageRequest;
    private void manage(String kind){
        if(mirrored())return;
        final int request=++manageRequest;
        if(kind.equals("Live TV")){managementPrefs=categories();managed=lineup.categories;showManageCategories();return;}
        boolean movie=kind.equals("Movie");final XtreamClient source=client;
        mediaWorker.execute(()->{
            try{List<Models.Category> groups=source.mediaGroups(movie);runOnUiThread(()->{
                if(!isDestroyed()&&request==manageRequest&&source==client&&screen==Screen.SETTINGS&&settingsTab==0){managementPrefs=mediaPrefs(movie);managed=groups;showManageCategories();}
            });}catch(Exception e){runOnUiThread(()->{if(request==manageRequest&&screen==Screen.SETTINGS)Glass.notice(this,"Categories unavailable. Select the library to retry.");});}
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
            invalidateSports();prepareSports(true);
        }
        showManageCategories();
    }

    private String favouriteKey(){return "favourites/"+watchAccount();}
    private Set<String> favourites() {
        return new HashSet<>(preferences.getStringSet(favouriteKey(),Collections.emptySet()));
    }

    boolean isFavourite(String id){return favourites().contains(id);}
    void toggleFavourite(String id){
        if(mirrored())return;
        Set<String> saved=favourites();
        if(!saved.add(id))saved.remove(id);
        preferences.edit().putStringSet(favouriteKey(),saved).apply();
        if(screen==Screen.HOME&&foreground){showHome();return;}
        if(grid!=null&&foreground)grid.refreshFavourites();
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
                    else if(i==2)openGroup(categories().groupFor(channel.categoryId),channel.id);
                    else{
                        String key="recent_"+watchAccount();
                        List<String> ids=new ArrayList<>(java.util.Arrays.asList(preferences.getString(key,"").split(",")));
                        ids.remove(channel.id);preferences.edit().putString(key,android.text.TextUtils.join(",",ids)).apply();showHome();
                    }
                });
    }
    void playbackPaused(String account){if(house!=null)house.playbackPaused(account);}
    private HouseMenu house;
    String watchAccount(){return house==null?cacheIdentity:house.scope();}
    boolean mirrored(){return house!=null&&house.locked();}
    void houseChanged(boolean switching){
        categorySettings=null;invalidateSports();
        if(switching){
            GuideReminders.stop();GuideReminders.activate(this,watchAccount());
            playbackCategory=null;tuneList=Collections.emptyList();pendingMatch=null;
            if(grid!=null)grid.cancelSave();grid=null;
            navigate(Screen.HOME);
        }else if(screen==Screen.HOME&&foreground)showHome();
        else prepareSports(false);
    }

    private boolean launchingLive;
    private void play(Models.Channel channel){play(channel,false);}
    void startGrid(Models.Channel channel,List<Models.Channel> source){
        playbackCategory=null;tuneList=source;play(channel,false,true);
    }
    private void play(Models.Channel channel,boolean preview){play(channel,preview,false);}
    private void play(Models.Channel channel,boolean preview,boolean multiview) {
        GuideReminders.activate(this,watchAccount());
        remember(channel.id);
        playerHost=new java.lang.ref.WeakReference<>(this);
        if(client==null||lineup==null)return;
        if(grid!=null)grid.cancelSave();
        launchingLive=true;
        Intent launch=liveIntent(channel).putExtra("guide_preview",preview).putExtra("open_grid",multiview);
        if(BuildConfig.DEBUG&&multiview)launch.putExtra("url_ts","http://127.0.0.1:18888/grid-original.mp4");
        startActivityForResult(launch,PREVIEW_PLAYER);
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
        if(screen==Screen.SPORTS){
            intent.putExtra("sports_hub",true);
            GuideFixture.sportPlayer(intent);
        }
        if(BuildConfig.DEBUG)GuideFixture.liveTest(intent,channel.id);
        intent.putExtra("channel",channel.display);intent.putExtra("channel_id",channel.id);return intent;
    }

    private void refreshChannels() {
        final XtreamClient source=client;
        final String identity=cacheIdentity;
        if(busy||source==null||closing())return;
        busy=true;
        nextRefreshAttempt=System.currentTimeMillis()+30*60*1000L;
        setStatus("Refreshing channel list and temporary NFL/PPV streams…");
        io.execute(()->{
            try {
                Models.Lineup updated=source.load();
                if(client!=source)return;
                try{LineupCache.save(getApplicationContext(),identity,updated);}
                catch(Exception ignored){}
                runOnUiThread(()->{
                    if(!active(source))return;
                    invalidateSports();lineup=updated;prepareSports(false);busy=false;
                    nextRefreshAttempt=System.currentTimeMillis()+LineupCache.REFRESH_MS;
                    repaintScreen();
                    setStatus(updated.channels.size()+" channels refreshed • saved for next launch.");
                    if(System.currentTimeMillis() >= nextGuideAttempt && !guide.isFresh(getApplicationContext()))loadGuide(false);
                });
            } catch(Exception e) {
                String error=Maintenance.message(e,"Unable to refresh channels");
                runOnUiThread(()->{if(!active(source))return;busy=false;setStatus("Refresh failed: "+error);});
            }
        });
    }

    private void loadGuide(boolean force) {
        final XtreamClient source=client;
        if(source==null||lineup==null||guideLoading||closing())return;
        prepareSports(false);guideLoading=true;
        final List<Models.Channel> snapshot=lineup.channels;
        nextGuideAttempt=System.currentTimeMillis()+30*60*1000L;
        setStatus("EPG loading 0%");
        io.execute(()->{
            try {
                if(client!=source)return;
                guide.refresh(getApplicationContext(),snapshot,force,percentage->
                    runOnUiThread(()->{if(active(source))setStatus(percentage>=100?
                        "EPG ready":"EPG loading "+percentage+"%");}));
                runOnUiThread(()->{
                    if(!active(source))return;
                    guideLoading=false;
                    if(lineup!=null){
                        prepareSports(true);warmGuide();
                        if(grid!=null&&foreground)grid.render();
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
                runOnUiThread(()->{if(!active(source))return;guideLoading=false;setStatus("EPG unavailable • Select Refresh guide to retry");});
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
    private TeamAlerts teamAlerts;
    @Override protected void onResume(){
        super.onResume();if(teamAlerts==null)teamAlerts=new TeamAlerts(this);teamAlerts.start();foreground=true;if(house!=null)house.resume();warmGuide();
        if(lineup!=null)GuideReminders.activate(this,watchAccount());
        if(library!=null)library.returnFromPlayback();
        refreshTimer.removeCallbacks(refreshTick);
        refreshTimer.post(refreshTick);
    }
    @Override protected void onPause(){
        if(sportsPage!=null)sportsPage.stopPreview();
        if(teamAlerts!=null)teamAlerts.stop();
        if(grid!=null&&!launchingLive)grid.savePosition();launchingLive=false;foreground=false;guide.cancelWarm();
        refreshTimer.removeCallbacks(refreshTick);
        GuideReminders.pause();
        if(house!=null)house.pause();super.onPause();
    }
    @Override protected void onDestroy() {
        finishAttempt();
        currentHome=null;
        invalidateSports();
        guide.cancelWarm();
        refreshTimer.removeCallbacks(refreshTick);
        if(library!=null)library.close();mediaWorker.shutdownNow();sportsWorker.shutdownNow();io.shutdownNow();if(house!=null)house.close();super.onDestroy();
    }
}
