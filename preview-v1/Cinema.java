package net.streamnova.tv;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.streamnova.tv.LibraryPage.Entry;
import net.streamnova.tv.LibraryPage.Metadata;

/** Shared presentation for the catalogue, film details and episode picker. */
final class Cinema extends TvDesign {
    private final MainActivity owner;
    private final WatchHistory history;

    Cinema(MainActivity owner, WatchHistory history) {
        super(owner);
        this.owner = owner;
        this.history = history;
    }
    interface Bind { void bind(View view, Entry item); }
    interface Pick { void open(Entry item); }

    String mediaKey(Entry e) {
        return e.type.equals("Series") ? history.lastEpisode(e.key()) : e.key();
    }

    private TextView lines(String value, int size, int colour, int count) {
        TextView view = label(value, size, colour, false);
        view.setMaxLines(count);
        view.setIncludeFontPadding(false);
        return view;
    }

    private FrameLayout background(Entry e) {
        FrameLayout frame = new FrameLayout(context);
        frame.setBackgroundColor(0xff24212a);
        ImageView art = new ImageView(context);
        boolean wide=e.meta.backdrop.startsWith("http")&&!e.meta.backdrop.equals(e.art);
        art.setScaleType(wide?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_END);
        frame.addView(art, new FrameLayout.LayoutParams(-1,-1,Gravity.END));
        ChannelArt.load(e.image(),art);
        View shade = new View(context);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xff090a0e,0xea090a0e,0xc7090a0e,0x4a090a0e,0x17090a0e}));
        frame.addView(shade,-1,-1);
        View floor = new View(context);
        floor.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x000d0d10,0x000d0d10,INK}));
        frame.addView(floor,-1,-1);
        return frame;
    }

    private String facts(Entry e) {
        Metadata m=e.meta;
        List<String> parts=new ArrayList<>();
        if(Metadata.score(m.rating)>0)parts.add("★ "+m.stars());
        for(String field:new String[]{m.year,m.duration,m.genre,e.quality})
            if(!field.isEmpty() && !field.equalsIgnoreCase("null"))parts.add(field);
        return TextUtils.join("    •    ",parts);
    }

    private LinearLayout heading(FrameLayout frame,Entry e,boolean compact) {
        LinearLayout copy=column();
        copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(dp(18),dp(6),dp(10),dp(7));
        int width=context.getResources().getConfiguration().screenWidthDp;
        frame.addView(copy,dp(Math.round(width*0.65f)),-1);
        TextView name=lines(e.name,compact?30:34,WHITE,1);
        name.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
        copy.addView(name);
        String facts=facts(e);
        if(!facts.isEmpty())copy.addView(lines(facts,14,WHITE,1));
        if(!e.summary.isEmpty()){
            TextView plot=lines(e.summary,15,MIST,compact?2:3);
            plot.setPadding(0,dp(4),0,dp(3));
            copy.addView(plot);
        }
        return copy;
    }

    View feature(Entry e,Runnable details,Runnable play) {
        FrameLayout hero=background(e);
        LinearLayout copy=heading(hero,e,true);
        LinearLayout row=new LinearLayout(context);
        row.setPadding(0,dp(5),0,0);
        if(e.type.equals("Movie") || history.position(mediaKey(e))>0)
            item(row,action(history.position(mediaKey(e))>0?"▶  Resume":"▶  Play",play),106,35);
        item(row,action(e.type.equals("Movie")?"Movie details":"Choose season",details),141,35);
        copy.addView(row);
        return hero;
    }

    private ProgressBar progress() {
        ProgressBar line=new ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal);
        line.setProgressTintList(android.content.res.ColorStateList.valueOf(0xfff12446));
        line.setMax(100);
        return line;
    }

    private final class Tile extends RecyclerView.ViewHolder {
        final ImageView image=new ImageView(context);
        final TextView title=lines("",14,WHITE,1);
        final TextView mark=lines("",12,WHITE,1);
        final TextView synopsis=lines("",13,MIST,2);
        final ProgressBar bar=progress();
        Tile(boolean episode) {
            super(new LinearLayout(context));
            LinearLayout card=(LinearLayout)itemView;
            card.setOrientation(LinearLayout.VERTICAL);
            focus(card,0xff1c1e25);
            card.setPadding(dp(3),dp(3),dp(3),dp(3));
            FrameLayout picture=new FrameLayout(context);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            picture.addView(image,-1,-1);
            View fade=new View(context);
            fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000,0x30000000,0xf5050609}));
            picture.addView(fade,-1,-1);
            mark.setBackground(shape(0xdc9d0c2e,0));
            mark.setPadding(dp(6),dp(2),dp(6),dp(2));
            picture.addView(mark,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END));
            title.setPadding(dp(7),0,dp(7),dp(7));
            title.setTypeface(Typeface.DEFAULT_BOLD);
            picture.addView(title,new FrameLayout.LayoutParams(-1,dp(31),Gravity.BOTTOM));
            picture.addView(bar,new FrameLayout.LayoutParams(-1,dp(9),Gravity.BOTTOM));
            card.addView(picture,new LinearLayout.LayoutParams(-1,0,1));
            if(episode){
                synopsis.setPadding(dp(6),0,dp(6),0);
                card.addView(synopsis,-1,dp(39));
            }
            int width=context.getResources().getConfiguration().screenWidthDp;
            RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(dp((width-72)/4),-1);
            lp.rightMargin=dp(8);
            card.setLayoutParams(lp);
        }
        void display(Entry e) {
            image.setImageDrawable(null);
            ChannelArt.load(e.image(),image);
            String key=mediaKey(e);
            boolean episode=e.series!=null;
            String text=episode?e.episode+". "+e.name:e.name;
            title.setText(text);
            synopsis.setText(episode&&e.summary.isEmpty()?"Episode "+e.episode+"  •  Select for details":e.summary);
            if(episode&&e.art.isEmpty()){
                image.setBackgroundColor(0xff293747);
                if(e.meta.backdrop.equals(e.series.image()))image.setImageDrawable(null);
            }
            int percent=history.percent(key);
            bar.setVisibility(percent>0 && percent<100?View.VISIBLE:View.GONE);
            bar.setProgress(percent);
            long age=System.currentTimeMillis()-e.meta.added;
            String badge="";
            if(history.completed(key))badge="✓";
            else if(episode && age>=0 && age<7L*86400000 && history.position(key)==0)badge="NEW";
            else if(episode)badge=e.meta.duration;
            else if(e.type.equals("Series"))badge=history.episodeLabel(e.key());
            mark.setText(badge);
            mark.setVisibility(badge.isEmpty()?View.GONE:View.VISIBLE);
        }
    }

    RecyclerView strip(List<Entry> entries,String label,Bind bind) {
        RecyclerView strip=new RecyclerView(context);
        strip.setLayoutManager(new LinearLayoutManager(context,LinearLayout.HORIZONTAL,false));
        strip.setItemAnimator(null);
        boolean episodes=label.equals("Episodes");
        strip.setAdapter(new RecyclerView.Adapter<Tile>(){
            public int getItemCount(){return entries.size();}
            public Tile onCreateViewHolder(ViewGroup parent,int type){return new Tile(episodes);}
            public void onBindViewHolder(Tile tile,int position){
                Entry entry=entries.get(position);
                tile.display(entry);
                bind.bind(tile.itemView,entry);
            }
        });
        return strip;
    }

    private String trailerId(String value) {
        if(value.matches("[A-Za-z0-9_-]{11}"))return value;
        Uri uri=Uri.parse(value);
        String host=uri.getHost();
        if(host==null)return "";
        String id="";
        if(host.equals("youtu.be"))id=uri.getLastPathSegment();
        if(host.equals("youtube.com")||host.equals("www.youtube.com")||host.equals("m.youtube.com"))
            id=uri.getQueryParameter("v");
        return id!=null && id.matches("[A-Za-z0-9_-]{11}")?id:"";
    }

    final class Details {
        final Dialog dialog=new Dialog(owner,R.style.StreamNovaFullscreen);
        final LinearLayout body=column();
        final LinearLayout actions=new LinearLayout(context);
        final Entry entry;
        final boolean movie;
        Details(Entry e) {
            entry=e;
            movie=e.type.equals("Movie");
            ScrollView scroll=new ScrollView(context);
            scroll.setBackgroundColor(INK);
            scroll.addView(body);
            dialog.setContentView(scroll);
            FrameLayout hero=background(e);
            body.addView(hero,-1,dp(movie?244:185));
            LinearLayout copy=heading(hero,e,false);
            if(movie && !e.meta.cast.isEmpty())copy.addView(lines("Cast   "+e.meta.cast,13,MIST,1));
            if(movie && !e.meta.director.isEmpty())copy.addView(lines("Director   "+e.meta.director,13,MIST,1));
            int seen=history.percent(mediaKey(e));
            if(seen>0 && seen<100){
                ProgressBar line=progress();
                line.setProgress(seen);
                copy.addView(line,dp(290),dp(12));
            }
            actions.setPadding(dp(18),0,0,dp(5));
            HorizontalScrollView options=new HorizontalScrollView(context);
            options.addView(actions);
            body.addView(options);
        }

        void option(String title,Runnable click) {
            TextView button=action(title,()->{dialog.dismiss();click.run();});
            item(actions,button,Math.min(266,Math.max(110,title.length()*8+24)),40);
        }
        void extras(String favourite,Runnable toggle) {
            String id=trailerId(entry.meta.trailer);
            if(!id.isEmpty()){
                item(actions,action("Trailer",()->{
                    try{
                        owner.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.youtube.com/watch?v="+id)));
                    }catch(android.content.ActivityNotFoundException | SecurityException ex){
                        Toast.makeText(context,"Install YouTube to open this trailer",Toast.LENGTH_SHORT).show();
                    }
                }),100,40);
            }
            option(favourite,toggle);
            option("Back",()->{});
        }
        void versions(List<Entry> choices,Pick play) {
            if(choices.size()<2)return;
            LinearLayout row=new LinearLayout(context);
            row.setPadding(dp(18),0,0,dp(6));
            item(row,label("Quality",15,MIST,true),80,37);
            for(Entry version:choices){
                String name=version.quality.equals("HD")?"Play HD version":version.quality;
                TextView button=action(name,()->{dialog.dismiss();play.open(version);});
                if(version.id.equals(entry.id))focus(button,0xff81203a);
                item(row,button,name.length()>10?153:96,37);
            }
            body.addView(row);
        }
        void related(List<Entry> suggestions,Pick select) {
            if(suggestions.isEmpty())return;
            TextView heading=label("More Like This",19,WHITE,true);
            heading.setPadding(dp(18),dp(6),0,dp(6));
            body.addView(heading);
            RecyclerView row=strip(suggestions,"Related",(v,item)->{
                v.setContentDescription(item.name);
                v.setOnClickListener(button->{dialog.dismiss();select.open(item);});
            });
            row.setPadding(dp(16),0,dp(16),0);
            body.addView(row,-1,dp(112));
        }

        private void episodes(FrameLayout panel,List<Entry> entries,Pick open,int start) {
            panel.removeAllViews();
            RecyclerView row=strip(entries,"Episodes",(v,episode)->{
                v.setContentDescription(episode.name);
                v.setOnClickListener(button->{dialog.dismiss();open.open(episode);});
            });
            panel.addView(row,-1,-1);
            if(start>0)row.scrollToPosition(start);
        }
        void seasons(List<List<Entry>> seasons,Entry resume,Pick open) {
            HorizontalScrollView tabs=new HorizontalScrollView(context);
            LinearLayout row=new LinearLayout(context);
            row.setPadding(dp(15),dp(6),dp(15),dp(6));
            tabs.addView(row);
            body.addView(tabs);
            FrameLayout panel=new FrameLayout(context);
            panel.setPadding(dp(15),0,dp(15),0);
            body.addView(panel,-1,dp(154));
            TextView active=null;
            for(List<Entry> season:seasons){
                TextView tab=action("Season "+season.get(0).season,()->{});
                item(row,tab,113,37);
                tab.setOnClickListener(v->{
                    for(int i=0;i<row.getChildCount();i++){
                        View child=row.getChildAt(i);
                        focus(child,child==v?0xff90152d:TILE);
                    }
                    episodes(panel,season,open,season.indexOf(resume));
                });
                if(season.contains(resume)||active==null)active=tab;
            }
            if(active!=null)active.performClick();
        }
        void show(){
            dialog.show();
            if(actions.getChildCount()>0)actions.getChildAt(0).requestFocus();
        }
    }
}
