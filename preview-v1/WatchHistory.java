package net.streamnova.tv;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.Locale;

/** Positions belong to individual movies/episodes. Series recency belongs to the series. */
final class WatchHistory {
    final SharedPreferences store,settings;
    WatchHistory(Context context,String account){
        settings=context.getSharedPreferences("tv_settings",0);
        store=context.getSharedPreferences("watch_"+account,Context.MODE_PRIVATE);
    }
    boolean favourite(String title){return store.getBoolean("fav/"+title,false);}
    void toggle(String title){store.edit().putBoolean("fav/"+title,!favourite(title)).apply();}
    long recent(String title){return store.getLong("recent/"+title,0);}
    void forget(String title){store.edit().remove("recent/"+title).apply();}
    long position(String media){return settings.getBoolean("resume_enabled",true)?store.getLong("position/"+media,0):0;}
    String lastEpisode(String title){return store.getString("last/"+title,"");}
    String episodeLabel(String title){return store.getString("label/"+title,"");}
    boolean completed(String key){return store.getBoolean("done/"+key,false);}
    int percent(String key){
        if(completed(key))return 100;
        long duration=store.getLong("length/"+key,0);
        return duration<=0?0:(int)Math.min(100,position(key)*100/duration);
    }
    void record(Intent source,long position,boolean completed){
        String title=source.getStringExtra("watch_title"),media=source.getStringExtra("watch_media");
        if(title==null||media==null)return;
        SharedPreferences.Editor edits=store.edit().putLong("recent/"+title,System.currentTimeMillis());
        if(source.hasExtra("history_name")){
            edits.putString("name/"+title,source.getStringExtra("history_name"));
            edits.putString("category/"+title,source.getStringExtra("history_category"));
            edits.putString("art/"+title,source.getStringExtra("history_art"));
        }else edits.remove("art/"+title).remove("name/"+title).remove("category/"+title);
        long duration=source.getLongExtra("watch_length",0);
        if(duration>0)edits.putLong("length/"+media,duration);
        edits.putBoolean("done/"+media,completed);
        if(completed)edits.remove("position/"+media);else edits.putLong("position/"+media,Math.max(0,position));
        if(media.startsWith("Episode/")){
            edits.putString("last/"+title,media);
            edits.putString("label/"+title,source.getStringExtra("watch_episode"));
        }
        edits.apply();
    }
    static String time(long millis){
        long s=millis/1000;
        return s>=3600?String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s/60%60,s%60):
                String.format(Locale.ROOT,"%d:%02d",s/60,s%60);
    }
}
