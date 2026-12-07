package net.streamnova.tv;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.List;

final class PreviewHome extends TvDesign {
    interface Watch { void play(Models.Channel channel); }
    PreviewHome(Activity activity){super(activity);}
    View build(List<Models.Channel> favourites,List<Models.Channel> recent,GuideRepository guide,
               Runnable live,Runnable grid,Watch watch){
        ScrollView scroll=new ScrollView(context);scroll.setFillViewport(true);scroll.setBackgroundColor(INK);
        LinearLayout page=column();scroll.addView(page);
        FrameLayout hero=new FrameLayout(context);
        ImageView art=new ImageView(context);art.setImageResource(R.drawable.aurora);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);hero.addView(art,new FrameLayout.LayoutParams(-1,-1));
        View fade=new View(context);fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xed081421,0x77081421,0x11081421}));hero.addView(fade,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout content=column();content.setPadding(dp(28),dp(14),dp(24),dp(18));
        hero.addView(content,new FrameLayout.LayoutParams(-1,-1));page.addView(hero,-1,dp(222));
        TextView brand=label("STREAMNOVA  TV",17,ICE,true);brand.setLetterSpacing(.11f);content.addView(brand);
        content.addView(new View(context),new LinearLayout.LayoutParams(1,0,1));
        content.addView(label("Home",42,WHITE,true));
        LinearLayout nav=new LinearLayout(context);content.addView(nav);
        TextView liveButton=action("Live TV",live);item(nav,liveButton,120,42);item(nav,action("TV guide",grid),120,42);
        LinearLayout shelves=column();shelves.setPadding(dp(28),dp(10),dp(18),dp(14));page.addView(shelves);
        View first=shelf(shelves,"Favourite channels",favourites,guide,watch);
        if(first==null)shelves.addView(label("Select ☆ beside a channel in Live TV to add it here.",15,MIST,false));
        if(!recent.isEmpty())shelf(shelves,"Recently watched",recent,guide,watch);
        View initial=first==null?liveButton:first;
        scroll.post(initial::requestFocus);
        return scroll;
    }
    private View shelf(LinearLayout page,String name,List<Models.Channel> channels,GuideRepository guide,Watch watch){
        TextView title=label(name,20,WHITE,true);page.addView(title,-1,dp(40));
        if(channels.isEmpty())return null;
        HorizontalScrollView scroller=new HorizontalScrollView(context);scroller.setHorizontalScrollBarEnabled(false);
        LinearLayout row=new LinearLayout(context);scroller.addView(row);page.addView(scroller);
        View first=null;
        for(Models.Channel ch:channels){
            LinearLayout tile=column();tile.setGravity(Gravity.CENTER_VERTICAL);tile.setPadding(dp(12),0,dp(12),0);
            focus(tile,TILE);TextView station=label(ch.name,18,WHITE,true);station.setMaxLines(2);tile.addView(station);
            String show=guide.nowText(ch);TextView subtitle=label(show,13,MIST,false);subtitle.setSingleLine(true);tile.addView(subtitle);
            tile.setOnClickListener(v->watch.play(ch));tile.setContentDescription(ch.name+", "+show);
            item(row,tile,178,74);if(first==null)first=tile;
        }
        return first;
    }
}
