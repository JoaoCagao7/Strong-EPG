package net.streamnova.tv;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;
import net.streamnova.tv.LibraryPage.Entry;

final class PreviewHome extends TvDesign {
    private static final java.util.regex.Pattern CRICKET=java.util.regex.Pattern.compile("(?i)\\b(?:odi|cricket|ckreckt|t20|ipl)\\b");
    interface ShelfWatch {void play(Models.Channel channel,List<Models.Channel> list);}
    interface Watch {void play(Models.Channel channel);}
    TextView progress;
    private final MainActivity host;
    private final WatchHistory history;
    private final int cardWidth;
    private final List<String> recentMedia=new ArrayList<>(),unfinished=new ArrayList<>();
    private final Map<String,Entry> cached=new HashMap<>();
    PreviewHome(MainActivity activity){
        super(activity);host=activity;history=new WatchHistory(host,host.watchAccount());
        cardWidth=(context.getResources().getConfiguration().screenWidthDp-81)/5-8;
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
        for(String k:recentMedia)if(history.position(media(k))>0&&unfinished.size()<12)unfinished.add(k);
    }
    private String media(String k){return k.startsWith("Movie/")?k:history.lastEpisode(k);}
    private String name(String k){return history.store.getString("name/"+k,"");}
    private String art(String k){return cached.containsKey(k)?cached.get(k).image():history.store.getString("art/"+k,"");}
    View build(List<Models.Channel> favourites,List<Models.Channel> recent,List<Models.Channel> live,
               List<Models.Channel> sports,GuideRepository guide,Runnable grid,Runnable choose,Watch match,ShelfWatch watch){
        ScrollView scroll=new ScrollView(context);scroll.setVerticalScrollBarEnabled(false);scroll.setBackgroundColor(INK);
        LinearLayout page=column();scroll.addView(page);
        FrameLayout hero=new FrameLayout(context);page.addView(hero,-1,dp(Math.min(275,context.getResources().getConfiguration().screenHeightDp*47/100)));
        Models.Channel pick=null;
        for(Models.Channel c:sports){
            String event=guide.nowText(c);
            if(SportPage.MATCH.matcher(event).find()&&!Discovery.adult(event)&&!CRICKET.matcher(c.name+" "+event).find()){pick=c;break;}
        }
        final Models.Channel featured=pick;
        final String key=unfinished.isEmpty()?null:unfinished.get(0);
        ImageView art=new ImageView(context);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if(key==null){
            boolean hockey=pick!=null&&(pick.name+" "+guide.nowText(pick)).toLowerCase(Locale.ROOT).matches(".*(nhl|hockey|leafs|bruins).*");
            art.setImageResource(hockey?R.drawable.ice:R.drawable.stadium);
        }else{art.setBackground(new GradientDrawable(GradientDrawable.Orientation.BL_TR,new int[]{INK,0xff183757,0xff5c4654}));
            ChannelArt.backdrop(art(key),art);}
        hero.addView(art,-1,-1);shade(hero);
        LinearLayout mark=wordmark(17);mark.setPadding(dp(18),0,0,0);hero.addView(mark,-2,dp(43));
        LinearLayout copy=column();copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(dp(26),dp(32),0,0);hero.addView(copy,dp(context.getResources().getConfiguration().screenWidthDp*6/10),-1);
        progress=label("",12,MIST,true);progress.setPadding(dp(10),0,dp(10),0);
        FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(-2,dp(32),Gravity.TOP|Gravity.END);badge.rightMargin=dp(100);hero.addView(progress,badge);
        String kicker=key!=null?(key.startsWith("Movie/")?"FEATURED MOVIE":"FEATURED SERIES"):featured==null?"STREAMNOVA SPORTS":"LIVE NOW";
        TextView tag=label(kicker,12,ICE,true);tag.setLetterSpacing(.18f);copy.addView(tag);
        TextView title=label(key!=null?name(key):featured==null?"Match centre":guide.nowText(featured),36,WHITE,true);
        title.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));title.setMaxLines(2);copy.addView(title);
        String details=key!=null?(history.episodeLabel(key)+"    Resume from "+WatchHistory.time(history.position(media(key)))).trim():
            featured==null?"Explore the live TV schedule":"Live on "+featured.display;
        TextView detail=label(details,15,WHITE,false);detail.setSingleLine();copy.addView(detail,-1,dp(28));
        LinearLayout buttons=new LinearLayout(context);buttons.setPadding(0,dp(12),0,0);copy.addView(buttons);
        TextView cta=key!=null?primary("▶   Resume",()->host.openMedia(key,true)):
                primary(featured==null?"Open TV guide":"Match details",featured==null?grid:()->match.play(featured));
        spotlight(cta);item(buttons,cta,136,36);
        if(key!=null)item(buttons,action("More info",()->host.openMedia(key,false)),119,36);
        if(featured!=null||key!=null)item(buttons,action("Open TV guide",grid),142,36);
        LinearLayout rows=column();rows.setPadding(dp(22),0,0,dp(22));page.addView(rows);
        if(!unfinished.isEmpty()){
            LinearLayout row=row(rows,"Continue Watching");
            for(String k:unfinished)mediaTile(row,k,true);
        }
        channels(rows,"Live now",live,guide,watch);
        if(!recent.isEmpty()||!recentMedia.isEmpty())channels(rows,"Recently watched",recent,guide,watch);
        if(favourites.isEmpty())item(row(rows,"My favourites"),action("☆   Choose favourite channels",choose),254,46);
        else channels(rows,"My favourites",favourites,guide,watch);
        scroll.post(cta::requestFocus);return scroll;
    }
    private LinearLayout row(LinearLayout parent,String title){
        TextView head=label(title,18,WHITE,true);head.setPadding(dp(4),0,0,0);parent.addView(head,-1,dp(33));
        HorizontalScrollView scroll=new HorizontalScrollView(context);scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout list=new LinearLayout(context);list.setPadding(dp(3),dp(3),dp(4),dp(5));scroll.addView(list);parent.addView(scroll);
        return list;
    }
    private FrameLayout tile(LinearLayout list,String image,String title,String sub,boolean channel){
        FrameLayout box=new FrameLayout(context);focus(box,TILE);spotlight(box);box.setPadding(dp(3),dp(3),dp(3),dp(3));
        item(list,box,cardWidth,cardWidth*9/16);
        ImageView picture=new ImageView(context);picture.setScaleType(channel?ImageView.ScaleType.FIT_CENTER:ImageView.ScaleType.CENTER_CROP);
        picture.setBackground(new GradientDrawable(GradientDrawable.Orientation.BL_TR,new int[]{0xff14151a,0xff263042,0xff17191e}));
        if(channel)picture.setPadding(dp(8),dp(6),dp(8),dp(30));
        if(channel)ChannelArt.load(image,picture);else ChannelArt.landscape(image,picture);
        box.addView(picture,-1,-1);
        LinearLayout caption=column();caption.setGravity(Gravity.BOTTOM);caption.setPadding(dp(8),0,dp(7),dp(7));
        caption.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xfb060609,0xb009090c,0x0009090c}));
        TextView heading=label(title,14,WHITE,true);heading.setSingleLine();caption.addView(heading);
        if(!sub.isEmpty()){TextView detail=label(sub,12,MIST,false);detail.setSingleLine();caption.addView(detail);}
        box.addView(caption,new FrameLayout.LayoutParams(-1,dp(59),Gravity.BOTTOM));
        return box;
    }
    private void mediaTile(LinearLayout row,String key,boolean resume){
        FrameLayout box=tile(row,art(key),name(key),history.episodeLabel(key),false);
        box.setContentDescription((resume?"Continue Watching":"Recently watched")+", "+name(key));
        box.setOnClickListener(v->host.openMedia(key,resume));
        box.setOnLongClickListener(v->{host.openMedia(key,false);return true;});
        int percent=history.percent(media(key));
        if(percent>0&&percent<100)box.addView(meter(percent),new FrameLayout.LayoutParams(-1,dp(5),Gravity.BOTTOM));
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
            if(row.getChildCount()>=16)break;
            Models.Channel ch=stations.get(id);
            if(ch==null){mediaTile(row,id,false);continue;}
            String show=guide.nowText(ch);
            FrameLayout box=tile(row,ch.logo,ch.display,"Schedule unavailable".equals(show)?"":show,true);
            box.setContentDescription(ch.display+", "+show);
            Models.Programme p=host.programmeAt(ch,System.currentTimeMillis());
            if(p!=null)box.addView(meter((int)(100*(System.currentTimeMillis()-p.start)/Math.max(1,p.end-p.start))),
                    new FrameLayout.LayoutParams(-1,dp(5),Gravity.BOTTOM));
            box.setOnLongClickListener(v->{host.channelOptions(ch,()->watch.play(ch,channels),mixed);return true;});
            box.setOnClickListener(v->watch.play(ch,channels));
        }
    }
}
