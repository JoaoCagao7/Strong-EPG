    private enum Screen { HOME,LIVE,GUIDE }
    private Screen screen=Screen.HOME;
    private PreviewGuide grid;
    private String lastChannel="";
    private static final int PREVIEW_PLAYER=731;
    static java.lang.ref.WeakReference<MainActivity> playerHost=new java.lang.ref.WeakReference<>(null);

    private void showHome(){
        screen=Screen.HOME;grid=null;
        List<Models.Channel> fav=new ArrayList<>(),recent=new ArrayList<>();
        Set<String> saved=favourites();
        Map<String,Models.Channel> remembered=new HashMap<>();
        String[] history=preferences.getString("recent_"+cacheIdentity,"").split(",");
        Set<String> ids=new HashSet<>(java.util.Arrays.asList(history));
        for(Models.Channel c:lineup.channels){
            if(categories().hidden(c.categoryId))continue;
            if(saved.contains(c.id)&&fav.size()<24)fav.add(c);
            if(ids.contains(c.id))remembered.put(c.id,c);
        }
        for(String id:history)if(remembered.containsKey(id))recent.add(remembered.get(id));
        setContentView(new PreviewHome(this).build(fav,recent,guide,this::showLive,this::showGrid,this::play));
    }
    private void remember(String id){
        lastChannel=id;
        String key="recent_"+cacheIdentity;
        java.util.LinkedHashSet<String> history=new java.util.LinkedHashSet<>();
        history.add(id);
        for(String old:preferences.getString(key,"").split(","))if(!old.isEmpty()&&history.size()<12)history.add(old);
        preferences.edit().putString(key,android.text.TextUtils.join(",",history)).apply();
    }
    PreviewGuide makeGrid(Activity owner,String channel,PreviewHome.Watch watch,Runnable back){
        return new PreviewGuide(owner,guide,lineup,categories(),favourites(),channel,watch,back);
    }
    private void showGrid(){
        screen=Screen.GUIDE;
        grid=makeGrid(this,lastChannel,this::play,this::showHome);
        setContentView(grid.root);
    }
    private void repaintScreen(){
        if(screen==Screen.HOME)showHome();else if(screen==Screen.GUIDE)showGrid();else showLive();
    }
    @Override public void onBackPressed(){
        if(lineup!=null&&screen!=Screen.HOME){showHome();return;}
        super.onBackPressed();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PREVIEW_PLAYER&&result==RESULT_OK&&lineup!=null&&data!=null){
            String id=data.getStringExtra("tune");
            for(Models.Channel channel:lineup.channels)if(channel.id.equals(id)){play(channel);break;}
        }
    }
