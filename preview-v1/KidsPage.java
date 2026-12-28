package net.streamnova.tv;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import org.json.*;
import net.streamnova.tv.LibraryPage.Entry;

/** A separate browser: no general discovery, search, autoplay or alternative streams. */
final class KidsPage extends TvDesign {
    static final int EXPORT=8631;
    final MainActivity host;
    final HouseMenu menu;
    final XtreamClient api;
    final ExecutorService io;
    final String profile;
    final int level;
    int generation;
    boolean closed;
    TextView status;
    ListView list;
    KidsPage(MainActivity host,HouseMenu menu,XtreamClient api,ExecutorService io){
        super(host);this.host=host;this.menu=menu;this.api=api;this.io=io;
        profile=menu.scope();level=menu.level();
    }
    void close(){closed=true;generation++;}
    boolean current(){return !closed&&!host.isDestroyed()&&profile.equals(menu.scope())&&level==menu.level();}
    void message(String s){if(current())menu.toast(s);}
    void show(Models.Lineup lineup){
        LinearLayout page=column();page.setBackgroundColor(INK);page.setPadding(dp(39),dp(21),dp(39),dp(16));
        LinearLayout header=wordmark(21);
        TextView badge=label("     KIDS     /     "+KidsRules.NAMES[level],16,ICE,true);
        header.addView(badge,new LinearLayout.LayoutParams(0,-1,1));
        item(header,action("Switch profile",()->menu.picker()),150,42);
        page.addView(header,-1,dp(50));
        LinearLayout tabs=new LinearLayout(context);
        TextView live=action("KIDS   •   Live TV",()->live(lineup));
        item(tabs,live,210,44);item(tabs,action("Movies",()->browse(true,false)),170,44);
        item(tabs,action("Series",()->browse(false,false)),170,44);
        page.addView(tabs,-1,dp(52));
        status=label("",14,MIST,false);page.addView(status,-1,dp(39));
        list=new ListView(host);list.setDividerHeight(dp(3));
        page.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        host.setContentView(page);live.requestFocus();live(lineup);
    }
    interface Pick{void choose(int index);}
    void rows(List<String> values,Pick pick,String empty){
        status.setText(values.isEmpty()?empty:values.size()+" available");
        list.setAdapter(new ArrayAdapter<String>(host,android.R.layout.simple_list_item_1,values){
            public View getView(int i,View reused,ViewGroup parent){
                TextView v=(TextView)super.getView(i,reused,parent);v.setTextSize(17);
                v.setTextColor(WHITE);v.setSingleLine();v.setPadding(dp(18),0,dp(16),0);
                v.setBackgroundColor(0x182a3444);return v;
            }
        });
        list.setSelector(shape(0xff573844,ICE));list.setSelection(0);
        list.setOnItemClickListener((a,v,i,id)->{if(current())pick.choose(i);});
    }
    void live(Models.Lineup lineup){
        generation++;
        Map<String,String> groups=new HashMap<>();
        for(Models.Category g:lineup.categories)groups.put(g.id,g.name);
        List<Models.Channel> channels=new ArrayList<>();List<String> names=new ArrayList<>();
        CategorySettings prefs=new CategorySettings(host,menu.home.scope("main"));
        for(Models.Channel ch:lineup.channels){
            if(!prefs.hidden(ch.categoryId)&&KidsRules.live(level,ch.epgId,ch.name,groups.get(ch.categoryId))){
                channels.add(ch);names.add(ch.display+"     •     "+ch.epgId.substring(ch.epgId.lastIndexOf('.')+1).toUpperCase(Locale.ROOT));
            }
        }
        rows(names,i->play(host.liveIntent(channels.get(i))),"No matched children’s channels.");
    }
    void play(Intent intent){
        if(!current()||!KidsRules.valid(level))return;
        MainActivity.playerHost=new java.lang.ref.WeakReference<>(null);
        host.startActivity(intent.putExtra("kid_session",true));
    }
    void browse(boolean movies,boolean review){
        int ticket=++generation;
        if(review)return;
        else {list.setAdapter(null);status.setText("Checking titles…");}
        Catalogue catalogue=host.catalogue(movies);
        CategorySettings prefs=new CategorySettings(host,menu.home.scope("main")+(movies?"/movies":"/series"));
        io.execute(()->{
            try{
                JSONObject choices=host.family.approvals();
                Catalogue.Data data=catalogue.load(api);
                List<Entry> items=new ArrayList<>();List<String> labels=new ArrayList<>();
                for(Entry e:data.titles){
                    if(prefs.hidden(e.category))continue;
                    int band=FamilyFeed.level(e,choices);
                    if(review?band!=KidsRules.REVIEW:!KidsRules.visible(level,band))continue;
                    items.add(e);labels.add(e.name+"   "+KidsRules.year(e)+(review?"   •   "+e.groupName:""));
                }
                host.runOnUiThread(()->{
                    if(!current()||ticket!=generation)return;
                    
                    rows(labels,i->{
                        Entry e=items.get(i);
                        if(movies)vod(e,e.id,e.ext,"");else episodes(e);
                    },"No approved titles in these categories yet.");
                });
            }catch(Exception e){host.runOnUiThread(()->{
                if(!current()||ticket!=generation)return;
                if(review)message("Catalogue unavailable");else status.setText("Unable to check this catalogue. Please try again.");
            });}
        });
    }
    void episodes(Entry e){
        int ticket=++generation;message("Loading episodes…");
        io.execute(()->{
            try{
                JSONObject seasons=api.details(false,e.id).getJSONObject("episodes");
                List<String> labels=new ArrayList<>();List<JSONObject> rows=new ArrayList<>();
                for(String season:Household.keys(seasons)){
                    if(!season.matches("[1-9][0-9]{0,2}"))continue;
                    JSONArray episodes=seasons.optJSONArray(season);if(episodes==null)continue;
                    for(int i=0;i<episodes.length();i++){
                        JSONObject ep=episodes.optJSONObject(i);
                        if(ep==null||!ep.optString("id").matches("[0-9]+")||Discovery.adult(ep.optString("title"))||
                           ep.optBoolean("adult")||ep.optBoolean("is_adult")||ep.optInt("is_adult")>0||ep.optInt("adult")>0)continue;
                        String number=ep.optString("episode_num",String.valueOf(i+1));
                        if(!number.matches("[0-9]{1,5}"))continue;
                        labels.add("Season "+season+"   •   Episode "+number);rows.add(ep);
                    }
                }
                host.runOnUiThread(()->{
                    if(!current()||generation!=ticket)return;
                    if(labels.isEmpty()){message("No episodes available");return;}
                    new AlertDialog.Builder(host).setTitle(e.name).setItems(labels.toArray(new String[0]),(d,i)->{
                        JSONObject ep=rows.get(i);vod(e,ep.optString("id"),ep.optString("container_extension","mp4"),labels.get(i));
                    }).show();
                });
            }catch(Exception ex){host.runOnUiThread(()->message("Episodes unavailable"));}
        });
    }
    void vod(Entry e,String id,String extension,String episode){
        try{
            if(!current()||!KidsRules.visible(level,FamilyFeed.level(e,host.family.approvals())))return;
            boolean movie=episode.isEmpty();String key=movie?e.key():"Episode/"+id;
            Intent intent=new Intent(host,PlayerActivity.class).putExtra("channel",e.name).putExtra("vod",true)
                .putExtra("url",api.media(movie,id,extension)).putExtra("watch_account",profile)
                .putExtra("watch_title",e.key()).putExtra("watch_media",key).putExtra("history_name",e.name)
                .putExtra("history_category",e.category).putExtra("watch_position",new WatchHistory(host,profile).position(key));
            if(!movie)intent.putExtra("watch_episode",episode);
            play(intent);
        }catch(Exception unavailable){message("Unable to check this title");}
    }
}
