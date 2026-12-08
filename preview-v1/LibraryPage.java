package net.streamnova.tv;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.text.*;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

/** Movie, series and cross-library search share a recycled, remote-friendly result browser. */
final class LibraryPage extends TvDesign {
    private final MainActivity owner;
    private final XtreamClient api;
    private final WatchHistory history;
    private String filter="All";
    private boolean launched;
    private final List<TextView> filters=new ArrayList<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<String,Map<String,Entry>> byId=new HashMap<>();
    private final Map<String,List<Entry>> cache=new HashMap<>();
    private final Map<String,List<Models.Category>> groups=new HashMap<>();
    private final Map<String,CategorySettings> prefs=new HashMap<>();
    private MediaCategories rail;
    private boolean categoriesLoaded;
    private String selectedGroup="";
    private RecyclerView grid;
    private final Posters posters=new Posters();
    private FrameLayout featured;
    private volatile int generation;

    private volatile boolean closed;
    private String query="",section="";
    private LinearLayout root;
    private TextView status,findTitle;
    private List<Entry> matches=Collections.emptyList();
    private final List<Models.Channel> channels;
    private final GuideRepository guide;
    private final PreviewHome.Watch watch;

    static class Entry {
        String name,id,type,art,ext,summary;
        final String category;
        boolean ultraHD,hd;
        private static final java.util.regex.Pattern UHD=java.util.regex.Pattern.compile("(?i)\\b(4k|uhd|2160p)\\b");
        private static final java.util.regex.Pattern HD=java.util.regex.Pattern.compile("(?i)\\b(fhd|hd|1080p|720p)\\b");
        private static final java.util.regex.Pattern PREFIX=java.util.regex.Pattern.compile("(?i)^\\s*(?:4K(?:[-:](?:TOP|NF))?|FHD|HD|1080P|720P|UHD)\\s*[-|:]\\s*");
        Models.Channel channel;
        Entry series;
        String season="",episode="";
        Models.Programme programme;
        String key(){return type+"/"+id;}
        Entry(String title,String key,String kind,String image,String extension,String info){
            this(title,key,kind,image,extension,info,"");
        }
        Entry(String title,String key,String kind,String image,String extension,String info,String group){
            category=group;ultraHD=UHD.matcher(title).find();hd=HD.matcher(title).find();
            name=PREFIX.matcher(title).replaceFirst("");id=key;type=kind;art=image;ext=extension;summary=info;
        }
    }
    LibraryPage(MainActivity host,XtreamClient api,List<Models.Channel> live,GuideRepository guide,PreviewHome.Watch watch){
        super(host);owner=host;history=new WatchHistory(host,host.watchAccount());
        prefs.put("Movie",host.mediaPrefs(true));prefs.put("Series",host.mediaPrefs(false));this.api=api;channels=live;this.guide=guide;this.watch=watch;
    }
    void close(){closed=true;generation++;worker.shutdownNow();}
    View open(String mode){
        section=mode;query="";
        root=column();root.setBackgroundColor(INK);root.setPadding(dp(22),dp(8),dp(22),0);
        EditText input=new EditText(context);input.setSingleLine(true);input.setTextColor(WHITE);
        input.setHintTextColor(MIST);input.setHint(mode.equals("Search")?"Search channels, programmes, movies and series":"Search "+mode.toLowerCase(Locale.ROOT));
        input.setTextSize(18);
        if(mode.equals("Search")){
            root.addView(input,-1,dp(48));
            LinearLayout tabs=new LinearLayout(context);root.addView(tabs);
            for(String choice:new String[]{"All","Live TV","Series","Movies"}){
                TextView chip=action(choice,()->{filter=choice;styleFilters();search();});
                chip.setContentDescription("Filter: "+choice);filters.add(chip);item(tabs,chip,95,35);
            }
            styleFilters();
        }
        if(!mode.equals("Search")){
            featured=new FrameLayout(context);
            root.addView(featured,-1,dp(Math.min(154,context.getResources().getConfiguration().screenHeightDp/3)));
            boolean movies=mode.equals("Movies");
            rail=new MediaCategories(owner,movies,prefs.get(movies?"Movie":"Series"),id->{selectedGroup=id;search();},this::focusPosters);
            root.addView(rail.root,-1,dp(38));
        }
        status=label("",14,MIST,false);
        LinearLayout summary=new LinearLayout(context);root.addView(summary,-1,dp(32));
        summary.addView(status,new LinearLayout.LayoutParams(0,-1,1));
        if(rail!=null){
            TextView find=action("Find a title",()->{
                if(input.getParent()!=null)((ViewGroup)input.getParent()).removeView(input);
                new AlertDialog.Builder(owner).setTitle("Search "+mode.toLowerCase(Locale.ROOT)).setView(input)
                    .setPositiveButton("Done",null).setNeutralButton("Clear",(d,w)->input.setText("")).show();
            });findTitle=find;summary.addView(find,dp(112),-1);
        }
        grid=new RecyclerView(context);
        GridLayoutManager layout=new GridLayoutManager(context,5);
        layout.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup(){
            public int getSpanSize(int position){return position==0?5:1;}
        });
        grid.setLayoutManager(layout);grid.setItemAnimator(null);grid.setAdapter(posters);
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        android.os.Handler delay=new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable update=()->{if(!closed)search();};
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                query=s.toString().trim().toLowerCase(Locale.ROOT);generation++;delay.removeCallbacks(update);delay.postDelayed(update,300);
            }
            public void afterTextChanged(Editable e){}
        });
        search();if(rail!=null)root.post(rail::initialFocus);return root;
    }
    private void focusPosters(){
        if(matches.isEmpty()){findTitle.requestFocus();return;}
        RecyclerView.ViewHolder first=grid.findViewHolderForAdapterPosition(1);
        if(first!=null){first.itemView.requestFocus();return;}
        grid.scrollToPosition(1);grid.postOnAnimation(()->{
            RecyclerView.ViewHolder poster=grid.findViewHolderForAdapterPosition(1);
            if(poster!=null&&rail.root.hasFocus())poster.itemView.requestFocus();
        });
    }
    private List<Entry> library(String type)throws Exception{
        if(cache.containsKey(type))return cache.get(type);
        boolean movie=type.equals("Movie");
        List<Entry> list=api.catalog(movie);
        List<Models.Category> categories;
        try{categories=api.mediaGroups(movie);}catch(Exception failed){categories=new ArrayList<>();}
        Map<String,String> labels=new HashMap<>();
        for(Models.Category c:categories)labels.put(c.id,c.name);
        Map<String,Entry> indexed=new HashMap<>();
        for(Entry e:list){
            indexed.put(e.id,e);
            if(!e.category.isEmpty()&&!labels.containsKey(e.category)){
                Models.Category missing=new Models.Category(e.category,"Category "+e.category);
                categories.add(missing);labels.put(e.category,missing.name);
            }
            String group=labels.get(e.category);
            if(group!=null){e.ultraHD|=Entry.UHD.matcher(group).find();e.hd|=Entry.HD.matcher(group).find();}
        }
        byId.put(type,indexed);groups.put(type,categories);cache.put(type,list);return list;
    }
    private void styleFilters(){
        for(TextView chip:filters){boolean active=filter.contentEquals(chip.getText());
            chip.setSelected(active);focus(chip,active?0xff862435:TILE);}
    }
    private void search(){
        final int task=++generation;final String term=query,group=selectedGroup,scope=filter;
        if(section.equals("Search")&&term.isEmpty()){matches=Collections.emptyList();posters.notifyDataSetChanged();status.setText("Enter a title, team or channel");return;}
        status.setText("Loading…");
        worker.execute(()->{
            if(task!=generation||closed)return;
            List<Entry> found=new ArrayList<>();List<String> missing=new ArrayList<>();
            if(section.equals("Search")&&(scope.equals("All")||scope.equals("Live TV"))){
                long now=System.currentTimeMillis();
                java.text.DateFormat clock=android.text.format.DateFormat.getTimeFormat(owner);
                java.text.DateFormat day=new java.text.SimpleDateFormat("EEE",Locale.getDefault());
                for(Models.Channel ch:channels){
                    if(task!=generation||closed)return;
                    boolean channelMatch=ch.name.toLowerCase(Locale.ROOT).contains(term);
                    if(channelMatch){
                        Entry e=new Entry(ch.display,ch.id,"Live TV",ch.logo,"",guide.nowText(ch));e.channel=ch;found.add(e);
                    }
                    List<Models.Programme> schedule=guide.forChannel(ch);
                    if(schedule==null)continue;
                    for(Models.Programme show:schedule){
                        if(show.end<=now||!show.title.toLowerCase(Locale.ROOT).contains(term))continue;
                        Date start=new Date(show.start);
                        String when=(show.start<=now?"On now":day.format(start))+"  "+clock.format(start);
                        Entry e=new Entry(show.title,ch.id,"Live TV",ch.logo,"",ch.display+"  •  "+when);
                        e.channel=ch;e.programme=show;found.add(e);
                    }
                }
            }
            for(String type:new String[]{"Movie","Series"}){
                if(section.equals("Search")&&!scope.equals("All")&&!scope.equals(type.equals("Movie")?"Movies":"Series"))continue;
                if(type.equals("Movie")&&section.equals("Series")||type.equals("Series")&&section.equals("Movies"))continue;
                try{for(Entry entry:library(type)){
                    if(closed||generation!=task)return;
                    if(!prefs.get(type).hidden(entry.category)&&(group.isEmpty()||prefs.get(type).contains(group,entry.category))
                            &&(term.isEmpty()||entry.name.toLowerCase(Locale.ROOT).contains(term)))found.add(entry);
                }}
                catch(Exception e){missing.add(type);}
            }
            if(!section.equals("Search")&&prefs.get(section.equals("Movies")?"Movie":"Series").isMerged(group)){
                Set<String> seen=new HashSet<>();
                java.util.Iterator<Entry> it=found.iterator();while(it.hasNext())if(!seen.add(it.next().id))it.remove();
                Collections.sort(found,(a,b)->CategorySettings.compareNames(a.name,b.name));
            }
            owner.runOnUiThread(()->{if(!closed&&task==generation){
                if(rail!=null&&!categoriesLoaded){
                    List<Models.Category> available=groups.get(section.equals("Movies")?"Movie":"Series");
                    if(available!=null){rail.load(available);categoriesLoaded=true;}
                }
                matches=found;render();grid.scrollToPosition(0);if(!missing.isEmpty())status.append("   •   Unavailable: "+TextUtils.join(", ",missing));
            }});
        });
    }
    private void render(){
        posters.notifyDataSetChanged();int count=matches.size();
        status.setText(count==0?"No matches":count+(count==1?" title":" titles"));
        if(featured!=null){featured.removeAllViews();featured.setVisibility(count>0?View.VISIBLE:View.GONE);}
        if(featured!=null&&count>0){
            Entry feature=matches.get(0);FrameLayout hero=new FrameLayout(context);hero.setBackgroundColor(0xff291b23);
            ImageView poster=new ImageView(context);poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
            FrameLayout.LayoutParams imageParams=new FrameLayout.LayoutParams(-1,-1,Gravity.END);
            hero.addView(poster,imageParams);ChannelArt.load(feature.art,poster);
            View fade=new View(context);fade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0xfb0e0d10,0xa2121218,0x10121218}));hero.addView(fade,-1,-1);
            LinearLayout copy=column();copy.setPadding(dp(22),dp(5),dp(10),dp(6));copy.setGravity(Gravity.CENTER_VERTICAL);
            hero.addView(copy,dp(context.getResources().getConfiguration().screenWidthDp*3/5),-1);copy.addView(label(section.toUpperCase(Locale.ROOT),14,ICE,true));
            TextView name=label(feature.name,36,WHITE,true);name.setMaxLines(1);name.setTypeface(Typeface.create("sans-serif",Typeface.BOLD_ITALIC));copy.addView(name);
            TextView synopsis=label(feature.summary,15,MIST,false);synopsis.setMaxLines(1);if(!feature.summary.isEmpty())copy.addView(synopsis);
            TextView details=action(section.equals("Series")?"Choose season":"Movie details",()->select(feature));
            attachMenu(details,feature,false);copy.addView(details,dp(150),dp(38));featured.addView(hero,-1,-1);
        }
    }
    private void bindShelves(LinearLayout results){
        results.removeAllViews();
        if(featured!=null&&selectedGroup.isEmpty()&&query.isEmpty()){
            List<Entry> fav=new ArrayList<>(),recent=new ArrayList<>();
            String type=section.equals("Movies")?"Movie":"Series";
            Map<String,Entry> indexed=byId.get(type);
            String favKey="fav/"+type+"/",recentKey="recent/"+type+"/";
            if(indexed!=null)for(Map.Entry<String,?> record:history.store.getAll().entrySet()){
                String key=record.getKey();boolean starred=key.startsWith(favKey)&&Boolean.TRUE.equals(record.getValue());
                if(!starred&&!key.startsWith(recentKey))continue;
                Entry e=indexed.get(key.substring(starred?favKey.length():recentKey.length()));
                if(e!=null&&!prefs.get(type).hidden(e.category))(starred?fav:recent).add(e);
            }
            Collections.sort(fav,(a,b)->a.name.compareToIgnoreCase(b.name));
            Collections.sort(recent,(a,b)->Long.compare(history.recent(b.key()),history.recent(a.key())));
            shelf(results,"Favourites",fav,false);shelf(results,"Recently watched",recent,true);
        }
    }

    private final class Card extends RecyclerView.ViewHolder {
        final ImageView image;
        final TextView name,kind,badge;
        Card(LinearLayout tile,boolean header){
            super(tile);
            if(header){image=null;name=null;kind=null;badge=null;return;}
            focus(tile,TILE);tile.setFocusableInTouchMode(true);tile.setPadding(dp(6),dp(5),dp(6),dp(4));
            FrameLayout cover=new FrameLayout(context);tile.addView(cover,-1,dp(104));
            image=new ImageView(context);image.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.addView(image,-1,-1);
            badge=label(" 4K ",12,0xffffd568,true);badge.setBackgroundColor(INK);
            cover.addView(badge,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END));
            name=label("",16,WHITE,true);name.setMaxLines(2);tile.addView(name);
            kind=label("",13,MIST,false);kind.setMaxLines(2);tile.addView(kind);
            RecyclerView.LayoutParams lp=new RecyclerView.LayoutParams(-1,-2);lp.setMargins(dp(2),dp(2),dp(2),dp(2));tile.setLayoutParams(lp);
        }
    }
    private final class Posters extends RecyclerView.Adapter<Card>{
        public int getItemCount(){return matches.size()+1;}
        public int getItemViewType(int position){return position==0?0:1;}
        public Card onCreateViewHolder(ViewGroup parent,int type){return new Card(column(),type==0);}
        public void onBindViewHolder(Card card,int position){
            if(position==0){bindShelves((LinearLayout)card.itemView);return;}
            Entry e=matches.get(position-1);card.name.setText(e.name);
            card.image.setImageDrawable(null);ChannelArt.load(e.art,card.image);
            card.badge.setVisibility(e.ultraHD?View.VISIBLE:View.GONE);
            card.kind.setVisibility(section.equals("Search")?View.VISIBLE:View.GONE);
            card.kind.setText(e.channel==null?e.type:"Live TV  •  "+e.summary);
            card.itemView.setContentDescription(e.name);
            attachMenu(card.itemView,e,false);card.itemView.setOnClickListener(v->select(e));
        }
    }
    void returnFromPlayback(){if(launched){launched=false;refreshShelves();}}
    private void refreshShelves(){if(featured!=null)posters.notifyItemChanged(0);}
    private String favouriteText(Entry e){return history.favourite(e.key())?"Remove from favourites":"Add to favourites";}
    private void toggle(Entry e){history.toggle(e.key());refreshShelves();}
    private void shelf(LinearLayout results,String title,List<Entry> items,boolean recent){
        if(items.isEmpty())return;
        results.addView(label(title,18,WHITE,true));
        androidx.recyclerview.widget.RecyclerView strip=new androidx.recyclerview.widget.RecyclerView(context);
        strip.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(context,LinearLayout.HORIZONTAL,false));
        results.addView(strip,-1,dp(56));
        class Card extends androidx.recyclerview.widget.RecyclerView.ViewHolder{
            final TextView text;
            Card(TextView text){super(text);this.text=text;}
        }
        strip.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<Card>(){
            public int getItemCount(){return items.size();}
            public Card onCreateViewHolder(ViewGroup parent,int type){
                TextView text=action("",()->{});androidx.recyclerview.widget.RecyclerView.LayoutParams lp=
                        new androidx.recyclerview.widget.RecyclerView.LayoutParams(dp(185),dp(52));
                lp.rightMargin=dp(6);text.setLayoutParams(lp);return new Card(text);
            }
            public void onBindViewHolder(Card card,int i){
                Entry e=items.get(i);
                String sub=recent&&e.type.equals("Series")?history.episodeLabel(e.key()):"";
                card.text.setText(e.name+(sub.isEmpty()?"":"  •  "+sub));card.text.setContentDescription(title+", "+e.name);
                card.text.setOnClickListener(v->select(e));attachMenu(card.text,e,recent);
            }
        });
    }
    private void attachMenu(View view,Entry e,boolean recent){
        view.setOnLongClickListener(v->{
            v.requestFocus();
            if(e.channel!=null){owner.channelOptions(e.channel,()->watch.play(e.channel));return true;}
            String media=e.type.equals("Series")?history.lastEpisode(e.key()):e.key();
            long pos=history.position(media);
            List<String> actions=new ArrayList<>();actions.add("Open");actions.add(favouriteText(e));
            if(pos>0)actions.add("Resume from "+WatchHistory.time(pos));
            if(recent)actions.add("Remove from recently watched");
            TitleMenu.show(owner,e.name,actions,(d,i)->{
                if(i==0)select(e);else if(i==1)toggle(e);
                else if(actions.get(i).startsWith("Resume"))select(e,true);
                else{history.forget(e.key());refreshShelves();}
            });return true;
        });
    }
    private void select(Entry e){select(e,false);}
    private void select(Entry e,boolean resume){
        if(e.channel!=null){
            if(e.programme!=null&&e.programme.start>System.currentTimeMillis()){
                new AlertDialog.Builder(owner).setTitle(e.name).setMessage(e.summary)
                    .setNegativeButton("Back",null).setPositiveButton("Watch channel live",(d,i)->watch.play(e.channel)).show();
            }else watch.play(e.channel);
            return;
        }
        final int task=++generation;status.setText("Loading "+e.name+"…");
        worker.execute(()->{
            try{
                boolean movie=e.type.equals("Movie");JSONObject data=api.details(movie,e.id);
                Entry alternate=hdVersion(e);
                owner.runOnUiThread(()->{if(!closed&&task==generation){
                    status.setText(e.name);
                    if(movie){
                        JSONObject info=data.optJSONObject("info");
                        if(resume)play(e,alternate,history.position(e.key()));
                        else movieDetails(e,alternate,info==null?e.summary:info.optString("plot",e.summary));
                    }else seasons(e,data.optJSONObject("episodes"),alternate,resume);
                }});
            }catch(Exception ex){owner.runOnUiThread(()->{if(!closed&&task==generation){
                status.setText("Details unavailable");if(e.type.equals("Movie"))movieDetails(e,null,e.summary);
            }});}
        });
    }
    private void movieDetails(Entry e,Entry alternate,String summary){
        DetailSheet sheet=new DetailSheet(owner,"Movie",e.name,summary,e.art,0);
        long pos=history.position(e.key());
        if(pos>0)sheet.option("Resume from "+WatchHistory.time(pos),()->play(e,alternate,pos));
        sheet.option(pos>0?"Start over":"Play movie",()->play(e,alternate,0));
        if(alternate!=null)sheet.option("Play HD version",()->start(e,alternate,null,pos));
        sheet.option(favouriteText(e),()->toggle(e));sheet.show();
    }
    private Entry episode(Entry series,String season,JSONObject row,int index){
        if(row==null||!row.optString("id").matches("[0-9]+"))return null;
        Entry ep=new Entry(row.optString("title","Episode "+(index+1)),row.optString("id"),"Episode","",row.optString("container_extension","mp4"),"");
        ep.series=series;ep.season=season;ep.episode=row.optString("episode_num",String.valueOf(index+1));return ep;
    }
    private void episodeOptions(Entry ep,Entry alternate){
        long pos=history.position(ep.key());
        if(pos<=0){playEpisode(ep,alternate,0);return;}
        DetailSheet sheet=new DetailSheet(owner,"Season "+ep.season,ep.name,"Episode "+ep.episode,ep.series.art,0);
        sheet.option("Resume from "+WatchHistory.time(pos),()->playEpisode(ep,alternate,pos));
        sheet.option("Start over",()->playEpisode(ep,alternate,0));sheet.show();
    }
    private void seasons(Entry e,JSONObject episodes,Entry alternate,boolean resume){
        if(episodes==null||episodes.length()==0){status.setText("No episodes listed");return;}
        List<String> keys=new ArrayList<>();for(Iterator<String> it=episodes.keys();it.hasNext();)keys.add(it.next());
        Collections.sort(keys,(a,b)->Integer.compare(number(a),number(b)));
        String[] labels=new String[keys.size()];for(int i=0;i<labels.length;i++)labels[i]="Season "+keys.get(i);
        DetailSheet sheet=new DetailSheet(owner,"Series",e.name,e.summary,e.art,0);
        String last=history.lastEpisode(e.key());
        long pos=history.position(last);
        if(pos>0){
            for(String season:keys){
                JSONArray rows=episodes.optJSONArray(season);
                for(int i=0;rows!=null&&i<rows.length();i++){
                    Entry ep=episode(e,season,rows.optJSONObject(i),i);
                    if(ep==null||!ep.key().equals(last))continue;
                    if(resume){playEpisode(ep,alternate,pos);return;}
                    sheet.option("Resume S"+season+" E"+ep.episode+" from "+WatchHistory.time(pos),()->playEpisode(ep,alternate,pos));
                    sheet.option("Start episode over",()->playEpisode(ep,alternate,0));break;
                }
            }
        }
        for(int i=0;i<keys.size();i++){
            final String season=keys.get(i);
            sheet.option(labels[i],()->{
                JSONArray episodesInSeason=episodes.optJSONArray(season);if(episodesInSeason==null)return;
                DetailSheet detail=new DetailSheet(owner,"Season "+season,e.name,"Choose an episode",e.art,0);
                for(int n=0;n<episodesInSeason.length();n++){
                    Entry ep=episode(e,season,episodesInSeason.optJSONObject(n),n);
                    if(ep!=null)detail.option(ep.name,()->episodeOptions(ep,alternate));
                }
                detail.show();
            });
        }
        sheet.option(favouriteText(e),()->toggle(e));sheet.show();
    }
    private int number(String s){try{return Integer.parseInt(s);}catch(NumberFormatException ex){return Integer.MAX_VALUE;}}
    private Entry hdVersion(Entry title){
        if(!title.ultraHD)return null;
        Entry found=null;
        for(Entry other:cache.get(title.type)){
            if(other.ultraHD||!other.hd||other.id.equals(title.id)||prefs.get(title.type).hidden(other.category)
                    ||!title.name.equalsIgnoreCase(other.name))continue;
            if(found!=null)return null;
            found=other;
        }
        return found;
    }
    private void playEpisode(Entry episode,Entry alternate,long position){
        String season=episode.season,number=episode.episode;
        if(alternate==null||!number.matches("[0-9]+")){play(episode,null,position);return;}
        int task=++generation;
        worker.execute(()->{
            Entry match=null;
            try{
                JSONObject seasons=api.details(false,alternate.id).optJSONObject("episodes");
                JSONArray list=seasons==null?null:seasons.optJSONArray(season);
                for(int i=0;list!=null&&i<list.length();i++){
                    JSONObject row=list.optJSONObject(i);
                    if(row==null||!number.equals(row.optString("episode_num"))||!row.optString("id").matches("[0-9]+")
                            ||row.optString("id").equals(episode.id))continue;
                    if(match!=null){match=null;break;}
                    match=new Entry(episode.name,row.optString("id"),"Episode","",row.optString("container_extension","mp4"),"");
                }
            }catch(Exception ignored){}
            final Entry hd=match;
            owner.runOnUiThread(()->{if(!closed&&task==generation)play(episode,hd,position);});
        });
    }
    private void play(Entry e,Entry alternate,long position){start(e,e,alternate,position);}
    private void start(Entry e,Entry source,Entry alternate,long position){
        Intent intent=new Intent(owner,PlayerActivity.class);intent.putExtra("vod",true);intent.putExtra("channel",e.name);
        intent.putExtra("watch_account",owner.watchAccount());intent.putExtra("watch_media",e.key());
        intent.putExtra("watch_title",e.series==null?e.key():e.series.key());
        intent.putExtra("watch_episode",e.series==null?"":"S"+e.season+" E"+e.episode);
        intent.putExtra("watch_position",position);
        if(alternate!=null)intent.putExtra("hd_url",api.media(e.type.equals("Movie"),alternate.id,alternate.ext));
        intent.putExtra("url",api.media(e.type.equals("Movie"),source.id,source.ext));launched=true;owner.startActivity(intent);
    }
}
