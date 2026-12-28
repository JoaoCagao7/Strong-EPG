package net.streamnova.tv;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;
import java.io.IOException;

/** Default profile reuses the original stores. Mirrors have an independent namespace. */
final class TvHouse {
    private final Context context;
    final SharedPreferences meta,tv;
    final String account;
    static final String[] OPTIONS={"resume_enabled","autoplay","vod_audio_language","vod_subtitle_language",
        "caption_size","caption_theme","vod_remember_audio","clock","seek_seconds"};
    static final String[] PARTS={"","/movies","/series"};
    TvHouse(Context c,String account){
        this.context=c.getApplicationContext();this.account=account;
        meta=prefs("house_"+account);tv=prefs("tv_settings");
    }
    SharedPreferences prefs(String key){return context.getSharedPreferences(key,0);}
    String role(){return meta.getString("role","off");}
    boolean mirror(){return role().equals("mirror");}
    String scope(String profile){
        return account+(mirror()?"_mirror_"+meta.getString("generation",""):"")+
            (profile.equals("main")?"":"_profile_"+profile);
    }
    JSONObject profiles()throws Exception{
        return new JSONObject(meta.getString("profiles","{\"main\":\"Home\"}"));
    }
    String selected(){return meta.getString("selected","main");}
    static final int MAX=6;
    JSONObject avatars()throws Exception{return new JSONObject(meta.getString("avatars","{}"));}
    boolean ready(){return meta.getBoolean("read191",false)&&meta.getBoolean("set191",false);}
    void confirm(String id)throws Exception{
        if(!profiles().has(id))throw new IOException();
        commit(meta.edit().putString("selected",id).putBoolean("set191",true));
    }
    int band(String id){return meta.getInt("band/"+scope(id),0);}
    String lockKey(){return "parent/"+scope("main");}
    void saveProfile(String id,String name,int avatar)throws Exception{
        saveProfile(id,name,avatar,id==null?0:band(id));
    }
    void saveProfile(String id,String name,int avatar,int level)throws Exception{
        if(level!=0&&(!KidsRules.valid(level)||!meta.contains(lockKey())||"main".equals(id)))throw new IOException();
        if(id!=null&&level!=band(id))throw new IOException();
        JSONObject list=profiles(),icons=avatars();
        name=name.trim();
        if(mirror()||name.isEmpty()||name.length()>24||name.matches(".*[\\p{Cntrl}].*")||avatar<0||avatar>=6)throw new IOException();
        if(id==null){
            if(list.length()>=MAX)throw new IOException();
            id=UUID.randomUUID().toString();
        }else if(!list.has(id))throw new IOException();
        for(String k:Household.keys(list))if(!k.equals(id)&&list.getString(k).equalsIgnoreCase(name))throw new IOException();
        commit(meta.edit().putString("profiles",list.put(id,name).toString()).putString("avatars",icons.put(id,avatar).toString())
            .putInt("band/"+scope(id),level).putBoolean("named191",true).putString("selected",id));
    }
    static boolean historyKey(String k){
        int i=k.indexOf('/');
        if(i<1||!k.substring(i+1).matches("(Movie|Series|Episode)/[^/]+"))return false;
        String field=k.substring(0,i);
        return Arrays.asList(Household.TITLE).contains(field)||Arrays.asList(Household.MEDIA).contains(field);
    }
    JSONObject options()throws Exception{
        JSONObject opts=new JSONObject();Map<String,?> all=tv.getAll();
        for(String k:OPTIONS)if(all.containsKey(k))opts.put(k,all.get(k));
        return opts;
    }
    Household.Snapshot snapshot()throws Exception{
        JSONObject layout=new JSONObject(),progress=new JSONObject(),list=profiles();
        for(String id:Household.keys(list)){
            String scope=scope(id);
            JSONObject group=new JSONObject().put("name",list.getString(id)).put("avatar",avatars().optInt(id,0));
            group.put("band",band(id));
            if(id.equals("main"))group.put("options",options()).put("parent",meta.getString(lockKey(),""))
                .put("revision",meta.getLong("revision193/"+scope,0)).put("approved",new JSONObject(meta.getString("approved193/"+scope,"{}")));
            for(String suffix:PARTS)group.put("categories"+suffix,
                prefs("category_customizations").getString("account_"+scope+suffix,"{}"));
            List<String> stars=new ArrayList<>(tv.getStringSet("favourites/"+scope,Collections.emptySet()));
            Collections.sort(stars);group.put("stars",new JSONArray(stars));
            JSONObject media=new JSONObject(),watch=new JSONObject();
            for(Map.Entry<String,?> e:prefs("watch_"+scope).getAll().entrySet()){
                String k=e.getKey();
                if(k.startsWith("fav/")&&Boolean.TRUE.equals(e.getValue()))media.put(k,true);
                if(historyKey(k))watch.put(k,e.getValue());
            }
            for(String ch:tv.getString("recent_"+scope,"").split(",")){
                if(!ch.isEmpty())watch.put("live/"+ch,tv.getLong("tuned/"+scope+"/"+ch,0));
            }
            group.put("media",media);layout.put(id,group);progress.put(id,watch);
        }
        return new Household.Snapshot(layout,progress,meta.getLong("rev",0));
    }
    static void writeOptions(SharedPreferences.Editor edit,JSONObject opts)throws Exception{
        for(String key:OPTIONS){
            if(!opts.has(key))edit.remove(key);
            else if(opts.get(key) instanceof Boolean)edit.putBoolean(key,opts.getBoolean(key));
            else edit.putInt(key,opts.getInt(key));
        }
    }
    static void commit(SharedPreferences.Editor e)throws Exception{if(!e.commit())throw new IOException();}
    synchronized void apply(Household.Snapshot incoming,boolean link)throws Exception{
        boolean copyLayout=link||mirror();
        JSONObject names=new JSONObject(),icons=new JSONObject();
        if(!incoming.layout.has("main")||incoming.layout.length()>MAX)throw new IOException();
        String generation=link?UUID.randomUUID().toString():meta.getString("generation","");
        SharedPreferences.Editor config=tv.edit(),categories=prefs("category_customizations").edit();
        List<SharedPreferences.Editor> watches=new ArrayList<>();
        SharedPreferences.Editor end=meta.edit().putLong("rev",incoming.rev);
        String proof=incoming.layout.getJSONObject("main").optString("parent","");
        if(!proof.isEmpty()&&!proof.matches("[a-f0-9-]{36}:[A-Za-z0-9+/]{43}="))throw new IOException();
        if(!link&&mirror()&&meta.contains(lockKey())&&proof.isEmpty())throw new IOException();
        if(!link&&!incoming.layout.has(selected()))throw new IOException();
        for(String id:Household.keys(incoming.layout)){
            if(!id.equals("main")&&!id.matches("[a-f0-9-]{36}"))throw new IOException();
            JSONObject group=incoming.layout.getJSONObject(id);
            String name=group.getString("name").trim();
            int avatar=group.optInt("avatar",0);
            if(name.isEmpty()||name.length()>24||avatar<0||avatar>=6)throw new IOException();
            names.put(id,name);icons.put(id,avatar);
            String target=link?account+"_mirror_"+generation+(id.equals("main")?"":"_profile_"+id):scope(id);
            int level=group.has("band")?group.getInt("band"):0;
            if(level!=0&&(!KidsRules.valid(level)||id.equals("main")||proof.isEmpty()))throw new IOException();
            if(!link&&profiles().has(id)&&band(id)!=level)throw new IOException();
            if(copyLayout){
                end.putInt("band/"+target,level);
                if(id.equals("main")){
                    if(!proof.isEmpty())end.putString("parent/"+target,proof);
                    long stamp=group.optLong("revision",0);
                    JSONObject allowed=group.optJSONObject("approved");
                    if(stamp<meta.getLong("revision193/"+target,0)||stamp>0&&allowed==null)throw new IOException();
                    end.putLong("revision193/"+target,stamp).putString("approved193/"+target,allowed==null?"{}":allowed.toString());
                }
            }
            SharedPreferences store=prefs("watch_"+target);
            SharedPreferences.Editor watch=store.edit();watches.add(watch);
            if(copyLayout){
                for(String part:PARTS){
                    String raw=group.getString("categories"+part);new JSONObject(raw);
                    categories.putString("account_"+target+part,raw);
                }
                JSONArray stars=group.getJSONArray("stars");
                Set<String> ids=new HashSet<>();
                for(int i=0;i<stars.length();i++)ids.add(stars.getString(i));
                config.putStringSet("favourites/"+target,ids);
                for(String k:store.getAll().keySet())if(k.startsWith("fav/"))watch.remove(k);
                for(String k:Household.keys(group.getJSONObject("media")))if(k.startsWith("fav/"))watch.putBoolean(k,true);
                if(id.equals("main"))writeOptions(config,group.getJSONObject("options"));
            }
            JSONObject data=incoming.history.getJSONObject(id);
            for(String k:store.getAll().keySet())if(historyKey(k)&&!data.has(k))watch.remove(k);
            List<String> live=new ArrayList<>();
            for(String k:Household.keys(data)){
                if(k.startsWith("live/")){
                    live.add(k.substring(5));config.putLong("tuned/"+target+"/"+k.substring(5),data.getLong(k));
                }else if(historyKey(k)){
                    Object v=data.get(k);
                    if(v instanceof String)watch.putString(k,(String)v);
                    else if(v instanceof Boolean)watch.putBoolean(k,(Boolean)v);
                    else watch.putLong(k,data.getLong(k));
                }
            }
            Collections.sort(live,(x,y)->Long.compare(data.optLong("live/"+y),data.optLong("live/"+x)));
            config.putString("recent_"+target,android.text.TextUtils.join(",",live.subList(0,Math.min(12,live.size()))));
        }
        if(link)commit(meta.edit().putString("backup",profiles().toString()).putString("oldIcons",avatars().toString()).putBoolean("oldReady",ready()).putString("prior",selected())
                .putString("settingsBackup",options().toString()));
        for(SharedPreferences.Editor e:watches)commit(e);
        commit(categories);commit(config);
        if(copyLayout)end.putString("profiles",names.toString()).putString("avatars",icons.toString());
        if(link)end.putBoolean("set191",true).putString("role","mirror").putString("generation",generation).putString("selected","main");
        commit(end);
    }
    synchronized void restore()throws Exception{
        if(!meta.contains("backup"))throw new IOException();
        commit(tv.edit().putString("lastMirrorOptions/"+account,options().toString()));
        commitOptions(new JSONObject(meta.getString("settingsBackup","{}")));
        commit(meta.edit().putBoolean("set191",meta.getBoolean("oldReady",false)).putString("avatars",meta.getString("oldIcons","{}")).remove("oldIcons").remove("oldReady").putString("profiles",meta.getString("backup","")).putString("selected",meta.getString("prior","main"))
            .remove("generation").remove("role").remove("rev").remove("backup").remove("prior").remove("settingsBackup"));
    }
    private void commitOptions(JSONObject opts)throws Exception{
        SharedPreferences.Editor edit=tv.edit();writeOptions(edit,opts);commit(edit);
    }
}
