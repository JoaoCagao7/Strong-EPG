package net.streamnova.tv;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

/** Movie, series and cross-library search share a paged, remote-friendly result browser. */
final class LibraryPage extends TvDesign {
    private final MainActivity owner;
    private final XtreamClient api;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<String,List<Entry>> cache=new HashMap<>();
    private final Map<String,List<Models.Category>> groups=new HashMap<>();
    private final Map<String,CategorySettings> prefs=new HashMap<>();
    private MediaCategories rail;
    private boolean categoriesLoaded;
    private String selectedGroup="";
    private ScrollView scroll;
    private FrameLayout featured;
    private volatile int generation;
    private int page;
    private volatile boolean closed;
    private String query="",section="";
    private LinearLayout root,results;
    private TextView status;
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
        Entry(String title,String key,String kind,String image,String extension,String info){
            this(title,key,kind,image,extension,info,"");
        }
        Entry(String title,String key,String kind,String image,String extension,String info,String group){
            category=group;ultraHD=UHD.matcher(title).find();hd=HD.matcher(title).find();
            name=PREFIX.matcher(title).replaceFirst("");id=key;type=kind;art=image;ext=extension;summary=info;
        }
    }
    LibraryPage(MainActivity host,XtreamClient api,List<Models.Channel> live,GuideRepository guide,PreviewHome.Watch watch){
        super(host);owner=host;
        prefs.put("Movie",host.mediaPrefs(true));prefs.put("Series",host.mediaPrefs(false));this.api=api;channels=live;this.guide=guide;this.watch=watch;
    }
    void close(){closed=true;generation++;worker.shutdownNow();}
    View open(String mode){
        section=mode;query="";page=0;
        root=column();root.setBackgroundColor(INK);root.setPadding(dp(22),dp(8),dp(22),0);
        EditText input=new EditText(context);input.setSingleLine(true);input.setTextColor(WHITE);
        input.setHintTextColor(MIST);input.setHint(mode.equals("Search")?"Search channels, programmes, movies and series":"Search "+mode.toLowerCase(Locale.ROOT));
        input.setTextSize(18);
        if(mode.equals("Search"))root.addView(input,-1,dp(48));
        if(!mode.equals("Search")){
            featured=new FrameLayout(context);
            root.addView(featured,-1,dp(Math.min(154,context.getResources().getConfiguration().screenHeightDp/3)));
            boolean movies=mode.equals("Movies");
            rail=new MediaCategories(owner,movies,prefs.get(movies?"Movie":"Series"),id->{selectedGroup=id;page=0;search();});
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
            });summary.addView(find,dp(112),-1);
        }
        scroll=new ScrollView(context);results=column();scroll.addView(results);root.addView(scroll);
        android.os.Handler delay=new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable update=()->{if(!closed)search();};
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                query=s.toString().trim().toLowerCase(Locale.ROOT);generation++;page=0;delay.removeCallbacks(update);delay.postDelayed(update,300);
            }
            public void afterTextChanged(Editable e){}
        });
        search();if(rail!=null)root.post(rail::initialFocus);return root;
    }
    private List<Entry> library(String type)throws Exception{
        if(cache.containsKey(type))return cache.get(type);
        boolean movie=type.equals("Movie");
        List<Entry> list=api.catalog(movie);
        List<Models.Category> categories;
        try{categories=api.mediaGroups(movie);}catch(Exception failed){categories=new ArrayList<>();}
        Map<String,String> labels=new HashMap<>();
        for(Models.Category c:categories)labels.put(c.id,c.name);
        for(Entry e:list){
            if(!e.category.isEmpty()&&!labels.containsKey(e.category)){
                Models.Category missing=new Models.Category(e.category,"Category "+e.category);
                categories.add(missing);labels.put(e.category,missing.name);
            }
            String group=labels.get(e.category);
            if(group!=null){e.ultraHD|=Entry.UHD.matcher(group).find();e.hd|=Entry.HD.matcher(group).find();}
        }
        groups.put(type,categories);cache.put(type,list);return list;
    }
    private void search(){
        final int task=++generation;final String term=query,group=selectedGroup;
        if(section.equals("Search")&&term.isEmpty()){results.removeAllViews();status.setText("Enter a title, team or channel");return;}
        status.setText("Loading…");
        worker.execute(()->{
            if(task!=generation||closed)return;
            List<Entry> found=new ArrayList<>();List<String> missing=new ArrayList<>();
            if(section.equals("Search")){
                for(Models.Channel ch:channels){
                    String programme=guide.nowText(ch);
                    if((ch.name+" "+programme).toLowerCase(Locale.ROOT).contains(term)){
                        Entry entry=new Entry(ch.name,ch.id,"Live TV",ch.logo,"",programme);entry.channel=ch;found.add(entry);
                    }
                }
            }
            for(String type:new String[]{"Movie","Series"}){
                if(type.equals("Movie")&&section.equals("Series")||type.equals("Series")&&section.equals("Movies"))continue;
                try{for(Entry entry:library(type)){
                    if(closed||generation!=task)return;
                    if(!prefs.get(type).hidden(entry.category)&&(group.isEmpty()||group.equals(entry.category))
                            &&(term.isEmpty()||entry.name.toLowerCase(Locale.ROOT).contains(term)))found.add(entry);
                }}
                catch(Exception e){missing.add(type);}
            }
            owner.runOnUiThread(()->{if(!closed&&task==generation){
                if(rail!=null&&!categoriesLoaded){
                    List<Models.Category> available=groups.get(section.equals("Movies")?"Movie":"Series");
                    if(available!=null){rail.load(available);categoriesLoaded=true;}
                }
                matches=found;page=0;render();scroll.scrollTo(0,0);if(!missing.isEmpty())status.append("   •   Unavailable: "+TextUtils.join(", ",missing));
            }});
        });
    }
    private void render(){
        results.removeAllViews();int count=matches.size();
        status.setText(count==0?"No matches":count+(count==1?" title":" titles")+"  •  Page "+(page+1)+" of "+((count+11)/12));
        if(featured!=null){featured.removeAllViews();featured.setVisibility(page==0&&count>0?View.VISIBLE:View.GONE);}
        if(featured!=null&&page==0&&count>0){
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
            copy.addView(action(section.equals("Series")?"Choose season":"Movie details",()->select(feature)),dp(150),dp(38));featured.addView(hero,-1,-1);
        }
        LinearLayout nav=new LinearLayout(context);results.addView(nav);
        if(page>0)item(nav,action("Previous",()->{page--;render();}),100,34);
        if((page+1)*12<count)item(nav,action("Next",()->{page++;render();}),85,34);
        LinearLayout row=null;
        for(int i=page*12;i<Math.min(count,(page+1)*12);i++){
            if((i-page*12)%5==0){row=new LinearLayout(context);results.addView(row);}
            Entry e=matches.get(i);LinearLayout tile=column();tile.setPadding(dp(9),dp(7),dp(9),dp(7));focus(tile,TILE);
            ImageView art=new ImageView(context);art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            FrameLayout poster=new FrameLayout(context);poster.setBackgroundColor(0xff28272c);tile.addView(poster,-1,dp(128));poster.addView(art,-1,-1);ChannelArt.load(e.art,art);
            if(e.ultraHD){TextView badge=label(" 4K ",12,0xffffd568,true);badge.setBackgroundColor(0xdd111114);poster.addView(badge,new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END));}
            TextView name=label(e.name,17,WHITE,true);name.setMaxLines(2);tile.addView(name);
            tile.setContentDescription(e.name);tile.setOnClickListener(v->select(e));
            item(row,tile,(context.getResources().getConfiguration().screenWidthDp-77)/5,178);
        }
    }
    private void select(Entry e){
        if(e.channel!=null){watch.play(e.channel);return;}
        final int task=++generation;status.setText("Loading "+e.name+"…");
        worker.execute(()->{
            try{
                boolean movie=e.type.equals("Movie");JSONObject data=api.details(movie,e.id);
                Entry alternate=hdVersion(e);
                owner.runOnUiThread(()->{if(!closed&&task==generation){
                    status.setText(e.name);
                    if(movie){
                        JSONObject info=data.optJSONObject("info");
                        DetailSheet sheet=new DetailSheet(owner,"Movie",e.name,info==null?e.summary:info.optString("plot",e.summary),e.art,0);
                        sheet.option("Play movie",()->play(e,alternate));
                        if(alternate!=null)sheet.option("Play HD version",()->play(alternate));sheet.show();
                    }else seasons(e,data.optJSONObject("episodes"),alternate);
                }});
            }catch(Exception ex){owner.runOnUiThread(()->{if(!closed&&task==generation){
                status.setText("Details unavailable");if(e.type.equals("Movie"))new AlertDialog.Builder(owner).setTitle(e.name)
                    .setPositiveButton("Play movie",(d,w)->play(e)).setNegativeButton("Back",null).show();
            }});}
        });
    }
    private void seasons(Entry e,JSONObject episodes,Entry alternate){
        if(episodes==null||episodes.length()==0){status.setText("No episodes listed");return;}
        List<String> keys=new ArrayList<>();for(Iterator<String> it=episodes.keys();it.hasNext();)keys.add(it.next());
        Collections.sort(keys,(a,b)->Integer.compare(number(a),number(b)));
        String[] labels=new String[keys.size()];for(int i=0;i<labels.length;i++)labels[i]="Season "+keys.get(i);
        DetailSheet sheet=new DetailSheet(owner,"Series",e.name,e.summary,e.art,0);
        for(int i=0;i<keys.size();i++){
            final String season=keys.get(i);
            sheet.option(labels[i],()->{
                JSONArray episodesInSeason=episodes.optJSONArray(season);if(episodesInSeason==null)return;
                DetailSheet detail=new DetailSheet(owner,"Season "+season,e.name,"Choose an episode",e.art,0);
                for(int n=0;n<episodesInSeason.length();n++){
                    JSONObject ep=episodesInSeason.optJSONObject(n);if(ep==null||!ep.optString("id").matches("[0-9]+"))continue;
                    Entry episode=new Entry(ep.optString("title","Episode "+(n+1)),ep.optString("id"),"Episode","",ep.optString("container_extension","mp4"),"");
                    String number=ep.optString("episode_num","");
                    detail.option(episode.name,()->playEpisode(episode,season,number,alternate));
                }
                detail.show();
            });
        }
        sheet.show();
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
    private void playEpisode(Entry episode,String season,String number,Entry alternate){
        if(alternate==null||!number.matches("[0-9]+")){play(episode);return;}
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
            owner.runOnUiThread(()->{if(!closed&&task==generation)play(episode,hd);});
        });
    }
    private void play(Entry e){play(e,null);}
    private void play(Entry e,Entry alternate){
        Intent intent=new Intent(owner,PlayerActivity.class);intent.putExtra("vod",true);intent.putExtra("channel",e.name);
        if(alternate!=null)intent.putExtra("hd_url",api.media(e.type.equals("Movie"),alternate.id,alternate.ext));
        intent.putExtra("url",api.media(e.type.equals("Movie"),e.id,e.ext));owner.startActivity(intent);
    }
}
