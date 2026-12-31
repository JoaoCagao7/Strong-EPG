package net.streamnova.tv;

import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;
import net.streamnova.tv.LibraryPage.Entry;

final class PreviewHome extends TvDesign {
    private static final int[] SCENES={R.drawable.collection_1,R.drawable.collection_2,R.drawable.collection_0};
    private static final int[] COLOURS={0xff39373e,0xff571523,0xff27282d,0xff35212b,0xff262832,0xff391523};
    private final int cardHeight;
    private final List<LinearLayout> lanes=new ArrayList<>();
    interface ShelfWatch {void play(Models.Channel channel,List<Models.Channel> list);}
    interface Watch {void play(Models.Channel channel);}
    TextView progress;
    private final MainActivity host;
    private final WatchHistory history;
    private final int cardWidth;
    private final List<String> recentMedia=new ArrayList<>(),unfinished=new ArrayList<>();
    private final Map<String,List<ImageView>> needsArt=new HashMap<>();
    private final Map<String,Entry> cached=new HashMap<>();
    PreviewHome(MainActivity activity){
        super(activity);host=activity;history=new WatchHistory(host,host.watchAccount());
        GuideFixture.history(history,host);
        android.content.res.Configuration screen=context.getResources().getConfiguration();
        cardWidth=(screen.screenWidthDp-117)/3-6;
        cardHeight=Math.min(cardWidth*9/16,screen.screenHeightDp*29/100);
        CategorySettings movies=host.mediaPrefs(true),shows=host.mediaPrefs(false);
        Catalogue.Data films=host.catalogue(true).peek(),series=host.catalogue(false).peek();
        for(String key:history.store.getAll().keySet()){
            if(!key.startsWith("recent/Movie/")&&!key.startsWith("recent/Series/"))continue;
            String k=key.substring(7),name=name(k);
            boolean film=k.startsWith("Movie/");
            if(name.isEmpty()||Discovery.adult(name)||(film?movies:shows).hidden(history.store.getString("category/"+k,"")))continue;
            Catalogue.Data data=film?films:series;
            if(data!=null){
                Entry item=data.index.get(k.substring(k.indexOf('/')+1));
                if(item==null||!item.safe()||(film?movies:shows).hidden(item.category))continue;
                cached.put(k,item);
            }
            recentMedia.add(k);
        }
        Collections.sort(recentMedia,(a,b)->Long.compare(history.recent(b),history.recent(a)));
        if(history.settings.getBoolean("homeResume/"+host.watchAccount(),true))
            for(String k:recentMedia)if(history.onShelf(k,media(k))&&unfinished.size()<12)unfinished.add(k);
    }
    private String media(String k){return k.startsWith("Movie/")?k:history.lastEpisode(k);}
    private String name(String k){return Entry.cleanTitle(history.store.getString("name/"+k,""));}
    private String art(String k){return cached.containsKey(k)?cached.get(k).image():history.store.getString("art/"+k,"");}
    private Banner hero;
    private TextView tag,sub,cta,competition;
    private Runnable sports,liveGrid;
    private SportPage.Index index;
    private final Runnable refresh=()->present(index);
    void present(SportPage.Index fresh){
        index=fresh;
        hero.removeCallbacks(refresh);
        long now=System.currentTimeMillis(),next=Long.MAX_VALUE;
        TeamPrefs prefs=new TeamPrefs(host);
        SportPage.Event[] slots=new SportPage.Event[5];
        if(index!=null)for(SportPage.Event e:index.events){
            if(e.start==Long.MAX_VALUE||e.end<=now||e.feeds.isEmpty())continue;
            boolean live=e.start<=now;
            boolean follows=prefs.follows(e);
            if(!live){
                next=Math.min(next,e.start);
                if(follows&&e.start>now+3600000)next=Math.min(next,e.start-3600000);
            }else next=Math.min(next,e.end);
            int rank=follows&&live?0:follows&&e.start-now<=3600000?1:live&&prefs.league(e)?2:live?3:4;
            if(slots[rank]==null)slots[rank]=e;
        }
        slides.clear();
        for(int i=0;i<slots.length;i++){
            if(i==(history.settings.getBoolean("resumeFirst/"+host.watchAccount(),false)?0:3)&&!unfinished.isEmpty())slides.add(null);
            if(slots[i]!=null)slides.add(slots[i]);
        }
        if(slides.isEmpty())slides.add(null);
        position=0;
        hero.feature(slides.get(0));
        more.setVisibility(slides.size()>1?View.VISIBLE:View.GONE);
        if(next!=Long.MAX_VALUE)hero.postDelayed(refresh,Math.max(1000,next-now+100));
    }
    private final List<SportPage.Event> slides=new ArrayList<>();
    private int position;
    private TextView more;
    private final class Banner extends FrameLayout implements Runnable {
        private final ImageView[] art={new ImageView(host),new ImageView(host)};
        private final LinearLayout indicators=new LinearLayout(host);
        private final boolean animate=!TvPerformance.reduceMotion(host);
        private int scene,layerIndex;
        private SportPage.Event featured;
        void feature(SportPage.Event e){
            
            boolean changed=featured!=e;
            featured=e;
            removeCallbacks(this);
            if(changed){
                scene=0;layerIndex=0;
                for(ImageView layer:art)layer.animate().cancel();
                art[1].setAlpha(0f);art[1].setImageDrawable(null);
                if(e==null)art[0].setImageResource(SCENES[0]);
                else if(e.special()!=0)art[0].setImageResource(e.special());
                else art[0].setImageDrawable(new MatchArt(context,e));
            }
            indicators.setVisibility(e==null?VISIBLE:INVISIBLE);
            if(e==null){
                competition.setText("");tag.setBackground(null);tag.setTextColor(ICE);
                title.setTextSize(36);
                if(!unfinished.isEmpty()){
                    String k=unfinished.get(0);
                    tag.setText("CONTINUE WATCHING");title.setText(name(k));sub.setText(history.percent(media(k))==0?"Up next   "+history.episodeLabel(k):history.percent(media(k))+"% watched");
                    cta.setText("▶   Resume");cta.setOnClickListener(v->host.openMedia(k,true));
                    if(!android.text.TextUtils.isEmpty(art(k)))ChannelArt.load(art(k),art[1]);
                    art[1].setAlpha(1);indicators.setVisibility(INVISIBLE);
                }else{
                    tag.setText("STREAMNOVA   /   EXPLORE");showScene();postpone();
                }
                return;
            }
            boolean live=e.start<=System.currentTimeMillis();
            tag.setBackground(Glass.surface(host,0xfffa2545,0xffcc0023,0,13));
            tag.setTextColor(WHITE);tag.setText(live?"   LIVE   ":"   UP NEXT   ");
            competition.setText(e.caption().toUpperCase(Locale.ROOT));
            title.setTextSize(Math.min(38,Math.max(21,Math.round(context.getResources().getConfiguration().screenWidthDp*.91f/Math.max(1,e.name.length())))));
            title.setText(e.name);
            java.text.DateFormat clock=android.text.format.DateFormat.getTimeFormat(host);
            String day=android.text.format.DateUtils.isToday(e.start)?"Today":
                android.text.format.DateUtils.getRelativeTimeSpanString(e.start,System.currentTimeMillis(),
                    android.text.format.DateUtils.DAY_IN_MILLIS).toString();
            String schedule=live&&!android.text.format.DateUtils.isToday(e.start)
                ?"Live until "+clock.format(new Date(e.end))
                :day+"    "+clock.format(new Date(e.start))+" – "+clock.format(new Date(e.end));
            sub.setText(schedule+
                (e.feeds.size()>1?"     •     "+e.feeds.size()+" broadcasts":""));
            cta.setText(live?"▶   Watch live":"Explore Sports");
            cta.setOnClickListener(v->host.openFixture(e));
        }
        private final String[] names={"Movies","Series","Live TV"};
        private void showScene(){
            title.setText(names[scene]);sub.setText("Explore your library and live channels");
            cta.setText("Open "+names[scene]);
            cta.setOnClickListener(v->{if(scene==2)liveGrid.run();else host.browseLibrary(scene==0);});
        }
        private final TextView title=label(names[0],44,WHITE,true);
        Banner(){
            super(host);
            int width=context.getResources().getConfiguration().screenWidthDp-70;
            for(ImageView layer:art){
                layer.setScaleType(ImageView.ScaleType.CENTER_CROP);
                addView(layer,new FrameLayout.LayoutParams(dp(width*.94f),-1,Gravity.END));
            }
            art[0].setImageResource(SCENES[0]);
            View fade=new View(host);
            fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{INK,0xdf060609,0x84060609,0x06060609,0x00060609}));
            addView(fade,new FrameLayout.LayoutParams(dp(width*.94f),-1,Gravity.END));
            View base=new View(host);
            base.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                    new int[]{INK,0x5509090c,0x0009090c}));
            addView(base,new FrameLayout.LayoutParams(-1,dp(122),Gravity.BOTTOM));
            indicators.setGravity(Gravity.CENTER_VERTICAL);
            if(animate)indicate();
        }
        private void indicate(){
            indicators.removeAllViews();
            for(int i=0;i<SCENES.length;i++){
                View dot=new View(host);dot.setBackground(shape(i==scene?0xffef2241:0xff8a8a92,0));
                item(indicators,dot,i==scene?24:5,4);
            }
        }
        void postpone(){
            removeCallbacks(this);
            if(featured==null&&unfinished.isEmpty()&&animate&&isAttachedToWindow()&&hasWindowFocus()&&isShown())postDelayed(this,12000);
        }
        @Override public void onWindowFocusChanged(boolean has){super.onWindowFocusChanged(has);postpone();}
        @Override protected void onDetachedFromWindow(){
            removeCallbacks(refresh);removeCallbacks(this);for(ImageView layer:art)layer.animate().cancel();
            super.onDetachedFromWindow();
        }
        @Override public void run(){
            if(!isShown()||!hasWindowFocus()||!host.inForeground())return;
            scene=(scene+1)%SCENES.length;showScene();Glass.entrance(title);
            layerIndex=1-layerIndex;ImageView next=art[layerIndex];
            next.setImageResource(SCENES[scene]);
            if(layerIndex==1)next.setAlpha(0f);
            art[1].animate().alpha(layerIndex).setDuration(560).start();
            indicate();postpone();
        }
    }
    View build(List<Models.Channel> favourites,List<Models.Channel> recent,GuideRepository guide,
               Runnable grid,Runnable choose,Runnable sports,ShelfWatch watch){
        liveGrid=grid;hero=new Banner();this.sports=sports;
        LinearLayout page=new LinearLayout(context){
            @Override public boolean dispatchKeyEvent(KeyEvent e){
                if(e.getAction()==KeyEvent.ACTION_DOWN)hero.postpone();
                int key=e.getKeyCode();
                if(key==KeyEvent.KEYCODE_DPAD_LEFT&&e.getAction()==KeyEvent.ACTION_DOWN){
                    for(LinearLayout lane:lanes)if(lane.getChildCount()>0&&lane.getChildAt(0).hasFocus()){
                        host.focusActiveTab();return true;
                    }
                }
                if(key!=KeyEvent.KEYCODE_DPAD_UP&&key!=KeyEvent.KEYCODE_DPAD_DOWN)return super.dispatchKeyEvent(e);
                if(e.getAction()==KeyEvent.ACTION_DOWN){
                    for(int i=0;i<lanes.size();i++)if(lanes.get(i).hasFocus()){
                        int dest=i+(key==KeyEvent.KEYCODE_DPAD_DOWN?1:-1);
                        if(dest>=0&&dest<lanes.size()){
                            LinearLayout lane=lanes.get(dest);
                            int index=lanes.get(i).indexOfChild(lanes.get(i).getFocusedChild());
                            index=Math.max(0,Math.min(index,lane.getChildCount()-1));
                            while(index>0&&lane.getChildAt(index).getVisibility()!=View.VISIBLE)index--;
                            if(lane.getChildCount()>0)lane.getChildAt(index).requestFocus();
                        }
                        break;
                    }
                }
                return true;
            }
        };
        page.setOrientation(LinearLayout.VERTICAL);
        int height=context.getResources().getConfiguration().screenHeightDp;
        page.addView(hero,-1,dp(Math.max(247,Math.round(height*(unfinished.isEmpty()?.55f:.63f)))));
        ScrollView viewport=new ScrollView(context);
        viewport.setFillViewport(true);viewport.setVerticalScrollBarEnabled(false);
        viewport.addView(page);
        LinearLayout copy=column();copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(dp(28),dp(20),0,0);hero.addView(copy,-1,-1);
        LinearLayout brand=wordmark(18);brand.removeViewAt(0);
        FrameLayout.LayoutParams logo=new FrameLayout.LayoutParams(-2,dp(36),Gravity.TOP|Gravity.START);
        logo.leftMargin=dp(24);logo.topMargin=dp(7);hero.addView(brand,logo);
        progress=label("",12,MIST,true);progress.setBackground(Glass.pane(host));progress.setPadding(dp(10),0,dp(10),0);
        FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(-2,dp(32),Gravity.TOP|Gravity.END);badge.rightMargin=dp(294);badge.topMargin=dp(7);hero.addView(progress,badge);
        LinearLayout user=new LinearLayout(context);user.setGravity(Gravity.CENTER_VERTICAL);host.profileBadge(user);
        FrameLayout.LayoutParams corner=new FrameLayout.LayoutParams(-2,dp(36),Gravity.TOP|Gravity.END);
        corner.topMargin=dp(6);corner.rightMargin=dp(119);hero.addView(user,corner);
        tag=label("SPORTS   /   SPOTLIGHT",11,ICE,true);tag.setLetterSpacing(.18f);
        LinearLayout flags=new LinearLayout(context);flags.setGravity(Gravity.CENTER_VERTICAL);
        flags.addView(tag,-2,dp(22));competition=label("",12,WHITE,true);competition.setLetterSpacing(.09f);
        competition.setPadding(dp(12),0,0,0);flags.addView(competition);
        copy.addView(flags,-2,dp(24));
        hero.title.setSingleLine();hero.title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        copy.addView(hero.title,dp(context.getResources().getConfiguration().screenWidthDp*.55f),dp(56));
        sub=label("Find broadcasts and upcoming games",15,MIST,false);
        sub.setGravity(Gravity.TOP);copy.addView(sub,-1,dp(37));
        LinearLayout buttons=new LinearLayout(context);copy.addView(buttons);lanes.add(buttons);
        cta=primary("Explore Sports",sports);
        android.graphics.drawable.StateListDrawable play=new android.graphics.drawable.StateListDrawable();
        play.addState(new int[]{android.R.attr.state_focused},Glass.surface(context,WHITE,0xffe6e6e9,WHITE,24));
        play.addState(new int[]{},Glass.surface(context,0xe92c262e,0xce17161b,0x63ffffff,24));
        cta.setBackground(play);
        cta.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);cta.setTextColor(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_focused},{}},new int[]{INK,WHITE}));cta.setFocusableInTouchMode(true);spotlight(cta);item(buttons,cta,162,43);
        TextView search=action("Search",host::openSearch);Glass.pill(search,false);item(buttons,search,98,43);
        more=action("Next",()->{if(!slides.isEmpty()){position=(position+1)%slides.size();hero.feature(slides.get(position));}});
        more.setContentDescription("Next spotlight");Glass.pill(more,false);item(buttons,more,74,43);
        TextView personalize=action("Personalize",()->new LibraryTools(host,history).personalize());
        Glass.pill(personalize,false);item(buttons,personalize,124,43);
        for(int i=0;i<buttons.getChildCount();i++)buttons.getChildAt(i).setOnFocusChangeListener((v,on)->{
            if(on)viewport.smoothScrollTo(0,0);
        });
        copy.addView(hero.indicators,-2,dp(35));
        LinearLayout rows=column();rows.setPadding(dp(22),0,0,dp(20));page.addView(rows);
        android.content.SharedPreferences local=host.getSharedPreferences("tv_settings",0);
        Runnable resumeRow=()->{
            if(unfinished.isEmpty())return;
            LinearLayout continuing=row(rows,"Continue Watching");
            for(String k:unfinished)mediaTile(continuing,k,true);
        };
        boolean shortcutsFirst=local.getBoolean("shortcutsFirst/"+host.watchAccount(),false);
        if(!shortcutsFirst)resumeRow.run();
        LinearLayout gateways=new LinearLayout(context);lanes.add(gateways);
        gateways.setPadding(dp(2),dp(2),dp(14),dp(12));
        rows.addView(gateways,-1,dp(Math.max(99,Math.round(height*.205f))));
        portal(gateways,"Live TV",R.drawable.collection_0,grid);
        portal(gateways,"Movies",R.drawable.collection_1,()->host.browseLibrary(true));
        portal(gateways,"Series",R.drawable.collection_2,()->host.browseLibrary(false));
        if(shortcutsFirst)resumeRow.run();
        if(local.getBoolean("homeStars/"+host.watchAccount(),true)){
        if(favourites.isEmpty()){
            LinearLayout empty=new LinearLayout(context);lanes.add(empty);
            empty.setGravity(Gravity.CENTER_VERTICAL);empty.setPadding(dp(4),0,0,0);rows.addView(empty,-1,dp(49));
            LinearLayout choice=new LinearLayout(context);choice.setGravity(Gravity.CENTER_VERTICAL);
            choice.addView(label("My favourites",17,WHITE,true),dp(144),-1);
            TextView add=action("☆   Choose favourite channels",choose);choice.addView(add,dp(248),dp(37));
            empty.addView(choice,-2,-1);
            // Keep the directional focus target on the actual button.
            lanes.set(lanes.size()-1,choice);
            choice.removeViewAt(0);empty.addView(label("My favourites",17,WHITE,true),0,new LinearLayout.LayoutParams(dp(144),-1));
        }
        else channels(rows,"My favourites",favourites,guide,watch);
        }
        if(local.getBoolean("homeRecent/"+host.watchAccount(),true)&&(!recent.isEmpty()||!recentMedia.isEmpty()))channels(rows,"Recently watched",recent,guide,watch);

        if(!needsArt.isEmpty()){
            String account=host.watchAccount();
            for(boolean movie:new boolean[]{true,false}){
                Set<String> ids=new HashSet<>();
                String type=movie?"Movie/":"Series/";
                for(String key:needsArt.keySet())if(key.startsWith(type))ids.add(key.substring(type.length()));
                if(ids.isEmpty())continue;
                Catalogue catalogue=host.catalogue(movie);
                ChannelArt.recover(catalogue,ids,page,images->{
                    if(!page.isAttachedToWindow()||!account.equals(host.watchAccount()))return;
                    for(Map.Entry<String,String> entry:images.entrySet()){
                        String key=type+entry.getKey();
                        List<ImageView> views=needsArt.get(key);
                        if(views!=null)for(ImageView view:views)
                            if(view.getDrawable()==null)ChannelArt.history(account,key,entry.getValue(),view);
                    }
                });
            }
        }
        page.post(()->{if(page.isAttachedToWindow()){cta.requestFocus();hero.postpone();}});
        Glass.entrance(viewport);
        return viewport;
    }
    private void portal(LinearLayout lane,String name,int asset,Runnable open){
        FrameLayout key=new FrameLayout(context);key.setContentDescription(name);
        focus(key,TILE);spotlight(key);key.setOnClickListener(v->open.run());
        key.setPadding(dp(3),dp(3),dp(3),dp(3));
        FrameLayout surface=new FrameLayout(context);
        surface.setBackground(shape(TILE,0));surface.setClipToOutline(true);
        ImageView image=new ImageView(context);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImageResource(asset);surface.addView(image,-1,-1);
        TextView label=label(name,22,WHITE,true);label.setPadding(dp(17),0,0,0);
        label.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0x99100b10,0x09000000}));
        surface.addView(label,-1,-1);key.addView(surface,-1,-1);
        LinearLayout.LayoutParams position=new LinearLayout.LayoutParams(0,-1,1);position.rightMargin=dp(9);
        lane.addView(key,position);
    }
    private LinearLayout row(LinearLayout parent,String title){
        TextView head=label(title,17,WHITE,true);head.setPadding(dp(4),0,0,0);parent.addView(head,-1,dp(33));
        HorizontalScrollView scroll=new HorizontalScrollView(context);scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout list=new LinearLayout(context);lanes.add(list);list.setPadding(dp(3),dp(3),dp(4),dp(5));scroll.addView(list);parent.addView(scroll);
        return list;
    }
    private FrameLayout tile(LinearLayout list,String image,String title,String sub,String mediaKey){
        boolean channel=mediaKey==null;
        FrameLayout box=new FrameLayout(context);focus(box,TILE);spotlight(box);box.setPadding(dp(3),dp(3),dp(3),dp(3));
        item(list,box,cardWidth,cardHeight);
        ImageView picture=new ImageView(context);picture.setScaleType(channel?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP);
        int colour=COLOURS[list.indexOfChild(box)%COLOURS.length];
        GradientDrawable panel=new GradientDrawable(GradientDrawable.Orientation.TR_BL,new int[]{colour,0xff131217});
        panel.setCornerRadius(dp(19));picture.setBackground(panel);picture.setClipToOutline(true);
        if(channel)picture.setPadding(dp(5),dp(1),dp(5),dp(29));
        if(channel)ChannelArt.load(image,picture);
        else{
            ChannelArt.history(host.watchAccount(),mediaKey,image,picture);
            if(image==null||image.isEmpty()){
                if(!needsArt.containsKey(mediaKey))needsArt.put(mediaKey,new ArrayList<>());
                needsArt.get(mediaKey).add(picture);
            }
        }
        box.addView(picture,-1,-1);
        LinearLayout caption=column();caption.setGravity(Gravity.BOTTOM);caption.setPadding(dp(5),0,dp(5),dp(channel?5:17));
        caption.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xe0060609,0x8709090c,0x0009090c}));
        TextView heading=label(title,channel?13:18,WHITE,true);heading.setGravity(channel?Gravity.CENTER:Gravity.START);heading.setPadding(channel?0:dp(9),0,0,0);heading.setSingleLine();caption.addView(heading);
        if(!sub.isEmpty()){TextView detail=label(sub,11,WHITE,false);detail.setGravity(Gravity.CENTER);detail.setSingleLine();caption.addView(detail);}
        box.addView(caption,new FrameLayout.LayoutParams(-1,dp(channel?47:76),Gravity.BOTTOM));
        return box;
    }
    private void mediaTile(LinearLayout row,String key,boolean resume){
        String sub=history.episodeLabel(key);
        if(sub.isEmpty()&&!resume)sub=key.startsWith("Movie/")?"Movie":"Series";
        FrameLayout box=tile(row,art(key),name(key),sub,key);
        box.setContentDescription((resume?"Continue Watching":"Recently watched")+", "+name(key));
        box.setOnClickListener(v->host.openMedia(key,resume));
        box.setOnLongClickListener(v->{
            new LibraryTools(host,history).homeTitle(key,name(key),resume);
            return true;
        });
        int percent=history.percent(media(key));
        if(percent>0&&percent<100){
            FrameLayout.LayoutParams bar=new FrameLayout.LayoutParams(-1,dp(5),Gravity.BOTTOM);
            bar.setMargins(dp(13),0,dp(13),dp(10));box.addView(meter(percent),bar);
        }
    }
    private void channels(LinearLayout rows,String title,List<Models.Channel> channels,GuideRepository guide,ShelfWatch watch){
        boolean mixed=title.equals("Recently watched");
        if(channels.isEmpty()&&!mixed)return;
        LinearLayout row=row(rows,title);
        Map<String,Models.Channel> stations=new HashMap<>();Map<String,Long> times=new HashMap<>();
        for(Models.Channel c:channels){
            stations.put(c.id,c);times.put(c.id,context.getSharedPreferences("tv_settings",0).getLong("tuned/"+host.watchAccount()+"/"+c.id,0));
        }
        List<String> ids=new ArrayList<>();for(Models.Channel c:channels)ids.add(c.id);
        if(mixed){
            for(String k:recentMedia){ids.add(k);times.put(k,history.recent(k));if(ids.size()>32)break;}
            Collections.sort(ids,(a,b)->Long.compare(times.get(b),times.get(a)));
        }
        for(String id:ids){
            if(mixed&&row.getChildCount()>=16)break;
            Models.Channel ch=stations.get(id);
            if(ch==null){mediaTile(row,id,false);continue;}
            String show=guide.nowText(ch);
            FrameLayout box=tile(row,ch.logo,ch.display,"Schedule unavailable".equals(show)?"":show,null);
            box.setContentDescription(ch.display+", "+show);
            Models.Programme p=host.programmeAt(ch,System.currentTimeMillis());
            if(p!=null)box.addView(meter((int)(100*(System.currentTimeMillis()-p.start)/Math.max(1,p.end-p.start))),
                    new FrameLayout.LayoutParams(-1,dp(5),Gravity.BOTTOM));
            box.setOnLongClickListener(v->{host.channelOptions(ch,()->watch.play(ch,channels),mixed);return true;});
            box.setOnClickListener(v->watch.play(ch,channels));
        }
    }
}
