package net.streamnova.tv;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.List;
import java.util.Locale;

final class PreviewHome extends TvDesign {
    private static final java.util.regex.Pattern CRICKET=java.util.regex.Pattern.compile("(?i)\\b(?:odi|cricket|ckreckt|t20|ipl)\\b");
    interface ShelfWatch {void play(Models.Channel channel,List<Models.Channel> list);}
    interface Watch { void play(Models.Channel channel); }
    TextView progress;
    PreviewHome(Activity activity){super(activity);}
    View build(List<Models.Channel> favourites,List<Models.Channel> recent,
               List<Models.Channel> sports,GuideRepository guide,Runnable grid,Runnable choose,Watch match,ShelfWatch watch){
        LinearLayout root=column();root.setBackgroundColor(INK);
        int width=context.getResources().getConfiguration().screenWidthDp;
        int height=context.getResources().getConfiguration().screenHeightDp;
        int gutter=Math.max(22,width/30);
        ScrollView scroll=new ScrollView(context);scroll.setVerticalScrollBarEnabled(false);root.addView(scroll);
        LinearLayout page=column();scroll.addView(page);
        FrameLayout hero=new FrameLayout(context);page.addView(hero,-1,dp(Math.max(210,height*55/100)));
        ImageView art=new ImageView(context);art.setImageResource(R.drawable.stadium);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);hero.addView(art,-1,-1);
        View fade=new View(context);fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xf2040914,0x98040914,0x05040914}));hero.addView(fade,-1,-1);
        LinearLayout content=column();content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(dp(gutter),0,dp(16),0);hero.addView(content,dp(width*6/10),-1);
        progress=label("",13,WHITE,true);progress.setPadding(dp(10),0,dp(10),0);progress.setBackgroundColor(0xdd14151b);
        FrameLayout.LayoutParams badge=new FrameLayout.LayoutParams(-2,dp(29),Gravity.TOP|Gravity.RIGHT);badge.setMargins(0,dp(8),dp(16),0);hero.addView(progress,badge);
        Models.Channel pick=null;
        for(Models.Channel c:sports)if(SportPage.MATCH.matcher(guide.nowText(c)).find()&&!CRICKET.matcher(c.name+" "+guide.nowText(c)).find()){pick=c;break;}
        final Models.Channel featured=pick;
        if(pick!=null && (pick.name+" "+guide.nowText(pick)).toLowerCase(Locale.ROOT).matches(".*(nhl|hockey|leafs|bruins).*"))art.setImageResource(R.drawable.ice);
        TextView kicker=label(featured==null?"STREAMNOVA SPORTS":"ON NOW  •  "+featured.display.toUpperCase(Locale.ROOT),14,ICE,true);
        kicker.setSingleLine();kicker.setLetterSpacing(.08f);content.addView(kicker);
        TextView title=label(featured==null?"Match centre":guide.nowText(featured),Math.min(56,Math.max(36,width/23)),WHITE,true);
        title.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));title.setMaxLines(2);content.addView(title);
        TextView detail=label(featured==null?"Explore the live TV schedule":"Live on "+featured.display,17,WHITE,false);
        content.addView(detail);content.addView(new View(context),1,dp(14));
        TextView cta=action(featured==null?"Open TV guide":"Match details",featured==null?grid:()->match.play(featured));
        content.addView(cta,dp(140),dp(40));
        LinearLayout shelves=column();shelves.setPadding(dp(gutter),dp(8),0,dp(20));page.addView(shelves);
        if(!favourites.isEmpty())shelf(shelves,"My favourites",favourites,guide,watch,width);
        if(favourites.isEmpty()){
            shelves.addView(label("My favourites",21,WHITE,true),-1,dp(35));
            LinearLayout shortcuts=new LinearLayout(context);shelves.addView(shortcuts);
            TextView add=action("☆   Choose favourite channels",choose);focus(add,0xff712137);item(shortcuts,add,245,58);
            if(featured!=null)item(shortcuts,action("Open TV guide",grid),150,58);
        }
        shelf(shelves,"Recently watched",recent,guide,watch,width);
        root.post(cta::requestFocus);return root;
    }
    private void shelf(LinearLayout page,String name,List<Models.Channel> channels,GuideRepository guide,ShelfWatch watch,int width){
        MainActivity host=(MainActivity)context;
        boolean combined="Recently watched".equals(name);
        WatchHistory history=new WatchHistory(context,host.watchAccount());
        java.util.Map<View,Long> times=new java.util.HashMap<>();
        android.content.SharedPreferences live=context.getSharedPreferences("tv_settings",0);
        HorizontalScrollView scroller=new HorizontalScrollView(context);scroller.setHorizontalScrollBarEnabled(false);
        LinearLayout row=new LinearLayout(context);scroller.addView(row);
        int[] colours={0xff722335,0xff153966,0xff343455,0xff18474b,0xff2e4165};
        for(Models.Channel ch:channels){
            if(combined&&Discovery.adult(ch.name))continue;
            LinearLayout tile=column();
            times.put(tile,live.getLong("tuned/"+host.watchAccount()+"/"+ch.id,0));
            tile.setGravity(Gravity.CENTER);tile.setPadding(dp(8),dp(4),dp(8),dp(4));
            focus(tile,colours[(ch.display.hashCode() & 0x7fffffff)%colours.length]);
            ImageView logo=new ImageView(context);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);logo.setVisibility(View.GONE);
            tile.addView(logo,-1,dp(33));ChannelArt.load(ch.logo,logo);
            TextView station=label(ch.display,17,WHITE,true);station.setGravity(Gravity.CENTER);station.setSingleLine();tile.addView(station);
            String show=guide.nowText(ch);
            if(!"Schedule unavailable".equals(show)){TextView sub=label(show,12,MIST,false);sub.setSingleLine();tile.addView(sub);}
            tile.setOnLongClickListener(v->{((MainActivity)context).channelOptions(ch,()->watch.play(ch,channels),"Recently watched".equals(name));return true;});
            tile.setOnClickListener(v->watch.play(ch,channels));tile.setContentDescription(ch.display+", "+show);
            item(row,tile,Math.max(125,width/6-12),Math.max(68,width/12));
        }
        if(combined){
            CategorySettings movie=host.mediaPrefs(true),shows=host.mediaPrefs(false);
            java.util.List<String> keys=new java.util.ArrayList<>();
            for(String k:history.store.getAll().keySet())if(k.startsWith("recent/Movie/")||k.startsWith("recent/Series/"))keys.add(k.substring(7));
            java.util.Collections.sort(keys,(a,b)->Long.compare(history.recent(b),history.recent(a)));
            for(String k:keys){
                boolean film=k.startsWith("Movie/");
                String title=history.store.getString("name/"+k,"");
                String group=history.store.getString("category/"+k,"");
                if(title.isEmpty()||Discovery.adult(title)||(film?movie:shows).hidden(group))continue;
                LinearLayout item=column();focus(item,film?0xff3a2847:0xff14354b);
                item.setGravity(Gravity.CENTER);item.setPadding(dp(8),0,dp(8),0);
                TextView titleView=label(title,16,WHITE,true);titleView.setMaxLines(2);item.addView(titleView);
                item.addView(label(film?"Movie":"Series  "+history.episodeLabel(k),13,MIST,false));
                item.setContentDescription("Recently watched, "+title);
                item.setOnClickListener(v->host.openMedia(k,false));
                long time=history.recent(k);int at=0;
                while(at<row.getChildCount()&&times.get(row.getChildAt(at))>=time)at++;
                if(at>=16)break;
                times.put(item,time);
                LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(Math.max(125,width/6-12)),dp(Math.max(68,width/12)));
                params.rightMargin=dp(8);row.addView(item,at,params);
                if(row.getChildCount()>16)row.removeViewAt(16);
            }
        }
        if(row.getChildCount()>0){page.addView(label(name,21,WHITE,true),-1,dp(40));page.addView(scroller);}
    }
}
