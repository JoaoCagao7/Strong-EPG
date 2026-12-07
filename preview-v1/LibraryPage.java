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
        Models.Channel channel;
        Entry(String title,String key,String kind,String image,String extension,String info){
            name=title;id=key;type=kind;art=image;ext=extension;summary=info;
        }
    }
    LibraryPage(MainActivity host,XtreamClient api,List<Models.Channel> live,GuideRepository guide,PreviewHome.Watch watch){
        super(host);owner=host;this.api=api;channels=live;this.guide=guide;this.watch=watch;
    }
    void close(){closed=true;generation++;worker.shutdownNow();}
    View open(String mode){
        section=mode;query="";page=0;
        root=column();root.setBackgroundColor(INK);root.setPadding(dp(22),dp(8),dp(22),0);
        EditText input=new EditText(context);input.setSingleLine(true);input.setTextColor(WHITE);
        input.setHintTextColor(MIST);input.setHint(mode.equals("Search")?"Search channels, programmes, movies and series":"Search "+mode.toLowerCase(Locale.ROOT));
        input.setTextSize(18);root.addView(input,-1,dp(48));
        status=label("",14,MIST,false);root.addView(status,-1,dp(27));
        ScrollView scroll=new ScrollView(context);results=column();scroll.addView(results);root.addView(scroll);
        android.os.Handler delay=new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable update=()->{if(!closed)search();};
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                query=s.toString().trim().toLowerCase(Locale.ROOT);generation++;page=0;delay.removeCallbacks(update);delay.postDelayed(update,300);
            }
            public void afterTextChanged(Editable e){}
        });
        search();return root;
    }
    private List<Entry> library(String type)throws Exception{
        if(cache.containsKey(type))return cache.get(type);
        boolean movie=type.equals("Movie");
        JSONArray data=api.catalog(movie?"get_vod_streams":"get_series");List<Entry> list=new ArrayList<>();
        for(int i=0;i<data.length();i++){
            JSONObject obj=data.optJSONObject(i);if(obj==null)continue;
            String id=obj.optString(movie?"stream_id":"series_id");
            if(id.matches("[0-9]+"))list.add(new Entry(obj.optString("name"),id,type,obj.optString(movie?"stream_icon":"cover"),obj.optString("container_extension","mp4"),obj.optString("plot","")));
        }
        cache.put(type,list);return list;
    }
    private void search(){
        final int task=++generation;final String term=query;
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
                try{for(Entry entry:library(type))if(term.isEmpty()||entry.name.toLowerCase(Locale.ROOT).contains(term))found.add(entry);}
                catch(Exception e){missing.add(type);}
            }
            owner.runOnUiThread(()->{if(!closed&&task==generation){
                matches=found;page=0;render();if(!missing.isEmpty())status.append("   •   Unavailable: "+TextUtils.join(", ",missing));
            }});
        });
    }
    private void render(){
        results.removeAllViews();int count=matches.size();
        status.setText(count==0?"No matches":count+" titles  •  Page "+(page+1)+" of "+((count+11)/12));
        if(!section.equals("Search")&&page==0&&count>0&&query.isEmpty()){
            Entry feature=matches.get(0);LinearLayout hero=new LinearLayout(context);hero.setGravity(Gravity.CENTER_VERTICAL);hero.setBackgroundColor(0xff23181d);
            hero.setPadding(dp(20),dp(8),dp(18),dp(8));ImageView poster=new ImageView(context);poster.setScaleType(ImageView.ScaleType.FIT_CENTER);
            hero.addView(poster,dp(130),dp(150));ChannelArt.load(feature.art,poster);
            LinearLayout copy=column();hero.addView(copy,new LinearLayout.LayoutParams(0,-2,1));copy.addView(label(section.toUpperCase(Locale.ROOT),14,ICE,true));
            TextView name=label(feature.name,30,WHITE,true);name.setMaxLines(2);copy.addView(name);
            TextView synopsis=label(feature.summary,15,MIST,false);synopsis.setMaxLines(2);copy.addView(synopsis);
            copy.addView(action(section.equals("Series")?"Choose season":"Movie details",()->select(feature)),dp(150),dp(38));results.addView(hero,-1,dp(170));
        }
        LinearLayout nav=new LinearLayout(context);results.addView(nav);
        if(page>0)item(nav,action("Previous",()->{page--;render();}),100,34);
        if((page+1)*12<count)item(nav,action("Next",()->{page++;render();}),85,34);
        LinearLayout row=null;
        for(int i=page*12;i<Math.min(count,(page+1)*12);i++){
            if(i%4==0){row=new LinearLayout(context);results.addView(row);}
            Entry e=matches.get(i);LinearLayout tile=column();tile.setPadding(dp(9),dp(7),dp(9),dp(7));focus(tile,TILE);
            ImageView art=new ImageView(context);art.setScaleType(ImageView.ScaleType.FIT_CENTER);tile.addView(art,-1,dp(118));ChannelArt.load(e.art,art);
            tile.addView(label(e.type,12,MIST,false));TextView name=label(e.name,17,WHITE,true);name.setMaxLines(2);tile.addView(name);
            tile.setContentDescription(e.name);tile.setOnClickListener(v->select(e));
            item(row,tile,(context.getResources().getConfiguration().screenWidthDp-80)/4,190);
        }
    }
    private void select(Entry e){
        if(e.channel!=null){watch.play(e.channel);return;}
        final int task=++generation;status.setText("Loading "+e.name+"…");
        worker.execute(()->{
            try{
                boolean movie=e.type.equals("Movie");JSONObject data=api.details(movie,e.id);
                owner.runOnUiThread(()->{if(!closed&&task==generation){
                    status.setText(e.name);
                    if(movie){
                        JSONObject info=data.optJSONObject("info");
                        new AlertDialog.Builder(owner).setTitle(e.name).setMessage(info==null?e.summary:info.optString("plot",e.summary))
                                .setNegativeButton("Back",null).setPositiveButton("Play movie",(d,w)->play(e)).show();
                    }else seasons(e,data.optJSONObject("episodes"));
                }});
            }catch(Exception ex){owner.runOnUiThread(()->{if(!closed&&task==generation){
                status.setText("Details unavailable");if(e.type.equals("Movie"))new AlertDialog.Builder(owner).setTitle(e.name)
                    .setPositiveButton("Play movie",(d,w)->play(e)).setNegativeButton("Back",null).show();
            }});}
        });
    }
    private void seasons(Entry e,JSONObject episodes){
        if(episodes==null||episodes.length()==0){status.setText("No episodes listed");return;}
        List<String> keys=new ArrayList<>();for(Iterator<String> it=episodes.keys();it.hasNext();)keys.add(it.next());
        Collections.sort(keys,(a,b)->Integer.compare(number(a),number(b)));
        String[] labels=new String[keys.size()];for(int i=0;i<labels.length;i++)labels[i]="Season "+keys.get(i);
        new AlertDialog.Builder(owner).setTitle(e.name).setItems(labels,(d,which)->{
            JSONArray season=episodes.optJSONArray(keys.get(which));if(season==null)return;
            List<Entry> entries=new ArrayList<>();List<String> names=new ArrayList<>();
            for(int i=0;i<season.length();i++){JSONObject ep=season.optJSONObject(i);if(ep==null||!ep.optString("id").matches("[0-9]+"))continue;
                String name=ep.optString("title","Episode "+(i+1));names.add(name);entries.add(new Entry(name,ep.optString("id"),"Episode","",ep.optString("container_extension","mp4"),""));}
            new AlertDialog.Builder(owner).setTitle(e.name+"  •  "+labels[which]).setItems(names.toArray(new String[0]),(dialog,pos)->play(entries.get(pos))).setNegativeButton("Back",(dialog,pos)->seasons(e,episodes)).show();
        }).show();
    }
    private int number(String s){try{return Integer.parseInt(s);}catch(NumberFormatException ex){return Integer.MAX_VALUE;}}
    private void play(Entry e){
        Intent intent=new Intent(owner,PlayerActivity.class);intent.putExtra("vod",true);intent.putExtra("channel",e.name);
        intent.putExtra("url",api.media(e.type.equals("Movie"),e.id,e.ext));owner.startActivity(intent);
    }
}
