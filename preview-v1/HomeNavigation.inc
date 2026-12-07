    private enum Screen { HOME,LIVE,GUIDE,SPORTS,MOVIES,SERIES,SEARCH }
    private Screen screen=Screen.HOME;
    private PreviewGuide grid;
    private String lastChannel="";
    private static final int PREVIEW_PLAYER=731;
    static java.lang.ref.WeakReference<MainActivity> playerHost=new java.lang.ref.WeakReference<>(null);

    private void showHome(){
        screen=Screen.HOME;grid=null;
        List<Models.Channel> fav=new ArrayList<>(),recent=new ArrayList<>();
        List<Models.Channel> sample=new ArrayList<>();
        Models.Lineup sports=new Models.Lineup();
        Set<String> sportIds=new HashSet<>();
        CategorySettings prefs=categories();
        java.util.regex.Pattern sportNames=java.util.regex.Pattern.compile(
                "(?i)\\b(sports?|nhl|nfl|nba|mlb|ufc|f1|formula (one|1)|soccer|football|hockey|baseball|premier league|la liga|serie a|liga portugal|primeira liga)\\b");
        for(Models.Category cat:lineup.categories){
            if(!prefs.hidden(cat.id)&&sportNames.matcher(cat.name).find()){
                sports.categories.add(cat);sportIds.add(cat.id);
            }
        }
        Set<String> saved=favourites();
        Map<String,Models.Channel> remembered=new HashMap<>();
        String[] history=preferences.getString("recent_"+cacheIdentity,"").split(",");
        Set<String> ids=new HashSet<>(java.util.Arrays.asList(history));
        for(Models.Channel c:lineup.channels){
            if(prefs.hidden(c.categoryId))continue;
            if(sample.size()<12)sample.add(c);
            if(sportIds.contains(c.categoryId)||SportPage.SPORTS.matcher(c.name).find())sports.channels.add(c);
            if(saved.contains(c.id)&&fav.size()<24)fav.add(c);
            if(ids.contains(c.id))remembered.put(c.id,c);
        }
        for(String id:history)if(remembered.containsKey(id))recent.add(remembered.get(id));
        PreviewHome home=new PreviewHome(this);
        mount(home.build(fav,recent,sample,sports.channels,guide,this::showLive,this::showGrid,ch->{
            showSports();for(SportPage.Event e:sportsPage.events)if(e.feeds.contains(ch)&&e.start<=System.currentTimeMillis()&&e.end>System.currentTimeMillis()){sportsPage.choose(e);break;}
        },
                (ch,list)->playFrom(ch,list)));
    }
    private LibraryPage library;
    private SportPage sportsPage;
    private List<Models.Channel> tuneList=java.util.Collections.emptyList(), liveSelection=tuneList;
    private static final String[] sections={"Home","Live TV","TV guide","Sports","Movies","Series","Search"};
    private void mount(View body){
        TvDesign ui=new TvDesign(this);
        LinearLayout shell=ui.column();shell.setBackgroundColor(TvDesign.INK);
        LinearLayout nav=new LinearLayout(this);nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(dp(18),0,dp(12),0);shell.addView(nav,-1,dp(50));
        TextView brand=ui.label("◢  StreamNova",20,WHITE,true);
        android.text.SpannableString mark=new android.text.SpannableString(brand.getText());
        mark.setSpan(new android.text.style.ForegroundColorSpan(0xffed3848),0,1,0);brand.setText(mark);nav.addView(brand,new LinearLayout.LayoutParams(0,-1,1.55f));
        for(int i=0;i<sections.length;i++){
            final Screen dst=Screen.values()[i];LinearLayout tab=ui.column();nav.addView(tab,new LinearLayout.LayoutParams(0,-1,1));
            TextView link=ui.action(sections[i],()->navigate(dst));link.setTextSize(14);
            ui.focus(link,TvDesign.INK);tab.addView(link,new LinearLayout.LayoutParams(-1,0,1));
            View line=new View(this);if(screen==dst)line.setBackgroundColor(0xffec303b);tab.addView(line,-1,dp(3));
        }
        shell.addView(body,new LinearLayout.LayoutParams(-1,0,1));setContentView(shell);
    }
    private void navigate(Screen to){
        if(library!=null){library.close();library=null;}grid=null;
        switch(to){
            case HOME:showHome();break;
            case LIVE:showLive();break;
            case GUIDE:showGrid();break;
            case SPORTS:showSports();break;
            default:
                screen=to;List<Models.Channel> available=new ArrayList<>();
                for(Models.Channel c:lineup.channels)if(!categories().hidden(c.categoryId))available.add(c);
                library=new LibraryPage(this,client,available,guide,ch->playFrom(ch,available));
                mount(library.open(sections[to.ordinal()]));
        }
    }
    private void showSports(){
        screen=Screen.SPORTS;grid=null;
        sportsPage=new SportPage(this,lineup,categories(),guide,ch->playFrom(ch,sportsPage.channels));
        mount(sportsPage.root);
    }
    List<Models.Channel> broadcasts(String id){
        if(sportsPage!=null)for(SportPage.Event event:sportsPage.events){
            if(event.start>System.currentTimeMillis()||event.end<System.currentTimeMillis())continue;
            for(Models.Channel ch:event.feeds)if(ch.id.equals(id))return event.feeds;
        }
        return java.util.Collections.emptyList();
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
    private void remember(String id){
        lastChannel=id;
        String key="recent_"+cacheIdentity;
        java.util.LinkedHashSet<String> history=new java.util.LinkedHashSet<>();
        history.add(id);
        for(String old:preferences.getString(key,"").split(","))if(!old.isEmpty()&&history.size()<12)history.add(old);
        preferences.edit().putString(key,android.text.TextUtils.join(",",history)).apply();
    }
    PreviewGuide makeGrid(Activity owner,String channel,PreviewHome.Watch watch,Runnable back){
        final PreviewGuide[] current=new PreviewGuide[1];
        current[0]=new PreviewGuide(owner,guide,lineup,categories(),favourites(),channel,ch->{tuneList=current[0].channels;watch.play(ch);},back);
        return current[0];
    }
    private void showGrid(){
        screen=Screen.GUIDE;
        grid=makeGrid(this,lastChannel,this::play,this::showHome);
        mount(grid.root);
    }
    private void repaintScreen(){
        if(screen==Screen.HOME)showHome();else if(screen==Screen.GUIDE)showGrid();else if(screen==Screen.LIVE)showLive();else if(screen==Screen.SPORTS)showSports();
    }
    @Override public void onBackPressed(){
        if(lineup!=null&&screen!=Screen.HOME){navigate(Screen.HOME);return;}
        super.onBackPressed();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PREVIEW_PLAYER&&result==RESULT_OK&&lineup!=null&&data!=null){
            String id=data.getStringExtra("tune");
            for(Models.Channel channel:lineup.channels)if(channel.id.equals(id)){play(channel);break;}
        }
    }
