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
    interface SeasonMark {void set(List<Entry> season,boolean watched);}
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

    interface SeasonLoader {void load(List<Entry> entries,RecyclerView list,TextView counter);}
    private static final int HERO_ART=0x00ad0211;
    static boolean hasWide(Entry e){
        return !e.meta.backdrop.isEmpty()&&!e.image().equals(e.art);
    }
    void refreshArt(View root,Entry e){
        ImageView art=root.findViewById(HERO_ART);
        if(art!=null)ChannelArt.cinematic(e.image(),e.art,art);
    }
    private FrameLayout background(Entry e,boolean browsing) {
        FrameLayout frame = new FrameLayout(context);
        frame.setBackground(new GradientDrawable(GradientDrawable.Orientation.BL_TR,
            new int[]{INK,0xff190d13,0xff390c1b}));
        ImageView art=new ImageView(context);
        if(e.image()==null||e.image().isEmpty()){
            ImageView still=new ImageView(context);still.setScaleType(ImageView.ScaleType.CENTER_CROP);
            still.setImageResource(e.type.equals("Movie")?R.drawable.collection_1:R.drawable.collection_2);
            still.setAlpha(.57f);frame.addView(still,-1,-1);
        }
        art.setId(HERO_ART);
        frame.addView(art,new FrameLayout.LayoutParams(-1,-1));
        refreshArt(frame,e);
        shade(frame);
        return frame;
    }

    private String facts(Entry e,boolean compact) {
        Metadata m=e.meta;
        List<String> parts=new ArrayList<>();
        if(MediaFields.valid(m.rating,10)>0&&(compact||m.ratings.isEmpty()))parts.add("★ "+m.stars()+"/10");
        for(String field:new String[]{m.year,m.duration,m.genre,e.quality})
            if(!field.isEmpty() && !field.equalsIgnoreCase("null"))parts.add(field);
        return TextUtils.join("    •    ",parts);
    }

    private LinearLayout heading(FrameLayout frame,Entry e,boolean compact) {
        LinearLayout copy=column();
        copy.setGravity(Gravity.CENTER_VERTICAL);
        copy.setPadding(dp(compact?14:34),dp(compact?31:15),dp(10),dp(7));
        int width=context.getResources().getConfiguration().screenWidthDp;
        frame.addView(copy,dp(Math.round(width*0.65f)),-1);
        TextView kind=label(e.type.equals("Movie")?"MOVIE":"SERIES",12,ICE,true);
        kind.setLetterSpacing(.16f);copy.addView(kind,-1,dp(24));
        TextView name=lines(e.name,compact?32:35,WHITE,2);
        name.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        name.setLetterSpacing(-.035f);
        if(compact&&android.os.Build.VERSION.SDK_INT>=26){
            name.setAutoSizeTextTypeUniformWithConfiguration(19,32,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            name.setMaxHeight(dp(76));
        }
        if(!compact&&android.os.Build.VERSION.SDK_INT>=26){
            name.setAutoSizeTextTypeUniformWithConfiguration(20,35,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            name.setMaxHeight(dp(66));
        }
        copy.addView(name);
        String facts=facts(e,compact);
        if(!facts.isEmpty()){
            TextView factsLine=lines(facts,14,WHITE,1);factsLine.setPadding(0,dp(6),0,dp(4));copy.addView(factsLine);
        }
        if(!e.summary.isEmpty()){
            TextView plot=lines(e.summary,15,MIST,e.type.equals("Movie")?3:2);
            plot.setPadding(0,dp(4),0,dp(3));
            copy.addView(plot);
        }
        return copy;
    }

    /** One banner per open library. Switching cards only changes the binding. */
    final class Spotlight {
        final FrameLayout frame=new FrameLayout(context);
        final ImageView image=new ImageView(context);
        final TextView section=label("",12,ICE,true),title=lines("",37,WHITE,2),meta=lines("",15,WHITE,1);
        final TextView play=primary("Play",()->{}),more=action("Details",()->{});
        final ProgressBar line=progress();
        final boolean compact;
        Spotlight(boolean small){
            compact=small;
            frame.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{INK,0xff201017,0xff34141e}));
            image.setId(HERO_ART);frame.addView(image,-1,-1);
            shade(frame);
            LinearLayout copy=column();copy.setGravity(Gravity.CENTER_VERTICAL);
            copy.setPadding(dp(24),0,dp(9),0);
            frame.addView(copy,dp((int)(context.getResources().getConfiguration().screenWidthDp*.59f)),-1);
            section.setLetterSpacing(.14f);copy.addView(section,-1,dp(small?21:30));
            title.setTypeface(Typeface.DEFAULT_BOLD);title.setLetterSpacing(-.035f);
            if(android.os.Build.VERSION.SDK_INT>=26)title.setAutoSizeTextTypeUniformWithConfiguration(20,small?28:38,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            if(small)title.setSingleLine();
            copy.addView(title,-1,dp(small?37:57));
            copy.addView(meta,-1,dp(small?24:32));
            LinearLayout buttons=new LinearLayout(context);
            buttons.setPadding(0,dp(small?5:11),0,0);
            Glass.pill(more,false);item(buttons,play,161,small?35:42);item(buttons,more,130,small?35:42);
            copy.addView(buttons);copy.addView(line,dp(154),dp(11));
        }
        void bind(Entry e,Runnable details,Runnable start){
            boolean film=e.type.equals("Movie"),resume=history.resumable(e.key(),mediaKey(e));
            section.setText((film?"MOVIES":"SERIES")+(resume?"     /     CONTINUE WATCHING":""));
            title.setText(e.name);meta.setText(facts(e,true));
            play.setText(resume?"▶   Resume"+(film?"":"  "+history.episodeLabel(e.key())):film?"▶   Play":"▶   Play series");
            play.setSingleLine();play.setOnClickListener(v->start.run());
            more.setText(film?"Details":"Episodes");more.setOnClickListener(v->details.run());
            line.setVisibility(resume?View.VISIBLE:View.INVISIBLE);line.setProgress(history.percent(mediaKey(e)));
            image.setImageDrawable(null);
            refreshArt(frame,e);
        }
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
            focus(card,0xff141419);spotlight(card);
            card.setPadding(dp(3),dp(3),dp(3),dp(3));
            FrameLayout picture=new FrameLayout(context);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            picture.addView(image,-1,-1);
            View fade=new View(context);
            fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000,0x30000000,0xf5050609}));
            picture.addView(fade,-1,-1);
            mark.setBackground(shape(0xe5c50e30,0));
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
            RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(dp((width-72)/5),-1);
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
                image.setBackgroundColor(0xff251d23);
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
        SeasonLoader onSeason;
        final boolean movie;
        Details(Entry e) {
            entry=e;
            movie=e.type.equals("Movie");
            ScrollView scroll=new ScrollView(context);
            scroll.setBackground(Glass.ambient(context));scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(body);
            dialog.setContentView(scroll);
            FrameLayout hero=background(e,false);
            body.addView(hero,-1,dp(movie?270:186));
            LinearLayout copy=heading(hero,e,false);
            if(movie && !e.meta.cast.isEmpty())copy.addView(lines("Cast   "+e.meta.cast,13,MIST,1));
            if(movie && !e.meta.director.isEmpty())copy.addView(lines("Director   "+e.meta.director,13,MIST,1));
            int seen=history.percent(mediaKey(e));
            if(seen>0 && seen<100){
                ProgressBar line=progress();
                line.setProgress(seen);
                copy.addView(line,dp(290),dp(12));
            }
            if(!e.meta.ratings.isEmpty()){
                TextView scores=label(e.meta.ratings,15,WHITE,false);
                scores.setPadding(dp(34),dp(4),dp(20),dp(10));body.addView(scores);
            }
            actions.setPadding(dp(32),0,0,dp(8));
            HorizontalScrollView options=new HorizontalScrollView(context);
            options.addView(actions);
            body.addView(options);
        }

        void option(String title,Runnable click) {
            Runnable open=()->{dialog.dismiss();click.run();};
            TextView button=actions.getChildCount()==0?primary(title,open):action(title,open);
            if(actions.getChildCount()>0)Glass.pill(button,false);
            spotlight(button);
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
            TextView star=action(favourite,()->{});
            star.setOnClickListener(v->{
                toggle.run();
                star.setText(history.favourite(entry.key())?"Remove from favourites":"Add to favourites");
                star.requestFocus();
            });
            Glass.pill(star,false);spotlight(star);item(actions,star,206,40);
            option("Back",()->{});
        }
        void versions(List<Entry> choices,Pick play) {
            if(choices.size()<2)return;
            LinearLayout row=new LinearLayout(context);
            row.setPadding(dp(32),0,0,dp(6));
            item(row,label("Quality",15,MIST,true),80,37);
            for(Entry version:choices){
                String name=version.quality.equals("HD")?"Play HD version":version.quality;
                TextView button=action(name,()->{dialog.dismiss();play.open(version);});
                Glass.pill(button,version.id.equals(entry.id));
                item(row,button,name.length()>10?153:96,37);
            }
            body.addView(row);
        }
        void related(List<Entry> suggestions,Pick select) {
            if(suggestions.isEmpty())return;
            TextView heading=label("More Like This",19,WHITE,true);
            heading.setPadding(dp(32),dp(7),0,dp(7));
            body.addView(heading);
            RecyclerView row=strip(suggestions,"Related",(v,item)->{
                v.setContentDescription(item.name);
                v.setOnClickListener(button->{dialog.dismiss();select.open(item);});
            });
            row.setPadding(dp(30),0,dp(30),0);
            body.addView(row,-1,dp(112));
        }

        final class EpisodeRow extends RecyclerView.ViewHolder {
            final ImageView image=new ImageView(context);
            final TextView title=lines("",17,WHITE,1),plot=lines("",14,MIST,2),time=lines("",13,MIST,3);
            final TextView fallback=label("",18,MIST,true);
            final ProgressBar position=progress();
            EpisodeRow(LinearLayout row){
                super(row);focus(row,0xdd1b191f);row.setGravity(Gravity.CENTER_VERTICAL);
                RecyclerView.LayoutParams size=new RecyclerView.LayoutParams(-1,dp(84));
                size.bottomMargin=dp(5);row.setLayoutParams(size);
                row.setPadding(dp(9),dp(6),dp(12),dp(6));
                FrameLayout still=new FrameLayout(context);still.setBackground(shape(TILE,0));still.setClipToOutline(true);
                fallback.setGravity(Gravity.CENTER);still.addView(fallback,-1,-1);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);still.addView(image,-1,-1);
                still.addView(position,new FrameLayout.LayoutParams(-1,dp(6),Gravity.BOTTOM));
                row.addView(still,dp(130),-1);
                LinearLayout lines=column();lines.setPadding(dp(16),0,dp(10),0);lines.setGravity(Gravity.CENTER_VERTICAL);
                title.setTypeface(Typeface.DEFAULT_BOLD);
                lines.addView(title,-1,dp(26));lines.addView(plot);
                row.addView(lines,new LinearLayout.LayoutParams(0,-1,1));
                time.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);row.addView(time,dp(110),-1);
            }
            void show(Entry ep,Pick open){
                itemView.setContentDescription(ep.name);title.setText(ep.episode+".  "+ep.name);
                plot.setText(ep.summary.isEmpty()?"Select for episode details":ep.summary);
                fallback.setText("S"+ep.season+"  E"+ep.episode);
                image.setImageDrawable(null);ChannelArt.load(ep.art,image);
                String score=Metadata.score(ep.meta.rating)>0?"\n★ "+ep.meta.stars()+"/10":"";
                time.setText((history.completed(ep.key())?"✓   ":"")+ep.meta.duration+
                    (ep.airDate.isEmpty()?"":"\n"+ep.airDate)+score);
                int percent=history.percent(ep.key());position.setProgress(percent);
                position.setVisibility(percent>0&&percent<100?View.VISIBLE:View.GONE);
                // The parent stays attached under episode details and playback.
                itemView.setOnClickListener(v->{v.requestFocus();open.open(ep);});
            }
        }
        private final java.util.Map<String,Integer> lastRow=new java.util.HashMap<>();
        private void episodes(FrameLayout panel,List<Entry> entries,Pick open,int start,TextView tab,TextView counter) {
            panel.removeAllViews();
            String season=entries.get(0).season;
            RemoteGrid row=new RemoteGrid(context,0,1,tab::requestFocus);
            row.setVerticalScrollBarEnabled(true);
            tab.setOnKeyListener((v,k,event)->{
                if(k==android.view.KeyEvent.KEYCODE_DPAD_UP){
                    if(event.getAction()==0)actions.getChildAt(0).requestFocus();
                    return true;
                }
                if(k!=android.view.KeyEvent.KEYCODE_DPAD_DOWN)return false;
                if(event.getAction()==android.view.KeyEvent.ACTION_DOWN)row.go(lastRow.containsKey(season)?lastRow.get(season):Math.max(0,start));
                return true;
            });
            LinearLayoutManager manager=new LinearLayoutManager(context);
            row.setLayoutManager(manager);row.setItemAnimator(null);
            row.setAdapter(new RecyclerView.Adapter<EpisodeRow>(){
                public int getItemCount(){return entries.size();}
                public EpisodeRow onCreateViewHolder(ViewGroup parent,int type){return new EpisodeRow(new LinearLayout(context));}
                public void onBindViewHolder(EpisodeRow item,int position){item.show(entries.get(position),open);
                    item.itemView.setOnFocusChangeListener((v,on)->{if(on)lastRow.put(season,position);});}
            });
            panel.addView(row,-1,-1);
            if(onSeason!=null)onSeason.load(entries,row,counter);
            int index=lastRow.containsKey(season)?lastRow.get(season):start;
            if(index>0)manager.scrollToPositionWithOffset(index,0);
        }
        void seasons(List<List<Entry>> seasons,Entry resume,Pick open,SeasonMark mark) {
            HorizontalScrollView tabs=new HorizontalScrollView(context);
            LinearLayout row=new LinearLayout(context);
            row.setPadding(dp(32),dp(6),dp(32),dp(6));
            tabs.addView(row);
            body.addView(tabs);
            TextView counter=label("",13,MIST,true);
            counter.setPadding(dp(39),0,0,0);body.addView(counter,-1,dp(26));
            FrameLayout panel=new FrameLayout(context);
            panel.setPadding(dp(28),0,dp(28),0);
            body.addView(panel,-1,dp(235));
            TextView active=null;
            final View[] currentTab={null};
            TextView seasonStatus=action("",()->{});
            Glass.pill(seasonStatus,false);item(actions,seasonStatus,238,40);
            for(int i=0;i<actions.getChildCount();i++){
                actions.getChildAt(i).setOnKeyListener((v,k,event)->{
                    if(k!=android.view.KeyEvent.KEYCODE_DPAD_DOWN||currentTab[0]==null)return false;
                    if(event.getAction()==0)currentTab[0].requestFocus();
                    return true;
                });
            }
            for(List<Entry> season:seasons){
                TextView tab=action("Season "+season.get(0).season,()->{});
                item(row,tab,113,37);
                tab.setOnClickListener(v->{
                    if(currentTab[0]==v)return;
                    currentTab[0]=v;
                    boolean all=true;
                    for(Entry ep:season)if(!history.completed(ep.key())){all=false;break;}
                    final boolean watched=!all;
                    seasonStatus.setText(watched?"Mark season as watched":"Mark season as unwatched");
                    seasonStatus.setOnClickListener(btn->mark.set(season,watched));
                    for(int i=0;i<row.getChildCount();i++){
                        View child=row.getChildAt(i);
                        child.setOnKeyListener(null);
                        Glass.pill((TextView)child,child==v);
                    }
                    counter.setText(season.size()+(season.size()==1?" episode":" episodes")+(season.size()>3?"    •    ↓  Scroll for more":""));
                    panel.getLayoutParams().height=dp(Math.min(356,season.size()*89));
                    episodes(panel,season,open,season.indexOf(resume),tab,counter);
                });
                if(season.contains(resume)||active==null)active=tab;
            }
            if(active!=null)active.performClick();
            for(int i=0;i<row.getChildCount();i++){
                View tab=row.getChildAt(i);
                tab.setOnFocusChangeListener((v,on)->{if(on)v.performClick();});
            }
        }
        void show(){
            if(!movie&&actions.getChildCount()>0)actions.getChildAt(0).setFocusableInTouchMode(true);
            dialog.show();
            dialog.getWindow().setLayout(-1,-1);
            if(actions.getChildCount()>0)actions.getChildAt(0).requestFocus();
        }
    }
}
