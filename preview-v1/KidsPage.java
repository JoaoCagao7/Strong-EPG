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
        item(header,action("Switch profile",()->menu.picker(false)),150,42);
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
        if(review)message("Checking titles…");
        else {list.setAdapter(null);status.setText("Checking titles…");}
        Catalogue catalogue=host.catalogue(movies);
        CategorySettings prefs=new CategorySettings(host,menu.home.scope("main")+(movies?"/movies":"/series"));
        io.execute(()->{
            try{
                JSONObject choices=menu.home.decisions();
                Catalogue.Data data=catalogue.load(api);
                List<Entry> items=new ArrayList<>();List<String> labels=new ArrayList<>();
                for(Entry e:data.titles){
                    if(prefs.hidden(e.category))continue;
                    int band=KidsRules.result(e,choices);
                    if(review?band!=KidsRules.REVIEW:!KidsRules.visible(level,band))continue;
                    items.add(e);labels.add(e.name+"   "+KidsRules.year(e)+(review?"   •   "+e.groupName:""));
                }
                host.runOnUiThread(()->{
                    if(!current()||ticket!=generation)return;
                    if(review){decide(items,labels,0);return;}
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
            if(!current()||!KidsRules.visible(level,KidsRules.result(e,menu.home.decisions())))return;
            boolean movie=episode.isEmpty();String key=movie?e.key():"Episode/"+id;
            Intent intent=new Intent(host,PlayerActivity.class).putExtra("channel",e.name).putExtra("vod",true)
                .putExtra("url",api.media(movie,id,extension)).putExtra("watch_account",profile)
                .putExtra("watch_title",e.key()).putExtra("watch_media",key).putExtra("history_name",e.name)
                .putExtra("history_category",e.category).putExtra("watch_position",new WatchHistory(host,profile).position(key));
            if(!movie)intent.putExtra("watch_episode",episode);
            play(intent);
        }catch(Exception unavailable){message("Unable to check this title");}
    }
    void review(){
        if(level!=0||menu.locked())return;
        new AlertDialog.Builder(host).setTitle("Kids • Parent review")
            .setItems(new String[]{"Review movies","Review series","Export pending titles","Review earlier decisions"},(d,i)->{
                if(!current())return;
                if(i<2)browse(i==0,true);
                else if(i==2){
                    try{host.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                        .putExtra(Intent.EXTRA_TITLE,"StreamNova-pending.jsonl"),EXPORT);}
                    catch(android.content.ActivityNotFoundException missing){message("No file picker on this device. Use the review list here.");}
                }else previous();
            }).show();
    }
    void previous(){
        try{
            JSONObject decisions=menu.home.decisions();
            List<String> ids=Household.keys(decisions);List<String> labels=new ArrayList<>();
            for(String id:ids){
                JSONArray a=new JSONArray(id);int band=decisions.getInt(id);
                labels.add(a.getString(2)+" "+a.getString(3)+"  •  "+(band==KidsRules.BLOCK?"Hidden":KidsRules.NAMES[band]));
            }
            if(ids.isEmpty()){message("No saved decisions");return;}
            new AlertDialog.Builder(host).setTitle("Select to return to review").setItems(labels.toArray(new String[0]),(d,i)->{
                if(current())save(ids.get(i),0);
            }).show();
        }catch(Exception e){message("Decisions unavailable");}
    }
    boolean save(String key,int band){
        try{
            if(!current()||level!=0||menu.locked())return false;
            JSONObject decisions=menu.home.decisions();
            if(band==0)decisions.remove(key);else decisions.put(key,band);
            return menu.home.meta.edit().putString(menu.home.reviewKey(),decisions.toString()).commit();
        }catch(Exception e){return false;}
    }
    void decide(List<Entry> items,List<String> labels,int start){
        if(!current()||level!=0)return;
        if(items.isEmpty()){message("No pending titles in the matched categories");return;}
        AlertDialog dlg=new AlertDialog.Builder(host).setTitle(items.size()+" awaiting review")
            .setItems(labels.toArray(new String[0]),(d,i)->{
                Entry e=items.get(i);
                new AlertDialog.Builder(host).setTitle(labels.get(i)).setItems(Arrays.copyOf(KidsRules.ACTIONS,4),(x,n)->{
                    if(save(KidsRules.key(e),n==0?KidsRules.BLOCK:n)){items.remove(i);labels.remove(i);}
                    else message("Decision not saved");
                    decide(items,labels,i);
                }).setOnCancelListener(x->decide(items,labels,i)).show();
            }).show();
        dlg.getListView().setSelection(Math.min(start,items.size()-1));
    }
    void export(Uri dest){
        if(!current()||level!=0||menu.locked()||dest==null||!"content".equals(dest.getScheme()))return;
        Catalogue[] lists={host.catalogue(true),host.catalogue(false)};
        message("Preparing title list…");
        io.execute(()->{
            int count=0;
            try(BufferedWriter w=new BufferedWriter(new OutputStreamWriter(host.getContentResolver().openOutputStream(dest,"wt"),"UTF-8"))){
                JSONObject decisions=menu.home.decisions();
                for(int i=0;i<lists.length;i++){
                    CategorySettings prefs=new CategorySettings(host,menu.home.scope("main")+(i==0?"/movies":"/series"));
                    for(Entry e:lists[i].load(api).titles)if(!prefs.hidden(e.category)&&KidsRules.result(e,decisions)==KidsRules.REVIEW){
                        w.write(KidsRules.report(e));w.newLine();count++;
                    }
                }
                w.flush();
            }catch(Exception ex){host.runOnUiThread(()->message("Export incomplete. Please discard the file."));return;}
            int total=count;host.runOnUiThread(()->message(total+" titles exported"));
        });
    }
}
